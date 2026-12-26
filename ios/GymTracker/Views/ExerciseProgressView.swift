import SwiftUI
import SwiftData
import Charts

/// Resumen de un ejercicio en un entrenamiento (como `ExerciseSession` de Android).
struct ExerciseSession: Identifiable {
    let workout: Workout
    let date: Date
    let bestWeightKg: Double
    let bestReps: Int
    let oneRepMaxKg: Double
    let volumeKg: Double
    let maxReps: Int
    let totalReps: Int
    let workingSets: Int
    var id: PersistentIdentifier { workout.persistentModelID }
}

enum ProgressMetric: String, CaseIterable, Identifiable {
    case maxWeight, oneRepMax, volume, maxReps, totalReps, bestTime
    var id: String { rawValue }

    var label: String {
        switch self {
        case .maxWeight: return "Peso máximo"
        case .oneRepMax: return "1RM estimado"
        case .volume: return "Volumen"
        case .maxReps: return "Más repeticiones"
        case .totalReps: return "Repeticiones totales"
        case .bestTime: return "Mejor tiempo"
        }
    }
    var shortLabel: String {
        switch self {
        case .maxWeight: return "Peso"
        case .oneRepMax: return "1RM"
        case .volume: return "Volumen"
        case .maxReps: return "Máx."
        case .totalReps: return "Total"
        case .bestTime: return "Tiempo"
        }
    }
    var unit: String {
        switch self {
        case .maxWeight, .oneRepMax, .volume: return WeightUnit.label
        case .maxReps, .totalReps: return "reps"
        case .bestTime: return "s"
        }
    }

    var isWeight: Bool { self == .maxWeight || self == .oneRepMax || self == .volume }

    /// Valor en la unidad elegida (los pesos se guardan en kg).
    func shown(_ session: ExerciseSession) -> Double {
        isWeight ? WeightUnit.fromKg(value(session)) : value(session)
    }

    func value(_ session: ExerciseSession) -> Double {
        switch self {
        case .maxWeight: return session.bestWeightKg
        case .oneRepMax: return session.oneRepMaxKg
        case .volume: return session.volumeKg
        case .maxReps, .bestTime: return Double(session.maxReps)
        case .totalReps: return Double(session.totalReps)
        }
    }
}

enum ExerciseProgress {
    /// 1RM estimado con la fórmula de Epley. Con 1 repetición es el mismo peso.
    static func epley(_ weightKg: Double, _ reps: Int) -> Double {
        if weightKg <= 0 || reps <= 0 { return 0 }
        return reps == 1 ? weightKg : weightKg * (1 + Double(reps) / 30)
    }

    /// Una sesión por entrenamiento terminado, la más antigua primero. Solo series efectivas marcadas.
    static func sessions(key: String, in workouts: [Workout]) -> [ExerciseSession] {
        var result: [ExerciseSession] = []
        for workout in workouts where workout.finishedAt != nil {
            let entries = workout.exercises.filter { $0.exerciseKey == key }
            guard let first = entries.first else { continue }
            let isTime = first.isTime
            var sets: [(kg: Double, reps: Int)] = []
            for entry in entries {
                for set in entry.sets where set.counts {
                    let amount = isTime ? set.seconds : set.reps
                    if amount > 0 { sets.append((isTime ? 0 : set.weightKg, amount)) }
                }
            }
            guard !sets.isEmpty else { continue }
            var best = sets[0]
            var oneRepMax = 0.0
            var volume = 0.0
            var maxReps = 0
            var totalReps = 0
            for set in sets {
                if set.kg > best.kg || (set.kg == best.kg && set.reps > best.reps) { best = set }
                oneRepMax = max(oneRepMax, epley(set.kg, set.reps))
                volume += set.kg * Double(set.reps)
                maxReps = max(maxReps, set.reps)
                totalReps += set.reps
            }
            result.append(ExerciseSession(workout: workout, date: workout.startedAt, bestWeightKg: best.kg, bestReps: best.reps,
                                          oneRepMaxKg: oneRepMax, volumeKg: volume, maxReps: maxReps,
                                          totalReps: totalReps, workingSets: sets.count))
        }
        return result.sorted { $0.date < $1.date }
    }

    /// Métricas que tienen sentido: por tiempo, sin peso o con peso.
    static func metrics(isTime: Bool, sessions: [ExerciseSession]) -> [ProgressMetric] {
        if isTime { return [.bestTime] }
        if sessions.contains(where: { $0.bestWeightKg > 0 }) { return [.maxWeight, .oneRepMax, .volume] }
        return [.maxReps, .totalReps]
    }
}

private struct ProgressPoint: Identifiable {
    let id: Int
    let date: Date
    let value: Double
}

/// Gráfica de progreso de un ejercicio con su mejor marca, la última vez y el cambio desde el inicio.
struct ExerciseProgressView: View {
    let key: String
    let name: String
    let isTime: Bool
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }, sort: \Workout.startedAt)
    private var workouts: [Workout]
    @State private var metric: ProgressMetric?

    var body: some View {
        let sessions = ExerciseProgress.sessions(key: key, in: workouts)
        let metrics = ExerciseProgress.metrics(isTime: isTime, sessions: sessions)
        let current = metric.flatMap { metrics.contains($0) ? $0 : nil } ?? metrics[0]
        List {
            if sessions.isEmpty {
                Text("Aún no hay series de este ejercicio en entrenamientos terminados.").foregroundStyle(Palette.muted)
            } else {
                Section {
                    if metrics.count > 1 {
                        Picker("Métrica", selection: Binding(get: { current }, set: { metric = $0 })) {
                            ForEach(metrics) { Text($0.shortLabel).tag($0) }
                        }
                        .pickerStyle(.segmented)
                    }
                    chart(sessions, current)
                    summary(sessions, current)
                } header: {
                    SectionLabel(current.label)
                }
                Section {
                    ForEach(sessions.reversed()) { session in
                        NavigationLink { WorkoutDetailView(workout: session.workout) } label: {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(Format.longDate.string(from: session.date).capitalized).font(.subheadline)
                                    Text("\(session.workingSets) series").font(.caption).foregroundStyle(Palette.muted)
                                }
                                Spacer()
                                Text(best(session)).font(.subheadline.monospacedDigit())
                            }
                        }
                    }
                } header: {
                    SectionLabel("Sesiones")
                }
            }
        }
        .navigationTitle(name)
        .navigationBarTitleDisplayMode(.inline)
    }

    @ViewBuilder private func chart(_ sessions: [ExerciseSession], _ metric: ProgressMetric) -> some View {
        let points = sessions.enumerated().map { ProgressPoint(id: $0.offset, date: $0.element.date, value: metric.shown($0.element)) }
        if points.count < 2 {
            Text("Con dos sesiones o más verás la gráfica.").font(.footnote).foregroundStyle(Palette.muted)
        } else {
            Chart(points) { point in
                LineMark(x: .value("Fecha", point.date), y: .value(metric.label, point.value))
                    .foregroundStyle(Palette.green)
                PointMark(x: .value("Fecha", point.date), y: .value(metric.label, point.value))
                    .foregroundStyle(Palette.green)
                    .symbolSize(24)
            }
            .chartYScale(domain: .automatic(includesZero: false))
            .frame(height: 200)
            .accessibilityLabel("Gráfica de \(metric.label.lowercased()): de \(value(points.first!.value, metric)) a \(value(points.last!.value, metric))")
        }
    }

    private func summary(_ sessions: [ExerciseSession], _ metric: ProgressMetric) -> some View {
        let values = sessions.map(metric.shown)
        let bestValue = values.max() ?? 0
        let change = (values.last ?? 0) - (values.first ?? 0)
        return HStack {
            stat(value(bestValue, metric), "Mejor marca")
            stat(value(values.last ?? 0, metric), "Última vez")
            stat((change > 0 ? "+" : "") + value(change, metric), "Desde el inicio")
        }
    }

    private func stat(_ text: String, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text(text).font(.headline.monospacedDigit()).lineLimit(1).minimumScaleFactor(0.7)
            Text(label).font(.caption).foregroundStyle(Palette.muted)
        }
        .frame(maxWidth: .infinity)
    }

    private func value(_ number: Double, _ metric: ProgressMetric) -> String {
        "\(Format.number(number)) \(metric.unit)"
    }

    private func best(_ session: ExerciseSession) -> String {
        if isTime { return "\(session.maxReps) s" }
        return session.bestWeightKg > 0 ? "\(Format.weight(session.bestWeightKg)) × \(session.bestReps)" : "\(session.maxReps) reps"
    }
}
