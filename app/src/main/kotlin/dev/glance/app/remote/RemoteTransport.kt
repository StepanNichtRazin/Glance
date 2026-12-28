package dev.glance.app.remote

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.glance.protocol.Failure
import dev.glance.protocol.REMOTE_PORT
import dev.glance.protocol.Request
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun ConnectivityManager.overlay(): Inet4Address? {
    val network = activeNetwork ?: return null
    if (getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) != true) return null
    return getLinkProperties(network)?.linkAddresses?.map { it.address }
        ?.filterIsInstance<Inet4Address>()?.singleOrNull { it.isOverlay() }
}

internal class Identity(val context: SSLContext, val fingerprint: String) {
    companion object {
        private const val ALIAS = "glance.remote.tls.v1"

        @Synchronized
        fun load(): Identity {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!store.containsAlias(ALIAS)) {
                val now = System.currentTimeMillis()
                val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    // Conscrypt signs the TLS transcript digest using NONEwithECDSA.
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_NONE)
                    .setCertificateNotBefore(Date(now - 86_400_000))
                    .setCertificateNotAfter(Date(now + 3650L * 86_400_000))
                    .build()
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
                    .apply { initialize(spec) }.generateKeyPair()
            }
            val leaf = store.getCertificate(ALIAS) as X509Certificate
            val key = store.getKey(ALIAS, null) as PrivateKey
            val tls = SSLContext.getInstance("TLS")
            tls.init(arrayOf(ServerKey(key, leaf)), null, null)
            return Identity(tls, leaf.encoded.sha256Hex())
        }
    }
}

/** One bounded request per TLS connection. No listening on wildcard or Wi-Fi addresses. */
internal class RemoteTransport {
    private val peers = ConcurrentHashMap.newKeySet<SSLSocket>()
    @Volatile private var listener: SSLServerSocket? = null
    @Volatile private var closed = false

    fun close() {
        closed = true
        runCatching { listener?.close() }
        peers.forEach { runCatching { it.close() } }
    }

    suspend fun serve(
        local: Inet4Address, identity: Identity,
        ready: () -> Unit,
        handle: suspend (String, Request) -> Reply,
    ) = withContext(Dispatchers.IO) {
        require(local.isOverlay())
        val socket = identity.context.serverSocketFactory.createServerSocket() as SSLServerSocket
        listener = socket
        try {
            if (closed) return@withContext
            socket.reuseAddress = true
            socket.enabledProtocols = socket.supportedProtocols.filter {
                it == "TLSv1.3" || it == "TLSv1.2"
            }.toTypedArray()
            socket.bind(InetSocketAddress(local, REMOTE_PORT), 6)
            withContext(Dispatchers.Main.immediate) { ready() }
            while (isActive && !closed) {
                val peer = socket.accept() as SSLSocket
                if (closed || !peer.inetAddress.isOverlay() || peers.size >= 4) {
                    peer.close()
                    continue
                }
                peers.add(peer)
                launch {
                    try {
                        peer.use {
                            if (!closed) exchange(it, handle)
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        // A broken connection must not stop other clients or disclose request data.
                    } finally {
                        peers.remove(peer)
                    }
                }
            }
        } finally {
            close()
        }
    }

    internal suspend fun exchange(peer: SSLSocket, handle: suspend (String, Request) -> Reply) = coroutineScope {
        val deadline = launch { delay(7_000); runCatching { peer.close() } }
        try {
            peer.soTimeout = 2_500
            peer.startHandshake()
            val request = peer.inputStream.buffered().request()
            val response = if (request == null) Reply(error = Failure.REQUEST) else {
                withContext(Dispatchers.Main.immediate) { handle(requireNotNull(peer.inetAddress.hostAddress), request) }
            }
            response.write(peer.outputStream)
        } finally {
            deadline.cancel()
        }
    }
}

/** Restrict TLS to this identity even if the app owns additional keys. */
private class ServerKey(
    private val key: PrivateKey,
    private val cert: X509Certificate,
) : X509ExtendedKeyManager() {
    override fun getClientAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
    override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? = null
    override fun getServerAliases(type: String?, issuers: Array<out Principal>?): Array<String>? =
        if (type == "EC") arrayOf("server") else null
    override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?) =
        getServerAliases(type, issuers)?.firstOrNull()
    override fun chooseEngineServerAlias(type: String?, issuers: Array<out Principal>?, engine: javax.net.ssl.SSLEngine?) =
        getServerAliases(type, issuers)?.firstOrNull()
    override fun getPrivateKey(alias: String?) = key.takeIf { alias == "server" }
    override fun getCertificateChain(alias: String?) = arrayOf(cert).takeIf { alias == "server" }
}
