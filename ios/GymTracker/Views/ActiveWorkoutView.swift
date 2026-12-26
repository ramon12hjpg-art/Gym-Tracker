import SwiftUI
import SwiftData

/// Entrenamiento en curso. Cada cambio se guarda al instante; cerrar no lo termina.
struct ActiveWorkoutView: View {
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Bindable var workout: Workout
    @State private var picking = false
    @State private var confirmFinish = false
    @State private var confirmDiscard = false
    @State private var restEnd: Date?
    @State private var record: String?
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }) private var finished: [Workout]
    @AppStorage("restSeconds") private var restSeconds = 90

    private var completedExercises: Int {
        workout.exercises.filter { !$0.sets.isEmpty && $0.sets.allSatisfy(\.completed) }.count
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        TimelineView(.periodic(from: .now, by: 1)) { timeline in
                            Text(elapsed(at: timeline.date)).font(.statNumber)
                        }
                        Text("\(completedExercises) de \(workout.exercises.count) ejercicios completados")
                            .foregroundStyle(Palette.muted)
                        ProgressView(value: Double(completedExercises), total: Double(max(1, workout.exercises.count)))
                            .tint(Palette.green)
                    }
                    .padding(.vertical, 4)
                }

                ForEach(workout.orderedExercises) { exercise in
                    Section {
                        ForEach(Array(exercise.orderedSets.enumerated()), id: \.element.id) { index, set in
                            SetRow(set: set, number: index + 1, isTime: exercise.isTime) { completed in
                                restEnd = completed && restSeconds > 0 ? Date.now.addingTimeInterval(Double(restSeconds)) : nil
                                if completed { checkRecord(set, in: exercise) }
                            }
                        }
                        .onDelete { offsets in
                            let sets = exercise.orderedSets
                            for index in offsets { context.delete(sets[index]) }
                            WorkoutActions.save(context)
                        }
                        Button {
                            WorkoutActions.addSet(to: exercise, context: context)
                        } label: {
                            Label("Agregar serie", systemImage: "plus")
                        }
                    } header: {
                        ExerciseHeader(exercise: exercise) {
                            context.delete(exercise)
                            WorkoutActions.save(context)
                        }
                    }
                }

                Section {
                    Button { picking = true } label: { Label("Agregar ejercicio", systemImage: "plus.circle") }
                    Button(role: .destructive) { confirmDiscard = true } label: {
                        Label("Descartar entrenamiento", systemImage: "trash")
                    }
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .overlay(alignment: .top) {
                if let record {
                    Label(record, systemImage: "trophy.fill")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(Color.black)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 12)
                        .background(Palette.green, in: Capsule())
                        .padding(.top, 8)
                        .transition(.move(edge: .top).combined(with: .opacity))
                        .accessibilityAddTraits(.isStaticText)
                }
            }
            .animation(.snappy, value: record)
            .sensoryFeedback(.success, trigger: record) { _, new in new != nil }
            .safeAreaInset(edge: .bottom) {
                if let end = restEnd {
                    RestBar(end: end, onChange: { restEnd = $0 }).id(end)
                }
            }
            .navigationTitle("Entrenamiento")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button { dismiss() } label: { Image(systemName: "chevron.down") }
                        .accessibilityLabel("Cerrar (el entrenamiento sigue en curso)")
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Finalizar") { confirmFinish = true }.bold()
                }
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button("Listo") { Keyboard.hide() }
                }
            }
            .sheet(isPresented: $picking) {
                CatalogPicker { exercise in WorkoutActions.add(exercise, to: workout, context: context) }
            }
            .alert("Finalizar entrenamiento", isPresented: $confirmFinish) {
                Button("Cancelar", role: .cancel) {}
                Button("Finalizar") {
                    WorkoutActions.finish(workout, context: context)
                    dismiss()
                }
            } message: {
                Text("Se guardará en tu historial.")
            }
            .alert("Descartar entrenamiento", isPresented: $confirmDiscard) {
                Button("Cancelar", role: .cancel) {}
                Button("Descartar", role: .destructive) {
                    // Se borra después de cerrar la pantalla, para que nada lea el entrenamiento ya eliminado.
                    let target = workout
                    dismiss()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) {
                        WorkoutActions.delete(target, context: context)
                    }
                }
            } message: {
                Text("Se eliminará el entrenamiento en curso y sus series. Esta acción no se puede deshacer.")
            }
        }
    }

    /// Aviso de récord: la serie supera el mayor peso de entrenamientos anteriores y de las demás series de hoy.
    private func checkRecord(_ set: WorkoutSet, in exercise: WorkoutExercise) {
        guard !exercise.isTime, set.weightKg > 0, set.reps > 0 else { return }
        let history = Records.previousBestKg(key: exercise.exerciseKey, excluding: workout, in: finished)
        guard history > 0 else { return }
        let today = exercise.sets.filter { $0.completed && $0.reps > 0 && $0.persistentModelID != set.persistentModelID }
            .map(\.weightKg).max() ?? 0
        let before = max(history, today)
        guard set.weightKg > before else { return }
        let message = "Récord en \(exercise.name): \(Format.kg(set.weightKg)) kg (antes \(Format.kg(before)) kg)"
        record = message
        DispatchQueue.main.asyncAfter(deadline: .now() + 4) {
            if record == message { record = nil }
        }
    }

    private func elapsed(at date: Date) -> String {
        let seconds = max(0, Int(date.timeIntervalSince(workout.startedAt)))
        let h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60
        return h > 0 ? String(format: "%d:%02d:%02d", h, m, s) : String(format: "%02d:%02d", m, s)
    }
}

private struct ExerciseHeader: View {
    let exercise: WorkoutExercise
    let onRemove: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            ExerciseThumb(key: exercise.exerciseKey, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text(exercise.name).font(.headline).foregroundStyle(.primary).textCase(nil)
                Text(MuscleGroups.displayName(exercise.group)).font(.caption).foregroundStyle(Palette.muted).textCase(nil)
            }
            Spacer()
            Menu {
                Button(role: .destructive, action: onRemove) { Label("Quitar ejercicio", systemImage: "minus.circle") }
            } label: {
                Image(systemName: "ellipsis").frame(width: 44, height: 44)
            }
            .accessibilityLabel("Opciones de \(exercise.name)")
        }
        .padding(.vertical, 4)
    }
}

private struct SetRow: View {
    @Environment(\.modelContext) private var context
    @Bindable var set: WorkoutSet
    let number: Int
    let isTime: Bool
    let onToggle: (Bool) -> Void
    @State private var weight = ""
    @State private var amount = ""
    @State private var loaded = false

    var body: some View {
        HStack(spacing: 10) {
            Text("\(number)").font(.headline.monospacedDigit()).frame(width: 24)
            if isTime {
                NumberField(placeholder: "Segundos", text: $amount)
            } else {
                NumberField(placeholder: "kg", text: $weight, decimal: true)
                Text("×").foregroundStyle(Palette.muted)
                NumberField(placeholder: "Reps", text: $amount)
            }
            Button {
                Keyboard.hide()
                set.completed.toggle()
                WorkoutActions.save(context)
                onToggle(set.completed)
            } label: {
                Image(systemName: set.completed ? "checkmark.circle.fill" : "circle")
                    .font(.title)
                    .foregroundStyle(set.completed ? Palette.green : Palette.muted)
                    .frame(width: 48, height: 48)
            }
            .buttonStyle(.borderless)
            .accessibilityLabel(set.completed ? "Serie \(number) completada" : "Marcar serie \(number)")
            .sensoryFeedback(.success, trigger: set.completed) { _, new in new }
        }
        .listRowBackground(set.completed ? Palette.green.opacity(0.12) : Palette.surface)
        .onAppear {
            guard !loaded else { return }
            weight = set.weightKg > 0 ? Format.kg(set.weightKg) : ""
            let value = isTime ? set.seconds : set.reps
            amount = value > 0 ? String(value) : ""
            loaded = true
        }
        .onChange(of: weight) { _, new in
            guard loaded else { return }
            set.weightKg = Double(new.replacingOccurrences(of: ",", with: ".")) ?? 0
            WorkoutActions.save(context)
        }
        .onChange(of: amount) { _, new in
            guard loaded else { return }
            let value = Int(new) ?? 0
            if isTime { set.seconds = value } else { set.reps = value }
            WorkoutActions.save(context)
        }
    }
}

/// Descanso entre series: cuenta regresiva con -15 s, +15 s y Saltar. Vibra al terminar.
private struct RestBar: View {
    let end: Date
    let onChange: (Date?) -> Void
    @State private var finished = false

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { timeline in
            let remaining = max(0, Int(end.timeIntervalSince(timeline.date).rounded(.up)))
            HStack(spacing: 16) {
                VStack(alignment: .leading, spacing: 0) {
                    Text("Descanso").font(.caption).foregroundStyle(Palette.muted)
                    Text(String(format: "%d:%02d", remaining / 60, remaining % 60))
                        .font(.statNumber)
                        .foregroundStyle(remaining == 0 ? Palette.green : Color.primary)
                }
                Spacer()
                Button("−15 s") { onChange(end.addingTimeInterval(-15)) }
                Button("+15 s") { onChange(end.addingTimeInterval(15)) }
                Button(remaining == 0 ? "Cerrar" : "Saltar") { onChange(nil) }.bold()
            }
            .buttonStyle(.borderless)
            .padding(.horizontal, 20)
            .padding(.vertical, 12)
            .background(Palette.surfaceHigh)
            .onChange(of: remaining == 0) { _, done in if done { finished = true } }
        }
        .sensoryFeedback(.warning, trigger: finished) { _, new in new }
        .accessibilityElement(children: .contain)
    }
}
