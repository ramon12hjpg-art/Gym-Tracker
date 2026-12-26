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
                                 seconds: template?.seconds ?? 0, kind: index < previous.count ? previous[index].kind : "NORMAL")
            context.insert(set)
            set.exercise = entry
        }
        save(context)
    }

    static func addSet(to exercise: WorkoutExercise, context: ModelContext) {
        let last = exercise.orderedSets.last
        let set = WorkoutSet(position: (last?.position ?? -1) + 1, weightKg: last?.weightKg ?? 0,
                             reps: last?.reps ?? 0, seconds: last?.seconds ?? 0,
                             kind: last.map { $0.isWorking ? $0.kind : "NORMAL" } ?? "NORMAL")
        context.insert(set)
        set.exercise = exercise
        save(context)
    }

    /// Cambia el tipo de una serie. Al pasar a drop set o rest-pause agrega la primera etapa; al
    /// dejarlo, borra las etapas.
    static func setKind(_ kind: SetKind, for set: WorkoutSet, context: ModelContext) {
        set.kind = kind.rawValue
        if kind.hasSegments {
            if set.segments.isEmpty { addSegment(to: set, context: context) }
        } else {
            for segment in set.segments { context.delete(segment) }
        }
        save(context)
    }

    /// Nueva etapa: en drop set sugiere un 20 % menos de peso que la etapa anterior (múltiplo de 0.5 kg).
    static func addSegment(to set: WorkoutSet, context: ModelContext) {
        let last = set.orderedSegments.last
        let baseWeight = last?.weightKg ?? set.weightKg
        let weight = set.setKind == .drop ? (baseWeight * 0.8 * 2).rounded() / 2 : baseWeight
        let segment = SetSegment(position: (last?.position ?? -1) + 1, weightKg: weight, reps: 0)
        context.insert(segment)
        segment.set = set
        save(context)
    }

    /// Vincula 2 o más ejercicios en una superserie nueva.
    static func linkSuperset(_ exercises: [WorkoutExercise], in workout: Workout, context: ModelContext) {
        guard exercises.count >= 2 else { return }
        let next = (workout.exercises.compactMap(\.supersetGroup).max() ?? 0) + 1
        for exercise in exercises { exercise.supersetGroup = next }
        save(context)
    }

    /// Saca un ejercicio de su superserie; si queda uno solo, la superserie desaparece.
    static func unlinkSuperset(_ exercise: WorkoutExercise, context: ModelContext) {
        guard let group = exercise.supersetGroup, let workout = exercise.workout else { return }
        exercise.supersetGroup = nil
        let rest = workout.exercises.filter { $0.supersetGroup == group }
        if rest.count < 2 { rest.forEach { $0.supersetGroup = nil } }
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
