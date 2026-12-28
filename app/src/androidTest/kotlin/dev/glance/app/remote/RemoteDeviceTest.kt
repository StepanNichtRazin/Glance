package dev.glance.app.remote

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import dev.glance.app.MainActivity
import dev.glance.app.R
import dev.glance.protocol.Command
import dev.glance.protocol.Failure
import java.net.InetAddress
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class RemoteDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun controlsStartWithNoCameraOrAccess() {
        compose.onNodeWithText(compose.activity.getString(R.string.remote_action)).assertExists()
        compose.onNodeWithTag("remote").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.remote_title)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.remote_enabled)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.remote_pair)).assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.done)).performClick()
    }

    @Test fun stableCertificate() {
        val identity = Identity.load()
        assertTrue(identity.fingerprint.matches(Regex("[0-9a-f]{64}")))
        assertEquals(identity.fingerprint, Identity.load().fingerprint)
    }

    @Test fun keystoreCompletesPinnedHandshake() {
        val identity = Identity.load()
        val trust = object : X509TrustManager {
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = error("No clients")
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                check(chain.first().encoded.sha256Hex() == identity.fingerprint)
            }
        }
        val client = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
        val localhost = InetAddress.getByName("127.0.0.1")
        val socket = identity.context.serverSocketFactory.createServerSocket(0, 1, localhost) as SSLServerSocket
        socket.use {
            socket.soTimeout = 5_000
            runBlocking(Dispatchers.IO) {
                val server = async {
                    (socket.accept() as SSLSocket).use { peer ->
                        RemoteTransport().exchange(peer) { _, request ->
                            assertEquals(Command.PAIR, request.command)
                            Reply(error = Failure.AUTH)
                        }
                    }
                }
                (client.socketFactory.createSocket(localhost, socket.localPort) as SSLSocket).use { peer ->
                    peer.soTimeout = 5_000
                    peer.startHandshake()
                    peer.outputStream.write("PAIR 00000000\n".toByteArray())
                    assertEquals("ERR AUTH", peer.inputStream.bufferedReader().readLine())
                }
                server.await()
            }
        }
    }

    @Test fun virtualLenses() {
        assumeTrue(Build.HARDWARE.startsWith("ranchu") &&
            InstrumentationRegistry.getArguments().getString("virtualLenses") == "true")
        val activity = compose.activity
        assertEquals(PackageManager.PERMISSION_GRANTED, activity.checkSelfPermission(Manifest.permission.CAMERA))
        runBlocking {
            val camera = CameraFrames(activity, activity)
            try {
                for (front in listOf(true, false, false)) {
                    val bytes = withContext(Dispatchers.Main) { camera.frame(front) }
                    val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    assertTrue(maxOf(image.height, image.width) in 1..640)
                    image.recycle()
                }
            } finally {
                withContext(Dispatchers.Main) { camera.stop() }
            }
        }
    }
}
