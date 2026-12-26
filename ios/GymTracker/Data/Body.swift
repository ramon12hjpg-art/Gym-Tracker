import Foundation
import SwiftData

/// Registro corporal de un día (como `body_entries` de Android). Pesos en kg, medidas en cm.
/// Todos los valores son opcionales: se guarda solo lo que se midió.
@Model
final class BodyEntry {
    /// Día de calendario "yyyy-MM-dd".
    var day: String
    var weightKg: Double?
    var bodyFatPercent: Double?
    var muscleMassPercent: Double?
    /// Masa libre de grasa en % del peso (0.19.0; como `leanMassPercent` de Android).
    var leanMassPercent: Double?
    var heightCm: Double?
    var chestCm: Double?
    var waistCm: Double?
    var hipCm: Double?
    var armCm: Double?
    var legCm: Double?

    init(day: String) {
        self.day = day
    }

    var date: Date { Challenges.day(day) ?? .now }

    var isEmpty: Bool {
        [weightKg, bodyFatPercent, leanMassPercent, muscleMassPercent, heightCm, chestCm, waistCm, hipCm, armCm, legCm].allSatisfy { $0 == nil }
    }
}

enum BodyStats {
    /// Último valor registrado de una medida (las entradas vienen de la más nueva a la más vieja).
    static func latest(_ entries: [BodyEntry], _ value: (BodyEntry) -> Double?) -> Double? {
        for entry in entries.sorted(by: { $0.day > $1.day }) {
            if let v = value(entry) { return v }
        }
        return nil
    }

    /// IMC con el último peso y la última estatura.
    static func bmi(_ entries: [BodyEntry]) -> Double? {
        guard let weight = latest(entries, { $0.weightKg }), let height = latest(entries, { $0.heightCm }), height > 0 else { return nil }
        let meters = height / 100
        return weight / (meters * meters)
    }

    static func bmiLabel(_ bmi: Double) -> String {
        switch bmi {
        case ..<18.5: "Bajo peso"
        case ..<25: "Normal"
        case ..<30: "Sobrepeso"
        default: "Obesidad"
        }
    }

    /// Kilos que representa un % del peso, y al revés (para capturar las masas en kg).
    static func kg(percent: Double, of weightKg: Double) -> Double { percent * weightKg / 100 }
    static func percent(kg: Double, of weightKg: Double) -> Double? { weightKg > 0 ? kg / weightKg * 100 : nil }

    static func number(_ value: Double) -> String {
        value == value.rounded() ? String(Int(value)) : String(format: "%.1f", value)
    }
}
