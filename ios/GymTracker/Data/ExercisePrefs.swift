import Foundation
import SwiftData

/// Datos fijos de un ejercicio (del catálogo o propio), por clave: la nota que se ve cada vez que se
/// hace y el peso vacío de la barra o máquina para la calculadora de discos. Como `note` y
/// `baseWeightKg` de `exercises` en Android.
@Model
final class ExercisePrefs {
    var key: String
    var note: String = ""
    /// Barra completa o máquina por lado, en kg; nil usa el valor por defecto del equipo.
    var baseWeightKg: Double?

    init(key: String) {
        self.key = key
    }

    static let noteMax = 300

    static func find(_ key: String, context: ModelContext) -> ExercisePrefs? {
        var descriptor = FetchDescriptor<ExercisePrefs>(predicate: #Predicate { $0.key == key })
        descriptor.fetchLimit = 1
        return try? context.fetch(descriptor).first
    }

    static func findOrCreate(_ key: String, context: ModelContext) -> ExercisePrefs {
        if let existing = find(key, context: context) { return existing }
        let prefs = ExercisePrefs(key: key)
        context.insert(prefs)
        return prefs
    }
}

/// Equipo que se carga con discos (como `PlateLoad` de Android).
enum PlateLoad: String {
    case barra = "BARRA", barraZ = "BARRA_Z", smith = "SMITH", maquina = "MAQUINA"

    var baseLabel: String {
        switch self {
        case .barra, .barraZ: return "Peso de la barra"
        case .smith: return "Peso de la barra del Smith"
        case .maquina: return "Peso de la máquina por lado"
        }
    }
    /// El peso vacío se captura por lado (máquinas) o completo (barras).
    var basePerSide: Bool { self == .maquina }
    var defaultBaseKg: Double {
        switch self {
        case .barra: return 20
        case .barraZ: return 10
        case .smith, .maquina: return 0
        }
    }

    static func forEquipment(_ equipment: String?) -> PlateLoad? { equipment.flatMap(PlateLoad.init(rawValue:)) }
}

/// Calculadora de discos: total = peso vacío + discos de los dos lados. La serie guarda solo el total.
enum PlateCalculator {
    static let plates: [Double] = [20, 15, 10, 5, 2.5]

    static func baseTotalKg(_ load: PlateLoad, stored: Double?) -> Double {
        let base = stored ?? load.defaultBaseKg
        return load.basePerSide ? base * 2 : base
    }

    static func totalKg(base: Double, perSide: [Double: Int]) -> Double {
        base + 2 * perSide.reduce(0) { $0 + $1.key * Double($1.value) }
    }

    /// Discos por lado que dan el total con el menor número de discos; `remainder` es lo que no cuadra.
    static func breakdown(total: Double, base: Double) -> (perSide: [Double: Int], remainder: Double) {
        var perSide = (total - base) / 2
        if perSide <= 0.001 { return ([:], 0) }
        var counts: [Double: Int] = [:]
        for plate in plates {
            let n = Int((perSide + 0.001) / plate)
            if n > 0 {
                counts[plate] = n
                perSide -= Double(n) * plate
            }
        }
        let remainder = (perSide * 2 * 100).rounded() / 100
        return (counts, abs(remainder) < 0.01 ? 0 : remainder)
    }
}
