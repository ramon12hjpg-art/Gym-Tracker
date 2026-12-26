import Foundation
import UIKit

/// Ejercicio del catálogo incluido en la app (mismo archivo que Android: catalog/exercises.json).
struct CatalogExercise: Decodable, Identifiable, Hashable {
    let key: String
    let name: String
    let group: String
    let type: String
    let equipment: String?
    let primary: [String]?
    let secondary: [String]?
    let steps: [String]?
    let images: Int?

    var id: String { key }
    var isTime: Bool { type == "TIME" }
    var groupName: String { MuscleGroups.displayName(group) }
    var equipmentName: String? { equipment.map { Equipments.displayName($0) } }
}

private struct CatalogFile: Decodable {
    let version: Int
    let exercises: [CatalogExercise]
}

enum Catalog {
    static let all: [CatalogExercise] = load()
    static let byKey: [String: CatalogExercise] = Dictionary(all.map { ($0.key, $0) }, uniquingKeysWith: { first, _ in first })

    private static func load() -> [CatalogExercise] {
        guard let url = Bundle.main.url(forResource: "exercises", withExtension: "json", subdirectory: "catalog"),
              let data = try? Data(contentsOf: url),
              let file = try? JSONDecoder().decode(CatalogFile.self, from: data)
        else { return [] }
        return file.exercises.sorted { $0.name.localizedCompare($1.name) == .orderedAscending }
    }

    private static let cache = NSCache<NSString, UIImage>()

    static func image(_ key: String, index: Int = 0) -> UIImage? {
        if key.hasPrefix("custom:") { return index == 0 ? customImage(key) : nil }
        let cacheKey = "\(key)/\(index)" as NSString
        if let cached = cache.object(forKey: cacheKey) { return cached }
        guard let url = Bundle.main.url(forResource: "\(index)", withExtension: "jpg", subdirectory: "exercises/\(key)")
        else { return nil }
        guard let image = UIImage(contentsOfFile: url.path) else { return nil }
        cache.setObject(image, forKey: cacheKey)
        return image
    }

    /// Búsqueda sin acentos ni mayúsculas.
    static func search(_ text: String) -> [CatalogExercise] {
        let query = text.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
            .trimmingCharacters(in: .whitespaces)
        guard !query.isEmpty else { return all }
        return all.filter {
            $0.name.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current).contains(query) ||
                $0.groupName.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current).contains(query)
        }
    }
}

enum MuscleGroups {
    static let order = ["PECHO", "ESPALDA", "HOMBROS", "BICEPS", "TRICEPS", "ANTEBRAZOS", "TRAPECIO",
                        "CUADRICEPS", "FEMORAL", "GLUTEOS", "ADUCTORES", "PANTORRILLAS", "ABDOMEN", "LUMBAR", "CARDIO"]
    private static let names: [String: String] = [
        "PECHO": "Pecho", "ESPALDA": "Espalda", "HOMBROS": "Hombros", "BICEPS": "Bíceps", "TRICEPS": "Tríceps",
        "ANTEBRAZOS": "Antebrazos", "TRAPECIO": "Trapecio", "CUADRICEPS": "Cuádriceps", "FEMORAL": "Femoral",
        "GLUTEOS": "Glúteos", "ADUCTORES": "Aductores", "PANTORRILLAS": "Pantorrillas", "ABDOMEN": "Abdomen",
        "LUMBAR": "Lumbar", "CARDIO": "Cardio",
    ]
    static func displayName(_ code: String) -> String { names[code] ?? code.capitalized }
}

enum Equipments {
    private static let names: [String: String] = [
        "BARRA": "Barra", "MANCUERNA": "Mancuernas", "POLEA": "Polea", "MAQUINA": "Máquina", "SMITH": "Smith",
        "BARRA_Z": "Barra Z", "PESO_CORPORAL": "Peso corporal", "PESA_RUSA": "Pesa rusa", "OTRO": "Otro",
    ]
    static func displayName(_ code: String) -> String { names[code] ?? code.capitalized }
}

/// Días de la semana: 1 = lunes … 7 = domingo (igual que Android).
enum WeekDays {
    static let names = ["Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"]
    static func name(_ day: Int) -> String { names[max(1, min(7, day)) - 1] }
    static func today(_ date: Date = .now) -> Int {
        let weekday = Calendar(identifier: .gregorian).component(.weekday, from: date) // 1 = domingo
        return weekday == 1 ? 7 : weekday - 1
    }
}
