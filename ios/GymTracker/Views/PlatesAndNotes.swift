import SwiftUI
import SwiftData

/// Panel para armar el peso con discos. Recuerda el peso vacío por ejercicio y devuelve el total.
struct PlateCalculatorView: View {
    let exerciseKey: String
    let load: PlateLoad
    let currentKg: Double
    let onUse: (Double) -> Void
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var baseText = ""
    @State private var perSide: [Double: Int] = [:]
    @State private var loaded = false

    private var baseValue: Double? { Double(baseText.replacingOccurrences(of: ",", with: ".")) }
    private var baseTotal: Double { PlateCalculator.baseTotalKg(load, stored: baseValue) }
    private var total: Double { PlateCalculator.totalKg(base: baseTotal, perSide: perSide) }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Text("\(Format.kg(total)) kg")
                        .font(.statNumber)
                        .frame(maxWidth: .infinity)
                        .accessibilityLabel("Total \(Format.kg(total)) kilos")
                } footer: {
                    Text(load.basePerSide
                         ? "Total = (peso de la máquina por lado + discos de un lado) × 2."
                         : "Total = barra + discos de los dos lados.")
                }
                Section {
                    HStack {
                        Text(load.baseLabel)
                        Spacer()
                        TextField(Format.kg(load.defaultBaseKg), text: $baseText)
                            .keyboardType(.decimalPad)
                            .multilineTextAlignment(.trailing)
                            .frame(width: 80)
                        Text("kg").foregroundStyle(Palette.muted)
                    }
                }
                Section {
                    ForEach(PlateCalculator.plates, id: \.self) { plate in
                        Stepper(value: Binding(get: { perSide[plate] ?? 0 }, set: { perSide[plate] = max(0, $0) }), in: 0...20) {
                            HStack {
                                Text("\(Format.kg(plate)) kg")
                                Spacer()
                                Text("× \(perSide[plate] ?? 0)").monospacedDigit().foregroundStyle(Palette.muted)
                            }
                        }
                    }
                    Button("Quitar todos los discos") { perSide = [:] }
                } header: {
                    SectionLabel("Discos por lado")
                }
            }
            .navigationTitle("Calcular con discos")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Usar") {
                        saveBase()
                        onUse(total)
                        dismiss()
                    }
                }
            }
            .onAppear {
                guard !loaded else { return }
                let stored = ExercisePrefs.find(exerciseKey, context: context)?.baseWeightKg
                baseText = stored.map(Format.kg) ?? ""
                if currentKg > 0 {
                    perSide = PlateCalculator.breakdown(total: currentKg, base: PlateCalculator.baseTotalKg(load, stored: stored)).perSide
                }
                loaded = true
            }
        }
    }

    private func saveBase() {
        let stored = ExercisePrefs.find(exerciseKey, context: context)?.baseWeightKg
        guard baseValue != stored else { return }
        ExercisePrefs.findOrCreate(exerciseKey, context: context).baseWeightKg = baseValue
        try? context.save()
    }
}

/// Nota fija de un ejercicio (máx. 300 caracteres). Se guarda al escribir y se ve cada vez que se hace.
struct ExerciseNoteField: View {
    let exerciseKey: String
    @Environment(\.modelContext) private var context
    @State private var text = ""
    @State private var loaded = false

    var body: some View {
        TextField("Nota del ejercicio (asiento, agarre…)", text: $text, axis: .vertical)
            .lineLimit(1...4)
            .font(.subheadline)
            .foregroundStyle(Palette.muted)
            .onAppear {
                guard !loaded else { return }
                text = ExercisePrefs.find(exerciseKey, context: context)?.note ?? ""
                loaded = true
            }
            .onChange(of: text) { _, new in
                guard loaded else { return }
                if new.count > ExercisePrefs.noteMax {
                    text = String(new.prefix(ExercisePrefs.noteMax))
                    return
                }
                let prefs = ExercisePrefs.find(exerciseKey, context: context)
                if prefs == nil && new.isEmpty { return }
                (prefs ?? ExercisePrefs.findOrCreate(exerciseKey, context: context)).note = new
                try? context.save()
            }
            .accessibilityLabel("Nota del ejercicio")
    }
}
