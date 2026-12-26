import Foundation
import SwiftData
import UIKit

/// Foto de progreso (como `photos` de Android). El archivo vive en Documents/photos/[fileName].
@Model
final class ProgressPhoto {
    var fileName: String
    /// Día de calendario "yyyy-MM-dd".
    var day: String
    var note: String

    init(fileName: String, day: String, note: String = "") {
        self.fileName = fileName
        self.day = day
        self.note = note
    }

    var date: Date { Challenges.day(day) ?? .now }
}

/// Archivos de las fotos de progreso. Nunca se borra un archivo sin que la persona lo pida.
enum PhotoStore {
    static var folder: URL {
        let url = URL.documentsDirectory.appending(path: "photos", directoryHint: .isDirectory)
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    static func url(_ fileName: String) -> URL { folder.appending(path: fileName) }

    /// Guarda la foto reducida (lado mayor de 2000 px) y devuelve el nombre del archivo.
    static func save(_ image: UIImage) throws -> String {
        let longest = max(image.size.width, image.size.height)
        let scale = min(1, 2000 / max(1, longest))
        let size = CGSize(width: (image.size.width * scale).rounded(), height: (image.size.height * scale).rounded())
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let resized = UIGraphicsImageRenderer(size: size, format: format).image { _ in image.draw(in: CGRect(origin: .zero, size: size)) }
        guard let data = resized.jpegData(compressionQuality: 0.85) else { throw CocoaError(.fileWriteUnknown) }
        let name = "progress_\(UUID().uuidString.prefix(8))_\(Int(Date().timeIntervalSince1970)).jpg"
        try data.write(to: url(name), options: .atomic)
        return name
    }

    static func save(data: Data, as fileName: String) throws {
        try data.write(to: url(fileName), options: .atomic)
    }

    static func image(_ fileName: String) -> UIImage? { UIImage(contentsOfFile: url(fileName).path) }

    static func exists(_ fileName: String) -> Bool { FileManager.default.fileExists(atPath: url(fileName).path) }

    static func delete(_ fileName: String) { try? FileManager.default.removeItem(at: url(fileName)) }
}

enum PhotoCompare {
    /// Peso registrado más cercano al día (a lo más 7 días); si hay empate, el anterior a la foto.
    static func weightNear(_ entries: [BodyEntry], day: String) -> Double? {
        guard let target = Challenges.day(day) else { return nil }
        let candidates = entries.compactMap { entry -> (Int, Bool, Double)? in
            guard let weight = entry.weightKg else { return nil }
            let distance = Calendar(identifier: .gregorian).dateComponents([.day], from: target, to: entry.date).day ?? 0
            return abs(distance) <= 7 ? (abs(distance), distance > 0, weight) : nil
        }
        return candidates.min { ($0.0, $0.1 ? 1 : 0) < ($1.0, $1.1 ? 1 : 0) }?.2
    }

    /// "Mismo día", "1 día", "45 días", "120 días (4 meses)".
    static func daysLabel(_ from: String, _ to: String) -> String {
        guard let a = Challenges.day(from), let b = Challenges.day(to) else { return "" }
        let days = abs(Calendar(identifier: .gregorian).dateComponents([.day], from: a, to: b).day ?? 0)
        switch days {
        case 0: return "Mismo día"
        case 1: return "1 día"
        case ..<60: return "\(days) días"
        default: return "\(days) días (\(days / 30) meses)"
        }
    }
}
