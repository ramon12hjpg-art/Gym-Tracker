import SwiftUI
import SwiftData

struct CatalogView: View {
    @State private var query = ""
    @State private var creating = false
    @Query(sort: \CustomExercise.name) private var customs: [CustomExercise]

    var body: some View {
        NavigationStack {
            let results = Catalog.search(query)
            let mine = customs.filter { !$0.archived }.map(\.asCatalog).filter { Catalog.matches($0, query) }
            List {
                if !mine.isEmpty {
                    Section("Mis ejercicios") {
                        ForEach(mine) { exercise in
                            NavigationLink { ExerciseDetailView(exercise: exercise) } label: {
                                HStack(spacing: 12) {
                                    ExerciseThumb(key: exercise.key)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(exercise.name)
                                        Text([exercise.groupName, exercise.equipmentName].compactMap { $0 }.joined(separator: " · "))
                                            .font(.subheadline).foregroundStyle(Palette.muted)
                                    }
                                }
                            }
                        }
                    }
                }
                ForEach(MuscleGroups.order, id: \.self) { group in
                    let items = results.filter { $0.group == group }
                    if !items.isEmpty {
                        Section(MuscleGroups.displayName(group)) {
                            ForEach(items) { exercise in
                                NavigationLink { ExerciseDetailView(exercise: exercise) } label: {
                                    HStack(spacing: 12) {
                                        ExerciseThumb(key: exercise.key)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(exercise.name)
                                            if let equipment = exercise.equipmentName {
                                                Text(equipment).font(.subheadline).foregroundStyle(Palette.muted)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .listStyle(.plain)
            .searchable(text: $query, prompt: "Buscar ejercicio")
            .navigationTitle("Ejercicios")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Menu {
                        Button { creating = true } label: { Label("Crear ejercicio", systemImage: "plus") }
                        NavigationLink { ArchivedExercisesView() } label: { Label("Archivados", systemImage: "archivebox") }
                    } label: {
                        Image(systemName: "plus")
                    }
                    .accessibilityLabel("Crear ejercicio o ver archivados")
                }
            }
            .sheet(isPresented: $creating) {
                NavigationStack { CustomExerciseForm() }
            }
            .overlay {
                if results.isEmpty && mine.isEmpty { ContentUnavailableView.search(text: query) }
            }
        }
    }
}

struct ExerciseDetailView: View {
    let exercise: CatalogExercise
    @Query private var customs: [CustomExercise]
    @State private var editing = false

    private var custom: CustomExercise? { customs.first { $0.key == exercise.key } }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                let count = max(1, exercise.images ?? 1)
                TabView {
                    ForEach(0..<count, id: \.self) { index in
                        if let image = Catalog.image(exercise.key, index: index) {
                            Image(uiImage: image).resizable().scaledToFit()
                        } else {
                            Image(systemName: "photo").font(.largeTitle).foregroundStyle(Palette.muted)
                        }
                    }
                }
                .tabViewStyle(.page)
                .frame(height: 260)
                .background(Palette.surface, in: RoundedRectangle(cornerRadius: 16))
                .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 6) {
                    Text(exercise.name).font(.title.bold().width(.condensed))
                    Text([exercise.groupName, exercise.equipmentName, exercise.isTime ? "Por tiempo" : nil]
                        .compactMap { $0 }.joined(separator: " · "))
                        .foregroundStyle(Palette.muted)
                }

                VStack(alignment: .leading, spacing: 8) {
                    SectionLabel("Nota")
                    ExerciseNoteField(exerciseKey: exercise.key)
                        .padding(12)
                        .background(Palette.surface, in: RoundedRectangle(cornerRadius: 12))
                }

                NavigationLink {
                    ExerciseProgressView(key: exercise.key, name: custom?.name ?? exercise.name, isTime: exercise.isTime)
                } label: {
                    Label("Ver progreso", systemImage: "chart.line.uptrend.xyaxis")
                        .frame(maxWidth: .infinity, minHeight: 36)
                }
                .buttonStyle(.bordered)

                if !(exercise.primary ?? []).isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        SectionLabel("Músculos")
                        MuscleMap(primary: exercise.primary ?? [], secondary: exercise.secondary ?? [])
                            .frame(maxHeight: 260)
                        HStack(spacing: 14) {
                            Label("Principal", systemImage: "circle.fill").foregroundStyle(Palette.green)
                            if !(exercise.secondary ?? []).isEmpty {
                                Label("Secundario", systemImage: "circle.fill").foregroundStyle(Palette.purple)
                            }
                        }
                        .font(.caption)
                    }
                }

                if let steps = exercise.steps, !steps.isEmpty {
                    VStack(alignment: .leading, spacing: 12) {
                        SectionLabel("Cómo hacerlo")
                        ForEach(Array(steps.enumerated()), id: \.offset) { index, step in
                            HStack(alignment: .top, spacing: 12) {
                                Text("\(index + 1)").font(.headline).foregroundStyle(Palette.green).frame(width: 20)
                                Text(step)
                            }
                        }
                    }
                }
            }
            .padding(20)
        }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if custom != nil {
                ToolbarItem(placement: .confirmationAction) { Button("Editar") { editing = true } }
            }
        }
        .sheet(isPresented: $editing) {
            if let custom { NavigationStack { CustomExerciseForm(exercise: custom) } }
        }
    }
}
