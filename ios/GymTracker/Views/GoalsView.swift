import SwiftUI
import SwiftData

/// Objetivo (como `goals` de Android). BODY_WEIGHT y EXERCISE van en kg y su valor actual se calcula
/// de los registros; CUSTOM usa `manualCurrent` y una unidad libre.
@Model
final class Goal {
    var type: String
    var title: String
    var exerciseKey: String?
    var startValue: Double
    var targetValue: Double
    var manualCurrent: Double?
    var customUnit: String?
    var createdAt: Date

    init(type: String, title: String, exerciseKey: String? = nil, startValue: Double, targetValue: Double,
         customUnit: String? = nil, createdAt: Date = .now) {
        self.type = type
        self.title = title
        self.exerciseKey = exerciseKey
        self.startValue = startValue
        self.targetValue = targetValue
        self.customUnit = customUnit
        self.createdAt = createdAt
    }

    var unit: String { type == "CUSTOM" ? (customUnit ?? "") : WeightUnit.label }

    /// Número para mostrar: los objetivos de peso se guardan en kg.
    func shown(_ value: Double) -> String {
        type == "CUSTOM" ? BodyStats.number(value) : Format.w(value)
    }
}

enum GoalProgress {
    /// De 0 a 1 desde el valor inicial hacia la meta; sirve para subir o bajar.
    static func fraction(start: Double, current: Double, target: Double) -> Double {
        if target == start { return current == target ? 1 : 0 }
        return min(1, max(0, (current - start) / (target - start)))
    }

    static func current(_ goal: Goal, latestWeight: Double?, bestByExercise: [String: Double]) -> Double? {
        switch goal.type {
        case "BODY_WEIGHT": return latestWeight
        case "EXERCISE": return goal.exerciseKey.flatMap { bestByExercise[$0] } ?? goal.startValue
        default: return goal.manualCurrent ?? goal.startValue
        }
    }
}

struct GoalsView: View {
    @Environment(\.modelContext) private var context
    @Query(sort: \Goal.createdAt, order: .reverse) private var goals: [Goal]
    @Query(sort: \BodyEntry.day, order: .reverse) private var bodyEntries: [BodyEntry]
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }) private var workouts: [Workout]
    @State private var adding = false
    @State private var updating: Goal?
    @State private var pendingDelete: Goal?

    var body: some View {
        let latestWeight = BodyStats.latest(bodyEntries, { $0.weightKg })
        let best = Dictionary(Records.all(workouts).filter { $0.bestKg > 0 }.map { ($0.key, $0.bestKg) }, uniquingKeysWith: { max($0, $1) })
        List {
            if goals.isEmpty {
                Text("Ponte una meta: un peso corporal, un peso en un ejercicio o algo personal.")
                    .foregroundStyle(Palette.muted)
            }
            ForEach(goals) { goal in
                let current = GoalProgress.current(goal, latestWeight: latestWeight, bestByExercise: best)
                let fraction = current.map { GoalProgress.fraction(start: goal.startValue, current: $0, target: goal.targetValue) } ?? 0
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(goal.title).font(.headline)
                        Spacer()
                        Text("\(Int((fraction * 100).rounded())) %")
                            .font(.headline.monospacedDigit())
                            .foregroundStyle(fraction >= 1 ? Palette.green : .primary)
                    }
                    ProgressView(value: fraction).tint(Palette.green)
                    Text("\(current.map { "\(goal.shown($0)) \(goal.unit)" } ?? "Sin datos") de \(goal.shown(goal.targetValue)) \(goal.unit) · inicio \(goal.shown(goal.startValue)) \(goal.unit)")
                        .font(.caption).foregroundStyle(Palette.muted)
                    if fraction >= 1 {
                        Label("Meta cumplida", systemImage: "checkmark.seal.fill").font(.caption.weight(.semibold)).foregroundStyle(Palette.green)
                    }
                    if goal.type == "CUSTOM" {
                        Button("Actualizar progreso") { updating = goal }
                            .buttonStyle(.borderless)
                            .font(.subheadline)
                    }
                }
                .padding(.vertical, 4)
                .swipeActions {
                    Button("Eliminar", role: .destructive) { pendingDelete = goal }
                }
            }
        }
        .navigationTitle("Objetivos")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                Button { adding = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("Nuevo objetivo")
            }
        }
        .sheet(isPresented: $adding) {
            NavigationStack { NewGoalView(latestWeight: latestWeight, bestByExercise: best) }
        }
        .sheet(item: $updating) { goal in
            NavigationStack { UpdateGoalView(goal: goal) }
                .presentationDetents([.medium])
        }
        .confirmationDialog("¿Eliminar este objetivo?", isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }),
                            titleVisibility: .visible) {
            Button("Eliminar", role: .destructive) {
                if let goal = pendingDelete {
                    context.delete(goal)
                    try? context.save()
                }
                pendingDelete = nil
            }
        }
    }
}

private func parseNumber(_ text: String) -> Double? {
    Double(text.replacingOccurrences(of: ",", with: ".").trimmingCharacters(in: .whitespaces))
}

struct NewGoalView: View {
    let latestWeight: Double?
    let bestByExercise: [String: Double]
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var type = "BODY_WEIGHT"
    @State private var target = ""
    @State private var start = ""
    @State private var title = ""
    @State private var customUnit = ""
    @State private var exercise: CatalogExercise?
    @State private var picking = false

    private var canSave: Bool {
        guard let value = parseNumber(target), value > 0 else { return false }
        switch type {
        case "BODY_WEIGHT": return latestWeight != nil && WeightUnit.toKg(value) <= 400
        case "EXERCISE": return exercise != nil && WeightUnit.toKg(value) <= 1000
        default: return !title.trimmingCharacters(in: .whitespaces).isEmpty && parseNumber(start) != nil
        }
    }

    var body: some View {
        Form {
            Picker("Tipo", selection: $type) {
                Text("Peso").tag("BODY_WEIGHT")
                Text("Ejercicio").tag("EXERCISE")
                Text("Personal").tag("CUSTOM")
            }
            .pickerStyle(.segmented)
            .listRowBackground(Color.clear)
            switch type {
            case "BODY_WEIGHT":
                Section {
                    if let latestWeight {
                        LabeledContent("Peso actual", value: "\(Format.weight(latestWeight))")
                        numberField("Peso objetivo", $target, unit: WeightUnit.label)
                    } else {
                        Text("Primero registra tu peso actual en Cuerpo.").foregroundStyle(Palette.red)
                    }
                }
            case "EXERCISE":
                Section {
                    Button(exercise?.name ?? "Elegir ejercicio") { picking = true }
                    if let exercise {
                        Text(bestByExercise[exercise.key].map { "Mejor marca actual: \(Format.weight($0))" }
                             ?? "Aún no tienes registros de este ejercicio.")
                            .font(.footnote).foregroundStyle(Palette.muted)
                    }
                    numberField("Peso objetivo", $target, unit: WeightUnit.label)
                }
            default:
                Section {
                    TextField("Meta", text: $title)
                        .onChange(of: title) { _, new in if new.count > 50 { title = String(new.prefix(50)) } }
                    TextField("Unidad (opcional)", text: $customUnit)
                        .onChange(of: customUnit) { _, new in if new.count > 12 { customUnit = String(new.prefix(12)) } }
                    numberField("Valor inicial", $start, unit: customUnit)
                    numberField("Valor objetivo", $target, unit: customUnit)
                }
            }
        }
        .navigationTitle("Nuevo objetivo")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $picking) { CatalogPicker { exercise = $0 } }
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) { Button("Guardar") { save() }.disabled(!canSave) }
        }
    }

    private func numberField(_ label: String, _ text: Binding<String>, unit: String) -> some View {
        HStack {
            Text(label)
            Spacer()
            TextField("—", text: text)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing)
                .frame(maxWidth: 100)
            if !unit.isEmpty { Text(unit).foregroundStyle(Palette.muted) }
        }
    }

    private func save() {
        guard let typed = parseNumber(target) else { return }
        // Los objetivos de peso se guardan en kg aunque se capturen en lb.
        let value = type == "CUSTOM" ? typed : WeightUnit.toKg(typed)
        let goal: Goal
        switch type {
        case "BODY_WEIGHT":
            goal = Goal(type: type, title: "Llegar a \(Format.weight(value))", startValue: latestWeight ?? value, targetValue: value)
        case "EXERCISE":
            guard let exercise else { return }
            goal = Goal(type: type, title: "\(exercise.name): \(Format.weight(value))", exerciseKey: exercise.key,
                        startValue: bestByExercise[exercise.key] ?? 0, targetValue: value)
        default:
            let unit = customUnit.trimmingCharacters(in: .whitespaces)
            goal = Goal(type: type, title: title.trimmingCharacters(in: .whitespaces), startValue: parseNumber(start) ?? 0,
                        targetValue: value, customUnit: unit.isEmpty ? nil : unit)
        }
        context.insert(goal)
        try? context.save()
        dismiss()
    }
}

struct UpdateGoalView: View {
    let goal: Goal
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""

    var body: some View {
        Form {
            Section {
                HStack {
                    Text("Valor actual")
                    Spacer()
                    TextField("—", text: $text)
                        .keyboardType(.decimalPad)
                        .multilineTextAlignment(.trailing)
                        .frame(maxWidth: 100)
                    if !goal.unit.isEmpty { Text(goal.unit).foregroundStyle(Palette.muted) }
                }
            } footer: {
                Text("Meta: \(goal.shown(goal.targetValue)) \(goal.unit)")
            }
        }
        .navigationTitle(goal.title)
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { text = BodyStats.number(goal.manualCurrent ?? goal.startValue) }
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Guardar") {
                    goal.manualCurrent = parseNumber(text)
                    try? context.save()
                    dismiss()
                }
                .disabled(parseNumber(text) == nil)
            }
        }
    }
}
