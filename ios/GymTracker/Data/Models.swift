import Foundation
import SwiftData

/// Ejercicio asignado a un día de la rutina semanal.
@Model
final class RoutineItem {
    var day: Int // 1 = lunes … 7 = domingo
    var exerciseKey: String
    var position: Int
    var targetSets: Int

    init(day: Int, exerciseKey: String, position: Int, targetSets: Int = 3) {
        self.day = day
        self.exerciseKey = exerciseKey
        self.position = position
        self.targetSets = targetSets
    }
}

/// Un entrenamiento. Sin `finishedAt` está en curso.
@Model
final class Workout {
    var startedAt: Date
    var finishedAt: Date?
    @Relationship(deleteRule: .cascade, inverse: \WorkoutExercise.workout)
    var exercises: [WorkoutExercise] = []

    init(startedAt: Date = .now) {
        self.startedAt = startedAt
    }

    var orderedExercises: [WorkoutExercise] { exercises.sorted { $0.position < $1.position } }

    /// Volumen en kg de las series efectivas completadas (peso × repeticiones), con las bajadas de
    /// drop set y las mini series de rest-pause, como Android.
    var volumeKg: Double {
        var total = 0.0
        for exercise in exercises where !exercise.isTime {
            for set in exercise.sets where set.counts {
                total += set.weightKg * Double(max(0, set.reps))
                for segment in set.segments {
                    total += segment.weightKg * Double(max(0, segment.reps))
                }
            }
        }
        return total
    }

    var groupsSummary: String {
        var seen: [String] = []
        for exercise in orderedExercises where !seen.contains(exercise.group) { seen.append(exercise.group) }
        return seen.map { MuscleGroups.displayName($0) }.joined(separator: " · ")
    }
}

/// Ejercicio dentro de un entrenamiento. Guarda una copia del nombre y grupo (como Android).
@Model
final class WorkoutExercise {
    var exerciseKey: String
    var name: String
    var group: String
    var type: String
    var position: Int
    /// Ejercicios del mismo entrenamiento con el mismo número forman una superserie.
    var supersetGroup: Int? = nil
    var workout: Workout?
    @Relationship(deleteRule: .cascade, inverse: \WorkoutSet.exercise)
    var sets: [WorkoutSet] = []

    init(exerciseKey: String, name: String, group: String, type: String, position: Int) {
        self.exerciseKey = exerciseKey
        self.name = name
        self.group = group
        self.type = type
        self.position = position
    }

    var orderedSets: [WorkoutSet] { sets.sorted { $0.position < $1.position } }
    var isTime: Bool { type == "TIME" }
}

/// Serie. Los pesos se guardan siempre en kg.
@Model
final class WorkoutSet {
    var position: Int
    var weightKg: Double
    var reps: Int
    var seconds: Int
    var completed: Bool
    /// Tipo de serie con los mismos nombres que Android (`SetType`): NORMAL, WARMUP, APPROACH, DROP,
    /// REST_PAUSE, FAILURE, PR.
    var kind: String = "NORMAL"
    var exercise: WorkoutExercise?
    /// Bajadas de un drop set o mini series de un rest-pause (la primera etapa es la propia serie).
    @Relationship(deleteRule: .cascade, inverse: \SetSegment.set)
    var segments: [SetSegment] = []

    init(position: Int, weightKg: Double = 0, reps: Int = 0, seconds: Int = 0, completed: Bool = false, kind: String = "NORMAL") {
        self.position = position
        self.weightKg = weightKg
        self.reps = reps
        self.seconds = seconds
        self.completed = completed
        self.kind = kind
    }

    var setKind: SetKind { SetKind(rawValue: kind) ?? .normal }
    /// Calentamiento y aproximación no son series efectivas.
    var isWorking: Bool { setKind.isWorking }
    /// Completada y efectiva: la que cuenta para volumen, récords, rangos y estadísticas.
    var counts: Bool { completed && isWorking }
    var orderedSegments: [SetSegment] { segments.sorted { $0.position < $1.position } }
}

/// Etapa extra de una serie (como `set_segments` de Android).
@Model
final class SetSegment {
    var position: Int
    var weightKg: Double
    var reps: Int
    var set: WorkoutSet?

    init(position: Int, weightKg: Double = 0, reps: Int = 0) {
        self.position = position
        self.weightKg = weightKg
        self.reps = reps
    }
}

enum SetKind: String, CaseIterable, Identifiable {
    case normal = "NORMAL", warmup = "WARMUP", approach = "APPROACH", drop = "DROP"
    case restPause = "REST_PAUSE", failure = "FAILURE", pr = "PR"

    var id: String { rawValue }
    var label: String {
        switch self {
        case .normal: return "Normal"
        case .warmup: return "Calentamiento"
        case .approach: return "Aproximación"
        case .drop: return "Drop set"
        case .restPause: return "Rest-pause"
        case .failure: return "Al fallo"
        case .pr: return "Récord (PR)"
        }
    }
    var short: String {
        switch self {
        case .normal: return ""
        case .warmup: return "C"
        case .approach: return "A"
        case .drop: return "D"
        case .restPause: return "RP"
        case .failure: return "F"
        case .pr: return "PR"
        }
    }
    var isWorking: Bool { self != .warmup && self != .approach }
    var hasSegments: Bool { self == .drop || self == .restPause }

    /// Etiquetas de una lista de series: calentamiento y aproximación no consumen número ("C", "1", "2D").
    static func labels(_ kinds: [SetKind]) -> [String] {
        var number = 0
        return kinds.map { kind in
            if !kind.isWorking { return kind.short }
            number += 1
            return kind == .normal ? "\(number)" : "\(number)\(kind.short)"
        }
    }
}

/// Unidad de visualización (Ajustes). Los pesos se guardan siempre en kg, como en Android.
enum WeightUnit {
    static let key = "weightUnit" // "kg" | "lb"
    static let lbPerKg = 2.2046226218
    static var isLb: Bool { UserDefaults.standard.string(forKey: key) == "lb" }
    static var label: String { isLb ? "lb" : "kg" }
    static func fromKg(_ kg: Double) -> Double { isLb ? kg * lbPerKg : kg }
    static func toKg(_ value: Double) -> Double { isLb ? value / lbPerKg : value }
}

enum Format {
    /// Número de un peso en la unidad elegida, sin unidad ("80", "176.37").
    static func w(_ kg: Double) -> String { number(WeightUnit.fromKg(kg)) }
    /// Peso con unidad ("80 kg", "176.37 lb").
    static func weight(_ kg: Double) -> String { "\(w(kg)) \(WeightUnit.label)" }
    /// Hasta 2 decimales sin ceros sobrantes.
    static func number(_ value: Double) -> String {
        let rounded = (value * 100).rounded() / 100
        if rounded == rounded.rounded() { return String(Int(rounded)) }
        return String(format: "%.2f", rounded).replacingOccurrences(of: #"0+$"#, with: "", options: .regularExpression)
    }

    static func kg(_ value: Double) -> String {
        value == value.rounded() ? String(Int(value)) : String(format: "%.1f", value)
    }

    static func duration(from start: Date, to end: Date) -> String {
        let minutes = max(0, Int(end.timeIntervalSince(start) / 60))
        return minutes >= 60 ? "\(minutes / 60) h \(minutes % 60) min" : "\(minutes) min"
    }

    static func set(_ set: WorkoutSet, isTime: Bool) -> String {
        if isTime { return "\(set.seconds) s" }
        let main = set.weightKg > 0 ? "\(weight(set.weightKg)) × \(set.reps)" : "\(set.reps) reps"
        let extra = set.orderedSegments.filter { $0.reps > 0 }.map { $0.weightKg > 0 ? "\(w($0.weightKg)) × \($0.reps)" : "\($0.reps)" }
        return extra.isEmpty ? main : main + " + " + extra.joined(separator: " + ")
    }

    static let longDate: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "es_MX")
        formatter.dateFormat = "EEEE d 'de' MMMM"
        return formatter
    }()
}
