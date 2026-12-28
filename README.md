<h1 align="center"><img src="docs/images/glance.svg" alt="" width="44" align="absmiddle"> Glance</h1>

<p align="center">
  <strong>Turn a spare phone into a desk clock and server dashboard.</strong><br>
  Check server load, track device health and wake a sleeping machine.
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> ·
  <a href="#glance-remote">Remote</a> ·
  <a href="docs/metrics.md">Metrics</a> ·
  <a href="#build">Build</a> ·
  <a href="README.ru.md">Русский</a>
</p>

<p align="center">
  <a href="docs/images/clock-en.jpg"><img src="docs/images/clock-en.jpg" width="30%" alt="Clock with a seconds ring, charging status and a mountain lake at twilight"></a>&nbsp;
  <a href="docs/images/servers-en.png"><img src="docs/images/servers-en.png" width="30%" alt="Server cards with latency, CPU, memory, temperature and a Wake button"></a>&nbsp;
  <a href="docs/images/device-en.png"><img src="docs/images/device-en.png" width="30%" alt="Device battery gauge, temperature, memory and storage"></a>
</p>
<p align="center">
  <sub>Sample data &nbsp; · &nbsp; <a href="docs/clock.png">Landscape view</a></sub>
</p>

## Quick start

Glance runs on **Android 8.0+**. You can use the clock, device readings and TCP checks without an account, root access or a hosted Glance service. Both apps support English and Russian.

1. [Build and install the dashboard](#build). Open **Display** to dim the clock, hide the landscape or keep the screen awake while charging.
2. Go to **Servers → Add server**. Enter a name, a hostname or IPv4 address, and a TCP port. Choose a service you actually use, such as SSH on port `22`.
3. Tap **Save**. The card shows how long it took to connect. Swipe to **Device** for the dashboard's own battery temperature, memory and storage.

### Add metrics or Wake-on-LAN

Each server profile can use either feature independently.

| To see or do this | Add to the profile |
| --- | --- |
| Track CPU, memory, temperatures, storage, network traffic and uptime | An [HTTPS endpoint](docs/metrics.md) that returns JSON. Use a dedicated read-only login for protected endpoints. |
| Wake a server on the same local network | The network adapter's MAC address. Enable Wake-on-LAN in the server firmware and OS. Leave the broadcast field blank for automatic detection. |

**Why can an unreachable server still show measurements?** The TCP check goes to the server. A separate collector can keep serving its last sample while the server sleeps. Glance marks samples older than five minutes as out of date.

## Glance Remote

Leave the dashboard on the server's local network. The optional [macOS 14+ client](clients/remote-swift) sends a wake request over a private VPN. The dashboard sends the Wake-on-LAN packet locally. The client checks the service after 15 seconds and retries at 35 seconds if needed.

<p align="center">
  <a href="docs/images/remote-en.png"><img src="docs/images/remote-en.png" width="640" alt="Glance Remote pairing form for the dashboard VPN address, certificate fingerprint and one-time code"></a>
</p>

1. Connect both devices to a private VPN with IPv4 addresses in `100.64.0.0/10`. Allow TCP `41473` to the dashboard only from the client. Keep the server's LAN outside the VPN routes.
2. On the dashboard, open **Remote → Accept commands → Pair client**. Enter the displayed address, certificate fingerprint and one-time code in Glance Remote.
3. Under **Wake over LAN**, select the server and confirm on the dashboard. Keep Glance visible and the screen unlocked. After restarting Glance, enable commands and select the target again. Check both settings if you rotate the screen.

**Camera access is separate.** Grant access on the dashboard for one or eight hours. Each preview lasts up to five minutes. Locking the screen or leaving Glance revokes camera access. The client records neither audio nor video.

[Pairing and recovery](docs/remote.md) · [Remote protocol](docs/remote-protocol.md)

<details>
<summary><strong>Network activity and data storage</strong></summary>

- Glance refreshes device readings every 10 seconds in the foreground. Visible server cards check TCP and HTTPS independently, waiting 20 seconds after each result. If the endpoint returns 401 or Glance cannot read the saved login, check the credentials and reopen the card to resume polling.
- TCP checks open a connection without sending application data. The metrics client sends a GET to the configured URL. Keep secrets out of the URL. Glance encrypts saved logins using Android Keystore and excludes app data from backups.
- Wake sends three 102-byte packets to UDP port 9. A custom broadcast address must match the local subnet. With a split VPN, use the server's private IPv4 address. A local wake triggers a TCP check after six seconds.
- Remote commands are off by default. Glance collects no analytics.

</details>

## Build

### Android dashboard

Install JDK 21, Android SDK Platform 36.1 and Build Tools 36.0.0. Set `ANDROID_HOME` or define `sdk.dir` in an untracked `local.properties`. From the repository root, run the following with one authorized device connected.

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Desktop client

On macOS 14+ with Xcode Command Line Tools installed, run the [client build](clients/remote-swift/README.md).

```sh
./clients/remote-swift/build.sh
open "clients/remote-swift/build/Glance Remote.app"
```

<details>
<summary><strong>Tests and continuous integration</strong></summary>

```sh
./gradlew :protocol:jvmTest :core:test :data:testDebugUnitTest :app:testDebugUnitTest lintDebug
python3 clients/remote-swift/Tests/localization.py
python3 clients/remote-swift/Tests/transport.py
```

Run the client tests after building the desktop app. For native protocol tests, use `:protocol:linuxX64Test` on Linux x64 or `:protocol:macosArm64Test` on Apple silicon.

**Use a dedicated test device** for `./gradlew :app:connectedDebugAndroidTest`. Connected tests can remove app data. Start with empty app storage. Virtual camera and wake tests require explicit opt-in on an emulator.

[View the verification workflow](.github/workflows/verify.yml)

</details>

## Project map

| Module | Responsibility |
| --- | --- |
| [app](app) | Dashboard UI, server profiles and local consent in Jetpack Compose |
| [core](core) | Device models, validation and monitoring interfaces |
| [data](data) | Android telemetry, network selection, HTTPS and credential storage |
| [protocol](protocol) | Kotlin Multiplatform library for commands, response framing and Wake-on-LAN packets |
| [remote-swift](clients/remote-swift) | SwiftUI client, certificate pinning and Keychain storage |

To add a collector, implement the [metrics format](docs/metrics.md). To build a client for another platform, start with the [wire protocol](docs/remote-protocol.md). Keep deployment details, credentials and signing keys outside the repository.
