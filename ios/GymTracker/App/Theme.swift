import SwiftUI

/// Misma paleta que la app de Android (ui/theme/Theme.kt): verde como único acento, grafito cálido.
enum Palette {
    static let green = Color(hex: 0x4ADE80)
    static let red = Color(hex: 0xF87171)
    static let purple = Color(hex: 0xA78BFA)
    static let background = Color(hex: 0x121110)
    static let surface = Color(hex: 0x1B1A18)
    static let surfaceHigh = Color(hex: 0x262421)
    static let surfaceHighest = Color(hex: 0x322F2B)
    static let muted = Color(hex: 0xB5ADA3)
}

extension Color {
    init(hex: UInt32) {
        self.init(
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255
        )
    }
}

/// Etiqueta de sección en mayúsculas, como en Android.
struct SectionLabel: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text.uppercased())
            .font(.caption.weight(.semibold))
            .tracking(0.8)
            .foregroundStyle(Palette.muted)
    }
}

/// Botón verde de acción principal.
struct PrimaryButton: View {
    let title: String
    let systemImage: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Label(title, systemImage: systemImage)
                .font(.headline)
                .frame(maxWidth: .infinity, minHeight: 52)
        }
        .buttonStyle(.borderedProminent)
        .tint(Palette.green)
        .foregroundStyle(Color.black)
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }
}

extension Font {
    /// Números grandes con la letra condensada del sistema (equivale a StatNumberStyle).
    static let statNumber = Font.system(size: 34, weight: .bold).width(.condensed).monospacedDigit()
}
