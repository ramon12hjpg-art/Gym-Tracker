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

    /// Volumen en kg de las series completadas (peso × repeticiones).
    var volumeKg: Double {
        exercises.flatMap(\.sets).filter(\.completed).reduce(0) { $0 + $1.weightKg * Double($1.reps) }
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
    var exercise: WorkoutExercise?

    init(position: Int, weightKg: Double = 0, reps: Int = 0, seconds: Int = 0, completed: Bool = false) {
        self.position = position
        self.weightKg = weightKg
        self.reps = reps
        self.seconds = seconds
        self.completed = completed
    }
}

enum Format {
    static func kg(_ value: Double) -> String {
        value == value.rounded() ? String(Int(value)) : String(format: "%.1f", value)
    }

    static func duration(from start: Date, to end: Date) -> String {
        let minutes = max(0, Int(end.timeIntervalSince(start) / 60))
        return minutes >= 60 ? "\(minutes / 60) h \(minutes % 60) min" : "\(minutes) min"
    }

    static func set(_ set: WorkoutSet, isTime: Bool) -> String {
        if isTime { return "\(set.seconds) s" }
        return set.weightKg > 0 ? "\(kg(set.weightKg)) kg × \(set.reps)" : "\(set.reps) reps"
    }

    static let longDate: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "es_MX")
        formatter.dateFormat = "EEEE d 'de' MMMM"
        return formatter
    }()
}
