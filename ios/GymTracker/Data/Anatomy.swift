import Foundation
import SwiftUI

/// Dibujo del cuerpo humano por músculos (react-native-body-highlighter, licencia MIT), el mismo
/// catalog/anatomy.json que usa Android. Se carga una sola vez.
struct AnatomySide {
    let offsetX: CGFloat
    let width: CGFloat
    let height: CGFloat
    let outline: Path
    let parts: [(slug: String, paths: [Path])]
}

enum Anatomy {
    private struct SideJSON: Decodable {
        let viewBox: [CGFloat]
        let outline: String
        let parts: [String: [String]]
    }
    private struct FileJSON: Decodable {
        let front: SideJSON
        let back: SideJSON
    }

    static let sides: (front: AnatomySide, back: AnatomySide)? = load()

    private static func load() -> (AnatomySide, AnatomySide)? {
        guard let url = Bundle.main.url(forResource: "anatomy", withExtension: "json", subdirectory: "catalog"),
              let data = try? Data(contentsOf: url),
              let file = try? JSONDecoder().decode(FileJSON.self, from: data) else { return nil }
        return (side(file.front), side(file.back))
    }

    private static func side(_ json: SideJSON) -> AnatomySide {
        AnatomySide(
            offsetX: json.viewBox.first ?? 0,
            width: json.viewBox.count > 2 ? json.viewBox[2] : 1,
            height: json.viewBox.count > 3 ? json.viewBox[3] : 1,
            outline: SVGPath.parse(json.outline),
            parts: json.parts.keys.sorted().map { ($0, json.parts[$0]!.map(SVGPath.parse)) }
        )
    }

    /// Partes del dibujo que corresponden a cada músculo del catálogo.
    static let slugsByMuscle: [String: [String]] = [
        "abdominals": ["abs", "obliques"], "abductors": ["gluteal"], "adductors": ["adductors"],
        "biceps": ["biceps"], "calves": ["calves"], "chest": ["chest"], "forearms": ["forearm"],
        "glutes": ["gluteal"], "hamstrings": ["hamstring"], "lats": ["upper-back"],
        "lower back": ["lower-back"], "middle back": ["upper-back"], "neck": ["neck"],
        "quadriceps": ["quadriceps"], "shoulders": ["deltoids"], "traps": ["trapezius"], "triceps": ["triceps"],
    ]

    /// Partes del dibujo de cada grupo muscular de la app (para los rangos).
    static let slugsByGroup: [String: [String]] = [
        "PECHO": ["chest"], "ESPALDA": ["upper-back"], "HOMBROS": ["deltoids"], "BICEPS": ["biceps"],
        "TRICEPS": ["triceps"], "ANTEBRAZOS": ["forearm"], "TRAPECIO": ["trapezius"], "CUADRICEPS": ["quadriceps"],
        "FEMORAL": ["hamstring"], "GLUTEOS": ["gluteal"], "ADUCTORES": ["adductors"], "PANTORRILLAS": ["calves"],
        "ABDOMEN": ["abs", "obliques"], "LUMBAR": ["lower-back"],
    ]

    static let hiddenParts: Set<String> = ["hair", "head", "hands", "feet", "ankles", "knees"]
    static let bodyFill = Color(hex: 0x34312D)
    static let bodyLine = Color(hex: 0x57524B)
}

/// Lector de datos de trazos SVG (M, L, H, V, C, S, Q, T, A, Z, absolutos y relativos).
enum SVGPath {
    static func parse(_ d: String) -> Path {
        var path = Path()
        let chars = Array(d.utf8)
        var i = 0
        var command: UInt8 = 0
        var current = CGPoint.zero
        var start = CGPoint.zero
        var lastControl: CGPoint?
        var lastCommand: UInt8 = 0

        func skipSeparators() {
            while i < chars.count, chars[i] == 32 || chars[i] == 44 || chars[i] == 10 || chars[i] == 13 || chars[i] == 9 { i += 1 }
        }
        func number() -> CGFloat? {
            skipSeparators()
            let begin = i
            if i < chars.count, chars[i] == 45 || chars[i] == 43 { i += 1 }
            var seenDot = false
            var seenExp = false
            while i < chars.count {
                let c = chars[i]
                if c >= 48 && c <= 57 { i += 1 }
                else if c == 46 && !seenDot && !seenExp { seenDot = true; i += 1 }
                else if (c == 101 || c == 69) && !seenExp {
                    seenExp = true; i += 1
                    if i < chars.count, chars[i] == 45 || chars[i] == 43 { i += 1 }
                } else { break }
            }
            guard i > begin, let text = String(bytes: chars[begin..<i], encoding: .ascii), let value = Double(text) else {
                i = begin
                return nil
            }
            return CGFloat(value)
        }
        func flag() -> Bool? {
            skipSeparators()
            guard i < chars.count, chars[i] == 48 || chars[i] == 49 else { return nil }
            defer { i += 1 }
            return chars[i] == 49
        }
        func isCommand(_ c: UInt8) -> Bool {
            let letters = "MmLlHhVvCcSsQqTtAaZz".utf8
            return letters.contains(c)
        }

        while i < chars.count {
            skipSeparators()
            guard i < chars.count else { break }
            if isCommand(chars[i]) {
                command = chars[i]
                i += 1
            } else if command == 0 {
                break
            }
            let relative = command >= 97
            let base = relative ? current : .zero
            switch command | 0x20 {
            case 109: // m
                guard let x = number(), let y = number() else { i = chars.count; break }
                current = CGPoint(x: base.x + x, y: base.y + y)
                start = current
                path.move(to: current)
                command = relative ? 108 : 76 // las coordenadas siguientes son líneas
                lastControl = nil
            case 108: // l
                guard let x = number(), let y = number() else { i = chars.count; break }
                current = CGPoint(x: base.x + x, y: base.y + y)
                path.addLine(to: current)
                lastControl = nil
            case 104: // h
                guard let x = number() else { i = chars.count; break }
                current = CGPoint(x: (relative ? current.x : 0) + x, y: current.y)
                path.addLine(to: current)
                lastControl = nil
            case 118: // v
                guard let y = number() else { i = chars.count; break }
                current = CGPoint(x: current.x, y: (relative ? current.y : 0) + y)
                path.addLine(to: current)
                lastControl = nil
            case 99: // c
                guard let x1 = number(), let y1 = number(), let x2 = number(), let y2 = number(),
                      let x = number(), let y = number() else { i = chars.count; break }
                let c1 = CGPoint(x: base.x + x1, y: base.y + y1)
                let c2 = CGPoint(x: base.x + x2, y: base.y + y2)
                current = CGPoint(x: base.x + x, y: base.y + y)
                path.addCurve(to: current, control1: c1, control2: c2)
                lastControl = c2
            case 115: // s
                guard let x2 = number(), let y2 = number(), let x = number(), let y = number() else { i = chars.count; break }
                let reflect = ("cCsS".utf8.contains(lastCommand)) ? lastControl : nil
                let c1 = reflect.map { CGPoint(x: 2 * current.x - $0.x, y: 2 * current.y - $0.y) } ?? current
                let c2 = CGPoint(x: base.x + x2, y: base.y + y2)
                current = CGPoint(x: base.x + x, y: base.y + y)
                path.addCurve(to: current, control1: c1, control2: c2)
                lastControl = c2
            case 113: // q
                guard let x1 = number(), let y1 = number(), let x = number(), let y = number() else { i = chars.count; break }
                let c = CGPoint(x: base.x + x1, y: base.y + y1)
                current = CGPoint(x: base.x + x, y: base.y + y)
                path.addQuadCurve(to: current, control: c)
                lastControl = c
            case 116: // t
                guard let x = number(), let y = number() else { i = chars.count; break }
                let reflect = ("qQtT".utf8.contains(lastCommand)) ? lastControl : nil
                let c = reflect.map { CGPoint(x: 2 * current.x - $0.x, y: 2 * current.y - $0.y) } ?? current
                current = CGPoint(x: base.x + x, y: base.y + y)
                path.addQuadCurve(to: current, control: c)
                lastControl = c
            case 97: // a
                guard let rx = number(), let ry = number(), let rotation = number(),
                      let large = flag(), let sweep = flag(), let x = number(), let y = number() else { i = chars.count; break }
                let end = CGPoint(x: base.x + x, y: base.y + y)
                addArc(&path, from: current, to: end, rx: rx, ry: ry, rotation: rotation, large: large, sweep: sweep)
                current = end
                lastControl = nil
            case 122: // z
                path.closeSubpath()
                current = start
                lastControl = nil
                command = 0
            default:
                i = chars.count
            }
            lastCommand = command
        }
        return path
    }

    /// Arco elíptico de SVG convertido a curvas de Bézier cúbicas (conversión de extremos a centro).
    private static func addArc(_ path: inout Path, from p0: CGPoint, to p1: CGPoint, rx rxIn: CGFloat, ry ryIn: CGFloat,
                               rotation: CGFloat, large: Bool, sweep: Bool) {
        var rx = abs(rxIn), ry = abs(ryIn)
        if rx == 0 || ry == 0 || p0 == p1 {
            path.addLine(to: p1)
            return
        }
        let phi = rotation * .pi / 180
        let cosPhi = cos(phi), sinPhi = sin(phi)
        let dx = (p0.x - p1.x) / 2, dy = (p0.y - p1.y) / 2
        let x1p = cosPhi * dx + sinPhi * dy
        let y1p = -sinPhi * dx + cosPhi * dy
        let lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
        if lambda > 1 {
            rx *= sqrt(lambda)
            ry *= sqrt(lambda)
        }
        let num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
        let den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
        var coef = den == 0 ? 0 : sqrt(max(0, num / den))
        if large == sweep { coef = -coef }
        let cxp = coef * rx * y1p / ry
        let cyp = -coef * ry * x1p / rx
        let cx = cosPhi * cxp - sinPhi * cyp + (p0.x + p1.x) / 2
        let cy = sinPhi * cxp + cosPhi * cyp + (p0.y + p1.y) / 2

        func angle(_ ux: CGFloat, _ uy: CGFloat, _ vx: CGFloat, _ vy: CGFloat) -> CGFloat {
            let a = atan2(ux * vy - uy * vx, ux * vx + uy * vy)
            return a
        }
        let theta1 = angle(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry)
        var delta = angle((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
        if !sweep && delta > 0 { delta -= 2 * .pi }
        if sweep && delta < 0 { delta += 2 * .pi }

        let segments = max(1, Int(ceil(abs(delta) / (.pi / 2))))
        let step = delta / CGFloat(segments)
        let k = 4 / 3 * tan(step / 4)
        var t = theta1
        func point(_ a: CGFloat) -> CGPoint {
            CGPoint(x: cx + rx * cos(a) * cosPhi - ry * sin(a) * sinPhi,
                    y: cy + rx * cos(a) * sinPhi + ry * sin(a) * cosPhi)
        }
        func derivative(_ a: CGFloat) -> CGPoint {
            CGPoint(x: -rx * sin(a) * cosPhi - ry * cos(a) * sinPhi,
                    y: -rx * sin(a) * sinPhi + ry * cos(a) * cosPhi)
        }
        for index in 0..<segments {
            let t2 = t + step
            let a = point(t), b = index == segments - 1 ? p1 : point(t2)
            let da = derivative(t), db = derivative(t2)
            path.addCurve(to: b,
                          control1: CGPoint(x: a.x + k * da.x, y: a.y + k * da.y),
                          control2: CGPoint(x: b.x - k * db.x, y: b.y - k * db.y))
            t = t2
        }
    }
}

/// Una vista del cuerpo (frente o espalda) con cada parte del color indicado.
struct BodyFigure: View {
    let side: AnatomySide
    let colors: [String: Color]

    var body: some View {
        Canvas { context, size in
            let s = size.width / side.width
            context.scaleBy(x: s, y: s)
            context.translateBy(x: -side.offsetX, y: 0)
            for part in side.parts {
                let color = colors[part.slug]
                    ?? (Anatomy.hiddenParts.contains(part.slug) ? Anatomy.bodyFill.opacity(0.6) : Anatomy.bodyFill)
                for path in part.paths { context.fill(path, with: .color(color)) }
            }
            context.stroke(side.outline, with: .color(Anatomy.bodyLine), lineWidth: 2 / s)
        }
        .aspectRatio(side.width / side.height, contentMode: .fit)
    }
}

/// Frente y espalda con los músculos principales en verde y los secundarios en morado.
struct MuscleMap: View {
    let primary: [String]
    let secondary: [String]

    var body: some View {
        if let sides = Anatomy.sides {
            HStack(spacing: 4) {
                BodyFigure(side: sides.front, colors: colors)
                BodyFigure(side: sides.back, colors: colors)
            }
            .accessibilityHidden(true)
        }
    }
}

extension MuscleMap {
    private var colors: [String: Color] {
        let p = Set(primary.flatMap { Anatomy.slugsByMuscle[$0] ?? [] })
        let s = Set(secondary.flatMap { Anatomy.slugsByMuscle[$0] ?? [] }).subtracting(p)
        var result: [String: Color] = [:]
        for slug in s { result[slug] = Palette.purple.opacity(0.75) }
        for slug in p { result[slug] = Palette.green }
        return result
    }
}

/// Frente y espalda con cada grupo pintado del color de su rango; sin rango queda gris.
struct RankMap: View {
    let ranks: [String: Rank]

    var body: some View {
        if let sides = Anatomy.sides {
            let colors = Dictionary(ranks.flatMap { group, rank in
                (Anatomy.slugsByGroup[group] ?? []).map { ($0, rank.color) }
            }, uniquingKeysWith: { first, _ in first })
            HStack(spacing: 4) {
                BodyFigure(side: sides.front, colors: colors)
                BodyFigure(side: sides.back, colors: colors)
            }
            .accessibilityHidden(true)
        }
    }
}
