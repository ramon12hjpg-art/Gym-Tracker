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
                    ForEach(BodyMetric.allCases) { Text($0.shortLabel).tag($0) }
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
        if let bmi = BodyStats.bmi(entries) {
            Text("IMC \(String(format: "%.1f", bmi)) · \(BodyStats.bmiLabel(bmi))").foregroundStyle(Palette.muted)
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
    case weight, fat, muscle, height, chest, waist, hip, arm, leg
    var id: String { rawValue }

    var label: String {
        switch self {
        case .weight: "Peso"
        case .fat: "Grasa corporal"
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
        case .muscle: "Músculo"
        default: label
        }
    }

    var unit: String {
        switch self {
        case .weight: WeightUnit.label
        case .fat, .muscle: "%"
        default: "cm"
        }
    }

    var keyPath: ReferenceWritableKeyPath<BodyEntry, Double?> {
        switch self {
        case .weight: \.weightKg
        case .fat: \.bodyFatPercent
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
    @State private var loaded = false

    private func parse(_ metric: BodyMetric) -> Double? {
        guard let text = texts[metric]?.replacingOccurrences(of: ",", with: "."), !text.isEmpty else { return nil }
        return Double(text)
    }

    private func error(_ metric: BodyMetric) -> String? {
        guard let text = texts[metric], !text.isEmpty else { return nil }
        guard let value = parse(metric) else { return "Número no válido" }
        return metric.range.contains(value) ? nil : "Entre \(BodyStats.number(metric.range.lowerBound)) y \(BodyStats.number(metric.range.upperBound)) \(metric.unit)"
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
            Section("Peso y composición") {
                field(.weight)
                field(.fat)
                field(.muscle)
                field(.height)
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
                Text(metric.unit).foregroundStyle(Palette.muted).frame(width: 28, alignment: .leading)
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
                target[keyPath: metric.keyPath] = parse(metric).map(metric.toStored)
            }
        }
        try? context.save()
        dismiss()
    }
}
