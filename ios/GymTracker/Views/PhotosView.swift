import SwiftUI
import SwiftData
import PhotosUI

/// Fotos de progreso: cuadrícula por fecha, tomar con la cámara de la app o elegir varias de la
/// galería (con su fecha original) y comparar dos.
struct PhotosView: View {
    @Environment(\.modelContext) private var context
    @Query(sort: \ProgressPhoto.day, order: .reverse) private var photos: [ProgressPhoto]
    @State private var items: [PhotosPickerItem] = []
    @State private var picking = false
    @State private var showCamera = false
    @State private var captured: UIImage?
    @State private var importing = false
    @State private var notice: String?
    @State private var newImage: IdentifiedImage?
    @State private var comparing = false
    @State private var selection: [ProgressPhoto] = []
    @State private var showCompare = false
    @State private var error: String?

    private let columns = [GridItem(.adaptive(minimum: 100), spacing: 4)]

    var body: some View {
        ScrollView {
            if photos.isEmpty {
                VStack(spacing: 10) {
                    Image(systemName: "photo.on.rectangle").font(.system(size: 40)).foregroundStyle(Palette.muted)
                    Text("Sin fotos de progreso").font(.headline)
                    Text("Toma una foto cada pocas semanas, con la misma luz y pose, para ver tu cambio.")
                        .font(.subheadline).foregroundStyle(Palette.muted).multilineTextAlignment(.center)
                }
                .padding(40)
            }
            if comparing {
                Text(selection.count < 2 ? "Elige 2 fotos para comparar (\(selection.count) de 2)" : "Listo")
                    .font(.subheadline).foregroundStyle(Palette.muted).padding(.top, 8)
            }
            if let error { Text(error).foregroundStyle(Palette.red).padding() }
            if importing { ProgressView("Agregando fotos…").padding() }
            if let notice { Text(notice).font(.subheadline).foregroundStyle(Palette.muted).padding(.top, 8) }
            LazyVGrid(columns: columns, spacing: 4) {
                ForEach(photos) { photo in
                    if comparing {
                        Button { toggle(photo) } label: { thumb(photo) }
                            .overlay(alignment: .topTrailing) {
                                Image(systemName: selection.contains(photo) ? "checkmark.circle.fill" : "circle")
                                    .font(.title3).foregroundStyle(selection.contains(photo) ? Palette.green : .white)
                                    .padding(6)
                            }
                    } else {
                        NavigationLink { PhotoDetailView(photo: photo) } label: { thumb(photo) }
                    }
                }
            }
            .padding(.horizontal, 4)
        }
        .navigationTitle("Fotos")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .confirmationAction) {
                if photos.count >= 2 {
                    Button(comparing ? "Cancelar" : "Comparar") {
                        comparing.toggle()
                        selection = []
                    }
                }
                Menu {
                    if CameraModel.available {
                        Button { showCamera = true } label: { Label("Tomar foto", systemImage: "camera") }
                    }
                    Button { picking = true } label: { Label("Elegir de la galería", systemImage: "photo.on.rectangle") }
                } label: {
                    Image(systemName: "plus")
                }
                .accessibilityLabel("Agregar foto")
                .disabled(importing)
            }
        }
        .photosPicker(isPresented: $picking, selection: $items, maxSelectionCount: 30, matching: .images)
        .onChange(of: items) { _, new in
            guard !new.isEmpty else { return }
            items = []
            Task { await add(new) }
        }
        .fullScreenCover(isPresented: $showCamera, onDismiss: {
            if let captured { newImage = IdentifiedImage(image: captured, date: .now) }
            captured = nil
        }) {
            ProgressCameraView(guideFile: photos.first?.fileName) { image in
                captured = image
                showCamera = false
            }
        }
        .sheet(item: $newImage) { wrapped in
            NavigationStack { NewPhotoView(image: wrapped.image, date: wrapped.date) }
        }
        .navigationDestination(isPresented: $showCompare) {
            if selection.count == 2 { PhotoCompareView(first: selection[0], second: selection[1]) }
        }
        .onChange(of: showCompare) { _, shown in
            if !shown {
                comparing = false
                selection = []
            }
        }
    }

    /// Una foto se revisa antes de guardar; varias se guardan directo, cada una con la fecha en que se
    /// tomó (EXIF) o la de hoy si no la trae.
    private func add(_ picked: [PhotosPickerItem]) async {
        error = nil
        notice = nil
        if picked.count == 1 {
            if let data = try? await picked[0].loadTransferable(type: Data.self), let image = UIImage(data: data) {
                newImage = IdentifiedImage(image: image, date: PhotoMetadata.originalDate(data) ?? .now)
            } else {
                error = "No se pudo leer la foto"
            }
            return
        }
        importing = true
        var added = 0, failed = 0, undated = 0
        for item in picked {
            guard let data = try? await item.loadTransferable(type: Data.self) else { failed += 1; continue }
            let date = PhotoMetadata.originalDate(data)
            let name: String? = await Task.detached {
                guard let image = UIImage(data: data) else { return nil }
                return try? PhotoStore.save(image)
            }.value
            guard let name else { failed += 1; continue }
            if date == nil { undated += 1 }
            context.insert(ProgressPhoto(fileName: name, day: Challenges.text(date ?? .now), note: ""))
            added += 1
        }
        try? context.save()
        importing = false
        var text = added == 1 ? "Se agregó 1 foto." : "Se agregaron \(added) fotos."
        if undated > 0 { text += " \(undated) sin fecha guardada quedaron con la de hoy." }
        if failed > 0 { text += " \(failed) no se pudieron leer." }
        notice = text
    }

    private func toggle(_ photo: ProgressPhoto) {
        if let index = selection.firstIndex(of: photo) {
            selection.remove(at: index)
        } else if selection.count < 2 {
            selection.append(photo)
            if selection.count == 2 { showCompare = true }
        }
    }

    private func thumb(_ photo: ProgressPhoto) -> some View {
        ZStack(alignment: .bottomLeading) {
            PhotoImage(fileName: photo.fileName)
                .frame(minWidth: 100, minHeight: 133)
                .clipped()
            Text(Self.short.string(from: photo.date))
                .font(.caption2.weight(.semibold))
                .padding(.horizontal, 6).padding(.vertical, 3)
                .background(.black.opacity(0.55), in: Capsule())
                .foregroundStyle(.white)
                .padding(5)
        }
        .aspectRatio(3 / 4, contentMode: .fit)
        .clipShape(RoundedRectangle(cornerRadius: 6))
        .accessibilityLabel("Foto del \(Format.longDate.string(from: photo.date))")
    }

    static let short: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "es_MX")
        f.dateFormat = "d MMM yy"
        return f
    }()
}

private struct IdentifiedImage: Identifiable {
    let image: UIImage
    let date: Date
    let id = UUID()
}

/// Imagen de una foto guardada, cargada fuera del hilo principal.
struct PhotoImage: View {
    let fileName: String
    var fit = false
    @State private var image: UIImage?
    @State private var missing = false

    var body: some View {
        Group {
            if let image {
                if fit {
                    Image(uiImage: image).resizable().scaledToFit()
                } else {
                    Image(uiImage: image).resizable().scaledToFill()
                }
            } else if missing {
                ZStack {
                    Palette.surfaceHigh
                    Image(systemName: "photo.badge.exclamationmark").foregroundStyle(Palette.muted)
                }
            } else {
                Palette.surfaceHigh
            }
        }
        .task(id: fileName) {
            let name = fileName
            let loaded = await Task.detached { PhotoStore.image(name) }.value
            image = loaded
            missing = loaded == nil
        }
    }
}

struct NewPhotoView: View {
    let image: UIImage
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var date: Date
    @State private var note = ""
    @State private var error: String?

    init(image: UIImage, date: Date = .now) {
        self.image = image
        _date = State(initialValue: min(date, .now))
    }

    var body: some View {
        Form {
            Section {
                Image(uiImage: image).resizable().scaledToFit().frame(maxHeight: 320)
            }
            Section {
                DatePicker("Fecha", selection: $date, in: ...Date.now, displayedComponents: .date)
                    .environment(\.locale, Locale(identifier: "es_MX"))
                TextField("Nota (opcional)", text: $note)
            } footer: {
                Text("La foto se guarda solo en este iPhone.")
            }
            if let error { Section { Text(error).foregroundStyle(Palette.red) } }
        }
        .navigationTitle("Nueva foto")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Guardar") {
                    do {
                        let name = try PhotoStore.save(image)
                        context.insert(ProgressPhoto(fileName: name, day: Challenges.text(date), note: note.trimmingCharacters(in: .whitespaces)))
                        try context.save()
                        dismiss()
                    } catch {
                        self.error = "No se pudo guardar la foto"
                    }
                }
            }
        }
    }
}

struct PhotoDetailView: View {
    @Bindable var photo: ProgressPhoto
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Query private var bodyEntries: [BodyEntry]
    @State private var confirmDelete = false

    var body: some View {
        List {
            Section {
                PhotoImage(fileName: photo.fileName, fit: true)
                    .listRowInsets(EdgeInsets())
            }
            Section {
                LabeledContent("Fecha", value: Format.longDate.string(from: photo.date).capitalized)
                if let weight = PhotoCompare.weightNear(bodyEntries, day: photo.day) {
                    LabeledContent("Peso cercano", value: "\(Format.weight(weight))")
                }
                TextField("Nota", text: $photo.note)
                    .onSubmit { try? context.save() }
            }
            Section {
                Button("Eliminar foto", role: .destructive) { confirmDelete = true }
            }
        }
        .navigationTitle("Foto")
        .navigationBarTitleDisplayMode(.inline)
        .onDisappear { try? context.save() }
        .alert("¿Eliminar esta foto?", isPresented: $confirmDelete) {
            Button("Eliminar", role: .destructive) {
                let name = photo.fileName
                dismiss()
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                    context.delete(photo)
                    try? context.save()
                    PhotoStore.delete(name)
                }
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Se borra de este iPhone. No se puede deshacer.")
        }
    }
}

/// Dos fotos lado a lado: antes (la más vieja) y después, con días entre ellas y pesos cercanos.
struct PhotoCompareView: View {
    let first: ProgressPhoto
    let second: ProgressPhoto
    @Query private var bodyEntries: [BodyEntry]

    var body: some View {
        let before = first.day <= second.day ? first : second
        let after = first.day <= second.day ? second : first
        let w1 = PhotoCompare.weightNear(bodyEntries, day: before.day)
        let w2 = PhotoCompare.weightNear(bodyEntries, day: after.day)
        ScrollView {
            VStack(spacing: 12) {
                HStack(spacing: 6) {
                    column(before, label: "Antes", weight: w1)
                    column(after, label: "Después", weight: w2)
                }
                Text(PhotoCompare.daysLabel(before.day, after.day)).font(.headline)
                if let w1, let w2 {
                    let change = w2 - w1
                    Text(change == 0 ? "Mismo peso" : "\(change > 0 ? "+" : "")\(Format.weight(change))")
                        .foregroundStyle(Palette.muted)
                }
            }
            .padding(8)
        }
        .navigationTitle("Comparar")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func column(_ photo: ProgressPhoto, label: String, weight: Double?) -> some View {
        VStack(spacing: 6) {
            PhotoImage(fileName: photo.fileName, fit: true)
                .clipShape(RoundedRectangle(cornerRadius: 8))
            Text(label).font(.subheadline.weight(.semibold))
            Text(PhotosView.short.string(from: photo.date)).font(.caption).foregroundStyle(Palette.muted)
            if let weight { Text("\(Format.weight(weight))").font(.caption).foregroundStyle(Palette.muted) }
        }
        .frame(maxWidth: .infinity)
    }
}
