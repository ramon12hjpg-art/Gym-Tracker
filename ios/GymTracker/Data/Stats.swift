import Foundation
import SwiftData

/// Racha y calendario de actividad, con las mismas reglas que `TrainingStats` y `ActivityCalendar` de Android.
enum TrainingStats {
    private static var calendar: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.firstWeekday = 2
        return c
    }

    /// 1 = lunes … 7 = domingo.
    static func weekday(_ date: Date) -> Int { WeekDays.today(date) }

    /// Días (texto "yyyy-MM-dd") con algún entrenamiento terminado.
    static func trainedDays(_ workouts: [Workout]) -> Set<String> {
        Set(workouts.filter { $0.finishedAt != nil }.map { Challenges.text($0.startedAt) })
    }

    /// Racha de días entrenados. Los días sin rutina no la rompen, y hoy tampoco mientras no termine.
    /// Sin rutina, todos los días cuentan como programados.
    static func currentStreak(trained: Set<String>, scheduledDays: Set<Int>, today: Date = .now) -> Int {
        guard let earliestText = trained.min(), let earliest = Challenges.day(earliestText) else { return 0 }
        let todayStart = calendar.startOfDay(for: today)
        var streak = 0
        var date = todayStart
        while date >= earliest {
            let text = Challenges.text(date)
            if trained.contains(text) {
                streak += 1
            } else if date != todayStart && (scheduledDays.isEmpty || scheduledDays.contains(weekday(date))) {
                return streak
            }
            date = calendar.date(byAdding: .day, value: -1, to: date)!
        }
        return streak
    }

    /// Mejor racha histórica con las mismas reglas.
    static func bestStreak(trained: Set<String>, scheduledDays: Set<Int>, today: Date = .now) -> Int {
        guard let earliestText = trained.min(), var date = Challenges.day(earliestText) else { return 0 }
        let todayStart = calendar.startOfDay(for: today)
        var best = 0
        var current = 0
        while date <= todayStart {
            if trained.contains(Challenges.text(date)) {
                current += 1
                best = max(best, current)
            } else if date != todayStart && (scheduledDays.isEmpty || scheduledDays.contains(weekday(date))) {
                current = 0
            }
            date = calendar.date(byAdding: .day, value: 1, to: date)!
        }
        return best
    }

    /// Nivel de cada día (1…4) según sus series completadas, por cuartiles; con pocos días, umbrales fijos.
    static func levels(setsPerDay: [String: Int]) -> [String: Int] {
        let values = setsPerDay.values.filter { $0 > 0 }.sorted()
        guard !values.isEmpty else { return [:] }
        func quantile(_ q: Double) -> Int { values[Int(Double(values.count - 1) * q)] }
        let thresholds = values.count < 8 ? [8, 15, 22] : [quantile(0.25), quantile(0.5), quantile(0.75)]
        return setsPerDay.filter { $0.value > 0 }.mapValues { sets in
            sets <= thresholds[0] ? 1 : sets <= thresholds[1] ? 2 : sets <= thresholds[2] ? 3 : 4
        }
    }

    static func setsPerDay(_ workouts: [Workout]) -> [String: Int] {
        var result: [String: Int] = [:]
        for workout in workouts where workout.finishedAt != nil {
            result[Challenges.text(workout.startedAt), default: 0] += workout.exercises.flatMap(\.sets).filter(\.completed).count
        }
        return result
    }

    /// Semanas (columnas, de lunes a domingo) que cubren el año; los días fuera del año son nil.
    static func weeksOfYear(_ year: Int) -> [[Date?]] {
        let cal = calendar
        guard let first = cal.date(from: DateComponents(year: year, month: 1, day: 1)),
              let last = cal.date(from: DateComponents(year: year, month: 12, day: 31)) else { return [] }
        let offset = weekday(first) - 1
        var start = cal.date(byAdding: .day, value: -offset, to: first)!
        var weeks: [[Date?]] = []
        while start <= last {
            weeks.append((0..<7).map { i in
                let day = cal.date(byAdding: .day, value: i, to: start)!
                return cal.component(.year, from: day) == year ? day : nil
            })
            start = cal.date(byAdding: .day, value: 7, to: start)!
        }
        return weeks
    }
}

/// Mejor marca de un ejercicio en el historial.
struct ExerciseRecord: Identifiable {
    let key: String
    let name: String
    let group: String
    let isTime: Bool
    /// Mayor peso levantado (kg) y sus repeticiones; 0 si nunca se usó peso.
    var bestKg: Double = 0
    var repsAtBest: Int = 0
    var bestKgDate: Date?
    /// Más repeticiones en una serie (o más segundos si es por tiempo).
    var bestReps: Int = 0
    var bestRepsDate: Date?
    var id: String { key }
}

enum Records {
    /// Récords de cada ejercicio con series completadas en entrenamientos terminados.
    static func all(_ workouts: [Workout]) -> [ExerciseRecord] {
        var records: [String: ExerciseRecord] = [:]
        for workout in workouts where workout.finishedAt != nil {
            for exercise in workout.exercises {
                var record = records[exercise.exerciseKey]
                    ?? ExerciseRecord(key: exercise.exerciseKey, name: exercise.name, group: exercise.group, isTime: exercise.isTime)
                for set in exercise.sets where set.completed {
                    let amount = exercise.isTime ? set.seconds : set.reps
                    if !exercise.isTime && set.reps > 0 &&
                        (set.weightKg > record.bestKg || (set.weightKg == record.bestKg && set.weightKg > 0 && set.reps > record.repsAtBest)) {
                        record.bestKg = set.weightKg
                        record.repsAtBest = set.reps
                        record.bestKgDate = workout.startedAt
                    }
                    if amount > record.bestReps {
                        record.bestReps = amount
                        record.bestRepsDate = workout.startedAt
                    }
                }
                records[exercise.exerciseKey] = record
            }
        }
        return records.values
            .filter { $0.bestKg > 0 || $0.bestReps > 0 }
            .sorted { $0.name.localizedCompare($1.name) == .orderedAscending }
    }

    /// Mayor peso con repeticiones de un ejercicio en otros entrenamientos terminados (0 si no hay).
    static func previousBestKg(key: String, excluding workout: Workout, in workouts: [Workout]) -> Double {
        workouts.filter { $0.finishedAt != nil && $0.persistentModelID != workout.persistentModelID }
            .flatMap(\.exercises).filter { $0.exerciseKey == key }
            .flatMap(\.sets).filter { $0.completed && $0.reps > 0 }
            .map(\.weightKg).max() ?? 0
    }
}
