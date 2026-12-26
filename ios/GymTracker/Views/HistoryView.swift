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
    @State private var account = AccountStore.shared

    var body: some View {
        List {
            Section {
                HStack(spacing: 24) {
                    stat(Format.duration(from: workout.startedAt, to: workout.finishedAt ?? .now), "Duración")
                    stat("\(workout.exercises.flatMap(\.sets).filter(\.counts).count)", "Series")
                    stat("\(Format.weight(workout.volumeKg))", "Volumen")
                }
            }
            if account.session != nil && workout.finishedAt != nil {
                ShareWorkoutSection(workout: workout)
            }
            ForEach(workout.orderedExercises) { exercise in
                Section {
                    let done = exercise.orderedSets.filter(\.completed)
                    let labels = SetKind.labels(done.map(\.setKind))
                    ForEach(Array(done.enumerated()), id: \.element.id) { index, set in
                        HStack {
                            Text(labels[index]).foregroundStyle(Palette.muted).frame(width: 34, alignment: .leading)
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

/// Compartir el entrenamiento en el Feed de la comunidad (o quitarlo).
struct ShareWorkoutSection: View {
    let workout: Workout
    @State private var postId: String?
    @State private var note = ""
    @State private var composing = false
    @State private var busy = false
    @State private var message: String?
    @State private var confirmRemove = false

    var body: some View {
        Section {
            if postId == nil {
                Button {
                    composing = true
                } label: {
                    Label("Compartir en el Feed", systemImage: "square.and.arrow.up")
                }
            } else {
                Label("Compartido en el Feed", systemImage: "checkmark.circle.fill")
                    .foregroundStyle(Palette.green)
                Button("Quitar del Feed", role: .destructive) { confirmRemove = true }
                    .disabled(busy)
            }
            if let message { Text(message).font(.footnote).foregroundStyle(Palette.muted) }
        } footer: {
            Text("Se comparten los grupos, la duración, las series, el volumen y la mejor serie de cada ejercicio.")
        }
        .onAppear { postId = SharedWorkouts.postId(for: workout) }
        .sheet(isPresented: $composing) {
            NavigationStack {
                Form {
                    Section {
                        TextField("Nota (opcional)", text: $note, axis: .vertical)
                            .lineLimit(2...5)
                            .onChange(of: note) { _, new in
                                if new.count > SocialRules.noteMax { note = String(new.prefix(SocialRules.noteMax)) }
                            }
                    } footer: {
                        Text("\(note.count)/\(SocialRules.noteMax)")
                    }
                    if let message {
                        Section { Text(message).foregroundStyle(Palette.red) }
                    }
                }
                .navigationTitle("Compartir entrenamiento")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { composing = false } }
                    ToolbarItem(placement: .confirmationAction) {
                        if busy { ProgressView() } else { Button("Compartir") { Task { await share() } } }
                    }
                }
            }
            .presentationDetents([.medium])
        }
        .alert("¿Quitar del Feed?", isPresented: $confirmRemove) {
            Button("Quitar", role: .destructive) { Task { await remove() } }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Se borra la publicación del servidor. El entrenamiento sigue en tu historial.")
        }
    }

    private func share() async {
        busy = true
        message = nil
        do {
            let id = try await SocialService.shareWorkout(SharedWorkouts.summary(for: workout), note: note)
            SharedWorkouts.set(id, for: workout)
            postId = id
            composing = false
            message = nil
        } catch {
            AccountStore.shared.handle(error)
            message = error.localizedDescription
        }
        busy = false
    }

    private func remove() async {
        guard let postId else { return }
        busy = true
        do {
            try await SocialService.deletePost(postId)
            SharedWorkouts.set(nil, for: workout)
            self.postId = nil
            message = nil
        } catch {
            AccountStore.shared.handle(error)
            message = error.localizedDescription
        }
        busy = false
    }
}
