import Foundation
import SwiftData
import UIKit

/// Ejercicio propio (como los personalizados de Android). Se archiva, nunca se borra.
/// La clave es "custom:" + el nombre con que se creó y no cambia aunque se edite el nombre.
@Model
final class CustomExercise {
    var key: String
    var name: String
    var group: String
    /// "REPS" o "TIME".
    var type: String
    var equipment: String?
    var archived: Bool = false
    /// Foto propia en Documents/photos.
    var photoFileName: String?
    var createdAt: Date = Date.now

    init(key: String, name: String, group: String, type: String = "REPS", equipment: String? = nil) {
        self.key = key
        self.name = name
        self.group = group
        self.type = type
        self.equipment = equipment
    }

    var asCatalog: CatalogExercise {
        CatalogExercise(key: key, name: name, group: group, type: type, equipment: equipment,
                        primary: nil, secondary: nil, steps: nil, images: photoFileName == nil ? 0 : 1)
    }

    /// Clave libre para un nombre nuevo ("custom:Remo", "custom:Remo 2"…).
    static func newKey(for name: String, existing: Set<String>) -> String {
        let base = "custom:" + name.trimmingCharacters(in: .whitespaces)
        if !existing.contains(base) { return base }
        var n = 2
        while existing.contains("\(base) \(n)") { n += 1 }
        return "\(base) \(n)"
    }
}

extension Catalog {
    /// Ejercicios propios (también archivados) para buscarlos por clave desde cualquier pantalla.
    /// Se actualiza al abrir la app, al editar y al importar.
    nonisolated(unsafe) static var custom: [String: CatalogExercise] = [:]
    nonisolated(unsafe) private static var customPhotos: [String: String] = [:]

    static func refreshCustom(_ context: ModelContext) {
        let all = (try? context.fetch(FetchDescriptor<CustomExercise>())) ?? []
        custom = Dictionary(all.map { ($0.key, $0.asCatalog) }, uniquingKeysWith: { first, _ in first })
        customPhotos = Dictionary(all.compactMap { e in e.photoFileName.map { (e.key, $0) } }, uniquingKeysWith: { first, _ in first })
    }

    /// Ejercicio del catálogo o propio.
    static func find(_ key: String) -> CatalogExercise? { byKey[key] ?? custom[key] }

    static func customImage(_ key: String) -> UIImage? {
        customPhotos[key].flatMap { PhotoStore.image($0) }
    }

    static func matches(_ exercise: CatalogExercise, _ text: String) -> Bool {
        let query = text.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
            .trimmingCharacters(in: .whitespaces)
        if query.isEmpty { return true }
        return exercise.name.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current).contains(query) ||
            exercise.groupName.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current).contains(query)
    }
}
