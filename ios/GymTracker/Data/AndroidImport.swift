import Foundation
import SwiftData

/// Importa el respaldo ZIP de la app de Android (data.json): rutina, historial, registros corporales, objetivos y fotos.
enum AndroidImport {
    struct Summary {
        let workouts: Int
        let sets: Int
        let routineItems: Int
        let skippedRoutine: Int
        let bodyEntries: Int
        let goals: Int
        let photos: Int
        let customExercises: Int
        let records: Int
    }

    private struct Backup: Decodable {
        let formatVersion: Int
        let exercises: [ExerciseDTO]
        let routineExercises: [RoutineDTO]
        let workouts: [WorkoutDTO]
        let workoutExercises: [WorkoutExerciseDTO]
        let workoutSets: [SetDTO]
        let setSegments: [SegmentDTO]?
        let bodyEntries: [BodyDTO]?
        let goals: [GoalDTO]?
        let photos: [PhotoDTO]?
        let personalRecords: [RecordDTO]?
    }
    private struct RecordDTO: Decodable {
        let exerciseId: Int64
        let exerciseName: String
        let weightKg: Double
        let reps: Int
        let date: Int64
        let note: String?
    }
    private struct PhotoDTO: Decodable {
        let fileName: String
        let date: Int64
        let note: String?
    }
    private struct GoalDTO: Decodable {
        let type: String
        let title: String
        let exerciseId: Int64?
        let startValue: Double
        let targetValue: Double
        let manualCurrent: Double?
        let customUnit: String?
        let createdAt: Int64
    }
    /// `date` es el día de calendario como `LocalDate.toEpochDay()`.
    private struct BodyDTO: Decodable {
        let date: Int64
        let weightKg: Double?
        let bodyFatPercent: Double?
        let leanMassPercent: Double?
        let muscleMassPercent: Double?
        let heightCm: Double?
        let chestCm: Double?
        let waistCm: Double?
        let hipCm: Double?
        let armCm: Double?
        let legCm: Double?
    }
    private struct ExerciseDTO: Decodable {
        let id: Int64
        let name: String
        let muscleGroup: String
        let type: String?
        let catalogKey: String?
        let isArchived: Bool?
        let equipment: String?
        let photoFileName: String?
        let note: String?
        let baseWeightKg: Double?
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
        let supersetGroup: Int?
    }
    private struct SegmentDTO: Decodable {
        let setId: Int64
        let position: Int
        let weightKg: Double?
        let reps: Int?
    }
    private struct SetDTO: Decodable {
        let id: Int64?
        let type: String?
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

        // Ejercicios propios (o que no están en el catálogo): se agregan los que falten; los del iPhone no se borran.
        var existingCustom = Set(try context.fetch(FetchDescriptor<CustomExercise>()).map(\.key))
        var customCount = 0
        for dto in backup.exercises {
            let exerciseKey = key(for: dto.id, fallbackName: dto.name)
            guard exerciseKey.hasPrefix("custom:"), exerciseKey.count > 7, !existingCustom.contains(exerciseKey) else { continue }
            let custom = CustomExercise(key: exerciseKey, name: dto.name, group: dto.muscleGroup,
                                        type: dto.type == "TIME" ? "TIME" : "REPS", equipment: dto.equipment)
            custom.archived = dto.isArchived ?? false
            if let photo = dto.photoFileName, let file = zip.entry(named: "photos/" + photo) {
                let safeName = (photo as NSString).lastPathComponent
                if !safeName.isEmpty {
                    try PhotoStore.save(data: zip.extract(file), as: safeName)
                    custom.photoFileName = safeName
                }
            }
            context.insert(custom)
            existingCustom.insert(exerciseKey)
            customCount += 1
        }

        // Nota fija y peso vacío para los discos: los del respaldo reemplazan a los del mismo ejercicio.
        for dto in backup.exercises {
            let note = (dto.note ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !note.isEmpty || dto.baseWeightKg != nil else { continue }
            let prefs = ExercisePrefs.findOrCreate(key(for: dto.id, fallbackName: dto.name), context: context)
            if !note.isEmpty { prefs.note = String(note.prefix(ExercisePrefs.noteMax)) }
            if let base = dto.baseWeightKg { prefs.baseWeightKg = base }
        }

        try context.delete(model: SetSegment.self)
        try context.delete(model: WorkoutSet.self)
        try context.delete(model: WorkoutExercise.self)
        try context.delete(model: Workout.self)
        try context.delete(model: RoutineItem.self)

        var routineCount = 0
        var skipped = 0
        for item in backup.routineExercises {
            let exerciseKey = key(for: item.exerciseId, fallbackName: "")
            if !existingCustom.contains(exerciseKey) && Catalog.byKey[exerciseKey] == nil { skipped += 1; continue }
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
            entry.supersetGroup = dto.supersetGroup
            context.insert(entry)
            entry.workout = workout
            entries[dto.id] = entry
        }

        var setCount = 0
        var sets: [Int64: WorkoutSet] = [:]
        for dto in backup.workoutSets {
            guard let entry = entries[dto.workoutExerciseId] else { continue }
            let reps = dto.reps ?? 0
            let set = WorkoutSet(
                position: dto.position, weightKg: dto.weightKg ?? 0,
                reps: entry.isTime ? 0 : reps, seconds: entry.isTime ? reps : 0,
                completed: dto.isCompleted ?? false,
                kind: SetKind(rawValue: dto.type ?? "")?.rawValue ?? "NORMAL"
            )
            context.insert(set)
            set.exercise = entry
            if let id = dto.id { sets[id] = set }
            setCount += 1
        }
        // Bajadas de drop set y mini series de rest-pause.
        for dto in backup.setSegments ?? [] {
            guard let set = sets[dto.setId] else { continue }
            let segment = SetSegment(position: dto.position, weightKg: dto.weightKg ?? 0, reps: dto.reps ?? 0)
            context.insert(segment)
            segment.set = set
        }

        // Registros corporales: se reemplazan solo si el respaldo trae alguno. Si hay dos del mismo día se juntan.
        var bodyCount = 0
        if let body = backup.bodyEntries, !body.isEmpty {
            try context.delete(model: BodyEntry.self)
            let formatter = DateFormatter()
            formatter.calendar = Calendar(identifier: .gregorian)
            formatter.locale = Locale(identifier: "en_US_POSIX")
            formatter.timeZone = TimeZone(identifier: "UTC")
            formatter.dateFormat = "yyyy-MM-dd"
            var byDay: [String: BodyEntry] = [:]
            for dto in body.sorted(by: { $0.date < $1.date }) {
                let day = formatter.string(from: Date(timeIntervalSince1970: Double(dto.date) * 86_400))
                let entry: BodyEntry
                if let existing = byDay[day] {
                    entry = existing
                } else {
                    entry = BodyEntry(day: day)
                    context.insert(entry)
                    byDay[day] = entry
                    bodyCount += 1
                }
                entry.weightKg = dto.weightKg ?? entry.weightKg
                entry.bodyFatPercent = dto.bodyFatPercent ?? entry.bodyFatPercent
                entry.muscleMassPercent = dto.muscleMassPercent ?? entry.muscleMassPercent
                entry.leanMassPercent = dto.leanMassPercent ?? entry.leanMassPercent
                entry.heightCm = dto.heightCm ?? entry.heightCm
                entry.chestCm = dto.chestCm ?? entry.chestCm
                entry.waistCm = dto.waistCm ?? entry.waistCm
                entry.hipCm = dto.hipCm ?? entry.hipCm
                entry.armCm = dto.armCm ?? entry.armCm
                entry.legCm = dto.legCm ?? entry.legCm
            }
        }

        // Objetivos: igual, se reemplazan solo si el respaldo trae alguno.
        var goalCount = 0
        if let goals = backup.goals, !goals.isEmpty {
            try context.delete(model: Goal.self)
            for dto in goals {
                let goal = Goal(type: dto.type, title: dto.title,
                                exerciseKey: dto.exerciseId.map { key(for: $0, fallbackName: "") },
                                startValue: dto.startValue, targetValue: dto.targetValue, customUnit: dto.customUnit,
                                createdAt: Date(timeIntervalSince1970: Double(dto.createdAt) / 1000))
                goal.manualCurrent = dto.manualCurrent
                context.insert(goal)
                goalCount += 1
            }
        }

        // Récords guardados a mano: se reemplazan solo si el respaldo trae alguno.
        var recordCount = 0
        if let records = backup.personalRecords, !records.isEmpty {
            try context.delete(model: PersonalRecord.self)
            let formatter = DateFormatter()
            formatter.calendar = Calendar(identifier: .gregorian)
            formatter.locale = Locale(identifier: "en_US_POSIX")
            formatter.timeZone = TimeZone(identifier: "UTC")
            formatter.dateFormat = "yyyy-MM-dd"
            for dto in records {
                context.insert(PersonalRecord(exerciseKey: key(for: dto.exerciseId, fallbackName: dto.exerciseName), name: dto.exerciseName,
                                              weightKg: dto.weightKg, reps: dto.reps,
                                              day: formatter.string(from: Date(timeIntervalSince1970: Double(dto.date) * 86_400)),
                                              note: dto.note ?? ""))
                recordCount += 1
            }
        }

        // Fotos de progreso: se agregan las que faltan (por nombre de archivo); las del iPhone no se borran.
        var photoCount = 0
        if let photos = backup.photos, !photos.isEmpty {
            let existing = Set(try context.fetch(FetchDescriptor<ProgressPhoto>()).map(\.fileName))
            let formatter = DateFormatter()
            formatter.calendar = Calendar(identifier: .gregorian)
            formatter.locale = Locale(identifier: "en_US_POSIX")
            formatter.timeZone = TimeZone(identifier: "UTC")
            formatter.dateFormat = "yyyy-MM-dd"
            for dto in photos where !existing.contains(dto.fileName) {
                let safeName = (dto.fileName as NSString).lastPathComponent
                guard !safeName.isEmpty, let file = zip.entry(named: "photos/" + dto.fileName) else { continue }
                try PhotoStore.save(data: zip.extract(file), as: safeName)
                context.insert(ProgressPhoto(fileName: safeName, day: formatter.string(from: Date(timeIntervalSince1970: Double(dto.date) * 86_400)),
                                             note: dto.note ?? ""))
                photoCount += 1
            }
        }

        try context.save()
        Catalog.refreshCustom(context)
        return Summary(workouts: workouts.count, sets: setCount, routineItems: routineCount, skippedRoutine: skipped,
                       bodyEntries: bodyCount, goals: goalCount, photos: photoCount, customExercises: customCount, records: recordCount)
    }
}
