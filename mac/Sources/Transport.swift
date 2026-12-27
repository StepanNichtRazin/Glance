import CryptoKit
import Foundation
import Network
import Security

enum RemoteError: LocalizedError {
    case address, pairing, keychain, certificate, timeout, network, invalidResponse
    case denied(String)

    var errorDescription: String? {
        switch self {
        case .address: return "Введите IPv4 телефона из Tailscale в диапазоне 100.64.0.0 – 100.127.255.255."
        case .pairing: return "Проверьте 24 символа отпечатка и 8 цифр кода на экране телефона."
        case .keychain: return "Связка ключей недоступна. Проверьте доступ и повторите попытку."
        case .certificate: return "Отпечаток не совпадает. Передача остановлена. Проверьте адрес и отпечаток на телефоне."
        case .timeout, .network: return "Телефон не отвечает. Проверьте Tailscale и откройте Glance на телефоне."
        case .invalidResponse: return "Некорректный ответ телефона."
        case .denied("AUTH"): return "Доступ отклонён. Проверьте код или повторите сопряжение на телефоне."
        case .denied("DISABLED"): return "Доступ выключен. Разрешите эту функцию в Glance на телефоне."
        case .denied("BUSY"): return "Телефон занят. Попробуйте позже."
        case .denied("RATE"): return "Слишком много запросов. Подождите перед повторной попыткой."
        case .denied("CAMERA"): return "Камера недоступна. Проверьте разрешение на телефоне."
        case .denied("NETWORK"): return "Проверьте домашнюю сеть телефона и профиль сервера."
        case .denied: return "Телефон отклонил запрос."
        }
    }
}

private extension String {
    func isHex(count: Int) -> Bool {
        utf8.count == count && utf8.allSatisfy { (48...57).contains($0) || (97...102).contains($0) }
    }
}

struct Endpoint {
    let host: String
    let ip: IPv4Address
    let port: NWEndpoint.Port

    init(_ host: String) throws {
        let bytes = host.split(separator: ".", omittingEmptySubsequences: false).compactMap { UInt8($0) }
        guard bytes.count == 4, bytes[0] == 100, (64...127).contains(bytes[1]),
              bytes.map({ String($0) }).joined(separator: ".") == host,
              let ip = IPv4Address(host) else { throw RemoteError.address }
        self.ip = ip
        self.host = host
        self.port = 41473
    }

    #if GLANCE_TRANSPORT_TESTS
    init(testPort: UInt16) {
        host = "127.0.0.1"
        ip = IPv4Address.loopback
        port = NWEndpoint.Port(rawValue: testPort)!
    }
    #endif
}

struct Pairing: Codable {
    let host: String
    let fingerprint: String
    fileprivate let wake: String
    fileprivate let camera: String

    func validate() throws {
        guard fingerprint.isHex(count: 64), wake.isHex(count: 64), camera.isHex(count: 64),
              wake != camera else { throw RemoteError.invalidResponse }
    }
}

enum Operation: String {
    case wake = "WAKE", probe = "PROBE", front = "FRONT", back = "BACK", stop = "STOP"
}

struct Phone {
    let endpoint: Endpoint

    func pair(fingerprint: String, code: String) async throws -> Pairing {
        let prefix = fingerprint.replacingOccurrences(of: " ", with: "").lowercased()
        guard prefix.isHex(count: 24), code.utf8.count == 8,
              code.utf8.allSatisfy({ (48...57).contains($0) }) else { throw RemoteError.pairing }
        let result = try await Request().exchange(endpoint, pin: prefix, line: "PAIR \(code)")
        guard result.payload.count == 129, let text = String(data: result.payload, encoding: .ascii) else {
            throw RemoteError.invalidResponse
        }
        let fields = text.components(separatedBy: " ")
        guard fields.count == 2 else { throw RemoteError.invalidResponse }
        let pair = Pairing(host: endpoint.host, fingerprint: result.leaf, wake: fields[0], camera: fields[1])
        try pair.validate()
        return pair
    }

    func send(_ operation: Operation, with pairing: Pairing) async throws -> Data {
        try pairing.validate()
        guard pairing.host == endpoint.host else { throw RemoteError.address }
        let token = (operation == .probe || operation == .wake) ? pairing.wake : pairing.camera
        let result = try await Request().exchange(endpoint, pin: pairing.fingerprint, line: "\(operation.rawValue) \(token)")
        let data = result.payload
        switch operation {
        case .wake, .stop:
            guard data.isEmpty else { throw RemoteError.invalidResponse }
        case .probe:
            guard data == Data("UP".utf8) || data == Data("DOWN".utf8) else { throw RemoteError.invalidResponse }
        case .front, .back:
            guard data.starts(with: [0xff, 0xd8]), data.suffix(2) == Data([0xff, 0xd9]) else {
                throw RemoteError.invalidResponse
            }
        }
        return data
    }
}

private struct Reply {
    let leaf: String
    let payload: Data
}

// All mutable state belongs to this serial queue, including TLS verification and cancellation.
private final class Request: @unchecked Sendable {
    private let queue = DispatchQueue(label: "dev.glance.remote.transport")
    private var connection: NWConnection?
    private var continuation: CheckedContinuation<Reply, Error>?
    private var cancelled = false
    private var leaf: String?
    private var received = Data()
    private var length: Int?

    func exchange(_ endpoint: Endpoint, pin: String, line: String) async throws -> Reply {
        try await withTaskCancellationHandler(operation: {
            try await withCheckedThrowingContinuation { continuation in
                queue.async {
                    self.continuation = continuation
                    guard !self.cancelled else { return self.finish(.failure(CancellationError())) }
                    self.start(endpoint, pin: pin, line: line)
                }
            }
        }, onCancel: {
            self.queue.async {
                self.cancelled = true
                self.finish(.failure(CancellationError()))
            }
        })
    }

    private func start(_ endpoint: Endpoint, pin: String, line: String) {
        let tls = NWProtocolTLS.Options()
        let options = tls.securityProtocolOptions
        sec_protocol_options_set_min_tls_protocol_version(options, .TLSv12)
        sec_protocol_options_set_tls_resumption_enabled(options, false)
        sec_protocol_options_set_tls_tickets_enabled(options, false)
        sec_protocol_options_set_peer_authentication_required(options, true)
        sec_protocol_options_set_verify_block(options, { [weak self] _, trust, complete in
            guard let self, self.continuation != nil,
                  let chain = SecTrustCopyCertificateChain(sec_trust_copy_ref(trust).takeRetainedValue()) as? [SecCertificate],
                  let certificate = chain.first else { return complete(false) }
            let der = SecCertificateCopyData(certificate) as Data
            let digest = SHA256.hash(data: der).map { String(format: "%02x", $0) }.joined()
            guard digest.hasPrefix(pin) else {
                complete(false)
                self.finish(.failure(RemoteError.certificate))
                return
            }
            self.leaf = digest
            complete(true)
        }, queue)
        let connection = NWConnection(host: .ipv4(endpoint.ip), port: endpoint.port,
                                      using: NWParameters(tls: tls, tcp: NWProtocolTCP.Options()))
        self.connection = connection
        connection.stateUpdateHandler = { [weak self] state in
            guard let self, self.continuation != nil else { return }
            switch state {
            case .ready:
                guard self.leaf != nil else { return self.finish(.failure(RemoteError.certificate)) }
                self.connection?.send(content: Data((line + "\n").utf8), completion: .contentProcessed { [weak self] error in
                    guard let self, self.continuation != nil else { return }
                    if error != nil { self.finish(.failure(RemoteError.network)) }
                    else { self.receive() }
                })
            case .failed, .cancelled: self.finish(.failure(RemoteError.network))
            default: break
            }
        }
        queue.asyncAfter(deadline: .now() + 7) { [weak self] in self?.finish(.failure(RemoteError.timeout)) }
        connection.start(queue: queue)
    }

    private func receive() {
        connection?.receive(minimumIncompleteLength: 1, maximumLength: 65_536) { [weak self] data, _, done, error in
            guard let self, self.continuation != nil else { return }
            if let data { self.received.append(data) }
            do {
                if let payload = try self.parse(), let leaf = self.leaf {
                    return self.finish(.success(Reply(leaf: leaf, payload: payload)))
                }
                if done || error != nil { throw RemoteError.network }
                self.receive()
            } catch { self.finish(.failure(error)) }
        }
    }

    private func parse() throws -> Data? {
        if length == nil {
            guard let newline = received.firstIndex(of: 10) else {
                if received.count > 32 { throw RemoteError.invalidResponse }
                return nil
            }
            guard newline <= 32, let header = String(data: received[..<newline], encoding: .ascii) else {
                throw RemoteError.invalidResponse
            }
            let fields = header.components(separatedBy: " ")
            guard fields.count == 2 else { throw RemoteError.invalidResponse }
            if fields[0] == "ERR" { throw RemoteError.denied(fields[1]) }
            guard fields[0] == "OK", let count = Int(fields[1]), String(count) == fields[1],
                  (0...1_048_576).contains(count) else { throw RemoteError.invalidResponse }
            length = count
            received.removeFirst(newline + 1)
        }
        guard let length, received.count <= length else { throw RemoteError.invalidResponse }
        return received.count == length ? received : nil
    }

    private func finish(_ result: Result<Reply, Error>) {
        guard let continuation else { return }
        self.continuation = nil
        connection?.stateUpdateHandler = nil
        connection?.cancel()
        connection = nil
        continuation.resume(with: result)
    }
}
