import SwiftUI
import SwiftData

/// Récords guardados a mano, agrupados por ejercicio (el más reciente primero). Tocar uno lo edita.
struct SavedRecordsSection: View {
    let records: [PersonalRecord]
    let onEdit: (PersonalRecord) -> Void

    var body: some View {
        let groups = Dictionary(grouping: records, by: \.exerciseKey).values
            .map { $0.sorted { $0.day > $1.day } }
            .sorted { ($0.first?.day ?? "") > ($1.first?.day ?? "") }
        Section {
            if records.isEmpty {
                Text("Registra tus mejores marcas con + o guarda una serie desde el entrenamiento con \"Guardar en récords\".")
                    .font(.subheadline).foregroundStyle(Palette.muted)
            }
            ForEach(groups, id: \.first!.persistentModelID) { group in
                ForEach(Array(group.enumerated()), id: \.element.persistentModelID) { index, record in
                    Button { onEdit(record) } label: {
                        HStack(spacing: 12) {
                            if index == 0 {
                                ExerciseThumb(key: record.exerciseKey, size: 40)
                            } else {
                                Color.clear.frame(width: 40, height: 1)
                            }
                            VStack(alignment: .leading, spacing: 2) {
                                if index == 0 { Text(record.name).font(.subheadline.weight(.semibold)) }
                                Text(record.valueLabel).font(.headline.monospacedDigit())
                                if !record.note.isEmpty {
                                    Text(record.note).font(.caption).foregroundStyle(Palette.muted)
                                }
                            }
                            Spacer()
                            Text(RecordsView.date.string(from: record.date)).font(.caption).foregroundStyle(Palette.muted)
                        }
                        .contentShape(Rectangle())
                    }
                    .foregroundStyle(.primary)
                }
            }
        } header: {
            SectionLabel("Guardados a mano")
        }
    }
}

/// Nuevo récord o editar uno guardado (con opción de eliminarlo, con confirmación).
struct PersonalRecordForm: View {
    let record: PersonalRecord?
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var exerciseKey = ""
    @State private var name = ""
    @State private var weight = ""
    @State private var reps = ""
    @State private var date = Date.now
    @State private var note = ""
    @State private var picking = false
    @State private var confirmDelete = false
    @State private var loaded = false

    private var repsValue: Int { Int(reps) ?? 0 }
    private var weightValue: Double? {
        weight.isEmpty ? 0 : Double(weight.replacingOccurrences(of: ",", with: "."))
    }
    private var valid: Bool {
        !exerciseKey.isEmpty && repsValue > 0 && repsValue < 10_000 && (weightValue ?? -1) >= 0
            && WeightUnit.toKg(weightValue ?? 0) <= 1000
    }

    var body: some View {
        Form {
            Section {
                Button { picking = true } label: {
                    HStack {
                        Text("Ejercicio").foregroundStyle(.primary)
                        Spacer()
                        Text(name.isEmpty ? "Elegir" : name).foregroundStyle(name.isEmpty ? Palette.green : Palette.muted)
                            .lineLimit(1)
                    }
                }
                HStack {
                    Text("Peso")
                    Spacer()
                    TextField("0", text: $weight).keyboardType(.decimalPad).multilineTextAlignment(.trailing).frame(maxWidth: 90)
                    Text(WeightUnit.label).foregroundStyle(Palette.muted).frame(width: 28, alignment: .leading)
                }
                if weightValue == nil { Text("Número no válido").font(.caption).foregroundStyle(Palette.red) }
                HStack {
                    Text("Reps")
                    Spacer()
                    TextField("0", text: $reps).keyboardType(.numberPad).multilineTextAlignment(.trailing).frame(maxWidth: 90)
                    Color.clear.frame(width: 28, height: 1)
                }
                DatePicker("Fecha", selection: $date, in: ...Date.now, displayedComponents: .date)
                    .environment(\.locale, Locale(identifier: "es_MX"))
                TextField("Nota (opcional)", text: $note)
                    .onChange(of: note) { _, new in if new.count > 200 { note = String(new.prefix(200)) } }
            } footer: {
                Text("Deja el peso vacío si el ejercicio es sin peso.")
            }
            if record != nil {
                Section {
                    Button("Eliminar récord", role: .destructive) { confirmDelete = true }
                }
            }
        }
        .navigationTitle(record == nil ? "Nuevo récord" : "Editar récord")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) { Button("Guardar", action: save).disabled(!valid) }
            ToolbarItemGroup(placement: .keyboard) {
                Spacer()
                Button("Listo") { Keyboard.hide() }
            }
        }
        .sheet(isPresented: $picking) {
            CatalogPicker { exercise in
                exerciseKey = exercise.key
                name = exercise.name
            }
        }
        .confirmationDialog("¿Eliminar este récord?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Eliminar", role: .destructive) {
                if let record {
                    context.delete(record)
                    try? context.save()
                }
                dismiss()
            }
        } message: {
            Text("No se puede deshacer.")
        }
        .onAppear {
            guard !loaded, let record else { loaded = true; return }
            exerciseKey = record.exerciseKey
            name = record.name
            weight = record.weightKg > 0 ? Format.w(record.weightKg) : ""
            reps = String(record.reps)
            date = record.date
            note = record.note
            loaded = true
        }
    }

    private func save() {
        let kg = WeightUnit.toKg(weightValue ?? 0)
        let day = Challenges.text(date)
        let trimmed = note.trimmingCharacters(in: .whitespaces)
        if let record {
            record.exerciseKey = exerciseKey
            record.name = name
            record.weightKg = kg
            record.reps = repsValue
            record.day = day
            record.note = trimmed
        } else {
            context.insert(PersonalRecord(exerciseKey: exerciseKey, name: name, weightKg: kg, reps: repsValue, day: day, note: trimmed))
        }
        try? context.save()
        dismiss()
    }
}
