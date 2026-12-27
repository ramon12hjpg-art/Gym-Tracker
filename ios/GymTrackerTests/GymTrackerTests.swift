import XCTest
import SwiftData
@testable import GymTracker

/// Pruebas de la lógica de la app de iPhone. Corren en un simulador de GitHub Actions (ios.yml) antes
/// de publicar la IPA. Usan una base en memoria: no tocan los datos de la app.
@MainActor
final class GymTrackerTests: XCTestCase {
    private let defaults = UserDefaults.standard
    private let touchedKeys = [WeightUnit.key, RankProfile.sexKey, RankProfile.birthYearKey]
    private var savedDefaults: [String: Any] = [:]

    override func setUp() {
        super.setUp()
        for key in touchedKeys { savedDefaults[key] = defaults.object(forKey: key) }
        defaults.set("kg", forKey: WeightUnit.key)
    }

    override func tearDown() {
        for key in touchedKeys { defaults.set(savedDefaults[key], forKey: key) }
        super.tearDown()
    }

    private func makeContext() throws -> ModelContext {
        let container = try ModelContainer(
            for: RoutineItem.self, Workout.self, WorkoutExercise.self, WorkoutSet.self, SetSegment.self, BodyEntry.self,
            Goal.self, ProgressPhoto.self, CustomExercise.self, ExercisePrefs.self, PersonalRecord.self,
            configurations: ModelConfiguration(isStoredInMemoryOnly: true)
        )
        return ModelContext(container)
    }

    private func day(_ text: String) -> Date { Challenges.day(text)! }

    /// Entrenamiento terminado con un ejercicio y sus series (peso, repeticiones, marcada, tipo).
    @discardableResult
    private func addWorkout(_ context: ModelContext, on dayText: String, key: String = "bench", name: String = "Press de banca",
                            group: String = "PECHO", sets: [(Double, Int, Bool, String)]) -> Workout {
        let workout = Workout(startedAt: day(dayText).addingTimeInterval(3600 * 18))
        workout.finishedAt = workout.startedAt.addingTimeInterval(3600)
        context.insert(workout)
        let exercise = WorkoutExercise(exerciseKey: key, name: name, group: group, type: "REPS", position: 0)
        context.insert(exercise)
        exercise.workout = workout
        for (index, values) in sets.enumerated() {
            let set = WorkoutSet(position: index, weightKg: values.0, reps: values.1, completed: values.2, kind: values.3)
            context.insert(set)
            set.exercise = exercise
        }
        return workout
    }

    // MARK: - Unidades y formato

    func testUnidad_kgYlb() {
        XCTAssertEqual(WeightUnit.fromKg(100), 100)
        XCTAssertEqual(Format.weight(80), "80 kg")
        defaults.set("lb", forKey: WeightUnit.key)
        XCTAssertEqual(WeightUnit.fromKg(100), 220.46226218, accuracy: 0.0001)
        XCTAssertEqual(WeightUnit.toKg(WeightUnit.fromKg(72.5)), 72.5, accuracy: 0.0001)
        XCTAssertEqual(Format.weight(100), "220.46 lb")
    }

    func testFormato_numeros() {
        XCTAssertEqual(Format.number(80), "80")
        XCTAssertEqual(Format.number(82.5), "82.5")
        XCTAssertEqual(Format.number(82.456), "82.46")
        XCTAssertEqual(Format.kg(80), "80")
        XCTAssertEqual(Format.duration(from: Date(timeIntervalSince1970: 0), to: Date(timeIntervalSince1970: 75 * 60)), "1 h 15 min")
    }

    func testEtiquetasDeSeries_calentamientoNoConsumeNumero() {
        XCTAssertEqual(SetKind.labels([.warmup, .normal, .drop, .approach, .normal, .failure]), ["C", "1", "2D", "A", "3", "4F"])
        XCTAssertFalse(SetKind.warmup.isWorking)
        XCTAssertTrue(SetKind.pr.isWorking)
    }

    // MARK: - Rachas

    func testRacha_diasSinRutinaNoLaRompen() {
        // 2026-12-21 es lunes. Rutina lunes, miércoles y viernes; entrenó los tres.
        let trained: Set<String> = ["2026-12-21", "2026-12-23", "2026-12-25"]
        let today = day("2026-12-26") // sábado, no programado
        XCTAssertEqual(TrainingStats.currentStreak(trained: trained, scheduledDays: [1, 3, 5], today: today), 3)
        // Sin rutina todos los días cuentan: el jueves vacío corta la racha en 1.
        XCTAssertEqual(TrainingStats.currentStreak(trained: trained, scheduledDays: [], today: today), 1)
    }

    func testRacha_hoyNoLaRompeMientrasNoTermine() {
        let trained: Set<String> = ["2026-12-24", "2026-12-25"]
        XCTAssertEqual(TrainingStats.currentStreak(trained: trained, scheduledDays: [], today: day("2026-12-26")), 2)
        XCTAssertEqual(TrainingStats.currentStreak(trained: trained, scheduledDays: [], today: day("2026-12-27")), 0)
    }

    func testMejorRacha() {
        let trained: Set<String> = ["2026-12-01", "2026-12-02", "2026-12-03", "2026-12-10", "2026-12-11"]
        XCTAssertEqual(TrainingStats.bestStreak(trained: trained, scheduledDays: [], today: day("2026-12-26")), 3)
        XCTAssertEqual(TrainingStats.bestStreak(trained: [], scheduledDays: [], today: day("2026-12-26")), 0)
    }

    // MARK: - Récords y volumen

    func testRecords_soloSeriesEfectivasMarcadas() throws {
        let context = try makeContext()
        addWorkout(context, on: "2026-12-20", sets: [(100, 5, false, "NORMAL"), (120, 3, true, "WARMUP"), (80, 8, true, "NORMAL")])
        addWorkout(context, on: "2026-12-22", sets: [(80, 10, true, "NORMAL"), (60, 15, true, "NORMAL")])
        let workouts = try context.fetch(FetchDescriptor<Workout>())

        let record = try XCTUnwrap(Records.all(workouts).first { $0.key == "bench" })
        XCTAssertEqual(record.bestKg, 80) // ni la serie sin marcar (100) ni el calentamiento (120)
        XCTAssertEqual(record.repsAtBest, 10) // mismo peso con más repeticiones
        XCTAssertEqual(record.bestReps, 15)
        XCTAssertEqual(Challenges.text(try XCTUnwrap(record.bestKgDate)), "2026-12-22")
    }

    func testVolumen_incluyeBajadasDelDropSet() throws {
        let context = try makeContext()
        let workout = addWorkout(context, on: "2026-12-20", sets: [(50, 10, true, "DROP"), (40, 10, true, "WARMUP")])
        let drop = try XCTUnwrap(workout.exercises.first?.sets.first { $0.kind == "DROP" })
        let segment = SetSegment(position: 0, weightKg: 30, reps: 8)
        context.insert(segment)
        segment.set = drop
        XCTAssertEqual(workout.volumeKg, 50 * 10 + 30 * 8) // el calentamiento no cuenta
    }

    // MARK: - Cuerpo y "Tus datos"

    func testIMCYMasas() throws {
        let context = try makeContext()
        let old = BodyEntry(day: "2026-12-01")
        old.weightKg = 90
        old.heightCm = 180
        let recent = BodyEntry(day: "2026-12-20")
        recent.weightKg = 81
        context.insert(old)
        context.insert(recent)
        let entries = [old, recent]

        // Último peso (81) con la última estatura registrada (180).
        XCTAssertEqual(try XCTUnwrap(BodyStats.bmi(entries)), 25, accuracy: 0.001)
        XCTAssertEqual(BodyStats.bmiLabel(24.9), "Normal")
        XCTAssertEqual(BodyStats.bmiLabel(25), "Sobrepeso")
        XCTAssertEqual(BodyStats.kg(percent: 20, of: 80), 16)
        XCTAssertEqual(try XCTUnwrap(BodyStats.percent(kg: 16, of: 80)), 20)
        XCTAssertNil(BodyStats.percent(kg: 16, of: 0))
    }

    func testTusDatos_completos() throws {
        let context = try makeContext()
        let entry = BodyEntry(day: "2026-12-20")
        entry.weightKg = 80
        entry.heightCm = 178
        context.insert(entry)

        defaults.set("hombre", forKey: RankProfile.sexKey)
        defaults.set(ProfileRules.currentYear - 30, forKey: RankProfile.birthYearKey)
        XCTAssertTrue(ProfileRules.isComplete(entries: [entry]))

        defaults.set("ninguno", forKey: RankProfile.sexKey) // "Prefiero no decir" no sirve para los rangos
        XCTAssertFalse(ProfileRules.isComplete(entries: [entry]))
        defaults.set("mujer", forKey: RankProfile.sexKey)
        defaults.set(ProfileRules.currentYear - 5, forKey: RankProfile.birthYearKey)
        XCTAssertFalse(ProfileRules.isComplete(entries: [entry]))
        defaults.set(ProfileRules.currentYear - 30, forKey: RankProfile.birthYearKey)
        XCTAssertFalse(ProfileRules.isComplete(entries: []))
    }

    // MARK: - Rangos

    func testRangos_cortesYEpley() {
        XCTAssertEqual(MuscleRanks.epley(100, reps: 1), 100 * (1 + 1.0 / 30), accuracy: 0.0001)
        XCTAssertEqual(MuscleRanks.epley(100, reps: 30), MuscleRanks.epley(100, reps: 12)) // tope de 12 reps
        let cutoffs = MuscleRanks.cutoffs("PECHO", female: false)
        XCTAssertEqual(MuscleRanks.rankFor(0.5, cutoffs: cutoffs), .bronce)
        XCTAssertEqual(MuscleRanks.rankFor(0.9, cutoffs: cutoffs), .oro)
        XCTAssertEqual(MuscleRanks.rankFor(5, cutoffs: cutoffs), .heroico)
        XCTAssertEqual(MuscleRanks.cutoffs("PECHO", female: true)[0], 0.6 * 0.7, accuracy: 0.0001)
        XCTAssertEqual(MuscleRanks.cutoffs("CUADRICEPS", female: true)[0], 0.8 * 0.8, accuracy: 0.0001)
    }

    func testRangos_cargaSegunEquipo() {
        func set(_ equipment: String?, kg: Double, reps: Int) -> RankSet {
            RankSet(group: "PECHO", exerciseName: "x", catalogKey: nil, equipment: equipment, weightKg: kg, reps: reps)
        }
        XCTAssertEqual(MuscleRanks.load(set("BARRA", kg: 100, reps: 5), bodyKg: 80), 100)
        XCTAssertEqual(MuscleRanks.load(set("MANCUERNA", kg: 30, reps: 5), bodyKg: 80)!, 48, accuracy: 0.0001)
        XCTAssertEqual(MuscleRanks.load(set("PESO_CORPORAL", kg: 10, reps: 10), bodyKg: 80)!, 80 * 0.65 + 10, accuracy: 0.0001)
        XCTAssertNil(MuscleRanks.load(set("BARRA", kg: 100, reps: 25), bodyKg: 80)) // más de 20 reps no cuenta
        XCTAssertNil(MuscleRanks.load(set("BARRA", kg: 0, reps: 5), bodyKg: 80))
    }

    func testRangos_guardarYLeer() {
        let rank = MuscleRank(group: "PECHO", rank: .platino, score: 1.3, exerciseName: "x", weightKg: 100, reps: 5, nextWeightKg: nil)
        let decoded = MuscleRanks.decode(MuscleRanks.encode(["PECHO": rank]))
        XCTAssertEqual(decoded, ["PECHO": Rank.platino.rawValue])
        let ups = MuscleRanks.rankUps(previous: ["PECHO": Rank.oro.rawValue], current: ["PECHO": rank])
        XCTAssertEqual(ups.map(\.group), ["PECHO"])
        XCTAssertTrue(MuscleRanks.rankUps(previous: ["PECHO": Rank.platino.rawValue], current: ["PECHO": rank]).isEmpty)
    }

    // MARK: - ZIP y respaldo

    func testZip_escribirYLeer() throws {
        var writer = ZipWriter()
        let json = Data(#"{"a":1}"#.utf8)
        let photo = Data((0..<2000).map { UInt8($0 % 251) })
        writer.add("data.json", json)
        writer.add("photos/ñ.jpg", photo)
        let zip = try ZipReader(data: writer.finish())
        XCTAssertEqual(zip.entries.map(\.name), ["data.json", "photos/ñ.jpg"])
        XCTAssertEqual(try zip.extract(XCTUnwrap(zip.entry(named: "data.json"))), json)
        XCTAssertEqual(try zip.extract(XCTUnwrap(zip.entry(named: "photos/ñ.jpg"))), photo)
        XCTAssertEqual(ZipWriter.crc32(Data("123456789".utf8)), 0xCBF43926) // valor de referencia de CRC-32
        XCTAssertThrowsError(try ZipReader(data: Data("no es zip".utf8)))
    }

    /// Exportar el respaldo y volver a importarlo en otra base deja los mismos datos.
    func testRespaldo_exportarEImportarConservaLosDatos() throws {
        let bench = try XCTUnwrap(Catalog.all.first { $0.name == "Press de banca" })
        let source = try makeContext()
        addWorkout(source, on: "2026-12-20", key: bench.key, name: bench.name, group: bench.group,
                   sets: [(60, 8, true, "NORMAL"), (70, 5, true, "PR"), (40, 10, false, "WARMUP")])
        source.insert(RoutineItem(day: 1, exerciseKey: bench.key, position: 0))
        let entry = BodyEntry(day: "2026-12-20")
        entry.weightKg = 80.5
        entry.bodyFatPercent = 18
        entry.leanMassPercent = 82
        source.insert(entry)
        source.insert(PersonalRecord(exerciseKey: bench.key, name: bench.name, weightKg: 75, reps: 3, day: "2026-12-21", note: "Gimnasio"))
        try source.save()

        let url = try BackupExport.makeZip(context: source)
        defer { try? FileManager.default.removeItem(at: url) }
        let target = try makeContext()
        let summary = try AndroidImport.run(url: url, context: target)

        XCTAssertEqual(summary.workouts, 1)
        XCTAssertEqual(summary.routineItems, 1)
        XCTAssertEqual(summary.bodyEntries, 1)
        XCTAssertEqual(summary.records, 1)

        let workout = try XCTUnwrap(target.fetch(FetchDescriptor<Workout>()).first)
        let exercise = try XCTUnwrap(workout.exercises.first)
        XCTAssertEqual(exercise.exerciseKey, bench.key)
        let sets = exercise.orderedSets.map { "\(Format.number($0.weightKg))x\($0.reps) \($0.completed) \($0.kind)" }
        XCTAssertEqual(sets, ["60x8 true NORMAL", "70x5 true PR", "40x10 false WARMUP"])
        XCTAssertEqual(workout.volumeKg, 60 * 8 + 70 * 5)

        let body = try XCTUnwrap(target.fetch(FetchDescriptor<BodyEntry>()).first)
        XCTAssertEqual(body.day, "2026-12-20")
        XCTAssertEqual(body.weightKg, 80.5)
        XCTAssertEqual(body.bodyFatPercent, 18)
        XCTAssertEqual(body.leanMassPercent, 82)

        let record = try XCTUnwrap(target.fetch(FetchDescriptor<PersonalRecord>()).first)
        XCTAssertEqual(record.weightKg, 75)
        XCTAssertEqual(record.reps, 3)
        XCTAssertEqual(record.day, "2026-12-21")
        XCTAssertEqual(record.note, "Gimnasio")
    }
}
