# Glance

Glance combines a desk clock, local device health and server monitoring. Add a server to check a TCP port, view metrics or send a Wake-on-LAN packet. A paired client can request a wake or a temporary camera preview.

The dashboard works on its own. It starts with an empty server list and needs no hosted service, account or root access. Both interfaces are available in English and Russian.

![Glance desk clock in landscape with the seconds scale and battery level](docs/clock.png)

## Components

| Role | What it does | Current implementation |
| --- | --- | --- |
| [Glance dashboard](app) | Displays the clock, monitors devices, manages permissions and sends wake packets | Android 8.0+ · Kotlin and Compose |
| [Glance Remote client](clients/remote-swift) | Requests actions authorized on the dashboard | macOS 14+ · SwiftUI |
| Target server | Provides a TCP service, optional HTTPS metrics and optional Wake-on-LAN | Any compatible system |

The [shared protocol module](protocol) uses Kotlin Multiplatform. Its JVM and native targets are library builds. The table lists the available applications.

## Set up a dashboard

1. Open **Display** to dim the clock, toggle seconds, hide the twilight landscape or keep the screen on while connected to power. These controls affect the app window.
2. Open **Servers → Add server** and enter a name, hostname or IPv4 address, and TCP port. The latency measures the time to establish a TCP connection. An unreachable port can also indicate a firewall or missing network route.
3. For CPU, memory, temperatures, storage, network traffic and uptime, supply an optional [HTTPS metrics endpoint](docs/metrics.md). It can run independently of the monitored server. Use a dedicated read-only login if the endpoint requires authentication.
4. To enable **Wake**, enter the MAC address of the target network adapter. Enable Wake-on-LAN in the target firmware and operating system. Leave the broadcast field empty to derive it from the local network.
5. The **Device** page shows local battery, memory and storage measurements for the dashboard.

## Remote access

[Pair a client](docs/remote.md) over a private VPN. Remote commands are disabled by default. Choose a wake target on the dashboard and authorize camera access separately. Viewing requires a visible, unlocked dashboard and ends when the local permission expires. The client does not record audio or video.

## Network and storage

- Device readings refresh every ten seconds in the foreground. Visible server cards poll TCP and HTTPS independently, waiting twenty seconds after each result. A 401 response or unreadable saved login pauses metrics polling until the flow restarts.
- Wake sends three 102-byte packets to UDP port 9 on the local Wi-Fi or Ethernet subnet. A custom broadcast address must match that subnet. With a split VPN, use a literal private IPv4 address and keep the destination outside VPN routes. A local wake triggers a TCP check after six seconds.
- Profiles and settings use private application storage and are excluded from backup. TCP probes transmit no application data. A visible card sends a GET to its configured metrics URL. Keep secrets out of URLs. Glance collects no analytics.

## Build and test

For the dashboard, install JDK 21, Android SDK platform 36.1 and build tools 36.0.0. Configure `ANDROID_HOME` or set `sdk.dir` in an untracked `local.properties`.

```sh
./gradlew :protocol:jvmTest :core:test :data:testDebugUnitTest :app:testDebugUnitTest lintDebug :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Run `./gradlew :app:connectedDebugAndroidTest` on a dedicated test device with empty app storage. Connected tests can remove app data. Virtual camera and wake tests require explicit opt-in on an emulator.

For the desktop build, follow the [client instructions](clients/remote-swift/README.md). Run `./gradlew :protocol:linuxX64Test` or `./gradlew :protocol:macosArm64Test` on the corresponding native host.

## Extending Glance

- [Protocol](protocol/src/commonMain/kotlin/dev/glance) defines the command grammar, capability mapping, response framing, VPN address range and Wake-on-LAN payload.
- [Core](core/src/main/kotlin/dev/glance/core) defines device models, profile validation and monitor interfaces.
- [Data](data/src/main/kotlin/dev/glance/data) implements platform telemetry, credential storage, network selection and transports.
- [Remote protocol](docs/remote-protocol.md) specifies how another client can pair and request actions. [Metrics integration](docs/metrics.md) describes the telemetry format.

Keep deployment instructions, device identities, credentials and signing keys outside the repository.
