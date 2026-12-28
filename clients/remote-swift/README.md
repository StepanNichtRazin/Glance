# Glance Remote · Swift client

Glance Remote pairs with a Glance dashboard over a private VPN. The dashboard can send a wake request to a server on its own network or grant temporary access to a camera. Each action needs separate permission on the dashboard.

## Build and test

This implementation requires macOS 14 or newer and Xcode Command Line Tools. The tests use Python 3 and OpenSSL. Run these commands from this directory.

```sh
./build.sh
python3 Tests/localization.py
python3 Tests/transport.py
open "build/Glance Remote.app"
```

The build produces a locally signed app for the current architecture. A new build may prompt you to grant access to secure storage again. The localization test verifies English and Russian strings in the built app, including the network permission prompt. The transport test runs a temporary TLS peer on loopback using a test-only client.

## Connect a dashboard

1. Follow the [remote access setup guide](../../docs/remote.md) to configure the private network and enable pairing. The client accepts numeric VPN IPv4 addresses in `100.64.0.0/10`.
2. Read the address, 24-character certificate fingerprint and eight-digit code directly from the dashboard. Enter them into Glance Remote and choose **Pair**. The client verifies the fingerprint prefix before transmitting the code and pins the full certificate fingerprint for subsequent connections.
3. Select the wake target on the dashboard. Choose **Wake** in the client. A successful TCP check confirms that the configured server port responded. If both checks time out, the server may still be starting.
4. To preview a camera, allow viewing on the dashboard and choose **Front** or **Rear** in the client. Use **Stop** before switching cameras. The preview ends when the client loses focus or after five minutes. The client displays up to four frames per second without saving images or requesting audio.
5. To revoke access, remove the pairing on the dashboard. **Forget dashboard** removes the credentials from this client only.

The client stores separate wake and camera credentials in the system keychain. If the certificate fingerprint changes, verify the cause on the dashboard before pairing again.
