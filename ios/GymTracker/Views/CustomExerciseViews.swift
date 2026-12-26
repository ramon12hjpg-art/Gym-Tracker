import SwiftUI
import SwiftData
import PhotosUI

/// Crear o editar un ejercicio propio. Archivar lo oculta de las listas sin borrar su historial.
struct CustomExerciseForm: View {
    var exercise: CustomExercise?
    var onCreated: ((CatalogExercise) -> Void)? = nil
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Query private var all: [CustomExercise]
    @State private var name = ""
    @State private var group = "PECHO"
    @State private var type = "REPS"
    @State private var equipment = ""
    @State private var archived = false
    @State private var photoItem: PhotosPickerItem?
    @State private var newPhoto: UIImage?
    @State private var removePhoto = false
    @State private var loaded = false
    @State private var error: String?

    private static let equipments = ["BARRA", "MANCUERNA", "POLEA", "MAQUINA", "SMITH", "BARRA_Z", "PESO_CORPORAL", "PESA_RUSA", "OTRO"]

    private var trimmed: String { name.trimmingCharacters(in: .whitespaces) }

    private var nameError: String? {
        if trimmed.isEmpty { return nil }
        if trimmed.count > 60 { return "Máximo 60 caracteres" }
        let taken = all.contains { $0 !== exercise && !$0.archived && $0.name.compare(trimmed, options: [.caseInsensitive, .diacriticInsensitive]) == .orderedSame }
            || Catalog.all.contains { $0.name.compare(trimmed, options: [.caseInsensitive, .diacriticInsensitive]) == .orderedSame }
        return taken ? "Ya existe un ejercicio con ese nombre" : nil
    }

    var body: some View {
        Form {
            Section {
                TextField("Nombre", text: $name)
                if let nameError { Text(nameError).font(.footnote).foregroundStyle(Palette.red) }
                Picker("Grupo muscular", selection: $group) {
                    ForEach(MuscleGroups.order, id: \.self) { Text(MuscleGroups.displayName($0)).tag($0) }
                }
                Picker("Se registra por", selection: $type) {
                    Text("Repeticiones").tag("REPS")
                    Text("Tiempo").tag("TIME")
                }
                Picker("Equipo", selection: $equipment) {
                    Text("Sin especificar").tag("")
                    ForEach(Self.equipments, id: \.self) { Text(Equipments.displayName($0)).tag($0) }
                }
            }
            Section {
                if let image = currentImage {
                    Image(uiImage: image).resizable().scaledToFit().frame(maxHeight: 200)
                }
                PhotosPicker(selection: $photoItem, matching: .images) {
                    Label(currentImage == nil ? "Elegir foto" : "Cambiar foto", systemImage: "photo")
                }
                if currentImage != nil {
                    Button("Quitar foto", role: .destructive) {
                        newPhoto = nil
                        removePhoto = true
                    }
                }
            } header: {
                SectionLabel("Foto")
            } footer: {
                Text("Se ve en las listas, la rutina y el entrenamiento.")
            }
            if exercise != nil {
                Section {
                    Toggle("Archivado", isOn: $archived)
                } footer: {
                    Text("Un ejercicio archivado no aparece al elegir ejercicios; su historial se conserva.")
                }
            }
            if let error { Section { Text(error).foregroundStyle(Palette.red) } }
        }
        .navigationTitle(exercise == nil ? "Nuevo ejercicio" : "Editar ejercicio")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Guardar", action: save).disabled(trimmed.isEmpty || nameError != nil)
            }
        }
        .onAppear {
            guard !loaded, let exercise else { loaded = true; return }
            name = exercise.name
            group = exercise.group
            type = exercise.type
            equipment = exercise.equipment ?? ""
            archived = exercise.archived
            loaded = true
        }
        .onChange(of: photoItem) { _, item in
            guard let item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self), let image = UIImage(data: data) {
                    newPhoto = image
                    removePhoto = false
                } else {
                    error = "No se pudo leer la foto"
                }
                photoItem = nil
            }
        }
    }

    private var currentImage: UIImage? {
        if let newPhoto { return newPhoto }
        if removePhoto { return nil }
        return exercise?.photoFileName.flatMap { PhotoStore.image($0) }
    }

    private func save() {
        do {
            let target: CustomExercise
            if let exercise {
                target = exercise
            } else {
                let keys = Set(all.map(\.key))
                target = CustomExercise(key: CustomExercise.newKey(for: trimmed, existing: keys), name: trimmed, group: group)
                context.insert(target)
            }
            target.name = trimmed
            target.group = group
            target.type = type
            target.equipment = equipment.isEmpty ? nil : equipment
            target.archived = archived
            // La foto anterior se deja en Documents/photos: nunca se borra un archivo sin que se pida.
            if let newPhoto {
                target.photoFileName = try PhotoStore.save(newPhoto)
            } else if removePhoto {
                target.photoFileName = nil
            }
            try context.save()
            Catalog.refreshCustom(context)
            onCreated?(target.asCatalog)
            dismiss()
        } catch {
            self.error = "No se pudo guardar el ejercicio"
        }
    }
}

/// Ejercicios propios archivados, para editarlos o desarchivarlos.
struct ArchivedExercisesView: View {
    @Query(filter: #Predicate<CustomExercise> { $0.archived }, sort: \CustomExercise.name) private var archived: [CustomExercise]
    @State private var editing: CustomExercise?

    var body: some View {
        List {
            if archived.isEmpty {
                Text("No tienes ejercicios archivados.").foregroundStyle(Palette.muted)
            }
            ForEach(archived) { exercise in
                Button { editing = exercise } label: {
                    HStack(spacing: 12) {
                        ExerciseThumb(key: exercise.key, size: 40)
                        Text(exercise.name).foregroundStyle(.primary)
                    }
                }
            }
        }
        .navigationTitle("Archivados")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(item: $editing) { exercise in
            NavigationStack { CustomExerciseForm(exercise: exercise) }
        }
    }
}
