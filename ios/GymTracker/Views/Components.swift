import SwiftUI
import UIKit

/// Foto pequeña del ejercicio (o un ícono si no tiene).
struct ExerciseThumb: View {
    let key: String
    var size: CGFloat = 48
    var body: some View {
        Group {
            if let image = Catalog.image(key) {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                Image(systemName: "dumbbell.fill").foregroundStyle(Palette.muted)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Palette.surfaceHigh)
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: 10))
        .accessibilityHidden(true)
    }
}

/// Campo numérico grande para peso, repeticiones o segundos.
struct NumberField: View {
    let placeholder: String
    @Binding var text: String
    var decimal = false
    var body: some View {
        TextField(placeholder, text: $text)
            .keyboardType(decimal ? .decimalPad : .numberPad)
            .multilineTextAlignment(.center)
            .font(.title3.weight(.bold).width(.condensed).monospacedDigit())
            .frame(minWidth: 64, minHeight: 48)
            .background(Palette.surfaceHigh, in: RoundedRectangle(cornerRadius: 10))
            .accessibilityLabel(placeholder)
    }
}

enum Keyboard {
    static func hide() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }
}

/// Lista de ejercicios del catálogo para elegir uno.
struct CatalogPicker: View {
    let onPick: (CatalogExercise) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""

    var body: some View {
        NavigationStack {
            List(Catalog.search(query)) { exercise in
                Button {
                    onPick(exercise)
                    dismiss()
                } label: {
                    HStack(spacing: 12) {
                        ExerciseThumb(key: exercise.key)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(exercise.name).foregroundStyle(.primary)
                            Text([exercise.groupName, exercise.equipmentName].compactMap { $0 }.joined(separator: " · "))
                                .font(.subheadline).foregroundStyle(Palette.muted)
                        }
                    }
                }
            }
            .listStyle(.plain)
            .searchable(text: $query, prompt: "Buscar ejercicio")
            .navigationTitle("Agregar ejercicio")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            }
        }
    }
}
