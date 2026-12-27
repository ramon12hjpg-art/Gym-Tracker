import Foundation
import AuthenticationServices
import CryptoKit
import UIKit

/// "Continuar con Google" sin dependencias: abre la página de Google en una hoja segura del sistema
/// (ASWebAuthenticationSession, OAuth con PKCE), cambia el código por un "ID token" y lo manda al mismo
/// endpoint del servidor que usa Android (`/api/gym/google`), que lo verifica con Google.
///
/// Necesita un ID de cliente "iOS" del mismo proyecto de Google Cloud que el de Android. Mientras
/// `iosClientID` esté vacío el botón no se muestra. Al ponerlo hay que agregarlo también a
/// `GOOGLE_CLIENT_IDS` en `server/pb_hooks/google.pb.js` y reiniciar el servidor (docs/IOS.md).
@MainActor
final class GoogleAuth: NSObject, ASWebAuthenticationPresentationContextProviding {
    static let iosClientID = "956871391786-o8ndutmogapjs1e9m09pno3qs7j9qln9.apps.googleusercontent.com"

    static var available: Bool { iosClientID.hasSuffix(".apps.googleusercontent.com") }

    /// Esquema que Google acepta para un cliente iOS: el ID al revés.
    private static var scheme: String {
        "com.googleusercontent.apps." + iosClientID.replacingOccurrences(of: ".apps.googleusercontent.com", with: "")
    }
    private static var redirectURI: String { scheme + ":/oauth2redirect" }

    private var session: ASWebAuthenticationSession?

    nonisolated func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        MainActor.assumeIsolated {
            UIApplication.shared.connectedScenes
                .compactMap { ($0 as? UIWindowScene)?.keyWindow }
                .first ?? ASPresentationAnchor()
        }
    }

    /// Devuelve el ID token de la cuenta elegida, o nil si la persona cerró la hoja.
    func idToken() async throws -> String? {
        guard Self.available else { throw AccountError(message: "El inicio con Google no está configurado en esta versión.") }
        let verifier = Self.randomString(64)
        let challenge = Self.base64URL(Data(SHA256.hash(data: Data(verifier.utf8))))
        let state = Self.randomString(24)
        var components = URLComponents(string: "https://accounts.google.com/o/oauth2/v2/auth")!
        components.queryItems = [
            URLQueryItem(name: "client_id", value: Self.iosClientID),
            URLQueryItem(name: "redirect_uri", value: Self.redirectURI),
            URLQueryItem(name: "response_type", value: "code"),
            URLQueryItem(name: "scope", value: "openid email profile"),
            URLQueryItem(name: "code_challenge", value: challenge),
            URLQueryItem(name: "code_challenge_method", value: "S256"),
            URLQueryItem(name: "state", value: state),
            URLQueryItem(name: "prompt", value: "select_account"),
        ]
        guard let authURL = components.url else { throw AccountError(message: "No se pudo abrir Google.") }

        let callback: URL?
        do {
            callback = try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<URL?, Error>) in
                let web = ASWebAuthenticationSession(url: authURL, callbackURLScheme: Self.scheme) { url, error in
                    if let url {
                        continuation.resume(returning: url)
                    } else if let error = error as? ASWebAuthenticationSessionError, error.code == .canceledLogin {
                        continuation.resume(returning: nil)
                    } else {
                        continuation.resume(throwing: AccountError(message: "No se pudo abrir el inicio de sesión de Google. Intenta de nuevo."))
                    }
                }
                web.presentationContextProvider = self
                session = web
                if !web.start() {
                    continuation.resume(throwing: AccountError(message: "No se pudo abrir el inicio de sesión de Google. Intenta de nuevo."))
                }
            }
        }
        session = nil
        guard let callback else { return nil }
        let items = URLComponents(url: callback, resolvingAgainstBaseURL: false)?.queryItems ?? []
        func value(_ name: String) -> String? { items.first { $0.name == name }?.value }
        if value("error") == "access_denied" { return nil }
        guard value("state") == state, let code = value("code") else {
            throw AccountError(message: "Google respondió algo inesperado. Intenta de nuevo.")
        }

        // Cambiar el código por los tokens (un cliente iOS no usa secreto; lo protege PKCE).
        var request = URLRequest(url: URL(string: "https://oauth2.googleapis.com/token")!, timeoutInterval: 15)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        let form = [("code", code), ("client_id", Self.iosClientID), ("redirect_uri", Self.redirectURI),
                    ("grant_type", "authorization_code"), ("code_verifier", verifier)]
        request.httpBody = Data(form.map { "\($0.0)=\(Self.formEncode($0.1))" }.joined(separator: "&").utf8)
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await URLSession.shared.data(for: request)
        } catch {
            throw AccountError(message: "No se pudo conectar con Google. Revisa tu internet.")
        }
        guard (response as? HTTPURLResponse)?.statusCode == 200,
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let idToken = json["id_token"] as? String else {
            throw AccountError(message: "Google no confirmó tu cuenta. Intenta de nuevo.")
        }
        return idToken
    }

    private static func randomString(_ length: Int) -> String {
        var bytes = [UInt8](repeating: 0, count: length)
        _ = SecRandomCopyBytes(kSecRandomDefault, length, &bytes)
        return String(base64URL(Data(bytes)).prefix(length))
    }

    private static func base64URL(_ data: Data) -> String {
        data.base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    private static func formEncode(_ text: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        return text.addingPercentEncoding(withAllowedCharacters: allowed) ?? text
    }
}

/// Cuenta de Google nueva: falta elegir el @usuario. El token sirve para terminar (dura ~1 hora).
struct PendingGoogleAccount: Identifiable {
    let idToken: String
    let suggestedName: String
    var id: String { idToken }
}
