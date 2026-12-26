import SwiftUI

struct CatalogView: View {
    @State private var query = ""

    var body: some View {
        NavigationStack {
            let results = Catalog.search(query)
            List {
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
            .overlay {
                if results.isEmpty { ContentUnavailableView.search(text: query) }
            }
        }
    }
}

struct ExerciseDetailView: View {
    let exercise: CatalogExercise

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
    }
}
