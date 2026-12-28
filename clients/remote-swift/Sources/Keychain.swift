import Foundation
import Security

enum Keychain {
    private static let key: [String: Any] = [
        kSecClass as String: kSecClassGenericPassword,
        kSecAttrService as String: "dev.glance.remote.pairing",
        // Immutable account identifier used by existing pairings since 0.3.0.
        kSecAttrAccount as String: "phone",
        kSecAttrSynchronizable as String: false
    ]

    static func read() throws -> Pairing? {
        var query = key
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = item as? Data,
              let pairing = try? JSONDecoder().decode(Pairing.self, from: data) else {
            throw RemoteError.keychain
        }
        try pairing.validate()
        _ = try Endpoint(pairing.host)
        return pairing
    }

    static func store(_ pairing: Pairing) throws {
        var attributes = key
        attributes[kSecValueData as String] = try JSONEncoder().encode(pairing)
        attributes[kSecAttrLabel as String] = "Glance Remote"
        guard SecItemAdd(attributes as CFDictionary, nil) == errSecSuccess else { throw RemoteError.keychain }
    }

    static func erase() throws {
        let status = SecItemDelete(key as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else { throw RemoteError.keychain }
    }
}
