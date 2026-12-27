# Remote access

Glance Remote is an optional macOS 14+ companion. [Build the Mac client](../mac/README.md) and connect both devices to the same private Tailscale network. The Android app must be visible and the phone unlocked. The Mac can be on another network. The phone needs a local Wi-Fi or Ethernet path to the sleeping host.

## Set up

1. Set a device PIN or password. Install [Tailscale on Android](https://tailscale.com/docs/install/android) and [on macOS](https://tailscale.com/docs/install/mac). Restrict access to TCP 41473 on the phone to the intended Mac using the [network policy](https://tailscale.com/docs/features/access-control/grants). Check existing broad permissions as well. Leave the phone on split routing so the server subnet stays local. Avoid port forwarding and public sharing.
2. On Android, create a server with its private IPv4 address, TCP service port and unicast Ethernet MAC address. The broadcast address is optional. Configure the target for Wake-on-LAN before putting it to sleep.
3. In Glance, open **Mac**, enable **Accept commands** and select **Pair Mac**. Confirm changes with the Android device credential. Read the phone address, six groups of four hexadecimal characters and eight-digit code directly from the protected dialog. Enter them into Glance Remote on your Mac. Never share them. If pairing fails after the phone accepted the code, revoke the existing grant and start over.
4. Under **Wake over LAN**, explicitly select one server and confirm. A check mark identifies the permitted target. Use **Разбудить** on the Mac. The phone sends three magic packets and checks the chosen TCP port on demand. A slow boot may outlast the two checks. A successful TCP handshake confirms only that a listener answered.
5. For optional live viewing, select one or eight hours on the phone. Grant Android camera permission and confirm the local prompt. The Mac can view one lens at a time during that window. Each preview ends after five minutes. Stop before switching lenses. Tap the amber indicator on Android to withdraw camera access immediately.

## Boundaries and recovery

- The listener runs on an IPv4 address in 100.64.0.0/10 on the active Android VPN. It checks address range and VPN transport, not the VPN provider identity. Use a trusted VPN. The Mac verifies the first 96 bits of the leaf SHA-256 fingerprint on pairing and pins the complete fingerprint for all later TLS connections.
- Credentials are independent of metrics accounts. Pairing is single-use, expires after two minutes and permits five attempts. A successful exchange issues two random 256-bit bearer credentials for wake/probe and camera/stop. The Mac stores them in Keychain. Android stores their hashes and the peer IPv4 in private preferences. The server signing key lives in Android Keystore.
- No arbitrary host, port or MAC is accepted over the wire. The local target is bound to the selected physical link, subnet and source address. Changing the server profile or losing the selected link can require reselecting it. Wake requests are limited to one every 15 seconds. The phone refuses ambiguous local routes and VPN routes covering the target or its broadcast.
- The camera opens only on an authorized preview request. A visible indicator names the active lens. Leaving the app, locking the phone or losing the VPN ends camera access. The camera closes after five seconds without requests. Access for another preview remains available until the local grant expires or is withdrawn. No microphone permission, saved video or remote shell is involved. Someone with access to the receiving screen could still capture it.
- Revoke a lost Mac on the phone and remove it from the private network. Forgetting the phone in the Mac app only removes local credentials. A changed overlay address or changed identity may require fresh pairing. After an Android process restart, re-enable access and reselect the wake target. Camera access always starts disabled.
- The phone does not forward camera data or wake requests to the monitoring service. Glance does not provide unattended camera access after reboot. Use a dedicated display device in a location where everyone present agrees to viewing.

## Verification

Run the standard Gradle tests and the local [Swift transport tests](../mac/Tests/transport.py). Connected tests exercise a pinned TLS handshake on loopback. Camera and wake instrumentation are opt-in and limited to an isolated Android emulator. Use emulated cameras and the emulator LAN with its synthetic host at 10.0.2.2. Never grant the test app camera access on a personal device.
