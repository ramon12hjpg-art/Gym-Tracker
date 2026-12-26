import Foundation
import SwiftData

/// ZIP sin compresión (método "stored"), suficiente para el respaldo: las fotos ya son JPEG.
struct ZipWriter {
    private var data = Data()
    private var central = Data()
    private var count: UInt16 = 0

    private static let crcTable: [UInt32] = (0..<256).map { i -> UInt32 in
        var c = UInt32(i)
        for _ in 0..<8 { c = (c & 1) != 0 ? 0xEDB88320 ^ (c >> 1) : c >> 1 }
        return c
    }

    static func crc32(_ bytes: Data) -> UInt32 {
        var crc: UInt32 = 0xFFFFFFFF
        for byte in bytes { crc = crcTable[Int((crc ^ UInt32(byte)) & 0xFF)] ^ (crc >> 8) }
        return crc ^ 0xFFFFFFFF
    }

    mutating func add(_ name: String, _ content: Data) {
        let nameData = Data(name.utf8)
        let crc = Self.crc32(content)
        let size = UInt32(content.count)
        let offset = UInt32(data.count)
        // Encabezado local (hora y fecha fijas: no importan para el respaldo).
        let local: [Field] = [.u32(0x04034b50), .u16(20), .u16(0x0800), .u16(0), .u16(0), .u16(0x21),
                              .u32(crc), .u32(size), .u32(size), .u16(UInt16(nameData.count)), .u16(0)]
        Self.write(local, to: &data)
        data.append(nameData)
        data.append(content)
        // Directorio central.
        let entry: [Field] = [.u32(0x02014b50), .u16(20), .u16(20), .u16(0x0800), .u16(0), .u16(0), .u16(0x21),
                              .u32(crc), .u32(size), .u32(size), .u16(UInt16(nameData.count)), .u16(0), .u16(0),
                              .u16(0), .u16(0), .u32(0), .u32(offset)]
        Self.write(entry, to: &central)
        central.append(nameData)
        count += 1
    }

    private enum Field {
        case u16(UInt16), u32(UInt32)
    }

    private static func write(_ fields: [Field], to target: inout Data) {
        for field in fields {
            switch field {
            case .u16(let v): withUnsafeBytes(of: v.littleEndian) { target.append(contentsOf: $0) }
            case .u32(let v): withUnsafeBytes(of: v.littleEndian) { target.append(contentsOf: $0) }
            }
        }
    }

    func finish() -> Data {
        var result = data
        let centralOffset = UInt32(data.count)
        result.append(central)
        let end: [Field] = [.u32(0x06054b50), .u16(0), .u16(0), .u16(count), .u16(count),
                            .u32(UInt32(central.count)), .u32(centralOffset), .u16(0)]
        Self.write(end, to: &result)
        return result
    }
}

/// Exporta todo a un ZIP con el mismo formato que el respaldo de Android (formatVersion 2):
/// se puede importar en la app de Android o en otro iPhone. Los pesos van en kg.
enum BackupExport {
    static func makeZip(context: ModelContext) throws -> URL {
        let routine = try context.fetch(FetchDescriptor<RoutineItem>())
        let workouts = try context.fetch(FetchDescriptor<Workout>(sortBy: [SortDescriptor(\.startedAt)]))
        let body = try context.fetch(FetchDescriptor<BodyEntry>())
        let goals = try context.fetch(FetchDescriptor<Goal>())
        let photos = try context.fetch(FetchDescriptor<ProgressPhoto>())
        let customs = try context.fetch(FetchDescriptor<CustomExercise>())
        let prefs = try context.fetch(FetchDescriptor<ExercisePrefs>())
        let records = try context.fetch(FetchDescriptor<PersonalRecord>())
        let customByKey = Dictionary(customs.map { ($0.key, $0) }, uniquingKeysWith: { first, _ in first })
        let prefsByKey = Dictionary(prefs.map { ($0.key, $0) }, uniquingKeysWith: { first, _ in first })

        // Ejercicios: uno por cada clave usada, con id numérico propio del respaldo.
        var exerciseIds: [String: Int64] = [:]
        var exercises: [JSON] = []
        func exerciseId(_ key: String, name: String, group: String, type: String) -> Int64 {
            if let id = exerciseIds[key] { return id }
            let id = Int64(exercises.count + 1)
            exerciseIds[key] = id
            var item: JSON = ["id": id, "muscleGroup": group, "type": type == "TIME" ? "TIME" : "REPS",
                              "note": prefsByKey[key]?.note ?? ""]
            if let base = prefsByKey[key]?.baseWeightKg { item["baseWeightKg"] = base }
            if let custom = customByKey[key] {
                item["name"] = custom.name
                item["muscleGroup"] = custom.group
                item["type"] = custom.type
                item["isCustom"] = true
                item["isArchived"] = custom.archived
                if let equipment = custom.equipment { item["equipment"] = equipment }
                if let photo = custom.photoFileName { item["photoFileName"] = photo }
            } else if let catalog = Catalog.byKey[key] {
                item["name"] = catalog.name
                item["catalogKey"] = catalog.key
                if let equipment = catalog.equipment { item["equipment"] = equipment }
            } else {
                // Ejercicio del historial que ya no existe: se exporta como propio y archivado.
                item["name"] = name.isEmpty ? key.replacingOccurrences(of: "custom:", with: "") : name
                item["isCustom"] = true
                item["isArchived"] = true
            }
            exercises.append(item)
            return id
        }
        for custom in customs { _ = exerciseId(custom.key, name: custom.name, group: custom.group, type: custom.type) }

        var routineRows: [JSON] = []
        var routineSeen = Set<String>()
        for item in routine.sorted(by: { ($0.day, $0.position) < ($1.day, $1.position) }) {
            guard let exercise = Catalog.find(item.exerciseKey) else { continue }
            let id = exerciseId(item.exerciseKey, name: exercise.name, group: exercise.group, type: exercise.type)
            guard routineSeen.insert("\(item.day)-\(id)").inserted else { continue } // clave única en Android
            routineRows.append(["dayOfWeek": item.day, "exerciseId": id, "position": item.position])
        }

        var workoutRows: [JSON] = []
        var exerciseRows: [JSON] = []
        var setRows: [JSON] = []
        var segmentRows: [JSON] = []
        for (wIndex, workout) in workouts.enumerated() {
            let workoutId = Int64(wIndex + 1)
            var row: JSON = ["id": workoutId, "startedAt": millis(workout.startedAt)]
            if let finished = workout.finishedAt { row["finishedAt"] = millis(finished) }
            workoutRows.append(row)
            for exercise in workout.orderedExercises {
                let weId = Int64(exerciseRows.count + 1)
                var entry: JSON = [
                    "id": weId, "workoutId": workoutId,
                    "exerciseId": exerciseId(exercise.exerciseKey, name: exercise.name, group: exercise.group, type: exercise.type),
                    "exerciseName": exercise.name, "muscleGroup": exercise.group,
                    "exerciseType": exercise.isTime ? "TIME" : "REPS", "position": exercise.position,
                ]
                if let group = exercise.supersetGroup { entry["supersetGroup"] = group }
                exerciseRows.append(entry)
                for set in exercise.orderedSets {
                    let setId = Int64(setRows.count + 1)
                    // En Android, en ejercicios por tiempo `reps` guarda los segundos.
                    setRows.append(["id": setId, "workoutExerciseId": weId, "position": set.position,
                                    "weightKg": set.weightKg, "reps": exercise.isTime ? set.seconds : set.reps,
                                    "isCompleted": set.completed, "type": set.kind])
                    for segment in set.orderedSegments {
                        segmentRows.append(["id": Int64(segmentRows.count + 1), "setId": setId, "position": segment.position,
                                            "weightKg": segment.weightKg, "reps": segment.reps])
                    }
                }
            }
        }

        let bodyRows: [JSON] = body.enumerated().compactMap { index, entry in
            guard let day = epochDay(entry.day) else { return nil }
            var row: JSON = ["id": Int64(index + 1), "date": day]
            let values: [(String, Double?)] = [("weightKg", entry.weightKg), ("bodyFatPercent", entry.bodyFatPercent),
                                               ("muscleMassPercent", entry.muscleMassPercent),
                                               ("leanMassPercent", entry.leanMassPercent), ("heightCm", entry.heightCm),
                                               ("chestCm", entry.chestCm), ("waistCm", entry.waistCm), ("hipCm", entry.hipCm),
                                               ("armCm", entry.armCm), ("legCm", entry.legCm)]
            for (name, value) in values { if let value { row[name] = value } }
            return row
        }

        let goalRows: [JSON] = goals.enumerated().map { index, goal in
            var row: JSON = ["id": Int64(index + 1), "type": goal.type, "title": goal.title, "startValue": goal.startValue,
                             "targetValue": goal.targetValue, "createdAt": millis(goal.createdAt)]
            if let key = goal.exerciseKey, let exercise = Catalog.find(key) {
                row["exerciseId"] = exerciseId(key, name: exercise.name, group: exercise.group, type: exercise.type)
            }
            if let manual = goal.manualCurrent { row["manualCurrent"] = manual }
            if let unit = goal.customUnit { row["customUnit"] = unit }
            return row
        }

        let photoRows: [JSON] = photos.enumerated().compactMap { index, photo in
            guard let day = epochDay(photo.day) else { return nil }
            return ["id": Int64(index + 1), "fileName": photo.fileName, "date": day, "note": photo.note]
        }

        let defaults = UserDefaults.standard
        let rest = defaults.object(forKey: "restSeconds") as? Int ?? 90
        var recordRows: [JSON] = []
        for (index, record) in records.enumerated() {
            guard let day = epochDay(record.day) else { continue }
            // Grupo válido en Android: del catálogo, del historial o, si no hay, Pecho.
            let catalog = Catalog.find(record.exerciseKey)
            let logged = workouts.lazy.flatMap(\.exercises).first { $0.exerciseKey == record.exerciseKey }
            let id = exerciseId(record.exerciseKey, name: record.name, group: catalog?.group ?? logged?.group ?? "PECHO",
                                type: catalog?.type ?? logged?.type ?? "REPS")
            recordRows.append(["id": Int64(index + 1), "exerciseId": id, "exerciseName": record.name,
                               "weightKg": record.weightKg, "reps": record.reps, "date": day, "note": record.note])
        }

        let backup: JSON = [
            "formatVersion": 2,
            "createdAt": millis(.now),
            "weightUnit": WeightUnit.isLb ? "LB" : "KG",
            "exercises": exercises,
            "routineDayMuscles": [JSON](),
            "routineExercises": routineRows,
            "workouts": workoutRows,
            "workoutExercises": exerciseRows,
            "workoutSets": setRows,
            "setSegments": segmentRows,
            "bodyEntries": bodyRows,
            "goals": goalRows,
            "photos": photoRows,
            "personalRecords": recordRows,
            "workoutPosts": [JSON](),
            "restSeconds": rest,
        ]

        var zip = ZipWriter()
        zip.add("data.json", try JSONSerialization.data(withJSONObject: backup))
        var files = Set(photos.map(\.fileName))
        files.formUnion(customs.compactMap(\.photoFileName))
        for name in files.sorted() {
            if let data = try? Data(contentsOf: PhotoStore.url(name)) { zip.add("photos/" + name, data) }
        }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd"
        let url = FileManager.default.temporaryDirectory.appending(path: "GymTracker-respaldo-\(formatter.string(from: .now)).zip")
        try zip.finish().write(to: url, options: .atomic)
        return url
    }

    private static func millis(_ date: Date) -> Int64 { Int64(date.timeIntervalSince1970 * 1000) }

    /// "yyyy-MM-dd" → días desde 1970-01-01 (como `LocalDate.toEpochDay()`).
    private static func epochDay(_ day: String) -> Int64? {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = TimeZone(identifier: "UTC")
        formatter.dateFormat = "yyyy-MM-dd"
        guard let date = formatter.date(from: day) else { return nil }
        return Int64((date.timeIntervalSince1970 / 86_400).rounded())
    }
}
