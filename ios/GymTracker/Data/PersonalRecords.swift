import Foundation
import SwiftData

/// Récord personal registrado a mano (como `personal_records` de Android): se crea desde Récords o con
/// "Guardar en récords" en una serie. Guarda copia del nombre del ejercicio. Peso en kg; día
/// "yyyy-MM-dd". Los récords del historial se siguen calculando solos aparte.
@Model
final class PersonalRecord {
    var exerciseKey: String = ""
    var name: String = ""
    var weightKg: Double = 0
    var reps: Int = 0
    var day: String = ""
    var note: String = ""
    var createdAt: Date = Date.now

    init(exerciseKey: String, name: String, weightKg: Double, reps: Int, day: String, note: String = "") {
        self.exerciseKey = exerciseKey
        self.name = name
        self.weightKg = weightKg
        self.reps = reps
        self.day = day
        self.note = note
    }

    var date: Date { Challenges.day(day) ?? createdAt }

    /// "80 kg × 8 reps" o "12 reps" si no lleva peso.
    var valueLabel: String {
        (weightKg > 0 ? "\(Format.weight(weightKg)) × " : "") + "\(reps) reps"
    }
}
