import Foundation
import SwiftData

/// Operaciones del entrenamiento. Cada cambio se guarda al instante.
enum WorkoutActions {
    /// Crea un entrenamiento con los ejercicios de hoy, rellenando peso y repeticiones de la última vez.
    @discardableResult
    static func start(context: ModelContext, routine: [RoutineItem]) -> Workout {
        let workout = Workout()
        context.insert(workout)
        for (index, item) in routine.sorted(by: { $0.position < $1.position }).enumerated() {
            guard let exercise = Catalog.byKey[item.exerciseKey] else { continue }
            add(exercise, to: workout, position: index, sets: item.targetSets, context: context)
        }
        save(context)
        return workout
    }

    static func add(_ exercise: CatalogExercise, to workout: Workout, position: Int? = nil, sets: Int = 3, context: ModelContext) {
        let entry = WorkoutExercise(
            exerciseKey: exercise.key, name: exercise.name, group: exercise.group, type: exercise.type,
            position: position ?? ((workout.exercises.map(\.position).max() ?? -1) + 1)
        )
        context.insert(entry)
        entry.workout = workout
        let previous = lastSets(exerciseKey: exercise.key, context: context)
        for index in 0..<max(1, sets) {
            let template = index < previous.count ? previous[index] : previous.last
            let set = WorkoutSet(position: index, weightKg: template?.weightKg ?? 0, reps: template?.reps ?? 0,
                                 seconds: template?.seconds ?? 0)
            context.insert(set)
            set.exercise = entry
        }
        save(context)
    }

    static func addSet(to exercise: WorkoutExercise, context: ModelContext) {
        let last = exercise.orderedSets.last
        let set = WorkoutSet(position: (last?.position ?? -1) + 1, weightKg: last?.weightKg ?? 0,
                             reps: last?.reps ?? 0, seconds: last?.seconds ?? 0)
        context.insert(set)
        set.exercise = exercise
        save(context)
    }

    static func finish(_ workout: Workout, context: ModelContext) {
        workout.finishedAt = .now
        save(context)
    }

    static func delete(_ workout: Workout, context: ModelContext) {
        context.delete(workout)
        save(context)
    }

    /// Series del último entrenamiento terminado que incluyó este ejercicio.
    static func lastSets(exerciseKey: String, context: ModelContext) -> [WorkoutSet] {
        var descriptor = FetchDescriptor<Workout>(
            predicate: #Predicate { $0.finishedAt != nil },
            sortBy: [SortDescriptor(\.startedAt, order: .reverse)]
        )
        descriptor.fetchLimit = 50
        let workouts = (try? context.fetch(descriptor)) ?? []
        for workout in workouts {
            if let match = workout.exercises.first(where: { $0.exerciseKey == exerciseKey }) {
                return match.orderedSets.filter(\.completed)
            }
        }
        return []
    }

    static func save(_ context: ModelContext) {
        try? context.save()
    }
}
