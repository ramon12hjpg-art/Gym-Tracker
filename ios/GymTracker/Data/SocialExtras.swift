import Foundation

struct PostComment: Identifiable, Hashable {
    let id: String
    let user: SocialUser?
    let text: String
    let created: String
    let canDelete: Bool
}

enum NoticeType { case follow, like, comment }

/// Aviso armado con follows, likes y comments que me apuntan (igual que Android).
struct Notice: Identifiable, Hashable {
    let id: String
    let type: NoticeType
    let user: SocialUser?
    let postId: String?
    let text: String
    let created: String
}

extension SocialRules {
    static let commentMax = 500
    static let noteMax = 280
}

extension SocialService {
    private static let userExpand = "expand.user.id,expand.user.username,expand.user.name,expand.user.avatar"

    private static func query(_ path: String, _ params: [(String, String)]) async throws -> JSON {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        let text = params.map { "\($0.0)=\($0.1.addingPercentEncoding(withAllowedCharacters: allowed) ?? "")" }.joined(separator: "&")
        return try await AccountStore.shared.request("GET", "\(path)?\(text)", body: nil, action: .social, auth: true)
    }

    private static func expandedUser(_ item: JSON, _ field: String) -> SocialUser? {
        item.obj("expand")?.obj(field).map(user(from:))
    }

    // MARK: Comentarios

    static func comments(_ post: FeedPost) async throws -> [PostComment] {
        let me = try myId()
        return try await query("/api/collections/comments/records", [
            ("filter", "post = '\(safeId(post.id))'"), ("sort", "created"), ("perPage", "200"), ("expand", "user"),
            ("fields", "id,user,text,created,\(userExpand)"),
        ]).items().map {
            PostComment(id: $0.str("id"), user: expandedUser($0, "user"), text: $0.str("text"), created: $0.str("created"),
                        canDelete: $0.str("user") == me || post.isMine)
        }
    }

    static func addComment(postId: String, text: String) async throws {
        let clean = String(text.trimmingCharacters(in: .whitespacesAndNewlines).prefix(SocialRules.commentMax))
        _ = try await AccountStore.shared.request("POST", "/api/collections/comments/records",
                                                  body: ["post": postId, "user": try myId(), "text": clean], action: .social, auth: true)
    }

    static func deleteComment(_ id: String) async throws {
        do {
            _ = try await AccountStore.shared.request("DELETE", "/api/collections/comments/records/\(safeId(id))", body: nil, action: .social, auth: true)
        } catch let error as AccountError where error.status == 404 {}
    }

    /// Una sola publicación (para abrirla desde un aviso). nil si ya no existe.
    static func post(_ id: String) async throws -> FeedPost? {
        try await listPosts("id = '\(safeId(id))'", perPage: 1).first
    }

    // MARK: Avisos

    /// Últimos avisos: quién me siguió, me dio me gusta o comentó. Lo mío no cuenta.
    static func notices() async throws -> [Notice] {
        let me = try myId()
        let follows = try await query("/api/collections/follows/records", [
            ("filter", "following = '\(me)'"), ("sort", "-created"), ("perPage", "20"), ("expand", "follower"),
            ("fields", "id,created,expand.follower.id,expand.follower.username,expand.follower.name,expand.follower.avatar"),
        ]).items().map { Notice(id: "f" + $0.str("id"), type: .follow, user: expandedUser($0, "follower"), postId: nil, text: "", created: $0.str("created")) }
        let likes = try await query("/api/collections/likes/records", [
            ("filter", "post.author = '\(me)' && user != '\(me)'"), ("sort", "-created"), ("perPage", "20"), ("expand", "user"),
            ("fields", "id,post,created,\(userExpand)"),
        ]).items().map { Notice(id: "l" + $0.str("id"), type: .like, user: expandedUser($0, "user"), postId: $0.str("post"), text: "", created: $0.str("created")) }
        let comments = try await query("/api/collections/comments/records", [
            ("filter", "post.author = '\(me)' && user != '\(me)'"), ("sort", "-created"), ("perPage", "20"), ("expand", "user"),
            ("fields", "id,post,text,created,\(userExpand)"),
        ]).items().map { Notice(id: "c" + $0.str("id"), type: .comment, user: expandedUser($0, "user"), postId: $0.str("post"), text: $0.str("text"), created: $0.str("created")) }
        return Array((follows + likes + comments).sorted { $0.created > $1.created }.prefix(40))
    }

    // MARK: Compartir un entrenamiento

    /// Publica el resumen de un entrenamiento terminado (mismo formato que Android). Devuelve el id.
    static func shareWorkout(_ summary: JSON, note: String) async throws -> String {
        let clean = String(note.trimmingCharacters(in: .whitespacesAndNewlines).prefix(SocialRules.noteMax))
        return try await AccountStore.shared.request("POST", "/api/collections/posts/records", body: [
            "author": try myId(), "kind": "entrenamiento", "summary": summary, "note": clean,
        ], action: .social, auth: true).str("id")
    }
}

/// Avisos ya vistos: se guarda la fecha del más nuevo (como `noticesSeenAt` de Android).
enum NoticesSeen {
    private static let key = "social.noticesSeenAt"
    static var value: String { UserDefaults.standard.string(forKey: key) ?? "" }
    static func mark(_ created: String) { UserDefaults.standard.set(created, forKey: key) }
}

/// Qué entrenamientos ya se compartieron en el Feed, por cuenta: [cuenta: [inicio en ms: id de la publicación]].
/// Va en los ajustes para no cambiar el esquema de SwiftData.
@MainActor
enum SharedWorkouts {
    private static let storeKey = "social.sharedWorkouts"

    private static func workoutKey(for workout: Workout) -> String { String(Int64(workout.startedAt.timeIntervalSince1970 * 1000)) }

    private static var all: [String: [String: String]] {
        get { UserDefaults.standard.dictionary(forKey: storeKey) as? [String: [String: String]] ?? [:] }
        set { UserDefaults.standard.set(newValue, forKey: storeKey) }
    }

    static func postId(for workout: Workout) -> String? {
        guard let account = AccountStore.shared.session?.userId else { return nil }
        return all[account]?[workoutKey(for: workout)]
    }

    static func set(_ postId: String?, for workout: Workout) {
        guard let account = AccountStore.shared.session?.userId else { return }
        var map = all
        var mine = map[account] ?? [:]
        mine[workoutKey(for: workout)] = postId
        map[account] = mine
        all = map
    }

    /// Resumen del entrenamiento: grupos, duración, series, volumen y la mejor serie de cada ejercicio.
    static func summary(for workout: Workout) -> JSON {
        let exercises = workout.orderedExercises
        let completed = exercises.flatMap { $0.sets.filter(\.completed) }
        var groups: [String] = []
        for exercise in exercises {
            let name = MuscleGroups.displayName(exercise.group)
            if !groups.contains(name) { groups.append(name) }
        }
        var summary: JSON = [
            "v": 1,
            "startedAt": Int64(workout.startedAt.timeIntervalSince1970 * 1000),
            "groups": groups,
            "exerciseCount": exercises.count,
            "workingSets": completed.count,
            "volumeKg": workout.volumeKg,
            "exercises": exercises.prefix(15).map { exercise -> JSON in
                let sets = exercise.sets.filter(\.completed)
                if exercise.isTime {
                    let best = sets.map(\.seconds).max() ?? 0
                    return ["name": exercise.name, "group": MuscleGroups.displayName(exercise.group), "bestKg": 0.0, "bestReps": best, "isTime": true]
                }
                let best = sets.filter { $0.reps > 0 || $0.weightKg > 0 }
                    .max { ($0.weightKg, $0.reps) < ($1.weightKg, $1.reps) }
                return ["name": exercise.name, "group": MuscleGroups.displayName(exercise.group),
                        "bestKg": best?.weightKg ?? 0.0, "bestReps": best?.reps ?? 0, "isTime": false]
            },
        ]
        if let finished = workout.finishedAt {
            summary["durationMinutes"] = max(0, Int(finished.timeIntervalSince(workout.startedAt) / 60))
        }
        return summary
    }
}
