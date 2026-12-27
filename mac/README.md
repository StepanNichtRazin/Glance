# Glance Remote for macOS

This companion app sends Wake-on-LAN requests to Glance on a paired Android phone and can display a short live preview from either camera. Both devices need Tailscale connectivity. No public port or VDS account is needed.

## Build and test

On macOS 14 or newer with Xcode Command Line Tools, run these commands from this directory.

```sh
./build.sh
python3 Tests/transport.py
open "build/Glance Remote.app"
```

The build produces a locally signed app for the Mac's architecture. A new local build may require renewed Keychain access. The transport test uses Python 3 and OpenSSL. It builds a separate test client and runs against a temporary TLS peer on loopback. The release build accepts only numeric Tailscale IPv4 addresses.

## Connect

1. Configure a local server with a Wake-on-LAN address in Glance on Android. Enable remote access and open pairing on the phone.
2. Enter the phone's Tailscale IPv4 address, the displayed 24-character certificate fingerprint and the eight-digit one-time code on the Mac. Read the fingerprint directly from the phone.
3. Select and confirm the wake target on the phone. Keep Glance visible on the unlocked phone. To wake the server, choose **Разбудить**. Glance sends a magic packet, then checks the configured TCP port up to twice. An unanswered probe can mean the server is still starting or the port is unreachable.
4. To view a camera, first grant camera access on the phone. Choose **Фронтальная** or **Основная** on the Mac. Use **Остановить** before switching cameras. The preview stops when the app loses focus or after five minutes. The app does not record audio or save images. Preview frame rate depends on latency and is capped at about four frames per second.
5. To revoke access, remove the pairing on the phone. **Забыть телефон** deletes only the Mac's local Keychain item.

A pairing requires trust in the fingerprint shown on the phone. The client checks that prefix before sending the one-time code and pins the full SHA-256 certificate fingerprint on subsequent requests. Separate wake and camera credentials are stored in the Mac's Keychain. If the certificate changes, verify the cause on the phone before pairing again.
