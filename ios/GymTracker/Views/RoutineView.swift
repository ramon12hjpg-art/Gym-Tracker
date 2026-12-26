import SwiftUI
import SwiftData

struct RoutineView: View {
    @Query(sort: \RoutineItem.position) private var routine: [RoutineItem]

    var body: some View {
        NavigationStack {
            List(1...7, id: \.self) { day in
                let items = routine.filter { $0.day == day }
                NavigationLink { DayRoutineView(day: day) } label: {
                    VStack(alignment: .leading, spacing: 2) {
                        HStack {
                            Text(WeekDays.name(day)).font(.headline)
                            if day == WeekDays.today() {
                                Text("Hoy").font(.caption.bold()).foregroundStyle(Palette.green)
                            }
                        }
                        Text(items.isEmpty ? "Descanso" : summary(items)).font(.subheadline).foregroundStyle(Palette.muted)
                    }
                    .padding(.vertical, 4)
                }
            }
            .listStyle(.plain)
            .navigationTitle("Rutina")
        }
    }

    private func summary(_ items: [RoutineItem]) -> String {
        var groups: [String] = []
        for item in items {
            if let group = Catalog.byKey[item.exerciseKey]?.group, !groups.contains(group) { groups.append(group) }
        }
        return "\(items.count) ejercicios · " + groups.map { MuscleGroups.displayName($0) }.joined(separator: ", ")
    }
}

struct DayRoutineView: View {
    let day: Int
    @Environment(\.modelContext) private var context
    @Query(sort: \RoutineItem.position) private var all: [RoutineItem]
    @State private var picking = false

    private var items: [RoutineItem] { all.filter { $0.day == day } }

    var body: some View {
        Group {
            if items.isEmpty {
                ContentUnavailableView {
                    Label("Día de descanso", systemImage: "bed.double")
                } description: {
                    Text("Agrega ejercicios para entrenar este día.")
                } actions: {
                    Button("Agregar ejercicio") { picking = true }.buttonStyle(.borderedProminent)
                }
            } else {
                List {
                    ForEach(items) { item in RoutineRow(item: item) }
                        .onDelete { offsets in
                            let current = items
                            for index in offsets { context.delete(current[index]) }
                            WorkoutActions.save(context)
                        }
                        .onMove { source, destination in
                            var current = items
                            current.move(fromOffsets: source, toOffset: destination)
                            for (index, item) in current.enumerated() { item.position = index }
                            WorkoutActions.save(context)
                        }
                }
            }
        }
        .navigationTitle(WeekDays.name(day))
        .toolbar {
            ToolbarItem(placement: .topBarLeading) { EditButton() }
            ToolbarItem(placement: .topBarTrailing) {
                Button { picking = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("Agregar ejercicio")
            }
        }
        .sheet(isPresented: $picking) {
            CatalogPicker { exercise in
                let item = RoutineItem(day: day, exerciseKey: exercise.key, position: (items.map(\.position).max() ?? -1) + 1)
                context.insert(item)
                WorkoutActions.save(context)
            }
        }
    }
}

private struct RoutineRow: View {
    @Environment(\.modelContext) private var context
    @Bindable var item: RoutineItem

    var body: some View {
        let exercise = Catalog.byKey[item.exerciseKey]
        HStack(spacing: 12) {
            ExerciseThumb(key: item.exerciseKey)
            VStack(alignment: .leading, spacing: 2) {
                Text(exercise?.name ?? item.exerciseKey.replacingOccurrences(of: "custom:", with: "")).font(.headline)
                Text(exercise?.groupName ?? "").font(.subheadline).foregroundStyle(Palette.muted)
            }
            Spacer()
            Stepper("\(item.targetSets) series", value: $item.targetSets, in: 1...10)
                .fixedSize()
                .onChange(of: item.targetSets) { _, _ in WorkoutActions.save(context) }
        }
    }
}
