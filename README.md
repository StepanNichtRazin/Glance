# Glance

A desk clock and infrastructure dashboard for Android phones and tablets. Swipe from the clock to check servers, wake a machine on your LAN, or inspect the display device's battery, memory and storage.

**Android 8.0+ · Kotlin · Jetpack Compose · English and Russian**

## Use the dashboard

1. Open **Display** in the top right to dim the screen, toggle seconds or keep the screen on while connected to power. These controls apply only to the app window.
2. Open **Servers → Add server**. Choose a name, a hostname or IPv4 address, and a TCP port that accepts connections. A successful connection shows the port latency in milliseconds. An unreachable port can also mean a firewall, an offline service or a missing network route.
3. Add an optional [HTTPS metrics endpoint](docs/metrics.md) to show CPU, memory, temperatures, storage, network traffic and uptime. It can run independently of the monitored host. If it requires HTTP Basic authentication, enter a dedicated read-only username and password in the profile.
4. For **Wake**, enter the target Ethernet adapter's MAC address. Leave the broadcast field empty to derive it from the active LAN. Enable Wake-on-LAN in the target firmware and OS first.
5. The **Device** page describes the phone or tablet running Glance. Its battery temperature and storage counters are local measurements.

The app starts with an empty server list. It does not require root, an account or a hosted backend. It does not collect analytics.

## Optional Mac companion

[Glance Remote](docs/remote.md) lets a paired Mac request Wake-on-LAN through a visible Android dashboard. You can also authorize a time-limited preview of either phone camera. Both capabilities start disabled. Setup requires a private VPN and local confirmation on the phone.

## Timing and network boundaries

Device readings refresh every ten seconds with Glance in the foreground. Visible server cards poll TCP and HTTPS independently, waiting twenty seconds after each result. A 401 response or an unreadable saved login pauses metrics polling until the flow restarts. Remote commands require explicit enablement and a foreground dashboard. Glance has no background wake service.

Wake sends three 102-byte magic packets to UDP port 9 on the active Wi-Fi or Ethernet subnet. A manually entered broadcast address must match that network. Mobile connections are excluded. With a split VPN, use a literal private IPv4 on the local link and keep the target subnet outside the VPN routes. The app probes the configured TCP port again after six seconds. Packet transmission alone cannot confirm a successful wake.

Profiles and display preferences live in private application storage and are excluded from Android backup. Use only endpoints and devices you trust. Do not put keys or tokens in URLs. TCP probes transmit no application data. The optional HTTPS endpoint receives a GET when the card is visible.

## Build and verify

Use JDK 21, the Android SDK platform 36.1 and build tools 36.0.0. Configure `ANDROID_HOME` or set `sdk.dir` in an untracked `local.properties`. The Gradle wrapper is included.

```sh
./gradlew :core:test :data:testDebugUnitTest :app:testDebugUnitTest lintDebug :app:assembleDebug
./gradlew :app:installDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Use a dedicated test device or emulator with an empty app store for instrumentation. Gradle can uninstall the app and clear its data during connected tests.

```sh
./gradlew :app:connectedDebugAndroidTest
```

The instrumentation suite checks navigation, display settings, validation, profile persistence, a real TCP handshake on loopback, and deletion. The default suite also verifies a pinned TLS handshake. Sending a synthetic wake packet and testing virtual cameras require opt-in emulator fixtures. CI builds the test APK and runs JVM tests and Android lint. Connected tests run separately.

## Structure

| Module | Responsibility |
| --- | --- |
| [core](core/src/main/kotlin/dev/glance/core) | Pure Kotlin contracts, profile validation and packet encoding |
| [data](data/src/main/kotlin/dev/glance/data) | Android telemetry, private storage, network policy and transports |
| [app](app/src/main/kotlin/dev/glance/app) | Compose dashboard, display settings and lifecycle-aware polling |

Start with [the integration guide](docs/metrics.md) to add a data source. Keep device identities and deployment details out of source control.
