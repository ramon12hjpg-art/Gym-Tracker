import SwiftUI
import SwiftData

/// Racha actual y mejor racha, con acceso a récords y al calendario. Va en Inicio.
struct StreakSection: View {
    let finished: [Workout]
    let routine: [RoutineItem]

    var body: some View {
        let trained = TrainingStats.trainedDays(finished)
        let scheduled = Set(routine.map(\.day))
        let current = TrainingStats.currentStreak(trained: trained, scheduledDays: scheduled)
        let best = TrainingStats.bestStreak(trained: trained, scheduledDays: scheduled)
        VStack(alignment: .leading, spacing: 12) {
            SectionLabel("Constancia")
            HStack(spacing: 32) {
                VStack(alignment: .leading, spacing: 0) {
                    Text("\(current)").font(.statNumber).foregroundStyle(current > 0 ? Palette.green : .primary)
                    Text(current == 1 ? "día de racha" : "días de racha").font(.subheadline).foregroundStyle(Palette.muted)
                }
                VStack(alignment: .leading, spacing: 0) {
                    Text("\(best)").font(.statNumber)
                    Text("mejor racha").font(.subheadline).foregroundStyle(Palette.muted)
                }
            }
            .accessibilityElement(children: .combine)
            Text(scheduled.isEmpty
                 ? "Sin rutina, cada día sin entrenar corta la racha."
                 : "Los días de descanso de tu rutina no cortan la racha.")
                .font(.footnote).foregroundStyle(Palette.muted)
            HStack {
                NavigationLink { RecordsView() } label: {
                    Label("Récords", systemImage: "trophy").frame(maxWidth: .infinity, minHeight: 36)
                }
                .buttonStyle(.bordered)
                NavigationLink { ActivityView() } label: {
                    Label("Actividad", systemImage: "calendar").frame(maxWidth: .infinity, minHeight: 36)
                }
                .buttonStyle(.bordered)
            }
        }
    }
}

/// Mejor marca de cada ejercicio.
struct RecordsView: View {
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }, sort: \Workout.startedAt, order: .reverse)
    private var workouts: [Workout]
    @Query(sort: \PersonalRecord.day, order: .reverse) private var saved: [PersonalRecord]
    @State private var search = ""
    @State private var creating = false
    @State private var editing: PersonalRecord?

    private func matches(_ name: String) -> Bool {
        search.isEmpty || name.range(of: search, options: [.caseInsensitive, .diacriticInsensitive]) != nil
    }

    var body: some View {
        let records = Records.all(workouts).filter { matches($0.name) }
        List {
            SavedRecordsSection(records: saved.filter { matches($0.name) }) { editing = $0 }
            Section {
            if workouts.isEmpty {
                Text("Tus récords aparecerán cuando termines entrenamientos.").foregroundStyle(Palette.muted)
            }
            ForEach(records) { record in
                NavigationLink {
                    ExerciseProgressView(key: record.key, name: record.name, isTime: record.isTime)
                } label: {
                HStack(spacing: 12) {
                    ExerciseThumb(key: record.key, size: 40)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(record.name).font(.subheadline.weight(.semibold))
                        Text(MuscleGroups.displayName(record.group)).font(.caption).foregroundStyle(Palette.muted)
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 2) {
                        Text(main(record)).font(.headline.monospacedDigit())
                        if let date = record.bestKg > 0 ? record.bestKgDate : record.bestRepsDate {
                            Text(Self.date.string(from: date)).font(.caption).foregroundStyle(Palette.muted)
                        }
                    }
                }
                }
            }
            } header: {
                SectionLabel("Del historial")
            }
        }
        .listStyle(.plain)
        .searchable(text: $search, prompt: "Buscar ejercicio")
        .navigationTitle("Récords")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                Button { creating = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("Nuevo récord")
            }
        }
        .sheet(isPresented: $creating) { NavigationStack { PersonalRecordForm(record: nil) } }
        .sheet(item: $editing) { record in NavigationStack { PersonalRecordForm(record: record) } }
    }

    private func main(_ record: ExerciseRecord) -> String {
        if record.isTime { return "\(record.bestReps) s" }
        if record.bestKg > 0 { return "\(Format.weight(record.bestKg)) × \(record.repsAtBest)" }
        return "\(record.bestReps) reps"
    }

    static let date: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "es_MX")
        f.dateFormat = "d MMM yyyy"
        return f
    }()
}

/// Calendario anual de actividad: un cuadro por día, más verde con más series.
struct ActivityView: View {
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }, sort: \Workout.startedAt, order: .reverse)
    private var workouts: [Workout]
    @State private var year = Calendar(identifier: .gregorian).component(.year, from: .now)
    @State private var selected: String?

    var body: some View {
        let sets = TrainingStats.setsPerDay(workouts)
        let levels = TrainingStats.levels(setsPerDay: sets)
        let weeks = TrainingStats.weeksOfYear(year)
        let daysThisYear = sets.keys.filter { $0.hasPrefix("\(year)-") }.count
        List {
            Section {
                HStack {
                    Button { year -= 1; selected = nil } label: { Image(systemName: "chevron.left").frame(width: 44, height: 44) }
                        .accessibilityLabel("Año anterior")
                    Spacer()
                    Text(String(year)).font(.headline)
                    Spacer()
                    Button { year += 1; selected = nil } label: { Image(systemName: "chevron.right").frame(width: 44, height: 44) }
                        .accessibilityLabel("Año siguiente")
                        .disabled(year >= Calendar(identifier: .gregorian).component(.year, from: .now))
                }
                .buttonStyle(.borderless)
                Text(daysThisYear == 1 ? "1 día entrenado" : "\(daysThisYear) días entrenados")
                    .foregroundStyle(Palette.muted)
                ScrollViewReader { proxy in
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 3) {
                            ForEach(Array(weeks.enumerated()), id: \.offset) { index, week in
                                VStack(spacing: 3) {
                                    ForEach(0..<7, id: \.self) { i in
                                        cell(week[i], levels: levels)
                                    }
                                }
                                .id(index)
                            }
                        }
                        .padding(.vertical, 4)
                    }
                    .onAppear { proxy.scrollTo(currentWeekIndex(weeks), anchor: .center) }
                }
                legend
            }
            if let selected {
                Section {
                    let dayWorkouts = workouts.filter { Challenges.text($0.startedAt) == selected }
                    if dayWorkouts.isEmpty {
                        Text("Sin entrenamientos ese día.").foregroundStyle(Palette.muted)
                    }
                    ForEach(dayWorkouts) { workout in
                        NavigationLink { WorkoutDetailView(workout: workout) } label: { WorkoutRow(workout: workout) }
                    }
                } header: {
                    SectionLabel(Challenges.day(selected).map { Format.longDate.string(from: $0) } ?? selected)
                }
            }
        }
        .navigationTitle("Actividad")
        .navigationBarTitleDisplayMode(.inline)
    }

    @ViewBuilder
    private func cell(_ date: Date?, levels: [String: Int]) -> some View {
        if let date {
            let key = Challenges.text(date)
            let level = levels[key] ?? 0
            RoundedRectangle(cornerRadius: 2)
                .fill(level == 0 ? Palette.surfaceHighest : Palette.green.opacity(0.25 + 0.1875 * Double(level - 1) + 0.0001))
                .overlay(RoundedRectangle(cornerRadius: 2).stroke(selected == key ? Color.primary : .clear, lineWidth: 1.5))
                .frame(width: 14, height: 14)
                .onTapGesture { selected = key }
                .accessibilityLabel("\(Format.longDate.string(from: date)), \(level == 0 ? "sin entrenar" : "entrenaste")")
                .accessibilityAddTraits(.isButton)
        } else {
            Color.clear.frame(width: 14, height: 14)
        }
    }

    private var legend: some View {
        HStack(spacing: 4) {
            Text("Menos").font(.caption2).foregroundStyle(Palette.muted)
            ForEach(0...4, id: \.self) { level in
                RoundedRectangle(cornerRadius: 2)
                    .fill(level == 0 ? Palette.surfaceHighest : Palette.green.opacity(0.25 + 0.1875 * Double(level - 1)))
                    .frame(width: 12, height: 12)
            }
            Text("Más").font(.caption2).foregroundStyle(Palette.muted)
        }
        .accessibilityHidden(true)
    }

    private func currentWeekIndex(_ weeks: [[Date?]]) -> Int {
        let today = Challenges.text(.now)
        return weeks.firstIndex { $0.contains { $0.map(Challenges.text) == today } } ?? max(0, weeks.count - 1)
    }
}
