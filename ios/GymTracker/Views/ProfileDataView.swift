import SwiftUI
import SwiftData

/// Reglas de "Tus datos", las mismas que `ProfileData` de Android.
enum ProfileRules {
    static let heightRange = 100.0...250.0
    static let weightRangeKg = 25.0...350.0
    static let ageMin = 10
    static let ageMax = 100
    static let nameKey = "profile.name"

    static var currentYear: Int { Calendar(identifier: .gregorian).component(.year, from: .now) }

    static func isComplete(entries: [BodyEntry]) -> Bool {
        let defaults = UserDefaults.standard
        let sex = defaults.string(forKey: RankProfile.sexKey) ?? ""
        let year = defaults.integer(forKey: RankProfile.birthYearKey)
        guard sex == "hombre" || sex == "mujer",
              year >= currentYear - ageMax, year <= currentYear - ageMin,
              let weight = BodyStats.latest(entries, { $0.weightKg }), weightRangeKg.contains(weight),
              let height = BodyStats.latest(entries, { $0.heightCm }), heightRange.contains(height) else { return false }
        return true
    }
}

/// Sexo, año de nacimiento, estatura y peso. Al empezar es obligatoria (no se puede cerrar sin
/// completarla); desde Ajustes se puede cancelar. Peso y estatura se guardan como registro corporal de
/// hoy solo si cambiaron. Todo se queda en el iPhone.
struct ProfileDataView: View {
    var required = false
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Query(sort: \BodyEntry.day, order: .reverse) private var entries: [BodyEntry]
    @AppStorage(ProfileRules.nameKey) private var savedName = ""
    @AppStorage(RankProfile.sexKey) private var savedSex = ""
    @AppStorage(RankProfile.birthYearKey) private var savedYear = 0
    @State private var name = ""
    @State private var sex = ""
    @State private var year = ""
    @State private var height = ""
    @State private var weight = ""
    @State private var loaded = false

    private func number(_ text: String) -> Double? { Double(text.replacingOccurrences(of: ",", with: ".")) }

    private var yearError: String? {
        guard let value = Int(year) else { return year.isEmpty ? nil : "Número no válido" }
        let current = ProfileRules.currentYear
        return (current - ProfileRules.ageMax...current - ProfileRules.ageMin).contains(value)
            ? nil : "Entre \(current - ProfileRules.ageMax) y \(current - ProfileRules.ageMin)"
    }
    private var heightError: String? {
        guard let value = number(height) else { return height.isEmpty ? nil : "Número no válido" }
        return ProfileRules.heightRange.contains(value) ? nil : "Entre 100 y 250 cm"
    }
    private var weightError: String? {
        guard let value = number(weight) else { return weight.isEmpty ? nil : "Número no válido" }
        let range = ProfileRules.weightRangeKg
        return range.contains(WeightUnit.toKg(value))
            ? nil : "Entre \(Int(WeightUnit.fromKg(range.lowerBound).rounded())) y \(Int(WeightUnit.fromKg(range.upperBound).rounded())) \(WeightUnit.label)"
    }
    private var valid: Bool {
        !sex.isEmpty && Int(year) != nil && number(height) != nil && number(weight) != nil
            && yearError == nil && heightError == nil && weightError == nil
    }

    var body: some View {
        Form {
            Section {
                TextField("Nombre (opcional)", text: $name)
                Picker("Sexo", selection: $sex) {
                    Text("Elegir").tag("")
                    Text("Hombre").tag("hombre")
                    Text("Mujer").tag("mujer")
                }
                field("Año de nacimiento", $year, unit: "", error: yearError, decimal: false)
                field("Estatura", $height, unit: "cm", error: heightError, decimal: true)
                field("Peso", $weight, unit: WeightUnit.label, error: weightError, decimal: true)
            } footer: {
                Text("Se usan para el IMC y los rangos por músculo. Se quedan solo en este iPhone; nunca se suben al servidor.")
            }
        }
        .navigationTitle("Tus datos")
        .navigationBarTitleDisplayMode(.inline)
        .interactiveDismissDisabled(required)
        .toolbar {
            if !required {
                ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            }
            ToolbarItem(placement: .confirmationAction) {
                Button(required ? "Continuar" : "Guardar", action: save).disabled(!valid)
            }
            ToolbarItemGroup(placement: .keyboard) {
                Spacer()
                Button("Listo") { Keyboard.hide() }
            }
        }
        .onAppear {
            guard !loaded else { return }
            name = savedName
            sex = savedSex == "hombre" || savedSex == "mujer" ? savedSex : ""
            year = savedYear > 0 ? String(savedYear) : ""
            height = BodyStats.latest(entries, { $0.heightCm }).map(BodyStats.number) ?? ""
            weight = BodyStats.latest(entries, { $0.weightKg }).map(Format.w) ?? ""
            loaded = true
        }
    }

    private func field(_ label: String, _ text: Binding<String>, unit: String, error: String?, decimal: Bool) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack {
                Text(label)
                Spacer()
                TextField("—", text: text)
                    .keyboardType(decimal ? .decimalPad : .numberPad)
                    .multilineTextAlignment(.trailing)
                    .frame(maxWidth: 90)
                if !unit.isEmpty { Text(unit).foregroundStyle(Palette.muted).frame(width: 28, alignment: .leading) }
            }
            if let error { Text(error).font(.caption).foregroundStyle(Palette.red) }
        }
    }

    private func save() {
        guard let heightCm = number(height), let typedWeight = number(weight), let birthYear = Int(year) else { return }
        let weightKg = WeightUnit.toKg(typedWeight)
        savedName = name.trimmingCharacters(in: .whitespaces)
        savedSex = sex
        savedYear = birthYear
        // Peso y estatura como registro de hoy, solo si cambiaron (comparando con lo que se mostraba).
        let lastWeight = BodyStats.latest(entries, { $0.weightKg })
        let lastHeight = BodyStats.latest(entries, { $0.heightCm })
        let weightChanged = lastWeight.map { abs(WeightUnit.fromKg($0) - typedWeight) > 0.005 } ?? true
        let heightChanged = lastHeight.map { abs($0 - heightCm) > 0.005 } ?? true
        if weightChanged || heightChanged {
            let today = Challenges.text(.now)
            let entry = entries.first { $0.day == today } ?? {
                let created = BodyEntry(day: today)
                context.insert(created)
                return created
            }()
            if weightChanged { entry.weightKg = weightKg }
            if heightChanged { entry.heightCm = heightCm }
            try? context.save()
        }
        dismiss()
    }
}
