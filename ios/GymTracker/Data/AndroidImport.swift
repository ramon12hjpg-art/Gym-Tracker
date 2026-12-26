import Foundation
import SwiftData

/// Importa el respaldo ZIP de la app de Android (data.json). Por ahora: rutina e historial.
enum AndroidImport {
    struct Summary {
        let workouts: Int
        let sets: Int
        let routineItems: Int
        let skippedRoutine: Int
    }

    private struct Backup: Decodable {
        let formatVersion: Int
        let exercises: [ExerciseDTO]
        let routineExercises: [RoutineDTO]
        let workouts: [WorkoutDTO]
        let workoutExercises: [WorkoutExerciseDTO]
        let workoutSets: [SetDTO]
    }
    private struct ExerciseDTO: Decodable {
        let id: Int64
        let name: String
        let muscleGroup: String
        let type: String?
        let catalogKey: String?
    }
    private struct RoutineDTO: Decodable {
        let dayOfWeek: Int
        let exerciseId: Int64
        let position: Int
    }
    private struct WorkoutDTO: Decodable {
        let id: Int64
        let startedAt: Int64
        let finishedAt: Int64?
    }
    private struct WorkoutExerciseDTO: Decodable {
        let id: Int64
        let workoutId: Int64
        let exerciseId: Int64
        let exerciseName: String
        let muscleGroup: String
        let exerciseType: String
        let position: Int
    }
    private struct SetDTO: Decodable {
        let workoutExerciseId: Int64
        let position: Int
        let weightKg: Double?
        let reps: Int?
        let isCompleted: Bool?
    }

    enum ImportError: LocalizedError {
        case noData
        var errorDescription: String? { "El ZIP no tiene data.json; elige un respaldo hecho en Ajustes de la app de Android." }
    }

    /// Reemplaza la rutina y el historial del iPhone por los del respaldo.
    static func run(url: URL, context: ModelContext) throws -> Summary {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        let zip = try ZipReader(data: Data(contentsOf: url))
        guard let entry = zip.entry(named: "data.json") else { throw ImportError.noData }
        let backup = try JSONDecoder().decode(Backup.self, from: zip.extract(entry))

        let exercises = Dictionary(backup.exercises.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        func key(for exerciseId: Int64, fallbackName: String) -> String {
            if let catalogKey = exercises[exerciseId]?.catalogKey, Catalog.byKey[catalogKey] != nil { return catalogKey }
            // Ejercicio propio o que no está en el catálogo: se busca por nombre, si no, se guarda su nombre.
            let name = exercises[exerciseId]?.name ?? fallbackName
            if let match = Catalog.all.first(where: { $0.name.compare(name, options: [.caseInsensitive, .diacriticInsensitive]) == .orderedSame }) {
                return match.key
            }
            return "custom:" + name
        }

        try context.delete(model: WorkoutSet.self)
        try context.delete(model: WorkoutExercise.self)
        try context.delete(model: Workout.self)
        try context.delete(model: RoutineItem.self)

        var routineCount = 0
        var skipped = 0
        for item in backup.routineExercises {
            let exerciseKey = key(for: item.exerciseId, fallbackName: "")
            if exerciseKey.hasPrefix("custom:") { skipped += 1; continue }
            context.insert(RoutineItem(day: item.dayOfWeek, exerciseKey: exerciseKey, position: item.position))
            routineCount += 1
        }

        var workouts: [Int64: Workout] = [:]
        for dto in backup.workouts {
            let workout = Workout(startedAt: Date(timeIntervalSince1970: Double(dto.startedAt) / 1000))
            // Un entrenamiento en curso en Android se importa como terminado a su hora de inicio.
            workout.finishedAt = Date(timeIntervalSince1970: Double(dto.finishedAt ?? dto.startedAt) / 1000)
            context.insert(workout)
            workouts[dto.id] = workout
        }

        var entries: [Int64: WorkoutExercise] = [:]
        for dto in backup.workoutExercises {
            guard let workout = workouts[dto.workoutId] else { continue }
            let entry = WorkoutExercise(
                exerciseKey: key(for: dto.exerciseId, fallbackName: dto.exerciseName),
                name: dto.exerciseName, group: dto.muscleGroup, type: dto.exerciseType, position: dto.position
            )
            context.insert(entry)
            entry.workout = workout
            entries[dto.id] = entry
        }

        var setCount = 0
        for dto in backup.workoutSets {
            guard let entry = entries[dto.workoutExerciseId] else { continue }
            let reps = dto.reps ?? 0
            let set = WorkoutSet(
                position: dto.position, weightKg: dto.weightKg ?? 0,
                reps: entry.isTime ? 0 : reps, seconds: entry.isTime ? reps : 0,
                completed: dto.isCompleted ?? false
            )
            context.insert(set)
            set.exercise = entry
            setCount += 1
        }

        try context.save()
        return Summary(workouts: workouts.count, sets: setCount, routineItems: routineCount, skippedRoutine: skipped)
    }
}
