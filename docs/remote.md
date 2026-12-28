# Remote access

Glance runs on the **dashboard**. Glance Remote is the **client**. The **server** is the machine the dashboard can wake. The dashboard and client communicate directly. The metrics service has no role in pairing or control.

## Requirements

- Use a trusted private VPN with an IPv4 address in `100.64.0.0/10` on each side. The dashboard checks that its active network is a VPN with a single matching address. It does not identify a VPN provider.
- Restrict inbound TCP port 41473 on the dashboard to the intended client in the VPN policy. Do not publish this port or forward it on a router. A manual pairing step is still required.
- Set a lock screen PIN or password on the dashboard. Keep Glance visible and the screen unlocked while accepting commands.
- For wake requests, the dashboard needs a Wi-Fi or Ethernet link to the server. Keep that subnet outside the VPN routes. The client can be on a different network.

## Pair a client

1. Open **Remote** in Glance. Enable **Accept commands** and select **Pair client**. Confirm changes with the local device credential.
2. Read the dashboard VPN address, 24-character certificate fingerprint and eight-digit code directly from the protected pairing dialog. Enter them in [Glance Remote](../clients/remote-swift/README.md) and choose **Pair**. The code is valid for two minutes and up to five attempts. Keep it private.
3. Verify that **Client** shows the expected VPN address. The dashboard accepts a single paired client. If the exchange was interrupted after the dashboard accepted the code, revoke the existing pairing before starting over.

## Allow a wake request

In **Servers**, create a profile with the private IPv4 address, service port and unicast MAC address of the server. Under **Remote → Wake over LAN**, select that profile and confirm. A check mark identifies the current target. Select it again to withdraw permission.

Choose **Wake** in the client. The dashboard sends three magic packets. The client then requests TCP checks after roughly 15 and 35 seconds. A successful handshake confirms that a listener answered. A slow boot can outlast both checks.

The client cannot supply a host, port or hardware address. The dashboard checks the selected physical link, subnet and source address before sending. If the local network changes, verify the profile and select it again. Wait at least 15 seconds between wake requests.

## Allow a live preview

Under **Remote → Dashboard cameras**, choose one or eight hours and approve the local permission prompts. In the client, choose **Front** or **Rear**. Each preview lasts up to five minutes. Choose **Stop** before switching cameras. The indicator on the dashboard identifies the active camera. Tap it to withdraw camera access immediately.

The camera opens on an authorized preview request. It closes after five seconds without requests. A new preview can start during the remaining grant period. Leaving Glance, locking the dashboard or losing the VPN ends the grant. Glance requests no microphone access and saves no frames to disk. Anyone who can see the receiving screen could capture it. Use a location where everyone present agrees to viewing.

## Disable or revoke access

- Turn off **Accept commands** to stop the listener. Restarting Glance requires enabling it again and reselecting a wake target. Camera access always starts disabled.
- Choose **Revoke client access** on the dashboard to invalidate both credentials. Remove a lost client from the VPN too. **Forget dashboard** only deletes the local credentials on that client.
- Changes to either VPN address or the dashboard certificate may require pairing again. Verify any unexpected changes on the dashboard before continuing.

See the [protocol specification](remote-protocol.md) for wire formats, authentication and failure codes.
