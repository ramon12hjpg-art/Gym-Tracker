import Foundation
import SwiftUI

/// Rangos por músculo, con la misma estimación que `MuscleRanks` de Android (no es una medición):
/// máximo estimado con Epley, carga "equivalente con barra" según el equipo, dividido entre el peso
/// corporal y corregido por peso, estatura, edad y sexo.
enum Rank: Int, CaseIterable {
    case bronce, plata, oro, platino, diamante, heroico

    var label: String { ["Bronce", "Plata", "Oro", "Platino", "Diamante", "Heroico"][rawValue] }

    /// Mismos colores que `RankColors` de Android.
    var color: Color {
        [Color(hex: 0xB0793F), Color(hex: 0xB8BEC8), Color(hex: 0xE5B83B),
         Color(hex: 0x5ED3C4), Color(hex: 0x6AA8FF), Color(hex: 0xF0506E)][rawValue]
    }

    var next: Rank? { Rank(rawValue: rawValue + 1) }
}

struct RankSet {
    let group: String
    let exerciseName: String
    let catalogKey: String?
    let equipment: String?
    let weightKg: Double
    let reps: Int
}

struct RankBody {
    let female: Bool
    let weightKg: Double
    let heightCm: Double
    let age: Int?
}

struct MuscleRank: Identifiable {
    let group: String
    let rank: Rank
    let score: Double
    let exerciseName: String
    let weightKg: Double
    let reps: Int
    /// Peso que haría falta en ese ejercicio, con las mismas repeticiones, para el siguiente rango.
    let nextWeightKg: Double?
    var id: String { group }
}

enum MuscleRanks {
    static let windowDays = 90
    static let maxCountedReps = 12
    static let maxReps = 20

    /// Cortes para Plata, Oro, Platino, Diamante y Heroico (debajo de Plata es Bronce). Hombres.
    static let thresholds: [String: [Double]] = [
        "PECHO": [0.6, 0.9, 1.2, 1.5, 1.8],
        "ESPALDA": [0.55, 0.8, 1.05, 1.3, 1.6],
        "HOMBROS": [0.4, 0.6, 0.8, 1.0, 1.2],
        "BICEPS": [0.3, 0.45, 0.6, 0.75, 0.9],
        "TRICEPS": [0.35, 0.55, 0.75, 0.95, 1.15],
        "ANTEBRAZOS": [0.2, 0.3, 0.4, 0.5, 0.6],
        "TRAPECIO": [0.8, 1.2, 1.6, 2.0, 2.4],
        "CUADRICEPS": [0.8, 1.2, 1.6, 2.0, 2.4],
        "FEMORAL": [0.7, 1.0, 1.4, 1.8, 2.2],
        "GLUTEOS": [0.9, 1.4, 1.9, 2.4, 3.0],
        "ADUCTORES": [0.5, 0.8, 1.1, 1.4, 1.7],
        "PANTORRILLAS": [0.8, 1.2, 1.6, 2.0, 2.5],
        "ABDOMEN": [0.5, 0.8, 1.1, 1.4, 1.8],
        "LUMBAR": [0.5, 0.8, 1.1, 1.4, 1.7],
    ]

    /// Grupos con rango, en el orden de la app (cardio no).
    static var groups: [String] { MuscleGroups.order.filter { thresholds[$0] != nil } }

    private static let lowerBody: Set<String> = ["CUADRICEPS", "FEMORAL", "GLUTEOS", "ADUCTORES", "PANTORRILLAS"]

    private static let equipmentFactor: [String: Double] = [
        "BARRA": 1.0, "BARRA_Z": 1.0, "SMITH": 0.85, "MANCUERNA": 1.6, "PESA_RUSA": 1.6, "MAQUINA": 0.75, "POLEA": 0.8,
    ]
    private static let defaultFactor = 0.8

    private static let keyFactor: [String: Double] = [
        "leg_press": 0.45, "calf_press_on_the_leg_press_machine": 0.55, "hack_squat": 0.7, "leg_extensions": 0.6,
        "butterfly": 0.6, "machine_bench_press": 0.85, "leverage_incline_chest_press": 0.7,
    ]

    private static let bodyweightShare: [String: Double] = [
        "PECHO": 0.65, "ESPALDA": 1.0, "BICEPS": 1.0, "TRICEPS": 0.9, "HOMBROS": 0.6, "CUADRICEPS": 0.75,
        "GLUTEOS": 0.6, "FEMORAL": 0.5, "PANTORRILLAS": 1.0, "ABDOMEN": 0.3, "LUMBAR": 0.5,
    ]
    private static let defaultBodyweightShare = 0.5

    private static func isBodyweight(_ set: RankSet) -> Bool { set.equipment == "PESO_CORPORAL" }

    private static func factor(_ set: RankSet) -> Double {
        set.catalogKey.flatMap { keyFactor[$0] } ?? set.equipment.flatMap { equipmentFactor[$0] } ?? defaultFactor
    }

    static func load(_ set: RankSet, bodyKg: Double) -> Double? {
        if set.reps < 1 || set.reps > maxReps || set.weightKg < 0 { return nil }
        if isBodyweight(set) { return bodyKg * (bodyweightShare[set.group] ?? defaultBodyweightShare) + set.weightKg }
        return set.weightKg <= 0 ? nil : set.weightKg * factor(set)
    }

    static func epley(_ load: Double, reps: Int) -> Double { load * (1 + Double(min(reps, maxCountedReps)) / 30) }

    static func adjustment(_ body: RankBody) -> Double {
        let refWeight = body.female ? 62.0 : 80.0
        let refHeight = body.female ? 162.0 : 175.0
        var ageFactor = 1.0
        if let age = body.age {
            if age < 23 { ageFactor = 1 + 0.015 * Double(23 - max(age, 14)) }
            else if age > 40 { ageFactor = 1 + 0.01 * Double(min(age, 80) - 40) }
        }
        return pow(body.weightKg / refWeight, 1.0 / 3) * pow(body.heightCm / refHeight, 0.4) * ageFactor
    }

    static func cutoffs(_ group: String, female: Bool) -> [Double] {
        let base = thresholds[group] ?? []
        let k = !female ? 1.0 : (lowerBody.contains(group) ? 0.8 : 0.7)
        return base.map { $0 * k }
    }

    static func rankFor(_ score: Double, cutoffs: [Double]) -> Rank {
        Rank(rawValue: cutoffs.filter { score >= $0 }.count) ?? .bronce
    }

    /// Rango de cada grupo con datos; los grupos sin series válidas no aparecen.
    static func compute(_ sets: [RankSet], body: RankBody) -> [String: MuscleRank] {
        guard body.weightKg > 0, body.heightCm > 0 else { return [:] }
        let adj = adjustment(body)
        var best: [String: (RankSet, Double)] = [:]
        for set in sets where thresholds[set.group] != nil {
            guard let load = load(set, bodyKg: body.weightKg) else { continue }
            let score = epley(load, reps: set.reps) / body.weightKg * adj
            if score > (best[set.group]?.1 ?? -1) { best[set.group] = (set, score) }
        }
        var result: [String: MuscleRank] = [:]
        for (group, value) in best {
            let (set, score) = value
            let cut = cutoffs(group, female: body.female)
            let rank = rankFor(score, cutoffs: cut)
            var nextWeight: Double?
            if let next = rank.next {
                let neededScore = cut[next.rawValue - 1]
                let neededLoad = neededScore * body.weightKg / adj / (1 + Double(min(set.reps, maxCountedReps)) / 30)
                let raw = isBodyweight(set)
                    ? neededLoad - body.weightKg * (bodyweightShare[group] ?? defaultBodyweightShare)
                    : neededLoad / factor(set)
                nextWeight = (max(0, raw) * 2).rounded(.up) / 2
            }
            result[group] = MuscleRank(group: group, rank: rank, score: score, exerciseName: set.exerciseName,
                                       weightKg: set.weightKg, reps: set.reps, nextWeightKg: nextWeight)
        }
        return result
    }

    /// Series completadas de los últimos 90 días, con el equipo del catálogo.
    static func sets(from workouts: [Workout], now: Date = .now) -> [RankSet] {
        let from = now.addingTimeInterval(-Double(windowDays) * 86_400)
        return workouts.filter { $0.finishedAt != nil && $0.startedAt >= from }.flatMap { workout in
            workout.exercises.filter { !$0.isTime }.flatMap { exercise in
                let catalog = Catalog.find(exercise.exerciseKey)
                return exercise.sets.filter(\.counts).map {
                    RankSet(group: exercise.group, exerciseName: exercise.name, catalogKey: catalog?.key,
                            equipment: catalog?.equipment, weightKg: $0.weightKg, reps: $0.reps)
                }
            }
        }
    }

    /// Rangos guardados para detectar subidas: "ESPALDA:3,PECHO:2" (como Android 1.20.0).
    static func encode(_ ranks: [String: MuscleRank]) -> String {
        ranks.keys.sorted().map { "\($0):\(ranks[$0]!.rank.rawValue)" }.joined(separator: ",")
    }

    static func decode(_ text: String) -> [String: Int] {
        var result: [String: Int] = [:]
        for part in text.split(separator: ",") {
            let pieces = part.split(separator: ":")
            if pieces.count == 2, let value = Int(pieces[1].trimmingCharacters(in: .whitespaces)) {
                result[pieces[0].trimmingCharacters(in: .whitespaces)] = value
            }
        }
        return result
    }

    /// Grupos que subieron respecto a los anteriores, del rango más alto al más bajo. Sin registro
    /// anterior no hay subidas; un grupo que antes no tenía rango tampoco cuenta.
    static func rankUps(previous: [String: Int]?, current: [String: MuscleRank]) -> [MuscleRank] {
        guard let previous else { return [] }
        return current.values
            .filter { rank in previous[rank.group].map { rank.rank.rawValue > $0 } ?? false }
            .sorted { $0.rank.rawValue > $1.rank.rawValue }
    }

    /// Compara con los últimos rangos vistos, guarda los actuales y devuelve las subidas.
    static func checkRankUps(workouts: [Workout], entries: [BodyEntry]) -> [MuscleRank] {
        guard let body = RankProfile.body(entries: entries) else { return [] }
        let current = compute(sets(from: workouts), body: body)
        let defaults = UserDefaults.standard
        let previous = defaults.string(forKey: RankProfile.lastKey).map(decode)
        defaults.set(encode(current), forKey: RankProfile.lastKey)
        return rankUps(previous: previous, current: current)
    }

    /// Lo que se sube al perfil: solo el rango de cada grupo ("PECHO" → 2).
    static func shareable(_ ranks: [String: MuscleRank]) -> [String: Int] { ranks.mapValues { $0.rank.rawValue } }
}

/// Datos personales para los rangos. Se guardan solo en este iPhone; nunca se suben.
enum RankProfile {
    static let sexKey = "profile.sex"            // "hombre" | "mujer"
    static let birthYearKey = "profile.birthYear" // 0 = sin dato
    static let shareKey = "profile.shareRanks"
    static let lastKey = "profile.lastRanks"

    static func body(entries: [BodyEntry]) -> RankBody? {
        let sex = UserDefaults.standard.string(forKey: sexKey) ?? ""
        guard sex == "hombre" || sex == "mujer",
              let weight = BodyStats.latest(entries, { $0.weightKg }),
              let height = BodyStats.latest(entries, { $0.heightCm }) else { return nil }
        let year = UserDefaults.standard.integer(forKey: birthYearKey)
        let currentYear = Calendar(identifier: .gregorian).component(.year, from: .now)
        let age = year > 1900 ? currentYear - year : nil
        return RankBody(female: sex == "mujer", weightKg: weight, heightCm: height, age: age)
    }
}

extension SocialService {
    /// Sube mis rangos (solo el número por grupo) o los quita del perfil con nil.
    static func setRanks(_ ranks: [String: Int]?) async throws {
        let value: Any = ranks.map { $0 as Any } ?? NSNull()
        _ = try await AccountStore.shared.request("PATCH", "/api/collections/users/records/\(try myId())",
                                                  body: ["ranks": value], action: .social, auth: true)
    }

    /// Rangos que otra persona decidió mostrar (vacío si no los muestra).
    static func ranksOf(_ userId: String) async throws -> [String: Int] {
        let json = try await AccountStore.shared.request("GET", "/api/collections/users/records/\(safeId(userId))?fields=ranks",
                                                         body: nil, action: .social, auth: true)
        var result: [String: Int] = [:]
        for (key, value) in json.obj("ranks") ?? [:] {
            if let n = value as? NSNumber { result[key] = n.intValue }
        }
        return result
    }
}
