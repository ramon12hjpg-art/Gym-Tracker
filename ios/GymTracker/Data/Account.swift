import Foundation
import Observation
import Security

/// Mismas reglas que la app de Android (domain/Account.kt). Las cuentas son las mismas en los dos sistemas.
enum AccountRules {
    static let usernameMin = 3
    static let usernameMax = 20
    static let passwordMin = 8
    static let nameMax = 30
    static let serverURL = "https://gymserver.tailff5fa0.ts.net"

    static func normalizeUsername(_ input: String) -> String {
        input.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    }

    static func usernameError(_ username: String) -> String? {
        if username.count < usernameMin { return "Mínimo \(usernameMin) caracteres" }
        if username.count > usernameMax { return "Máximo \(usernameMax) caracteres" }
        let allowed = Set("abcdefghijklmnopqrstuvwxyz0123456789_.")
        if !username.allSatisfy({ allowed.contains($0) }) { return "Solo letras sin acento, números, punto y guion bajo" }
        return nil
    }

    static func passwordError(_ password: String) -> String? {
        password.count < passwordMin ? "Mínimo \(passwordMin) caracteres" : nil
    }

    static func emailError(_ email: String) -> String? {
        let e = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let parts = e.split(separator: "@", omittingEmptySubsequences: false)
        guard parts.count == 2, !parts[0].isEmpty, parts[1].contains("."), !e.hasSuffix("."), !e.contains(" ") else {
            return "Correo no válido"
        }
        return nil
    }
}

enum AccountAction { case register, login, update, delete, refresh, google, social }

/// Error del servidor ya traducido al español. [status] = 0 si no hubo conexión.
struct AccountError: LocalizedError {
    let message: String
    var sessionExpired = false
    var status = 0
    var errorDescription: String? { message }
}

/// Traduce una respuesta de error de PocketBase (igual que `accountErrorMessage` de Android).
func accountErrorMessage(status: Int, fieldCodes: [String: String], action: AccountAction) -> String {
    if status == 0 { return "No se pudo conectar con el servidor. Revisa tu internet o intenta más tarde." }
    if status == 429 { return "Demasiados intentos. Espera un momento y vuelve a intentarlo." }
    if let code = fieldCodes["username"] {
        return code == "validation_not_unique" ? "Ese nombre de usuario ya está ocupado" : "Nombre de usuario no válido"
    }
    if let code = fieldCodes["email"] {
        return code == "validation_not_unique" ? "Ya hay una cuenta con ese correo" : "Correo no válido"
    }
    if fieldCodes["password"] != nil || fieldCodes["passwordConfirm"] != nil {
        return "La contraseña debe tener al menos \(AccountRules.passwordMin) caracteres"
    }
    if fieldCodes["name"] != nil { return "Nombre no válido" }
    if action == .google && (status == 400 || status == 401) { return "Google no confirmó tu cuenta. Intenta de nuevo." }
    if action == .login && status == 400 { return "Usuario, correo o contraseña incorrectos" }
    if status == 401 || status == 403 { return "Tu sesión expiró. Vuelve a iniciar sesión." }
    if action == .social && status == 404 { return "Ya no existe en el servidor" }
    if action == .social && status == 400 { return "No se pudo guardar. Revisa los datos." }
    if status == 404 && action != .login { return "Tu cuenta ya no existe en el servidor" }
    if status >= 500 { return "El servidor tuvo un problema. Intenta más tarde." }
    return "No se pudo completar la operación (código \(status))"
}

/// El token se guarda en el llavero del iPhone, nunca en los ajustes ni en respaldos sin cifrar.
private enum Keychain {
    static let service = "com.ramon.gymtracker.account"

    static func get(_ key: String) -> String? {
        let query: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                    kSecAttrAccount as String: key, kSecReturnData as String: true,
                                    kSecMatchLimit as String: kSecMatchLimitOne]
        var item: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess, let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    static func set(_ key: String, _ value: String) {
        delete(key)
        let query: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                    kSecAttrAccount as String: key, kSecValueData as String: Data(value.utf8),
                                    kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        SecItemAdd(query as CFDictionary, nil)
    }

    static func delete(_ key: String) {
        let query: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                    kSecAttrAccount as String: key]
        SecItemDelete(query as CFDictionary)
    }
}

struct AccountSession: Codable, Equatable {
    var userId: String
    var username: String
    var email: String
    var name: String
}

typealias JSON = [String: Any]

extension Dictionary where Key == String, Value == Any {
    func str(_ key: String) -> String {
        if let s = self[key] as? String { return s }
        if let n = self[key] as? NSNumber { return n.stringValue }
        return ""
    }
    func int(_ key: String) -> Int { (self[key] as? NSNumber)?.intValue ?? Int(str(key)) ?? 0 }
    func double(_ key: String) -> Double { (self[key] as? NSNumber)?.doubleValue ?? Double(str(key)) ?? 0 }
    func obj(_ key: String) -> JSON? { self[key] as? JSON }
    func items() -> [JSON] { self["items"] as? [JSON] ?? [] }
}

/// Cuenta opcional en el servidor (PocketBase). La app funciona igual sin cuenta.
@MainActor
@Observable
final class AccountStore {
    static let shared = AccountStore()

    private(set) var session: AccountSession?
    private let sessionKey = "account.session"

    private init() {
        if Keychain.get("token") != nil,
           let data = UserDefaults.standard.data(forKey: sessionKey),
           let saved = try? JSONDecoder().decode(AccountSession.self, from: data) {
            session = saved
        }
    }

    func register(email: String, password: String, username: String, name: String) async throws {
        let body: JSON = [
            "email": email.trimmingCharacters(in: .whitespaces), "password": password, "passwordConfirm": password,
            "username": AccountRules.normalizeUsername(username), "name": name.trimmingCharacters(in: .whitespaces),
        ]
        _ = try await request("POST", "/api/collections/users/records", body: body, action: .register, auth: false)
        try await login(identity: email, password: password)
    }

    func login(identity: String, password: String) async throws {
        let trimmed = identity.trimmingCharacters(in: .whitespaces)
        let body: JSON = ["identity": trimmed.contains("@") ? trimmed : AccountRules.normalizeUsername(trimmed), "password": password]
        try saveAuth(try await request("POST", "/api/collections/users/auth-with-password", body: body, action: .login, auth: false))
    }

    /// Entra con la cuenta de Google. Si es la primera vez devuelve la cuenta pendiente para pedir el
    /// @usuario y luego llamar a `finishGoogleAccount` (igual que Android).
    func loginWithGoogle(idToken: String) async throws -> PendingGoogleAccount? {
        let response = try await request("POST", "/api/gym/google", body: ["idToken": idToken], action: .google, auth: false)
        if response["needsUsername"] as? Bool == true {
            return PendingGoogleAccount(idToken: idToken, suggestedName: response.str("name"))
        }
        try saveAuth(response)
        return nil
    }

    func finishGoogleAccount(_ pending: PendingGoogleAccount, username: String, name: String) async throws {
        let body: JSON = ["idToken": pending.idToken, "username": AccountRules.normalizeUsername(username),
                          "name": name.trimmingCharacters(in: .whitespaces)]
        try saveAuth(try await request("POST", "/api/gym/google", body: body, action: .google, auth: false))
    }

    /// Renueva el token. Si el servidor dice que la sesión ya no vale, la cierra; sin conexión no cambia nada.
    func refresh() async {
        guard session != nil else { return }
        do {
            try saveAuth(try await request("POST", "/api/collections/users/auth-refresh", body: nil, action: .refresh, auth: true))
        } catch let error as AccountError where error.sessionExpired {
            logout()
        } catch {}
    }

    func updateProfile(username: String, name: String) async throws {
        guard let session else { throw AccountError(message: "No has iniciado sesión", sessionExpired: true) }
        let body: JSON = ["username": AccountRules.normalizeUsername(username), "name": name.trimmingCharacters(in: .whitespaces)]
        saveRecord(try await request("PATCH", "/api/collections/users/records/\(session.userId)", body: body, action: .update, auth: true))
    }

    /// Borra la cuenta del servidor. Los datos del iPhone (rutina, historial) no se tocan.
    func deleteAccount() async throws {
        guard let session else { throw AccountError(message: "No has iniciado sesión", sessionExpired: true) }
        _ = try await request("DELETE", "/api/collections/users/records/\(session.userId)", body: nil, action: .delete, auth: true)
        logout()
    }

    /// Cierra la sesión solo en este iPhone.
    func logout() {
        Keychain.delete("token")
        UserDefaults.standard.removeObject(forKey: sessionKey)
        session = nil
    }

    /// Si una respuesta dice que la sesión expiró, la cierra para volver a pedir el inicio de sesión.
    func handle(_ error: Error) {
        if let error = error as? AccountError, error.sessionExpired { logout() }
    }

    private func saveAuth(_ response: JSON) throws {
        guard let token = response["token"] as? String, let record = response.obj("record") else {
            throw AccountError(message: "Respuesta inesperada del servidor")
        }
        Keychain.set("token", token)
        saveRecord(record)
    }

    func saveRecord(_ record: JSON) {
        let email = record.str("email")
        let updated = AccountSession(userId: record.str("id"), username: record.str("username"),
                                     email: email.isEmpty ? (session?.email ?? "") : email, name: record.str("name"))
        session = updated
        if let data = try? JSONEncoder().encode(updated) { UserDefaults.standard.set(data, forKey: sessionKey) }
    }

    // MARK: - HTTP

    func request(_ method: String, _ path: String, body: JSON?, action: AccountAction, auth: Bool) async throws -> JSON {
        var payload: (String, Data)?
        if let body { payload = ("application/json; charset=utf-8", try JSONSerialization.data(withJSONObject: body)) }
        return try await execute(method, path, action: action, auth: auth, body: payload)
    }

    /// Petición multipart con campos de texto y, si viene, un JPEG en [fileField] (foto de perfil o de publicación).
    func upload(_ method: String, _ path: String, fields: [String: String], fileField: String, jpeg: Data?) async throws -> JSON {
        let boundary = "----gymtracker" + UUID().uuidString.replacingOccurrences(of: "-", with: "")
        var data = Data()
        func write(_ text: String) { data.append(Data(text.utf8)) }
        for (name, value) in fields {
            write("--\(boundary)\r\nContent-Disposition: form-data; name=\"\(name)\"\r\n\r\n\(value)\r\n")
        }
        if let jpeg {
            write("--\(boundary)\r\nContent-Disposition: form-data; name=\"\(fileField)\"; filename=\"foto.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n")
            data.append(jpeg)
            write("\r\n")
        }
        write("--\(boundary)--\r\n")
        return try await execute(method, path, action: .social, auth: true, body: ("multipart/form-data; boundary=\(boundary)", data))
    }

    private func execute(_ method: String, _ path: String, action: AccountAction, auth: Bool, body: (String, Data)?) async throws -> JSON {
        guard let url = URL(string: AccountRules.serverURL + path) else {
            throw AccountError(message: accountErrorMessage(status: 0, fieldCodes: [:], action: action))
        }
        var request = URLRequest(url: url, timeoutInterval: 15)
        request.httpMethod = method
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if auth {
            guard let token = Keychain.get("token") else {
                throw AccountError(message: "No has iniciado sesión", sessionExpired: true)
            }
            request.setValue(token, forHTTPHeaderField: "Authorization")
        }
        if let body {
            request.setValue(body.0, forHTTPHeaderField: "Content-Type")
            request.httpBody = body.1
        }
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await URLSession.shared.data(for: request)
        } catch {
            throw AccountError(message: accountErrorMessage(status: 0, fieldCodes: [:], action: action))
        }
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        let parsed = (try? JSONSerialization.jsonObject(with: data)) as? JSON
        if (200...299).contains(status) { return parsed ?? [:] }
        var codes: [String: String] = [:]
        if let fields = parsed?.obj("data") {
            for (field, value) in fields {
                if let code = (value as? JSON)?["code"] as? String { codes[field] = code }
            }
        }
        throw AccountError(
            message: accountErrorMessage(status: status, fieldCodes: codes, action: action),
            // En la red social un 404 es "eso ya no existe", no una sesión vencida.
            sessionExpired: auth && (status == 401 || status == 403 || (status == 404 && action != .social)),
            status: status
        )
    }
}
