import AppKit
import Combine
import ImageIO

@MainActor
final class Controller: ObservableObject {
    @Published private(set) var pair: Pairing?
    @Published private(set) var status = ""
    @Published private(set) var waking = false
    @Published private(set) var pairing = false
    @Published private(set) var viewing: Operation?
    @Published private(set) var stopping = false
    @Published private(set) var image: NSImage?
    @Published private(set) var message = ""
    @Published private(set) var busyLoading = true

    private var videoTask: Task<Void, Never>?
    private var sessionTimeout: Task<Void, Never>?
    private var wakeTask: Task<Void, Never>?

    func load() {
        guard busyLoading else { return }
        busyLoading = false
        do { pair = try Keychain.read() }
        catch { message = error.localizedDescription }
    }

    func connect(host: String, fingerprint: String, code: String) async {
        guard !pairing, pair == nil else { return }
        pairing = true
        message = ""
        defer { pairing = false }
        do {
            let client = DashboardClient(endpoint: try Endpoint(host.trimmingCharacters(in: .whitespacesAndNewlines)))
            let credentials = try await client.pair(fingerprint: fingerprint, code: code)
            try Keychain.store(credentials)
            pair = credentials
        } catch { message = error.localizedDescription }
    }

    func forget() {
        wakeTask?.cancel()
        wakeTask = nil
        waking = false
        stop()
        do {
            try Keychain.erase()
            pair = nil
            status = ""
            message = ""
        } catch { message = error.localizedDescription }
    }

    func wake() {
        guard let pair, !waking else { return }
        waking = true
        status = String(localized: "wake.requesting")
        wakeTask = Task {
            defer { if !Task.isCancelled { waking = false } }
            var sent = false
            do {
                let client = DashboardClient(endpoint: try Endpoint(pair.host))
                _ = try await client.send(.wake, with: pair)
                try Task.checkCancellation()
                sent = true
                status = String(localized: "wake.waiting")
                for delay in [15, 20] {
                    try await Task.sleep(for: .seconds(delay))
                    let result = try await client.send(.probe, with: pair)
                    try Task.checkCancellation()
                    if result == Data("UP".utf8) {
                        status = String(localized: "wake.online")
                        return
                    }
                }
                status = String(localized: "wake.offline")
            } catch {
                if !Task.isCancelled {
                    status = sent ? String(format: String(localized: "wake.probeError"), error.localizedDescription) : error.localizedDescription
                }
            }
        }
    }

    func watch(_ lens: Operation) {
        guard let pair, !stopping, viewing == nil, lens == .front || lens == .back else { return }
        viewing = lens
        message = ""
        sessionTimeout = Task {
            do {
                try await Task.sleep(for: .seconds(300))
                stop()
                message = String(localized: "camera.expired")
            } catch {}
        }
        videoTask = Task {
            do {
                let client = DashboardClient(endpoint: try Endpoint(pair.host))
                while !Task.isCancelled {
                    let started = ContinuousClock.now
                    let data = try await client.send(lens, with: pair)
                    try Task.checkCancellation()
                    guard let next = Self.frame(data) else { throw RemoteError.invalidResponse }
                    image = next
                    // Space arrivals even if the previous TLS handshake was unusually slow.
                    let nextRequest = max(started + .milliseconds(260), ContinuousClock.now + .milliseconds(130))
                    try await Task.sleep(until: nextRequest, clock: .continuous)
                }
            } catch {
                guard !Task.isCancelled else { return }
                stop()
                message = error.localizedDescription
            }
        }
    }

    func stop() {
        guard let pair, viewing != nil else { return }
        image = nil
        viewing = nil
        sessionTimeout?.cancel()
        sessionTimeout = nil
        videoTask?.cancel()
        videoTask = nil
        stopping = true
        Task {
            defer { stopping = false }
            do {
                let client = DashboardClient(endpoint: try Endpoint(pair.host))
                _ = try await client.send(.stop, with: pair)
            } catch {
                if self.pair != nil && message.isEmpty {
                    message = String(localized: "camera.unconfirmed")
                }
            }
        }
    }

    private static func frame(_ bytes: Data) -> NSImage? {
        guard let source = CGImageSourceCreateWithData(bytes as CFData, nil),
              CGImageSourceGetType(source) as String? == "public.jpeg",
              let props = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [String: Any],
              let w = props[kCGImagePropertyPixelWidth as String] as? Int,
              let h = props[kCGImagePropertyPixelHeight as String] as? Int,
              (1...2048).contains(w), (1...2048).contains(h),
              let image = CGImageSourceCreateImageAtIndex(source, 0, nil) else { return nil }
        return NSImage(cgImage: image, size: NSSize(width: w, height: h))
    }
}
