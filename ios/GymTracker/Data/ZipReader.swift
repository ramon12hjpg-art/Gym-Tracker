import Foundation
import Compression

/// Lector mínimo de ZIP (solo lectura; sin cifrado ni ZIP64). Suficiente para el respaldo de Android,
/// que guarda `data.json` y `photos/` con compresión deflate o sin comprimir.
struct ZipReader {
    struct Entry {
        let name: String
        let method: UInt16
        let compressedSize: Int
        let size: Int
        let localHeaderOffset: Int
    }

    enum ZipError: LocalizedError {
        case notZip, unsupported(String), corrupt
        var errorDescription: String? {
            switch self {
            case .notZip: return "El archivo no es un ZIP válido."
            case .unsupported(let what): return "El ZIP usa algo no compatible: \(what)."
            case .corrupt: return "El ZIP está dañado."
            }
        }
    }

    let data: Data
    let entries: [Entry]

    init(data: Data) throws {
        self.data = data
        self.entries = try ZipReader.readDirectory(data)
    }

    func entry(named name: String) -> Entry? { entries.first { $0.name == name } }

    func extract(_ entry: Entry) throws -> Data {
        let local = entry.localHeaderOffset
        guard local + 30 <= data.count, data.u32(local) == 0x04034B50 else { throw ZipError.corrupt }
        let nameLength = Int(data.u16(local + 26))
        let extraLength = Int(data.u16(local + 28))
        let start = local + 30 + nameLength + extraLength
        guard start + entry.compressedSize <= data.count else { throw ZipError.corrupt }
        let payload = data.subdata(in: start..<(start + entry.compressedSize))
        switch entry.method {
        case 0:
            return payload
        case 8:
            return try inflate(payload, expected: entry.size)
        default:
            throw ZipError.unsupported("método \(entry.method)")
        }
    }

    private func inflate(_ input: Data, expected: Int) throws -> Data {
        if expected == 0 { return Data() }
        var output = Data(count: expected)
        let written = output.withUnsafeMutableBytes { (out: UnsafeMutableRawBufferPointer) -> Int in
            input.withUnsafeBytes { (src: UnsafeRawBufferPointer) -> Int in
                compression_decode_buffer(
                    out.bindMemory(to: UInt8.self).baseAddress!, expected,
                    src.bindMemory(to: UInt8.self).baseAddress!, input.count,
                    nil, COMPRESSION_ZLIB
                )
            }
        }
        guard written == expected else { throw ZipError.corrupt }
        return output
    }

    private static func readDirectory(_ data: Data) throws -> [Entry] {
        // Fin del directorio central: firma 0x06054b50 en los últimos 64 KB.
        guard data.count >= 22 else { throw ZipError.notZip }
        var eocd = -1
        var position = data.count - 22
        let limit = max(0, data.count - 22 - 65_535)
        while position >= limit {
            if data.u32(position) == 0x06054B50 { eocd = position; break }
            position -= 1
        }
        guard eocd >= 0 else { throw ZipError.notZip }
        let count = Int(data.u16(eocd + 10))
        var offset = Int(data.u32(eocd + 16))
        if count == 0xFFFF || offset == 0xFFFF_FFFF { throw ZipError.unsupported("ZIP64") }
        var entries: [Entry] = []
        for _ in 0..<count {
            guard offset + 46 <= data.count, data.u32(offset) == 0x02014B50 else { throw ZipError.corrupt }
            let flags = data.u16(offset + 8)
            if flags & 0x1 != 0 { throw ZipError.unsupported("cifrado") }
            let method = data.u16(offset + 10)
            let compressed = Int(data.u32(offset + 20))
            let size = Int(data.u32(offset + 24))
            let nameLength = Int(data.u16(offset + 28))
            let extraLength = Int(data.u16(offset + 30))
            let commentLength = Int(data.u16(offset + 32))
            let localOffset = Int(data.u32(offset + 42))
            guard offset + 46 + nameLength <= data.count else { throw ZipError.corrupt }
            let nameData = data.subdata(in: (offset + 46)..<(offset + 46 + nameLength))
            let name = String(data: nameData, encoding: .utf8) ?? ""
            entries.append(Entry(name: name, method: method, compressedSize: compressed, size: size, localHeaderOffset: localOffset))
            offset += 46 + nameLength + extraLength + commentLength
        }
        return entries
    }
}

private extension Data {
    func u16(_ at: Int) -> UInt16 {
        UInt16(self[startIndex + at]) | (UInt16(self[startIndex + at + 1]) << 8)
    }
    func u32(_ at: Int) -> UInt32 {
        UInt32(u16(at)) | (UInt32(u16(at + 2)) << 16)
    }
}
