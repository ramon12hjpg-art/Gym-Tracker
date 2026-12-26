import SwiftUI
import SwiftData

struct PublishedRoutineRow: View {
    let routine: PublishedRoutine
    var showAuthor = true

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(routine.title).font(.headline)
            Text(details).font(.subheadline).foregroundStyle(Palette.muted)
        }
        .padding(.vertical, 2)
    }

    private var details: String {
        var parts: [String] = []
        if showAuthor, let author = routine.author { parts.append("@\(author.username)") }
        parts.append(routine.days == 1 ? "1 día" : "\(routine.days) días")
        if let goal = routine.goal { parts.append(goal.label) }
        if let level = routine.level { parts.append(level.label) }
        parts.append(routine.copies == 1 ? "1 copia" : "\(routine.copies) copias")
        return parts.joined(separator: " · ")
    }
}

/// Detalle de una rutina publicada: días y ejercicios, copiarla a mi rutina o borrarla si es mía.
struct PublishedRoutineDetailView: View {
    let routineId: String
    var onDeleted: (() -> Void)? = nil
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var routine: PublishedRoutine?
    @State private var error: String?
    @State private var message: String?
    @State private var confirmCopy = false
    @State private var confirmDelete = false
    @State private var openUser: SocialUser?

    var body: some View {
        List {
            if let error {
                Section {
                    Text(error).foregroundStyle(Palette.red)
                    Button("Reintentar") { Task { await load() } }
                }
            }
            if let routine {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(routine.title).font(.title3.bold())
                        PublishedRoutineRow(routine: routine, showAuthor: false)
                            .font(.subheadline)
                        if !routine.description.isEmpty { Text(routine.description).padding(.top, 4) }
                    }
                    if let author = routine.author {
                        Button {
                            openUser = author
                        } label: {
                            HStack(spacing: 10) {
                                AvatarView(user: author, size: 32)
                                Text("Publicada por \(author.displayName)").font(.subheadline)
                            }
                        }
                        .foregroundStyle(.primary)
                    }
                }
                if let shared = routine.routine {
                    ForEach(shared.days.filter { !$0.exercises.isEmpty }, id: \.day) { day in
                        Section {
                            ForEach(Array(day.exercises.enumerated()), id: \.offset) { _, exercise in
                                HStack(spacing: 12) {
                                    if let key = RoutineCopy.catalogKey(for: exercise) {
                                        ExerciseThumb(key: key, size: 36)
                                    }
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(exercise.name)
                                        Text(MuscleGroups.displayName(exercise.group)).font(.caption).foregroundStyle(Palette.muted)
                                    }
                                }
                            }
                        } header: {
                            SectionLabel(WeekDays.name(day.day))
                        }
                    }
                    Section {
                        Button("Copiar a mi rutina") { confirmCopy = true }
                        if let message { Text(message).font(.footnote).foregroundStyle(Palette.muted) }
                        if routine.isMine {
                            Button("Borrar rutina publicada", role: .destructive) { confirmDelete = true }
                        }
                    } footer: {
                        let missing = RoutineCopy.missingCount(shared)
                        if missing > 0 {
                            Text(missing == 1
                                 ? "1 ejercicio es propio de quien la publicó y no está en el catálogo: no se copiará."
                                 : "\(missing) ejercicios son propios de quien la publicó y no están en el catálogo: no se copiarán.")
                        }
                    }
                }
            }
        }
        .overlay { if routine == nil && error == nil { ProgressView() } }
        .task { if routine == nil { await load() } }
        .navigationTitle("Rutina")
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(item: $openUser) { ProfileView(userId: $0.id) }
        .alert("¿Reemplazar tu rutina?", isPresented: $confirmCopy) {
            Button("Reemplazar", role: .destructive) { Task { await copy() } }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Tu rutina semanal actual se cambia por esta. Tu historial de entrenamientos no se toca.")
        }
        .alert("¿Borrar la rutina publicada?", isPresented: $confirmDelete) {
            Button("Borrar", role: .destructive) { Task { await delete() } }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Se borra del servidor. Tu rutina semanal no cambia.")
        }
    }

    private func load() async {
        do {
            routine = try await SocialService.publishedRoutine(routineId)
            error = nil
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
    }

    private func copy() async {
        guard let routine, let shared = routine.routine else { return }
        do {
            let copied = try RoutineCopy.replaceMyRoutine(with: shared, context: context)
            message = copied == 1 ? "Listo: se copió 1 ejercicio a tu rutina." : "Listo: se copiaron \(copied) ejercicios a tu rutina."
            await SocialService.registerCopy(routine.id)
        } catch {
            message = "No se pudo copiar la rutina."
        }
    }

    private func delete() async {
        guard let routine else { return }
        do {
            try await SocialService.deleteRoutine(routine.id)
            onDeleted?()
            dismiss()
        } catch {
            AccountStore.shared.handle(error)
            message = error.localizedDescription
        }
    }
}

/// Rutinas más copiadas de la comunidad, con filtro por objetivo y nivel.
struct PopularRoutinesView: View {
    @State private var goal: TrainingGoal?
    @State private var level: TrainingLevel?
    @State private var routines: [PublishedRoutine] = []
    @State private var loaded = false
    @State private var error: String?

    var body: some View {
        List {
            Section {
                Picker("Objetivo", selection: $goal) {
                    Text("Cualquiera").tag(TrainingGoal?.none)
                    ForEach(TrainingGoal.allCases) { Text($0.label).tag(TrainingGoal?.some($0)) }
                }
                Picker("Nivel", selection: $level) {
                    Text("Cualquiera").tag(TrainingLevel?.none)
                    ForEach(TrainingLevel.allCases) { Text($0.label).tag(TrainingLevel?.some($0)) }
                }
            }
            Section {
                if let error {
                    Text(error).foregroundStyle(Palette.red)
                } else if loaded && routines.isEmpty {
                    Text("Todavía no hay rutinas publicadas con esos filtros.").foregroundStyle(Palette.muted)
                }
                ForEach(routines) { routine in
                    NavigationLink {
                        PublishedRoutineDetailView(routineId: routine.id)
                    } label: {
                        PublishedRoutineRow(routine: routine)
                    }
                }
            } header: {
                SectionLabel("Más copiadas")
            }
        }
        .overlay { if !loaded && error == nil { ProgressView() } }
        .refreshable { await load() }
        .task(id: "\(goal?.rawValue ?? "")-\(level?.rawValue ?? "")") { await load() }
        .navigationTitle("Rutinas de la comunidad")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func load() async {
        do {
            routines = try await SocialService.popularRoutines(goal: goal, level: level)
            error = nil
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        loaded = true
    }
}

/// Publicar mi rutina semanal en mi perfil.
struct PublishRoutineView: View {
    var onPublished: () -> Void
    @Environment(\.dismiss) private var dismiss
    @Query(sort: \RoutineItem.position) private var items: [RoutineItem]
    @State private var title = ""
    @State private var description = ""
    @State private var goal: TrainingGoal = .muscle
    @State private var level: TrainingLevel = .beginner
    @State private var busy = false
    @State private var error: String?

    private var routine: SharedRoutine { RoutineCopy.fromMyRoutine(items) }
    private var exerciseCount: Int { routine.days.flatMap(\.exercises).count }

    var body: some View {
        Form {
            if exerciseCount == 0 {
                Section {
                    Text("Tu rutina semanal está vacía. Agrega ejercicios en la pestaña Rutina para poder publicarla.")
                        .foregroundStyle(Palette.muted)
                }
            } else {
                Section {
                    VStack(alignment: .leading, spacing: 4) {
                        TextField("Nombre de la rutina", text: $title)
                        if !title.isEmpty, let titleError = SocialRules.titleError(title) {
                            Text(titleError).font(.caption).foregroundStyle(Palette.red)
                        }
                    }
                    TextField("Descripción (opcional)", text: $description, axis: .vertical)
                        .lineLimit(2...6)
                        .onChange(of: description) { _, new in
                            if new.count > SocialRules.descriptionMax { description = String(new.prefix(SocialRules.descriptionMax)) }
                        }
                } footer: {
                    Text("Se publica tu rutina semanal actual: \(routine.trainingDays == 1 ? "1 día" : "\(routine.trainingDays) días"), \(exerciseCount) ejercicios. Cualquier persona con cuenta la puede ver y copiar.")
                }
                Section {
                    Picker("Objetivo", selection: $goal) {
                        ForEach(TrainingGoal.allCases) { Text($0.label).tag($0) }
                    }
                    Picker("Nivel", selection: $level) {
                        ForEach(TrainingLevel.allCases) { Text($0.label).tag($0) }
                    }
                }
            }
            if let error {
                Section { Text(error).foregroundStyle(Palette.red) }
            }
        }
        .navigationTitle("Publicar mi rutina")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                if busy {
                    ProgressView()
                } else {
                    Button("Publicar") { Task { await publish() } }
                        .disabled(exerciseCount == 0 || SocialRules.titleError(title) != nil)
                }
            }
        }
    }

    private func publish() async {
        busy = true
        error = nil
        do {
            try await SocialService.publishRoutine(title: title, description: description, goal: goal, level: level, routine: routine)
            onPublished()
            dismiss()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }
}
