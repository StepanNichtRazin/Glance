import Foundation

@main
struct Integration {
    static func main() async throws {
        for value in ["127.0.0.1", "localhost", "100.63.255.255", "100.128.0.0", "100.64.0.256", "100.064.1.1", "::ffff:100.64.0.1"] {
            precondition((try? Endpoint(value)) == nil)
        }
        _ = try Endpoint("100.64.0.1")
        _ = try Endpoint("100.127.255.255")

        let client = DashboardClient(endpoint: Endpoint(testPort: UInt16(CommandLine.arguments[1])!))
        let digest = CommandLine.arguments[2]
        let code = "01234567"
        do {
            _ = try await client.pair(fingerprint: String(repeating: "f", count: 24), code: code)
            fatalError("Mismatched pin accepted")
        } catch RemoteError.certificate {}
        let pair = try await client.pair(fingerprint: String(digest.prefix(24)).uppercased(), code: code)
        precondition(pair.fingerprint == digest)
        do {
            let replaced = String(digest.prefix(24)) + String(repeating: "a", count: 40)
            let json = String(decoding: try JSONEncoder().encode(pair), as: UTF8.self)
                .replacingOccurrences(of: digest, with: replaced)
            let changed = try JSONDecoder().decode(Pairing.self, from: Data(json.utf8))
            _ = try await client.send(.wake, with: changed)
            fatalError("Partial pin accepted after pairing")
        } catch RemoteError.certificate {}
        _ = try await client.send(.wake, with: pair)
        let probe = try await client.send(.probe, with: pair)
        precondition(probe == Data("UP".utf8))
        let front = try await client.send(.front, with: pair)
        precondition(front.count == 1048576)
        do {
            _ = try await client.send(.back, with: pair)
            fatalError("Disabled camera accepted")
        } catch RemoteError.denied("DISABLED") {}
        _ = try await client.send(.stop, with: pair)
        do {
            _ = try await client.send(.back, with: pair)
            fatalError("Oversized frame accepted")
        } catch RemoteError.invalidResponse {}
        do {
            _ = try await client.send(.probe, with: pair)
            fatalError("Invalid probe accepted")
        } catch RemoteError.invalidResponse {}
        let task = Task { try await client.send(.probe, with: pair) }
        try await Task.sleep(for: .milliseconds(500))
        task.cancel()
        do {
            _ = try await task.value
            fatalError("Cancellation ignored")
        } catch is CancellationError {}
        print("Transport integration passed")
    }
}
