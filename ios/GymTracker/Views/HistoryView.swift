import SwiftUI
import SwiftData

struct HistoryView: View {
    @Environment(\.modelContext) private var context
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }, sort: \Workout.startedAt, order: .reverse)
    private var workouts: [Workout]
    @State private var pendingDelete: Workout?

    var body: some View {
        NavigationStack {
            Group {
                if workouts.isEmpty {
                    ContentUnavailableView(
                        "Sin entrenamientos",
                        systemImage: "clock.arrow.circlepath",
                        description: Text("Cuando termines un entrenamiento aparecerá aquí.")
                    )
                } else {
                    List {
                        ForEach(workouts) { workout in
                            NavigationLink { WorkoutDetailView(workout: workout) } label: { WorkoutRow(workout: workout) }
                                .swipeActions {
                                    Button("Eliminar", role: .destructive) { pendingDelete = workout }
                                }
                        }
                    }
                    .listStyle(.plain)
                }
            }
            .navigationTitle("Historial")
            .confirmationDialog(
                "¿Eliminar este entrenamiento?",
                isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }),
                titleVisibility: .visible
            ) {
                Button("Eliminar", role: .destructive) {
                    if let workout = pendingDelete { WorkoutActions.delete(workout, context: context) }
                    pendingDelete = nil
                }
            } message: {
                Text("Se borran sus series. No se puede deshacer.")
            }
        }
    }
}

struct WorkoutRow: View {
    let workout: Workout

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(workout.groupsSummary.isEmpty ? "Entrenamiento" : workout.groupsSummary).font(.headline)
            Text([
                Format.longDate.string(from: workout.startedAt).capitalized,
                "\(workout.exercises.count) ejercicios",
                Format.duration(from: workout.startedAt, to: workout.finishedAt ?? .now),
            ].joined(separator: " · "))
                .font(.subheadline).foregroundStyle(Palette.muted)
            HStack(alignment: .firstTextBaseline, spacing: 4) {
                Text(Format.kg(workout.volumeKg)).font(.title2.bold().width(.condensed).monospacedDigit())
                Text("kg de volumen").font(.subheadline).foregroundStyle(Palette.muted)
            }
        }
        .padding(.vertical, 4)
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
    }
}

struct WorkoutDetailView: View {
    let workout: Workout

    var body: some View {
        List {
            Section {
                HStack(spacing: 24) {
                    stat(Format.duration(from: workout.startedAt, to: workout.finishedAt ?? .now), "Duración")
                    stat("\(workout.exercises.flatMap(\.sets).filter(\.completed).count)", "Series")
                    stat("\(Format.kg(workout.volumeKg)) kg", "Volumen")
                }
            }
            ForEach(workout.orderedExercises) { exercise in
                Section {
                    ForEach(Array(exercise.orderedSets.filter(\.completed).enumerated()), id: \.element.id) { index, set in
                        HStack {
                            Text("\(index + 1)").foregroundStyle(Palette.muted).frame(width: 28, alignment: .leading)
                            Text(Format.set(set, isTime: exercise.isTime)).monospacedDigit()
                        }
                    }
                } header: {
                    HStack(spacing: 12) {
                        ExerciseThumb(key: exercise.exerciseKey, size: 40)
                        VStack(alignment: .leading) {
                            Text(exercise.name).font(.headline).foregroundStyle(.primary).textCase(nil)
                            Text(MuscleGroups.displayName(exercise.group)).font(.caption).textCase(nil)
                        }
                    }
                }
            }
        }
        .navigationTitle(Format.longDate.string(from: workout.startedAt).capitalized)
        .navigationBarTitleDisplayMode(.inline)
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value).font(.headline.monospacedDigit())
            Text(label).font(.caption).foregroundStyle(Palette.muted)
        }
    }
}
