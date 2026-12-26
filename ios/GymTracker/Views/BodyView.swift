import SwiftUI
import SwiftData
import Charts

/// Resumen corporal en Inicio: último peso y acceso al progreso corporal.
struct BodySummarySection: View {
    @Query(sort: \BodyEntry.day, order: .reverse) private var entries: [BodyEntry]

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            SectionLabel("Cuerpo")
            NavigationLink { BodyView() } label: {
                HStack {
                    if let weight = BodyStats.latest(entries, { $0.weightKg }) {
                        VStack(alignment: .leading, spacing: 0) {
                            HStack(alignment: .firstTextBaseline, spacing: 4) {
                                Text(Format.w(weight)).font(.statNumber)
                                Text(WeightUnit.label).font(.subheadline).foregroundStyle(Palette.muted)
                            }
                            Text("Peso actual").font(.subheadline).foregroundStyle(Palette.muted)
                        }
                    } else {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Registra tu peso y medidas").font(.headline)
                            Text("Para ver tu progreso con el tiempo.").font(.subheadline).foregroundStyle(Palette.muted)
                        }
                    }
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(Palette.muted)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            HStack {
                NavigationLink { GoalsView() } label: {
                    Label("Objetivos", systemImage: "target").frame(maxWidth: .infinity, minHeight: 36)
                }
                .buttonStyle(.bordered)
                NavigationLink { PhotosView() } label: {
                    Label("Fotos", systemImage: "photo.on.rectangle").frame(maxWidth: .infinity, minHeight: 36)
                }
                .buttonStyle(.bordered)
                NavigationLink { RanksView() } label: {
                    Label("Rangos", systemImage: "shield.lefthalf.filled").frame(maxWidth: .infinity, minHeight: 36)
                }
                .buttonStyle(.bordered)
            }
        }
    }
}

/// Progreso corporal: gráfica, últimos valores e historial de registros.
struct BodyView: View {
    @Environment(\.modelContext) private var context
    @Query(sort: \BodyEntry.day, order: .reverse) private var entries: [BodyEntry]
    @State private var editing: BodyEntry?
    @State private var adding = false
    @State private var metric: BodyMetric = .weight
    @State private var pendingDelete: BodyEntry?

    var body: some View {
        List {
            Section {
                summary
            }
            Section {
                Picker("Medida", selection: $metric) {
                    ForEach(BodyMetric.allCases.filter { m in m == .weight || m == metric || entries.contains { m.value($0) != nil } }) {
                        Text($0.shortLabel).tag($0)
                    }
                }
                .pickerStyle(.segmented)
                chart
            } header: {
                SectionLabel("Gráfica")
            }
            Section {
                if entries.isEmpty {
                    Text("Aún no hay registros. Toca + para agregar el primero.").foregroundStyle(Palette.muted)
                }
                ForEach(entries) { entry in
                    Button { editing = entry } label: { row(entry) }
                        .foregroundStyle(.primary)
                        .swipeActions {
                            Button("Eliminar", role: .destructive) { pendingDelete = entry }
                        }
                }
            } header: {
                SectionLabel("Registros")
            }
        }
        .navigationTitle("Cuerpo")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                Button { adding = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("Agregar registro")
            }
        }
        .sheet(isPresented: $adding) {
            NavigationStack { BodyEntryForm(entry: nil, lastHeight: BodyStats.latest(entries, { $0.heightCm })) }
        }
        .sheet(item: $editing) { entry in
            NavigationStack { BodyEntryForm(entry: entry, lastHeight: nil) }
        }
        .confirmationDialog("¿Eliminar este registro?", isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }),
                            titleVisibility: .visible) {
            Button("Eliminar", role: .destructive) {
                if let entry = pendingDelete {
                    context.delete(entry)
                    try? context.save()
                }
                pendingDelete = nil
            }
        } message: {
            Text("No se puede deshacer.")
        }
    }

    @ViewBuilder private var summary: some View {
        let weight = BodyStats.latest(entries, { $0.weightKg })
        let first = entries.sorted { $0.day < $1.day }.compactMap(\.weightKg).first
        HStack(spacing: 24) {
            stat(weight.map { "\(Format.weight($0))" } ?? "—", "Peso")
            if let weight, let first, weight != first {
                let change = weight - first
                stat("\(change > 0 ? "+" : "")\(Format.weight(change))", "Desde el inicio")
            }
            if let fat = BodyStats.latest(entries, { $0.bodyFatPercent }) {
                stat("\(BodyStats.number(fat)) %", "Grasa")
            }
        }
        composition
        if let bmi = BodyStats.bmi(entries) {
            Text("IMC \(String(format: "%.1f", bmi)) · \(BodyStats.bmiLabel(bmi))").foregroundStyle(Palette.muted)
        }
    }

    /// Composición más reciente en % y kg (con el peso de ese registro o el último). Sin dato de masa
    /// libre de grasa, se calcula como 100 − % de grasa.
    private struct CompositionLine: Identifiable {
        let label: String
        let percent: Double
        let weightKg: Double?
        var id: String { label }
    }

    private func compositionLines() -> [CompositionLine] {
        let lastWeight = BodyStats.latest(entries, { $0.weightKg })
        var lines: [CompositionLine] = []
        if let e = entries.first(where: { $0.bodyFatPercent != nil }), let p = e.bodyFatPercent {
            lines.append(CompositionLine(label: "Masa de grasa", percent: p, weightKg: e.weightKg ?? lastWeight))
        }
        if let e = entries.first(where: { $0.leanMassPercent != nil || $0.bodyFatPercent != nil }) {
            let p: Double? = e.leanMassPercent ?? e.bodyFatPercent.map { 100 - $0 }
            if let p { lines.append(CompositionLine(label: "Masa libre de grasa", percent: p, weightKg: e.weightKg ?? lastWeight)) }
        }
        if let e = entries.first(where: { $0.muscleMassPercent != nil }), let p = e.muscleMassPercent {
            lines.append(CompositionLine(label: "Masa muscular", percent: p, weightKg: e.weightKg ?? lastWeight))
        }
        return lines
    }

    @ViewBuilder private var composition: some View {
        let lines = compositionLines()
        if !lines.isEmpty {
            VStack(alignment: .leading, spacing: 4) {
                ForEach(lines) { line in
                    HStack {
                        Text(line.label).font(.subheadline)
                        Spacer()
                        Text("\(BodyStats.number(line.percent)) %").font(.subheadline.monospacedDigit())
                        if let weight = line.weightKg {
                            Text(Format.weight(BodyStats.kg(percent: line.percent, of: weight)))
                                .font(.subheadline.monospacedDigit()).foregroundStyle(Palette.muted)
                                .frame(minWidth: 70, alignment: .trailing)
                        }
                    }
                }
            }
        }
    }

    @ViewBuilder private var chart: some View {
        let points = entries.compactMap { entry in metric.value(entry).map { BodyPoint(date: entry.date, value: $0) } }
            .sorted { $0.date < $1.date }
        if points.count < 2 {
            Text("Necesitas al menos 2 registros de \(metric.label.lowercased()) para ver la gráfica.")
                .font(.subheadline).foregroundStyle(Palette.muted)
        } else {
            let values = points.map(\.value)
            let low = values.min() ?? 0
            let high = values.max() ?? 0
            let pad = max(1, (high - low) * 0.15)
            Chart(points) { point in
                LineMark(x: .value("Fecha", point.date), y: .value(metric.label, point.value))
                    .foregroundStyle(Palette.green)
                PointMark(x: .value("Fecha", point.date), y: .value(metric.label, point.value))
                    .foregroundStyle(Palette.green)
            }
            .chartYScale(domain: (low - pad)...(high + pad))
            .frame(height: 180)
            .accessibilityLabel("Gráfica de \(metric.label.lowercased()): de \(BodyStats.number(points.first!.value)) a \(BodyStats.number(points.last!.value)) \(metric.unit)")
        }
    }

    private func row(_ entry: BodyEntry) -> some View {
        let parts = BodyMetric.allCases.compactMap { metric in
            metric.value(entry).map { "\(metric.shortLabel) \(BodyStats.number($0)) \(metric.unit)" }
        }
        return VStack(alignment: .leading, spacing: 2) {
            Text(Format.longDate.string(from: entry.date).capitalized).font(.subheadline.weight(.semibold))
            Text(parts.isEmpty ? "Sin datos" : parts.joined(separator: " · ")).font(.caption).foregroundStyle(Palette.muted)
        }
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value).font(.headline.monospacedDigit())
            Text(label).font(.caption).foregroundStyle(Palette.muted)
        }
    }
}

struct BodyPoint: Identifiable {
    let date: Date
    let value: Double
    let id = UUID()
}

enum BodyMetric: String, CaseIterable, Identifiable {
    case weight, fat, lean, muscle, height, chest, waist, hip, arm, leg
    var id: String { rawValue }

    var label: String {
        switch self {
        case .weight: "Peso"
        case .fat: "Grasa corporal"
        case .lean: "Masa libre de grasa"
        case .muscle: "Masa muscular"
        case .height: "Estatura"
        case .chest: "Pecho"
        case .waist: "Cintura"
        case .hip: "Cadera"
        case .arm: "Brazo"
        case .leg: "Pierna"
        }
    }

    var shortLabel: String {
        switch self {
        case .fat: "Grasa"
        case .lean: "Libre"
        case .muscle: "Músculo"
        default: label
        }
    }

    var unit: String {
        switch self {
        case .weight: WeightUnit.label
        case .fat, .lean, .muscle: "%"
        default: "cm"
        }
    }

    var keyPath: ReferenceWritableKeyPath<BodyEntry, Double?> {
        switch self {
        case .weight: \.weightKg
        case .fat: \.bodyFatPercent
        case .lean: \.leanMassPercent
        case .muscle: \.muscleMassPercent
        case .height: \.heightCm
        case .chest: \.chestCm
        case .waist: \.waistCm
        case .hip: \.hipCm
        case .arm: \.armCm
        case .leg: \.legCm
        }
    }

    /// Valor en la unidad que se muestra (el peso puede estar en lb; se guarda en kg).
    func value(_ entry: BodyEntry) -> Double? { entry[keyPath: keyPath].map(toShown) }
    func toShown(_ stored: Double) -> Double { self == .weight ? WeightUnit.fromKg(stored) : stored }
    func toStored(_ shown: Double) -> Double { self == .weight ? WeightUnit.toKg(shown) : shown }

    /// Rango razonable para no guardar errores de dedo.
    var range: ClosedRange<Double> {
        switch self {
        case .weight: WeightUnit.fromKg(20)...WeightUnit.fromKg(400)
        case .fat, .muscle: 1...80
        case .lean: 1...99
        case .height: 100...250
        default: 10...250
        }
    }
}

/// Agregar o editar un registro corporal. Si ya hay uno ese día, se completa en lugar de duplicarlo.
struct BodyEntryForm: View {
    let entry: BodyEntry?
    let lastHeight: Double?
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Query private var all: [BodyEntry]
    @State private var date = Date.now
    @State private var texts: [BodyMetric: String] = [:]
    /// Masas (grasa, libre de grasa, músculo) que se están capturando en kg en lugar de %.
    @State private var inKg: Set<BodyMetric> = []
    @State private var loaded = false

    private static let masses: [BodyMetric] = [.fat, .lean, .muscle]

    private func parse(_ metric: BodyMetric) -> Double? {
        guard let text = texts[metric]?.replacingOccurrences(of: ",", with: "."), !text.isEmpty else { return nil }
        return Double(text)
    }

    /// Peso para convertir kg a %: el de este registro o, si no se escribió, el último registrado.
    private var refWeightKg: Double? {
        if let typed = parse(.weight), typed > 0 { return WeightUnit.toKg(typed) }
        return BodyStats.latest(all, { $0.weightKg })
    }

    /// Valor como se guarda: kg para el peso, % para las masas (aunque se escriban en kg).
    private func stored(_ metric: BodyMetric) -> Double? {
        guard let value = parse(metric) else { return nil }
        if inKg.contains(metric) {
            guard let ref = refWeightKg else { return nil }
            return BodyStats.percent(kg: WeightUnit.toKg(value), of: ref)
        }
        return metric.toStored(value)
    }

    private func error(_ metric: BodyMetric) -> String? {
        guard let text = texts[metric], !text.isEmpty else { return nil }
        guard parse(metric) != nil else { return "Número no válido" }
        if inKg.contains(metric) {
            guard let percent = stored(metric) else { return "Escribe tu peso para calcularlo" }
            return metric.range.contains(percent) ? nil
                : "Entre \(BodyStats.number(metric.range.lowerBound)) y \(BodyStats.number(metric.range.upperBound)) % de tu peso"
        }
        let value = parse(metric) ?? 0
        return metric.range.contains(value) ? nil : "Entre \(BodyStats.number(metric.range.lowerBound)) y \(BodyStats.number(metric.range.upperBound)) \(metric.unit)"
    }

    private static func decimals(_ value: Double) -> String {
        var text = String(format: "%.2f", value)
        while text.hasSuffix("0") { text.removeLast() }
        if text.hasSuffix(".") { text.removeLast() }
        return text
    }

    /// Cambia la masa entre % y kg convirtiendo lo ya escrito.
    private func toggleUnit(_ metric: BodyMetric) {
        if let value = parse(metric), let ref = refWeightKg {
            if inKg.contains(metric) {
                if let percent = BodyStats.percent(kg: WeightUnit.toKg(value), of: ref) { texts[metric] = Self.decimals(percent) }
            } else {
                texts[metric] = Self.decimals(WeightUnit.fromKg(BodyStats.kg(percent: value, of: ref)))
            }
        }
        if inKg.contains(metric) { inKg.remove(metric) } else { inKg.insert(metric) }
    }

    private var valid: Bool {
        BodyMetric.allCases.allSatisfy { error($0) == nil } && BodyMetric.allCases.contains { parse($0) != nil }
    }

    var body: some View {
        Form {
            Section {
                DatePicker("Fecha", selection: $date, in: ...Date.now, displayedComponents: .date)
                    .environment(\.locale, Locale(identifier: "es_MX"))
            }
            Section("Peso y estatura") {
                field(.weight)
                field(.height)
            }
            Section {
                ForEach(Self.masses) { field($0) }
            } header: {
                Text("Datos corporales")
            } footer: {
                Text(refWeightKg == nil
                     ? "Escribe tu peso para capturar las masas en \(WeightUnit.label)."
                     : "Toca % o \(WeightUnit.label) para cambiar cómo capturas cada masa; se guarda en % de tu peso.")
            }
            Section("Medidas") {
                field(.chest)
                field(.waist)
                field(.hip)
                field(.arm)
                field(.leg)
            }
        }
        .navigationTitle(entry == nil ? "Nuevo registro" : "Editar registro")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            guard !loaded else { return }
            loaded = true
            if let entry {
                date = entry.date
                for metric in BodyMetric.allCases {
                    if let value = metric.value(entry) { texts[metric] = BodyStats.number(value) }
                }
            } else if let lastHeight {
                texts[.height] = BodyStats.number(lastHeight)
            }
        }
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Guardar") { save() }.disabled(!valid)
            }
            ToolbarItemGroup(placement: .keyboard) {
                Spacer()
                Button("Listo") { Keyboard.hide() }
            }
        }
    }

    private func field(_ metric: BodyMetric) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack {
                Text(metric.label)
                Spacer()
                TextField("—", text: Binding(get: { texts[metric] ?? "" }, set: { texts[metric] = $0 }))
                    .keyboardType(.decimalPad)
                    .multilineTextAlignment(.trailing)
                    .frame(maxWidth: 90)
                if Self.masses.contains(metric) {
                    Button(inKg.contains(metric) ? WeightUnit.label : "%") { toggleUnit(metric) }
                        .buttonStyle(.borderless)
                        .disabled(refWeightKg == nil && !inKg.contains(metric))
                        .frame(width: 28, alignment: .leading)
                        .accessibilityLabel(inKg.contains(metric) ? "En \(WeightUnit.label). Cambiar a porcentaje" : "En porcentaje. Cambiar a \(WeightUnit.label)")
                } else {
                    Text(metric.unit).foregroundStyle(Palette.muted).frame(width: 28, alignment: .leading)
                }
            }
            if let error = error(metric) { Text(error).font(.caption).foregroundStyle(Palette.red) }
        }
    }

    private func save() {
        let day = Challenges.text(date)
        let target: BodyEntry
        if let entry {
            target = entry
            target.day = day
        } else if let existing = all.first(where: { $0.day == day }) {
            target = existing
        } else {
            target = BodyEntry(day: day)
            context.insert(target)
        }
        for metric in BodyMetric.allCases {
            if entry != nil || parse(metric) != nil {
                target[keyPath: metric.keyPath] = stored(metric)
            }
        }
        try? context.save()
        dismiss()
    }
}
