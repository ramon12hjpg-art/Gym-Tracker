import SwiftUI
import SwiftData

struct HomeView: View {
    @Environment(\.modelContext) private var context
    @Query(filter: #Predicate<Workout> { $0.finishedAt == nil }, sort: \Workout.startedAt, order: .reverse)
    private var active: [Workout]
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }, sort: \Workout.startedAt, order: .reverse)
    private var finished: [Workout]
    @Query(sort: \RoutineItem.position) private var routine: [RoutineItem]
    @State private var open: Workout?
    @Query private var bodyEntries: [BodyEntry]
    @State private var rankUps: [MuscleRank] = []
    @State private var showRanks = false

    private var todayItems: [RoutineItem] { routine.filter { $0.day == WeekDays.today() } }

    private var todayGroups: String {
        var seen: [String] = []
        for item in todayItems {
            if let group = Catalog.find(item.exerciseKey)?.group, !seen.contains(group) { seen.append(group) }
        }
        return seen.map { MuscleGroups.displayName($0) }.joined(separator: " · ")
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 28) {
                    HStack(alignment: .top) {
                        VStack(alignment: .leading, spacing: 4) {
                            SectionLabel(Format.longDate.string(from: .now))
                            Text("Gym Tracker").font(.largeTitle.bold().width(.condensed))
                        }
                        Spacer()
                        NavigationLink { SettingsView() } label: {
                            Image(systemName: "gearshape.fill").font(.title2).foregroundStyle(Palette.muted)
                                .frame(width: 44, height: 44)
                        }
                        .accessibilityLabel("Ajustes")
                    }
                    todaySection
                    Divider()
                    WeekStrip(workouts: finished)
                    Divider()
                    StreakSection(finished: finished, routine: routine)
                    Divider()
                    BodySummarySection()
                    if let last = finished.first {
                        Divider()
                        VStack(alignment: .leading, spacing: 10) {
                            SectionLabel("Último entrenamiento")
                            NavigationLink { WorkoutDetailView(workout: last) } label: { WorkoutRow(workout: last) }
                                .buttonStyle(.plain)
                        }
                    }
                }
                .padding(20)
            }
            .background(Palette.background)
            .toolbar(.hidden, for: .navigationBar)
            .fullScreenCover(item: $open) { workout in ActiveWorkoutView(workout: workout) }
            // Al terminar un entrenamiento (o al abrir la app) revisa si subiste de rango.
            .task(id: "\(finished.count)-\(open == nil)") {
                guard open == nil else { return }
                await WorkoutReminder.reschedule(context: context)
                try? await Task.sleep(for: .milliseconds(600))
                let ups = MuscleRanks.checkRankUps(workouts: finished, entries: bodyEntries)
                if !ups.isEmpty { rankUps = ups }
            }
            .alert(rankUps.count == 1 ? "Subiste de rango" : "Subiste de rango en \(rankUps.count) músculos",
                   isPresented: Binding(get: { !rankUps.isEmpty }, set: { if !$0 { rankUps = [] } })) {
                Button("Ver rangos") {
                    rankUps = []
                    showRanks = true
                }
                Button("Cerrar", role: .cancel) { rankUps = [] }
            } message: {
                Text(rankUps.map { "\(MuscleGroups.displayName($0.group)): \($0.rank.label)" }.joined(separator: "\n"))
            }
            .navigationDestination(isPresented: $showRanks) { RanksView() }
        }
    }

    @ViewBuilder private var todaySection: some View {
        VStack(alignment: .leading, spacing: 10) {
            SectionLabel("Hoy")
            if let current = active.first {
                Text("Entrenamiento en curso").font(.title.bold().width(.condensed))
                TimelineView(.periodic(from: .now, by: 30)) { timeline in
                    Text("Llevas \(Format.duration(from: current.startedAt, to: timeline.date))")
                        .foregroundStyle(Palette.muted)
                }
                PrimaryButton(title: "Continuar entrenamiento", systemImage: "play.fill") { open = current }
            } else if todayItems.isEmpty {
                Text("Sin rutina para hoy").font(.title.bold().width(.condensed))
                Text("Asigna ejercicios en Rutina o haz un entrenamiento libre.").foregroundStyle(Palette.muted)
                PrimaryButton(title: "Entrenamiento libre", systemImage: "play.fill") {
                    open = WorkoutActions.start(context: context, routine: [])
                }
            } else {
                Text(todayGroups).font(.title.bold().width(.condensed))
                Text("\(todayItems.count) ejercicios").foregroundStyle(Palette.muted)
                PrimaryButton(title: "Iniciar entrenamiento", systemImage: "play.fill") {
                    open = WorkoutActions.start(context: context, routine: todayItems)
                }
            }
        }
    }
}

/// Semana actual (L a D): verde si entrenaste ese día.
struct WeekStrip: View {
    let workouts: [Workout]

    var body: some View {
        var calendar = Calendar(identifier: .gregorian)
        calendar.firstWeekday = 2
        let start = calendar.dateInterval(of: .weekOfYear, for: .now)?.start ?? .now
        let days = (0..<7).compactMap { calendar.date(byAdding: .day, value: $0, to: start) }
        let trained = Set(workouts.map { calendar.startOfDay(for: $0.startedAt) })
        let today = calendar.startOfDay(for: .now)
        let letters = ["L", "M", "M", "J", "V", "S", "D"]
        return VStack(alignment: .leading, spacing: 12) {
            SectionLabel("Esta semana: \(days.filter { trained.contains($0) }.count) días")
            HStack {
                ForEach(0..<7, id: \.self) { index in
                    let day = days[index]
                    let done = trained.contains(day)
                    VStack(spacing: 6) {
                        Text(letters[index]).font(.caption.weight(.semibold))
                            .foregroundStyle(day == today ? Color.primary : Palette.muted)
                        ZStack {
                            Circle().fill(done ? Palette.green : Color.clear)
                            Circle().stroke(done ? Palette.green : (day == today ? Palette.green : Palette.surfaceHighest), lineWidth: 2)
                            if done { Image(systemName: "checkmark").font(.caption.bold()).foregroundStyle(.black) }
                        }
                        .frame(width: 36, height: 36)
                    }
                    .frame(maxWidth: .infinity)
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel("\(WeekDays.name(index + 1)): \(done ? "entrenaste" : "sin entrenar")")
                }
            }
        }
    }
}
