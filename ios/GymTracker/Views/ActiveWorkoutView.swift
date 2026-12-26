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
    @State private var linking = false
    @State private var progressFor: WorkoutExercise?
    @State private var reordering = false
    @AppStorage("keepScreenOn") private var keepScreenOn = true
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }) private var finished: [Workout]
    @AppStorage("restSeconds") private var restSeconds = 90

    private var completedExercises: Int {
        workout.exercises.filter { !$0.sets.isEmpty && $0.sets.allSatisfy(\.completed) }.count
    }

    /// Ejercicios en orden; los de una superserie van juntos, donde aparece el primero.
    private var displayed: [WorkoutExercise] {
        let ordered = workout.orderedExercises
        var result: [WorkoutExercise] = []
        var placed = Set<Int>()
        for exercise in ordered {
            if let group = exercise.supersetGroup {
                guard !placed.contains(group) else { continue }
                placed.insert(group)
                result += ordered.filter { $0.supersetGroup == group }
            } else {
                result.append(exercise)
            }
        }
        return result
    }

    /// Bloques para reordenar: una superserie se mueve completa.
    private var blocks: [[WorkoutExercise]] {
        var result: [[WorkoutExercise]] = []
        for exercise in displayed {
            if let group = exercise.supersetGroup, let last = result.last, last.first?.supersetGroup == group {
                result[result.count - 1].append(exercise)
            } else {
                result.append([exercise])
            }
        }
        return result
    }

    private func members(of exercise: WorkoutExercise) -> [WorkoutExercise] {
        guard let group = exercise.supersetGroup else { return [] }
        return displayed.filter { $0.supersetGroup == group }
    }

    var body: some View {
        NavigationStack {
          ScrollViewReader { proxy in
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

                ForEach(displayed) { exercise in
                    let sets = exercise.orderedSets
                    let labels = SetKind.labels(sets.map(\.setKind))
                    let group = members(of: exercise)
                    let plate = exercise.isTime ? nil : PlateLoad.forEquipment(Catalog.find(exercise.exerciseKey)?.equipment)
                    let previous = WorkoutActions.lastSets(exerciseKey: exercise.exerciseKey, context: context)
                    Section {
                        ExerciseNoteField(exerciseKey: exercise.exerciseKey)
                        ForEach(Array(sets.enumerated()), id: \.element.id) { index, set in
                            SetRow(set: set, label: labels[index], isTime: exercise.isTime, inSuperset: !group.isEmpty,
                                   exerciseKey: exercise.exerciseKey, plate: plate,
                                   previous: index < previous.count ? previous[index] : previous.last,
                                   onSaveRecord: { saveRecord(set, in: exercise) }) { completed in
                                completedSet(set, in: exercise, completed: completed, group: group, proxy: proxy)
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
                        ExerciseHeader(exercise: exercise, partners: group.filter { $0 !== exercise }.map(\.name), onUnlink: {
                            WorkoutActions.unlinkSuperset(exercise, context: context)
                        }, onProgress: { progressFor = exercise }) {
                            WorkoutActions.unlinkSuperset(exercise, context: context)
                            context.delete(exercise)
                            WorkoutActions.save(context)
                        }
                    }
                    .id(exercise.persistentModelID)
                }

                Section {
                    Button { picking = true } label: { Label("Agregar ejercicio", systemImage: "plus.circle") }
                    if workout.exercises.count >= 2 {
                        Button { reordering = true } label: { Label("Reordenar ejercicios", systemImage: "arrow.up.arrow.down") }
                    }
                    if workout.exercises.filter({ $0.supersetGroup == nil }).count >= 2 {
                        Button { linking = true } label: { Label("Crear superserie", systemImage: "link") }
                    }
                    Button(role: .destructive) { confirmDiscard = true } label: {
                        Label("Descartar entrenamiento", systemImage: "trash")
                    }
                }
            }
            .scrollDismissesKeyboard(.interactively)
          }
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
            .navigationDestination(item: $progressFor) { exercise in
                ExerciseProgressView(key: exercise.exerciseKey, name: exercise.name, isTime: exercise.isTime)
            }
            .sheet(isPresented: $reordering) {
                ReorderExercisesView(blocks: blocks) { ordered in
                    for (index, exercise) in ordered.flatMap({ $0 }).enumerated() { exercise.position = index }
                    WorkoutActions.save(context)
                }
            }
            .onAppear { UIApplication.shared.isIdleTimerDisabled = keepScreenOn }
            .onChange(of: restEnd) { _, end in RestAlert.schedule(end) }
            .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
            .sheet(isPresented: $linking) {
                SupersetPicker(candidates: displayed.filter { $0.supersetGroup == nil }) { chosen in
                    WorkoutActions.linkSuperset(chosen, in: workout, context: context)
                }
            }
            .sheet(isPresented: $picking) {
                CatalogPicker { exercise in WorkoutActions.add(exercise, to: workout, context: context) }
            }
            .alert("Finalizar entrenamiento", isPresented: $confirmFinish) {
                Button("Cancelar", role: .cancel) {}
                Button("Finalizar") {
                    RestAlert.schedule(nil)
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
                    RestAlert.schedule(nil)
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

    /// Marca o desmarca una serie. En una superserie el descanso empieza al cerrar la ronda (último
    /// ejercicio del grupo) y, si no es el último, la lista baja al siguiente ejercicio del grupo.
    private func completedSet(_ set: WorkoutSet, in exercise: WorkoutExercise, completed: Bool,
                              group: [WorkoutExercise], proxy: ScrollViewProxy) {
        guard completed else {
            restEnd = nil
            return
        }
        checkRecord(set, in: exercise)
        let index = group.firstIndex { $0 === exercise }
        let isLast = index == nil || index == group.count - 1
        if isLast {
            restEnd = restSeconds > 0 ? Date.now.addingTimeInterval(Double(restSeconds)) : nil
        } else if let index {
            let next = group[index + 1]
            withAnimation { proxy.scrollTo(next.persistentModelID, anchor: .top) }
        }
    }

    /// "Guardar en récords": copia la serie a los récords guardados a mano.
    private func saveRecord(_ set: WorkoutSet, in exercise: WorkoutExercise) {
        context.insert(PersonalRecord(exerciseKey: exercise.exerciseKey, name: exercise.name, weightKg: set.weightKg,
                                      reps: set.reps, day: Challenges.text(.now)))
        WorkoutActions.save(context)
        let message = "Guardado en Récords: \(exercise.name), \(set.weightKg > 0 ? "\(Format.weight(set.weightKg)) × " : "")\(set.reps) reps"
        record = message
        DispatchQueue.main.asyncAfter(deadline: .now() + 4) {
            if record == message { record = nil }
        }
    }

    /// Aviso de récord: la serie supera el mayor peso de entrenamientos anteriores y de las demás series de hoy.
    private func checkRecord(_ set: WorkoutSet, in exercise: WorkoutExercise) {
        guard !exercise.isTime, set.isWorking, set.weightKg > 0, set.reps > 0 else { return }
        let history = Records.previousBestKg(key: exercise.exerciseKey, excluding: workout, in: finished)
        guard history > 0 else { return }
        let today = exercise.sets.filter { $0.counts && $0.reps > 0 && $0.persistentModelID != set.persistentModelID }
            .map(\.weightKg).max() ?? 0
        let before = max(history, today)
        guard set.weightKg > before else { return }
        let message = "Récord en \(exercise.name): \(Format.weight(set.weightKg)) (antes \(Format.weight(before)))"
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
    let partners: [String]
    let onUnlink: () -> Void
    let onProgress: () -> Void
    let onRemove: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            ExerciseThumb(key: exercise.exerciseKey, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                if !partners.isEmpty {
                    Label("Superserie con \(partners.joined(separator: ", "))", systemImage: "link")
                        .font(.caption.weight(.semibold)).foregroundStyle(Palette.purple).textCase(nil)
                        .lineLimit(1)
                }
                Text(exercise.name).font(.headline).foregroundStyle(.primary).textCase(nil)
                Text(MuscleGroups.displayName(exercise.group)).font(.caption).foregroundStyle(Palette.muted).textCase(nil)
            }
            Spacer()
            Menu {
                Button(action: onProgress) { Label("Ver progreso", systemImage: "chart.line.uptrend.xyaxis") }
                if exercise.supersetGroup != nil {
                    Button(action: onUnlink) { Label("Quitar de la superserie", systemImage: "link.badge.plus") }
                }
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
    let label: String
    let isTime: Bool
    let inSuperset: Bool
    let exerciseKey: String
    let plate: PlateLoad?
    let previous: WorkoutSet?
    let onSaveRecord: () -> Void
    @State private var calculating = false
    let onToggle: (Bool) -> Void
    @State private var weight = ""
    @State private var amount = ""
    @State private var loaded = false

    var body: some View {
      VStack(alignment: .leading, spacing: 8) {
        HStack(spacing: 10) {
            Menu {
                Picker("Tipo de serie", selection: Binding(get: { set.setKind }, set: { kind in
                    WorkoutActions.setKind(kind, for: set, context: context)
                })) {
                    ForEach(SetKind.allCases) { kind in
                        Text(kind.short.isEmpty ? kind.label : "\(kind.label) (\(kind.short))").tag(kind)
                    }
                }
                Section {
                    if let previous {
                        Button {
                            // Los campos guardan al cambiar, igual que si se escribiera.
                            weight = previous.weightKg > 0 ? Format.w(previous.weightKg) : ""
                            let value = isTime ? previous.seconds : previous.reps
                            amount = value > 0 ? String(value) : ""
                        } label: {
                            Label("Igual que la vez pasada (\(Format.set(previous, isTime: isTime)))", systemImage: "arrow.uturn.backward")
                        }
                    }
                    if !isTime && set.reps > 0 {
                        Button(action: onSaveRecord) { Label("Guardar en récords", systemImage: "trophy") }
                    }
                }
            } label: {
                Text(label)
                    .font(.headline.monospacedDigit())
                    .foregroundStyle(set.isWorking ? (set.setKind == .normal ? Color.primary : Palette.purple) : Palette.muted)
                    .frame(width: 36, height: 44)
            }
            .accessibilityLabel("Serie \(label), \(set.setKind.label). Cambiar tipo")
            if isTime {
                NumberField(placeholder: "Segundos", text: $amount)
            } else {
                NumberField(placeholder: WeightUnit.label, text: $weight, decimal: true)
                if plate != nil {
                    Button {
                        Keyboard.hide()
                        calculating = true
                    } label: {
                        Image(systemName: "circle.circle").foregroundStyle(Palette.muted).frame(width: 32, height: 44)
                    }
                    .buttonStyle(.borderless)
                    .accessibilityLabel("Calcular con discos")
                }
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
            .accessibilityLabel(set.completed ? "Serie \(label) completada" : "Marcar serie \(label)")
            .sensoryFeedback(.success, trigger: set.completed) { _, new in new }
        }
        if set.setKind.hasSegments && !isTime {
            ForEach(set.orderedSegments) { segment in
                SegmentRow(segment: segment)
            }
            Button {
                WorkoutActions.addSegment(to: set, context: context)
            } label: {
                Label(set.setKind == .drop ? "Agregar bajada" : "Agregar mini serie", systemImage: "plus")
                    .font(.subheadline)
            }
            .buttonStyle(.borderless)
            .padding(.leading, 46)
        }
      }
        .sheet(isPresented: $calculating) {
            if let plate {
                PlateCalculatorView(exerciseKey: exerciseKey, load: plate, currentKg: set.weightKg) { total in
                    weight = Format.w(total)
                }
                .presentationDetents([.large])
            }
        }
        .listRowBackground(
            ZStack(alignment: .leading) {
                set.completed ? Palette.green.opacity(0.12) : Palette.surface
                if inSuperset { Palette.purple.frame(width: 4) }
            }
        )
        .onAppear {
            guard !loaded else { return }
            weight = set.weightKg > 0 ? Format.w(set.weightKg) : ""
            let value = isTime ? set.seconds : set.reps
            amount = value > 0 ? String(value) : ""
            loaded = true
        }
        .onChange(of: weight) { _, new in
            guard loaded else { return }
            set.weightKg = WeightUnit.toKg(Double(new.replacingOccurrences(of: ",", with: ".")) ?? 0)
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

/// Bajada de un drop set o mini serie de un rest-pause. Se guarda al instante.
private struct SegmentRow: View {
    @Environment(\.modelContext) private var context
    @Bindable var segment: SetSegment
    @State private var weight = ""
    @State private var reps = ""
    @State private var loaded = false

    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: "arrow.turn.down.right").foregroundStyle(Palette.muted).frame(width: 36)
            NumberField(placeholder: WeightUnit.label, text: $weight, decimal: true)
            Text("×").foregroundStyle(Palette.muted)
            NumberField(placeholder: "Reps", text: $reps)
            Button {
                context.delete(segment)
                WorkoutActions.save(context)
            } label: {
                Image(systemName: "minus.circle").foregroundStyle(Palette.muted).frame(width: 48, height: 40)
            }
            .buttonStyle(.borderless)
            .accessibilityLabel("Quitar etapa")
        }
        .onAppear {
            guard !loaded else { return }
            weight = segment.weightKg > 0 ? Format.w(segment.weightKg) : ""
            reps = segment.reps > 0 ? String(segment.reps) : ""
            loaded = true
        }
        .onChange(of: weight) { _, new in
            guard loaded else { return }
            segment.weightKg = WeightUnit.toKg(Double(new.replacingOccurrences(of: ",", with: ".")) ?? 0)
            WorkoutActions.save(context)
        }
        .onChange(of: reps) { _, new in
            guard loaded else { return }
            segment.reps = Int(new) ?? 0
            WorkoutActions.save(context)
        }
    }
}

/// Reordenar arrastrando; las superseries se mueven juntas.
private struct ReorderExercisesView: View {
    @State var blocks: [[WorkoutExercise]]
    let onSave: ([[WorkoutExercise]]) -> Void
    @Environment(\.dismiss) private var dismiss

    init(blocks: [[WorkoutExercise]], onSave: @escaping ([[WorkoutExercise]]) -> Void) {
        _blocks = State(initialValue: blocks)
        self.onSave = onSave
    }

    var body: some View {
        NavigationStack {
            List {
                ForEach(Array(blocks.enumerated()), id: \.element.first!.persistentModelID) { _, block in
                    VStack(alignment: .leading, spacing: 4) {
                        if block.count > 1 {
                            Label("Superserie", systemImage: "link").font(.caption.weight(.semibold)).foregroundStyle(Palette.purple)
                        }
                        ForEach(block) { exercise in
                            Text(exercise.name)
                        }
                    }
                }
                .onMove { blocks.move(fromOffsets: $0, toOffset: $1) }
            }
            .environment(\.editMode, .constant(.active))
            .navigationTitle("Reordenar ejercicios")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Guardar") {
                        onSave(blocks)
                        dismiss()
                    }
                }
            }
        }
    }
}

/// Elegir 2 o más ejercicios para una superserie.
private struct SupersetPicker: View {
    let candidates: [WorkoutExercise]
    let onConfirm: ([WorkoutExercise]) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var chosen: [PersistentIdentifier] = []

    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(candidates) { exercise in
                        Button {
                            if let index = chosen.firstIndex(of: exercise.persistentModelID) { chosen.remove(at: index) }
                            else { chosen.append(exercise.persistentModelID) }
                        } label: {
                            HStack {
                                Text(exercise.name).foregroundStyle(.primary)
                                Spacer()
                                Image(systemName: chosen.contains(exercise.persistentModelID) ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(chosen.contains(exercise.persistentModelID) ? Palette.green : Palette.muted)
                            }
                        }
                    }
                } footer: {
                    Text("Haces una serie de cada uno seguidas; el descanso empieza al terminar la ronda.")
                }
            }
            .navigationTitle("Crear superserie")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Vincular") {
                        onConfirm(chosen.compactMap { id in candidates.first { $0.persistentModelID == id } })
                        dismiss()
                    }
                    .disabled(chosen.count < 2)
                }
            }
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
