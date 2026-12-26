import Foundation
import SwiftData

enum TrainingGoal: String, CaseIterable, Identifiable {
    case muscle = "musculo", fatLoss = "grasa", strength = "fuerza", health = "salud"
    var id: String { rawValue }
    var label: String {
        switch self {
        case .muscle: "Ganar músculo"
        case .fatLoss: "Perder grasa"
        case .strength: "Ganar fuerza"
        case .health: "Salud y constancia"
        }
    }
}

enum TrainingLevel: String, CaseIterable, Identifiable {
    case beginner = "principiante", intermediate = "intermedio", advanced = "avanzado"
    var id: String { rawValue }
    var label: String {
        switch self {
        case .beginner: "Principiante"
        case .intermediate: "Intermedio"
        case .advanced: "Avanzado"
        }
    }
}

/// Rutina compartida (mismo JSON que `SharedRoutine` de Android, formato "gymtracker-rutina").
struct SharedRoutine: Hashable {
    struct Exercise: Hashable {
        let name: String
        let group: String
        let type: String
        let key: String?
    }
    struct Day: Hashable {
        let day: Int
        let groups: [String]
        let exercises: [Exercise]
    }
    let days: [Day]

    init(days: [Day]) { self.days = days }

    init?(json: JSON) {
        guard let rawDays = json["days"] as? [JSON] else { return nil }
        days = rawDays.map { day in
            Day(day: day.int("day"), groups: day["groups"] as? [String] ?? [],
                exercises: (day["exercises"] as? [JSON] ?? []).map {
                    Exercise(name: $0.str("name"), group: $0.str("group"), type: $0.str("type").isEmpty ? "REPS" : $0.str("type"),
                             key: ($0["key"] as? String).flatMap { $0.isEmpty ? nil : $0 })
                })
        }.sorted { $0.day < $1.day }
    }

    var json: JSON {
        [
            "format": "gymtracker-rutina", "version": 1,
            "days": days.map { day -> JSON in
                [
                    "day": day.day, "groups": day.groups,
                    "exercises": day.exercises.map { e -> JSON in
                        var item: JSON = ["name": e.name, "group": e.group, "type": e.type]
                        if let key = e.key { item["key"] = key }
                        return item
                    },
                ]
            },
        ]
    }

    /// Días con algo que entrenar (como `Recommendations.trainingDays`), entre 1 y 7.
    var trainingDays: Int { min(7, max(1, days.filter { !$0.groups.isEmpty || !$0.exercises.isEmpty }.count)) }
}

/// Rutina publicada. [routine] solo viene al abrir el detalle.
struct PublishedRoutine: Identifiable, Hashable {
    let id: String
    let author: SocialUser?
    let title: String
    let description: String
    let goal: TrainingGoal?
    let level: TrainingLevel?
    let days: Int
    let copies: Int
    let created: String
    let isMine: Bool
    var routine: SharedRoutine?
}

extension SocialRules {
    static let titleMin = 3
    static let titleMax = 60
    static let descriptionMax = 500

    static func titleError(_ title: String) -> String? {
        let t = title.trimmingCharacters(in: .whitespaces)
        if t.count < titleMin { return "Mínimo \(titleMin) caracteres" }
        if t.count > titleMax { return "Máximo \(titleMax) caracteres" }
        return nil
    }
}

extension SocialService {
    private static let routineListFields =
        "id,title,description,goal,level,days,copies,created,author,expand.author.id,expand.author.username,expand.author.name,expand.author.avatar"

    private static func routineQuery(_ params: [(String, String)], path: String = "/api/collections/routines/records") async throws -> JSON {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        let text = params.map { "\($0.0)=\($0.1.addingPercentEncoding(withAllowedCharacters: allowed) ?? "")" }.joined(separator: "&")
        return try await AccountStore.shared.request("GET", "\(path)?\(text)", body: nil, action: .social, auth: true)
    }

    private static func routine(from item: JSON, withData: Bool, me: String) -> PublishedRoutine {
        PublishedRoutine(
            id: item.str("id"), author: item.obj("expand")?.obj("author").map(user(from:)), title: item.str("title"),
            description: item.str("description"), goal: TrainingGoal(rawValue: item.str("goal")),
            level: TrainingLevel(rawValue: item.str("level")), days: item.int("days"), copies: item.int("copies"),
            created: item.str("created"), isMine: item.str("author") == me,
            routine: withData ? (item["data"] as? JSON).flatMap(SharedRoutine.init(json:)) : nil
        )
    }

    static func routinesBy(_ userId: String) async throws -> [PublishedRoutine] {
        let me = try myId()
        return try await routineQuery([
            ("filter", "author = '\(safeId(userId))'"), ("sort", "-created"), ("expand", "author"), ("fields", routineListFields),
        ]).items().map { routine(from: $0, withData: false, me: me) }
    }

    /// Las más copiadas, opcionalmente del objetivo y nivel indicados.
    static func popularRoutines(goal: TrainingGoal?, level: TrainingLevel?) async throws -> [PublishedRoutine] {
        let me = try myId()
        var params: [(String, String)] = [("sort", "-copies,-created"), ("perPage", "30"), ("expand", "author"), ("fields", routineListFields)]
        let parts = [goal.map { "goal = '\($0.rawValue)'" }, level.map { "level = '\($0.rawValue)'" }].compactMap { $0 }
        if !parts.isEmpty { params.append(("filter", parts.joined(separator: " && "))) }
        return try await routineQuery(params).items().map { routine(from: $0, withData: false, me: me) }
    }

    static func publishedRoutine(_ id: String) async throws -> PublishedRoutine {
        let me = try myId()
        return routine(from: try await routineQuery([("expand", "author")], path: "/api/collections/routines/records/\(safeId(id))"),
                       withData: true, me: me)
    }

    static func publishRoutine(title: String, description: String, goal: TrainingGoal, level: TrainingLevel, routine: SharedRoutine) async throws {
        _ = try await AccountStore.shared.request("POST", "/api/collections/routines/records", body: [
            "author": try myId(), "title": title.trimmingCharacters(in: .whitespaces),
            "description": String(description.trimmingCharacters(in: .whitespacesAndNewlines).prefix(SocialRules.descriptionMax)),
            "goal": goal.rawValue, "level": level.rawValue, "days": routine.trainingDays, "data": routine.json,
        ], action: .social, auth: true)
    }

    static func deleteRoutine(_ id: String) async throws {
        _ = try await AccountStore.shared.request("DELETE", "/api/collections/routines/records/\(safeId(id))", body: nil, action: .social, auth: true)
    }

    /// Suma una copia al contador. Si falla no importa: la copia en el iPhone ya se hizo.
    static func registerCopy(_ id: String) async {
        _ = try? await AccountStore.shared.request("POST", "/api/gym/routines/\(safeId(id))/copy", body: nil, action: .social, auth: true)
    }
}

/// Pasar rutinas entre la rutina semanal del iPhone y el formato compartido.
enum RoutineCopy {
    /// Mi rutina semanal en el formato compartido (los 7 días).
    static func fromMyRoutine(_ items: [RoutineItem]) -> SharedRoutine {
        SharedRoutine(days: (1...7).map { day in
            let dayItems = items.filter { $0.day == day }.sorted { $0.position < $1.position }
            let exercises = dayItems.compactMap { item -> SharedRoutine.Exercise? in
                guard let e = Catalog.byKey[item.exerciseKey] else { return nil }
                return SharedRoutine.Exercise(name: e.name, group: e.group, type: e.type, key: e.key)
            }
            var groups: [String] = []
            for e in exercises where !groups.contains(e.group) { groups.append(e.group) }
            return SharedRoutine.Day(day: day, groups: groups, exercises: exercises)
        })
    }

    /// Clave del catálogo para un ejercicio compartido: por su clave, si no por nombre (sin acentos).
    static func catalogKey(for exercise: SharedRoutine.Exercise) -> String? {
        if let key = exercise.key, Catalog.byKey[key] != nil { return key }
        return Catalog.all.first { $0.name.compare(exercise.name, options: [.caseInsensitive, .diacriticInsensitive]) == .orderedSame }?.key
    }

    /// Cuántos ejercicios no se pueden copiar (propios de quien la publicó y que no están en el catálogo).
    static func missingCount(_ routine: SharedRoutine) -> Int {
        routine.days.flatMap(\.exercises).filter { catalogKey(for: $0) == nil }.count
    }

    /// Reemplaza la rutina semanal del iPhone (el historial no se toca). Devuelve cuántos ejercicios se copiaron.
    @discardableResult
    static func replaceMyRoutine(with routine: SharedRoutine, context: ModelContext) throws -> Int {
        try context.delete(model: RoutineItem.self)
        var copied = 0
        for day in routine.days where (1...7).contains(day.day) {
            var position = 0
            for exercise in day.exercises {
                guard let key = catalogKey(for: exercise) else { continue }
                context.insert(RoutineItem(day: day.day, exerciseKey: key, position: position))
                position += 1
                copied += 1
            }
        }
        try context.save()
        return copied
    }
}
