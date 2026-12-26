import Foundation
import UIKit

/// Persona en la red social (nunca incluye el correo).
struct SocialUser: Identifiable, Hashable {
    let id: String
    let username: String
    let name: String
    let bio: String
    /// Dirección completa de la foto de perfil, o vacío (se muestra la inicial).
    let avatarURL: String

    var displayName: String { name.trimmingCharacters(in: .whitespaces).isEmpty ? "@\(username)" : name }
}

struct SocialProfile {
    var user: SocialUser
    var followers: Int
    var following: Int
    /// Id del registro "yo sigo a esta persona", o nil si no la sigo.
    var myFollowId: String?
    let isMe: Bool
}

/// Ejercicio de un entrenamiento compartido (mismo JSON que WorkoutPostSummary de Android).
struct PostExercise: Decodable, Hashable {
    let name: String
    let group: String
    var bestKg: Double = 0
    var bestReps: Int = 0
    var isTime: Bool = false

    enum CodingKeys: String, CodingKey { case name, group, bestKg, bestReps, isTime }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        group = try c.decodeIfPresent(String.self, forKey: .group) ?? ""
        bestKg = try c.decodeIfPresent(Double.self, forKey: .bestKg) ?? 0
        bestReps = try c.decodeIfPresent(Int.self, forKey: .bestReps) ?? 0
        isTime = try c.decodeIfPresent(Bool.self, forKey: .isTime) ?? false
    }
}

struct PostSummary: Decodable, Hashable {
    var startedAt: Int64 = 0
    var durationMinutes: Int?
    var groups: [String] = []
    var exercises: [PostExercise] = []
    var exerciseCount: Int = 0
    var workingSets: Int = 0
    var volumeKg: Double = 0

    enum CodingKeys: String, CodingKey { case startedAt, durationMinutes, groups, exercises, exerciseCount, workingSets, volumeKg }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        startedAt = try c.decodeIfPresent(Int64.self, forKey: .startedAt) ?? 0
        durationMinutes = try c.decodeIfPresent(Int.self, forKey: .durationMinutes)
        groups = try c.decodeIfPresent([String].self, forKey: .groups) ?? []
        exercises = try c.decodeIfPresent([PostExercise].self, forKey: .exercises) ?? []
        exerciseCount = try c.decodeIfPresent(Int.self, forKey: .exerciseCount) ?? 0
        workingSets = try c.decodeIfPresent(Int.self, forKey: .workingSets) ?? 0
        volumeKg = try c.decodeIfPresent(Double.self, forKey: .volumeKg) ?? 0
    }
}

/// Publicación del Feed: un entrenamiento compartido o una publicación normal (texto y foto opcional).
struct FeedPost: Identifiable, Hashable {
    let id: String
    let author: SocialUser?
    let summary: PostSummary?
    let note: String
    let created: String
    var likes = 0
    var myLikeId: String?
    let isMine: Bool
    var comments = 0
    let isWorkout: Bool
    let text: String
    let imageURL: String
}

enum SocialRules {
    static let postTextMax = 500
    static let bioMax = 150

    /// Texto seguro para un filtro de PocketBase entre comillas simples.
    static func filterText(_ query: String) -> String {
        String(query.trimmingCharacters(in: .whitespaces).prefix(30)
            .filter { $0.isLetter || $0.isNumber || $0 == "_" || $0 == "." || $0 == " " })
    }

    /// "hace 5 min", "ayer"... a partir de la fecha de PocketBase ("2026-12-25 10:20:30.123Z").
    static func relative(_ created: String) -> String {
        let iso = ISO8601DateFormatter()
        iso.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        let text = created.replacingOccurrences(of: " ", with: "T")
        guard let date = iso.date(from: text) ?? ISO8601DateFormatter().date(from: text) else { return "" }
        if Date().timeIntervalSince(date) < 60 { return "ahora" }
        let formatter = RelativeDateTimeFormatter()
        formatter.locale = Locale(identifier: "es_MX")
        formatter.unitsStyle = .short
        return formatter.localizedString(for: date, relativeTo: Date())
    }
}

/// Red social: perfiles, seguir personas y el Feed, con la misma sesión que [AccountStore].
@MainActor
enum SocialService {
    static let userFields = "id,username,name,bio,avatar"
    static let postFields = "id,author,summary,note,created,kind,text,image,expand.author.id,expand.author.username,expand.author.name,expand.author.avatar"

    private static var account: AccountStore { AccountStore.shared }

    static func myId() throws -> String {
        guard let id = account.session?.userId else {
            throw AccountError(message: "Inicia sesión para usar la comunidad", sessionExpired: true)
        }
        return id
    }

    /// Los ids de PocketBase son alfanuméricos; cualquier otra cosa se descarta antes del filtro.
    static func safeId(_ id: String) -> String { id.filter { $0.isLetter || $0.isNumber } }

    private static func get(_ path: String, _ params: [(String, String)] = []) async throws -> JSON {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        let query = params.map { "\($0.0)=\($0.1.addingPercentEncoding(withAllowedCharacters: allowed) ?? "")" }.joined(separator: "&")
        return try await account.request("GET", query.isEmpty ? path : "\(path)?\(query)", body: nil, action: .social, auth: true)
    }

    private static func send(_ method: String, _ path: String, _ body: JSON?) async throws -> JSON {
        try await account.request(method, path, body: body, action: .social, auth: true)
    }

    static func user(from json: JSON) -> SocialUser {
        let id = json.str("id")
        let file = json.str("avatar")
        let url = (file.isEmpty || id.isEmpty) ? "" : "\(AccountRules.serverURL)/api/files/users/\(id)/\(file)"
        return SocialUser(id: id, username: json.str("username"), name: json.str("name"), bio: json.str("bio"), avatarURL: url)
    }

    // MARK: Personas

    static func searchUsers(_ query: String) async throws -> [SocialUser] {
        let q = SocialRules.filterText(query)
        guard q.count >= 2 else { return [] }
        let me = try myId()
        return try await get("/api/collections/users/records", [
            ("filter", "(username ~ '\(q)' || name ~ '\(q)') && id != '\(me)'"),
            ("sort", "username"), ("perPage", "30"), ("fields", userFields),
        ]).items().map(user(from:))
    }

    static func profile(_ userId: String) async throws -> SocialProfile {
        let me = try myId()
        let id = safeId(userId)
        let found = user(from: try await get("/api/collections/users/records/\(id)", [("fields", userFields)]))
        let followers = try await countFollows("following = '\(id)'")
        let following = try await countFollows("follower = '\(id)'")
        var myFollow: String?
        if id != me {
            myFollow = try await get("/api/collections/follows/records", [
                ("filter", "follower = '\(me)' && following = '\(id)'"), ("perPage", "1"), ("fields", "id"),
            ]).items().first?.str("id")
        }
        return SocialProfile(user: found, followers: followers, following: following, myFollowId: myFollow, isMe: id == me)
    }

    private static func countFollows(_ filter: String) async throws -> Int {
        try await get("/api/collections/follows/records", [("filter", filter), ("perPage", "1"), ("fields", "id")]).int("totalItems")
    }

    static func follow(_ userId: String) async throws -> String {
        try await send("POST", "/api/collections/follows/records", ["follower": try myId(), "following": userId]).str("id")
    }

    static func unfollow(_ followId: String) async throws {
        _ = try await send("DELETE", "/api/collections/follows/records/\(safeId(followId))", nil)
    }

    static func followingUsers() async throws -> [SocialUser] {
        try await get("/api/collections/follows/records", [
            ("filter", "follower = '\(try myId())'"), ("perPage", "200"), ("sort", "-created"), ("expand", "following"),
            ("fields", "expand.following.id,expand.following.username,expand.following.name,expand.following.avatar,expand.following.bio"),
        ]).items().compactMap { $0.obj("expand")?.obj("following").map(user(from:)) }
    }

    static func updateBio(_ bio: String) async throws {
        let clean = String(bio.trimmingCharacters(in: .whitespacesAndNewlines).prefix(SocialRules.bioMax))
        _ = try await send("PATCH", "/api/collections/users/records/\(try myId())", ["bio": clean])
    }

    static func uploadAvatar(_ jpeg: Data) async throws {
        _ = try await account.upload("PATCH", "/api/collections/users/records/\(try myId())", fields: [:], fileField: "avatar", jpeg: jpeg)
    }

    static func removeAvatar() async throws {
        _ = try await send("PATCH", "/api/collections/users/records/\(try myId())", ["avatar": NSNull()])
    }

    // MARK: Publicaciones

    static func postsBy(_ userId: String) async throws -> [FeedPost] {
        try await listPosts("author = '\(safeId(userId))'", perPage: 20)
    }

    /// Publicaciones recientes mías y de la gente que sigo.
    static func feedPosts(following: [SocialUser]) async throws -> [FeedPost] {
        var ids = following.prefix(50).map(\.id)
        ids.append(try myId())
        let unique = Array(Set(ids))
        return try await listPosts(unique.map { "author = '\(safeId($0))'" }.joined(separator: " || "), perPage: 30)
    }

    /// Da o quita "me gusta" y devuelve la publicación con el conteo actualizado.
    static func toggleLike(_ post: FeedPost) async throws -> FeedPost {
        var updated = post
        if let likeId = post.myLikeId {
            do {
                _ = try await send("DELETE", "/api/collections/likes/records/\(safeId(likeId))", nil)
            } catch let error as AccountError where error.status == 404 {}
            updated.myLikeId = nil
            updated.likes = max(0, post.likes - 1)
        } else {
            updated.myLikeId = try await send("POST", "/api/collections/likes/records", ["post": post.id, "user": try myId()]).str("id")
            updated.likes = post.likes + 1
        }
        return updated
    }

    /// Publicación normal: texto (hasta 500) y una foto opcional ya reducida con [ImageShrink].
    static func createPost(text: String, jpeg: Data?) async throws {
        let clean = String(text.trimmingCharacters(in: .whitespacesAndNewlines).prefix(SocialRules.postTextMax))
        _ = try await account.upload("POST", "/api/collections/posts/records",
                                     fields: ["author": try myId(), "kind": "publicacion", "text": clean], fileField: "image", jpeg: jpeg)
    }

    /// Si ya no existía en el servidor, se toma como borrada.
    static func deletePost(_ id: String) async throws {
        do {
            _ = try await send("DELETE", "/api/collections/posts/records/\(safeId(id))", nil)
        } catch let error as AccountError where error.status == 404 {}
    }

    private static func listPosts(_ filter: String, perPage: Int) async throws -> [FeedPost] {
        let me = try myId()
        var posts = try await get("/api/collections/posts/records", [
            ("filter", filter), ("sort", "-created"), ("perPage", "\(perPage)"), ("expand", "author"), ("fields", postFields),
        ]).items().map { item -> FeedPost in
            let id = item.str("id")
            let isWorkout = item.str("kind") != "publicacion"
            let image = item.str("image")
            var summary: PostSummary?
            if isWorkout, let raw = item["summary"], let data = try? JSONSerialization.data(withJSONObject: raw) {
                summary = try? JSONDecoder().decode(PostSummary.self, from: data)
            }
            return FeedPost(
                id: id, author: item.obj("expand")?.obj("author").map(user(from:)), summary: summary,
                note: item.str("note"), created: item.str("created"), isMine: item.str("author") == me,
                isWorkout: isWorkout, text: item.str("text"),
                imageURL: image.isEmpty ? "" : "\(AccountRules.serverURL)/api/files/posts/\(id)/\(image)"
            )
        }
        guard !posts.isEmpty else { return posts }
        let postFilter = posts.map { "post = '\(safeId($0.id))'" }.joined(separator: " || ")
        let likes = try await get("/api/collections/likes/records", [("filter", postFilter), ("perPage", "500"), ("fields", "id,post,user")]).items()
        let comments = try await get("/api/collections/comments/records", [("filter", postFilter), ("perPage", "500"), ("fields", "post")]).items()
        for index in posts.indices {
            let mine = likes.filter { $0.str("post") == posts[index].id }
            posts[index].likes = mine.count
            posts[index].myLikeId = mine.first { $0.str("user") == me }?.str("id")
            posts[index].comments = comments.filter { $0.str("post") == posts[index].id }.count
        }
        return posts
    }
}

/// Reduce fotos antes de subirlas, con los mismos límites que Android (AvatarImage y PostImage).
enum ImageShrink {
    /// Foto de perfil: cuadrada de 512 px, hasta 280 KB.
    static func avatar(_ image: UIImage) -> Data? {
        let side = min(image.size.width, image.size.height)
        guard side > 0 else { return nil }
        let size = CGSize(width: 512, height: 512)
        let scale = 512 / side
        let drawn = CGSize(width: image.size.width * scale, height: image.size.height * scale)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let result = UIGraphicsImageRenderer(size: size, format: format).image { _ in
            image.draw(in: CGRect(x: (512 - drawn.width) / 2, y: (512 - drawn.height) / 2, width: drawn.width, height: drawn.height))
        }
        return jpeg(result, maxBytes: 280 * 1024, startQuality: 0.88, step: 0.12, minQuality: 0.30)
    }

    /// Foto de publicación: lado mayor de 1280 px como máximo, hasta 380 KB.
    static func post(_ image: UIImage) -> Data? {
        let longest = max(image.size.width, image.size.height)
        guard longest > 0 else { return nil }
        let scale = min(1, 1280 / longest)
        let size = CGSize(width: (image.size.width * scale).rounded(), height: (image.size.height * scale).rounded())
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let result = UIGraphicsImageRenderer(size: size, format: format).image { _ in
            image.draw(in: CGRect(origin: .zero, size: size))
        }
        return jpeg(result, maxBytes: 380 * 1024, startQuality: 0.85, step: 0.10, minQuality: 0.25)
    }

    private static func jpeg(_ image: UIImage, maxBytes: Int, startQuality: CGFloat, step: CGFloat, minQuality: CGFloat) -> Data? {
        var quality = startQuality
        var data = image.jpegData(compressionQuality: quality)
        while let current = data, current.count > maxBytes, quality - step > minQuality {
            quality -= step
            data = image.jpegData(compressionQuality: quality)
        }
        return data
    }
}
