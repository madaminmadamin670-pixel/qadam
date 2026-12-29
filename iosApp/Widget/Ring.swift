import SwiftUI
import WidgetKit

/// The colours of app/src/main/res/values/colors.xml and values-night/colors.xml.
struct Shades {
    let dark: Bool
    var lapis: Color { dark ? Color(hex: 0x172B7A) : Color(hex: 0x2340B8) }
    var lapisDeep: Color { dark ? Color(hex: 0x0F1E59) : Color(hex: 0x19308F) }
    let chalk = Color(hex: 0xF8FAFF)
    let gold = Color(hex: 0xFFC93C)
    let turquoise = Color(hex: 0x5FE0D3)
    let ghost = Color(hex: 0xAFC0FF)
}

private extension Color {
    init(hex: UInt32) {
        self.init(red: Double(hex >> 16 & 0xFF) / 255, green: Double(hex >> 8 & 0xFF) / 255, blue: Double(hex & 0xFF) / 255)
    }
}

/// The ring of tiles, drawn as in RingArt.kt.
struct Ring: View {
    let today: Today
    let shades: Shades
    @Environment(\.widgetRenderingMode) private var mode

    /// How wide a number in the middle may be, as a part of the ring's width.
    static let room: CGFloat = 0.6

    private static let tiles = 40
    private static let depth: CGFloat = 0.094
    private static let gap: CGFloat = 0.0125
    private static let corner: CGFloat = 0.014

    var body: some View {
        Canvas { canvas, space in
            let size = min(space.width, space.height)
            canvas.translateBy(x: space.width / 2, y: space.height / 2)

            // On a tinted or a locked screen only the opacity of a colour is left.
            let full = mode == .fullColor
            let you = share(today.steps ?? 0)
            let empty = full ? shades.lapisDeep : .white.opacity(0.25)
            let lit = full ? (you >= 1 ? shades.gold : shades.turquoise) : .white
            let tile = Self.tile(outer: size / 2, inner: size * (0.5 - Self.depth), gap: size * Self.gap, corner: size * Self.corner)
            for i in 0..<Self.tiles {
                var spot = canvas
                spot.rotate(by: .degrees(360 * Double(i) / Double(Self.tiles)))
                spot.fill(tile, with: .color(empty))
                let part = min(max(you * Double(Self.tiles) - Double(i), 0), 1)
                if part > 0 { spot.fill(tile, with: .color(lit.opacity(part))) }
            }
            if let usual = today.usual {
                let mark = Self.mark(share(usual), size: size, radius: 0.0215)
                canvas.stroke(mark, with: .color(full ? shades.ghost : .white.opacity(0.6)), lineWidth: size * 0.009)
            }
            if let yesterday = today.yesterday {
                canvas.fill(Self.mark(share(yesterday), size: size, radius: 0.0175), with: .color(shades.chalk))
            }
        }
        .aspectRatio(1, contentMode: .fit)
    }

    private func share(_ steps: Int) -> Double { Double(steps) / Double(max(today.goal, 1)) }

    /// Whoever has passed the goal waits just before the top, because a mark at the top means nothing walked.
    private static func mark(_ share: Double, size: CGFloat, radius: CGFloat) -> Path {
        let angle = 2 * Double.pi * min(max(share, 0), 0.985)
        let distance = size * (0.5 - depth - 0.037)
        let center = CGPoint(x: distance * CGFloat(sin(angle)), y: -distance * CGFloat(cos(angle)))
        let reach = size * radius
        return Path(ellipseIn: CGRect(x: center.x - reach, y: center.y - reach, width: 2 * reach, height: 2 * reach))
    }

    /// The upper one of the tiles that stand in a ring around (0, 0).
    private static func tile(outer: CGFloat, inner: CGFloat, gap: CGFloat, corner: CGFloat) -> Path {
        let slope = CGFloat(tan(Double.pi / Double(tiles)))
        let top = outer * slope - gap / 2
        let low = inner * slope - gap / 2
        let points = [CGPoint(x: -top, y: -outer), CGPoint(x: top, y: -outer), CGPoint(x: low, y: -inner), CGPoint(x: -low, y: -inner)]

        // Every corner is cut off between two points on its sides and bent back through itself.
        func cut(_ i: Int, toward j: Int) -> CGPoint {
            let (a, b) = (points[i], points[j])
            let part = min(0.5, corner / hypot(b.x - a.x, b.y - a.y))
            return CGPoint(x: a.x + (b.x - a.x) * part, y: a.y + (b.y - a.y) * part)
        }
        var path = Path()
        for i in 0..<4 {
            let from = cut(i, toward: (i + 3) % 4)
            if i == 0 { path.move(to: from) } else { path.addLine(to: from) }
            path.addQuadCurve(to: cut(i, toward: (i + 1) % 4), control: points[i])
        }
        path.closeSubpath()
        return path
    }
}
