import Foundation
import SwiftData

enum ChallengeMetric: String, CaseIterable, Identifiable {
    case days = "dias", volume = "volumen"
    var id: String { rawValue }
    var label: String { self == .days ? "Días entrenados" : "Volumen" }
}

enum ChallengePeriod: CaseIterable, Identifiable {
    case thisMonth, nextMonth, fourWeeks
    var id: Self { self }
    var label: String {
        switch self {
        case .thisMonth: "Este mes"
        case .nextMonth: "Próximo mes"
        case .fourWeeks: "4 semanas desde hoy"
        }
    }
}

struct Challenge: Identifiable, Hashable {
    let id: String
    let creatorId: String
    let title: String
    let metric: ChallengeMetric?
    let target: Double
    /// Días de calendario en formato "2026-12-01" (como LocalDate de Android).
    let starts: String
    let ends: String
    let code: String
}

struct ChallengeMember: Identifiable, Hashable {
    let id: String
    let user: SocialUser?
    let value: Double
}

struct MyChallenge: Identifiable, Hashable {
    let challenge: Challenge
    let memberId: String
    let myValue: Double
    var id: String { challenge.id }
}

/// Mismas reglas que `Challenges` de Android.
enum Challenges {
    static let codeLength = 6
    private static let codeAlphabet = Array("ABCDEFGHJKLMNPQRSTUVWXYZ23456789")

    static func newCode() -> String { String((0..<codeLength).map { _ in codeAlphabet.randomElement()! }) }

    static func normalizeCode(_ input: String) -> String {
        String(input.uppercased().filter { $0.isASCII && ($0.isLetter || $0.isNumber) }.prefix(codeLength))
    }

    static func titleError(_ title: String) -> String? {
        let count = title.trimmingCharacters(in: .whitespaces).count
        if count < 3 { return "Escribe al menos 3 letras" }
        if count > 60 { return "Máximo 60 caracteres" }
        return nil
    }

    private static var calendar: Calendar { Calendar(identifier: .gregorian) }

    static let dayFormatter: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = .current
        f.dateFormat = "yyyy-MM-dd"
        return f
    }()

    static func day(_ text: String) -> Date? { dayFormatter.date(from: String(text.prefix(10))) }
    static func text(_ date: Date) -> String { dayFormatter.string(from: date) }

    static func dates(_ period: ChallengePeriod, today: Date = .now) -> (String, String) {
        let start = calendar.startOfDay(for: today)
        let monthStart = calendar.date(from: calendar.dateComponents([.year, .month], from: start))!
        switch period {
        case .thisMonth:
            let end = calendar.date(byAdding: DateComponents(month: 1, day: -1), to: monthStart)!
            return (text(monthStart), text(end))
        case .nextMonth:
            let next = calendar.date(byAdding: .month, value: 1, to: monthStart)!
            let end = calendar.date(byAdding: DateComponents(month: 1, day: -1), to: next)!
            return (text(next), text(end))
        case .fourWeeks:
            return (text(start), text(calendar.date(byAdding: .day, value: 27, to: start)!))
        }
    }

    /// "12 dic – 5 ene".
    static func periodLabel(_ starts: String, _ ends: String) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "es_MX")
        f.dateFormat = "d MMM"
        guard let s = day(starts), let e = day(ends) else { return "" }
        return "\(f.string(from: s)) – \(f.string(from: e))".replacingOccurrences(of: ".", with: "")
    }

    static func statusLabel(_ challenge: Challenge, today: Date = .now) -> String {
        let todayText = text(today)
        if todayText < challenge.starts {
            return "Empieza el \(day(challenge.starts).map { calendar.component(.day, from: $0) } ?? 0)"
        }
        if todayText > challenge.ends { return "Terminado" }
        guard let end = day(challenge.ends) else { return "" }
        let left = (calendar.dateComponents([.day], from: calendar.startOfDay(for: today), to: end).day ?? 0) + 1
        return left == 1 ? "Último día" : "Quedan \(left) días"
    }

    static func value(_ metric: ChallengeMetric?, _ value: Double) -> String {
        if metric == .volume { return "\(Format.weight(value))" }
        let days = Int(value)
        return days == 1 ? "1 día" : "\(days) días"
    }

    /// Avance con mis entrenamientos terminados dentro de las fechas: días distintos o kilos totales.
    static func progress(_ challenge: Challenge, workouts: [Workout]) -> Double {
        guard let metric = challenge.metric else { return 0 }
        let inRange = workouts.filter { workout in
            guard workout.finishedAt != nil else { return false }
            let dayText = text(workout.startedAt)
            return dayText >= challenge.starts && dayText <= challenge.ends
        }
        switch metric {
        case .days: return Double(Set(inRange.map { text($0.startedAt) }).count)
        case .volume: return inRange.reduce(0) { $0 + $1.volumeKg }.rounded()
        }
    }
}

extension SocialService {
    private static func challengeQuery(_ path: String, _ params: [(String, String)]) async throws -> JSON {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        let text = params.map { "\($0.0)=\($0.1.addingPercentEncoding(withAllowedCharacters: allowed) ?? "")" }.joined(separator: "&")
        return try await AccountStore.shared.request("GET", text.isEmpty ? path : "\(path)?\(text)", body: nil, action: .social, auth: true)
    }

    private static func challengeSend(_ method: String, _ path: String, _ body: JSON?) async throws -> JSON {
        try await AccountStore.shared.request(method, path, body: body, action: .social, auth: true)
    }

    static func challenge(from item: JSON) -> Challenge {
        Challenge(id: item.str("id"), creatorId: item.str("creator"), title: item.str("title"),
                  metric: ChallengeMetric(rawValue: item.str("metric")), target: item.double("target"),
                  starts: String(item.str("starts").prefix(10)), ends: String(item.str("ends").prefix(10)), code: item.str("code"))
    }

    /// Crea el reto con un código nuevo y me une. Si el código ya existía, prueba otro.
    static func createChallenge(title: String, metric: ChallengeMetric, target: Double, period: ChallengePeriod, workouts: [Workout]) async throws -> Challenge {
        let (starts, ends) = Challenges.dates(period)
        var lastError: Error = AccountError(message: "No se pudo crear el reto")
        for _ in 0..<3 {
            do {
                let created = challenge(from: try await challengeSend("POST", "/api/collections/challenges/records", [
                    "creator": try myId(), "title": title.trimmingCharacters(in: .whitespaces), "metric": metric.rawValue,
                    "target": target, "starts": starts, "ends": ends, "code": Challenges.newCode(),
                ]))
                try await joinChallenge(created, workouts: workouts)
                return created
            } catch let error as AccountError where error.status == 400 {
                lastError = error
            }
        }
        throw lastError
    }

    static func challengeByCode(_ code: String) async throws -> Challenge {
        guard let item = try await challengeQuery("/api/collections/challenges/records", [
            ("filter", "code = '\(Challenges.normalizeCode(code))'"), ("perPage", "1"),
        ]).items().first else {
            throw AccountError(message: "No hay ningún reto con ese código")
        }
        return challenge(from: item)
    }

    static func challenge(_ id: String) async throws -> Challenge {
        challenge(from: try await challengeQuery("/api/collections/challenges/records/\(safeId(id))", []))
    }

    @discardableResult
    static func joinChallenge(_ challenge: Challenge, workouts: [Workout]) async throws -> String {
        try await challengeSend("POST", "/api/collections/challenge_members/records", [
            "challenge": challenge.id, "user": try myId(), "value": Challenges.progress(challenge, workouts: workouts),
        ]).str("id")
    }

    static func leaveChallenge(memberId: String) async throws {
        _ = try await challengeSend("DELETE", "/api/collections/challenge_members/records/\(safeId(memberId))", nil)
    }

    static func deleteChallenge(_ id: String) async throws {
        _ = try await challengeSend("DELETE", "/api/collections/challenges/records/\(safeId(id))", nil)
    }

    static func myChallenges() async throws -> [MyChallenge] {
        try await challengeQuery("/api/collections/challenge_members/records", [
            ("filter", "user = '\(try myId())'"), ("sort", "-created"), ("perPage", "50"), ("expand", "challenge"),
        ]).items().compactMap { item in
            guard let raw = item.obj("expand")?.obj("challenge") else { return nil }
            return MyChallenge(challenge: challenge(from: raw), memberId: item.str("id"), myValue: item.double("value"))
        }
    }

    /// Tabla del reto, de mayor a menor avance.
    static func challengeMembers(_ challengeId: String) async throws -> [ChallengeMember] {
        try await challengeQuery("/api/collections/challenge_members/records", [
            ("filter", "challenge = '\(safeId(challengeId))'"), ("sort", "-value,created"), ("perPage", "200"), ("expand", "user"),
            ("fields", "id,value,expand.user.id,expand.user.username,expand.user.name,expand.user.avatar"),
        ]).items().map { ChallengeMember(id: $0.str("id"), user: $0.obj("expand")?.obj("user").map(user(from:)), value: $0.double("value")) }
    }

    /// Sube mi avance en los retos en curso (y hasta una semana después de terminar). Devuelve la lista actualizada.
    static func syncMyChallenges(workouts: [Workout]) async throws -> [MyChallenge] {
        let mine = try await myChallenges()
        let today = Challenges.text(.now)
        let weekAgo = Challenges.text(Calendar(identifier: .gregorian).date(byAdding: .day, value: -7, to: .now)!)
        var result: [MyChallenge] = []
        for item in mine {
            var current = item
            if item.challenge.starts <= today && item.challenge.ends >= weekAgo {
                let value = Challenges.progress(item.challenge, workouts: workouts)
                if value != item.myValue,
                   (try? await challengeSend("PATCH", "/api/collections/challenge_members/records/\(safeId(item.memberId))", ["value": value])) != nil {
                    current = MyChallenge(challenge: item.challenge, memberId: item.memberId, myValue: value)
                }
            }
            result.append(current)
        }
        return result
    }
}
