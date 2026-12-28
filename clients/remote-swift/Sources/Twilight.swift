import SwiftUI

enum Palette {
    static let ink = Color(rgb: 0x090F1E)
    static let surface = Color(rgb: 0x141E33)
    static let paper = Color(rgb: 0xF4F7FF)
    static let muted = Color(rgb: 0xABBAD4)
    static let sky = Color(rgb: 0xAAC5FF)
    static let apricot = Color(rgb: 0xFFBC91)
}

private extension Color {
    init(rgb: Int) {
        self.init(red: Double(rgb >> 16) / 255, green: Double((rgb >> 8) & 255) / 255,
                  blue: Double(rgb & 255) / 255)
    }
}

struct Wordmark: View {
    var body: some View {
        HStack(spacing: 0) {
            Canvas { ctx, _ in
                var mark = Path()
                mark.addArc(center: CGPoint(x: 15, y: 15), radius: 12.5,
                            startAngle: .degrees(0), endAngle: .degrees(315), clockwise: false)
                mark.move(to: CGPoint(x: 27.5, y: 15))
                mark.addLine(to: CGPoint(x: 18, y: 15))
                ctx.stroke(mark, with: .color(Palette.sky), style: StrokeStyle(lineWidth: 3.8, lineCap: .round))
                ctx.fill(Path(ellipseIn: CGRect(x: 8.5, y: 12.5, width: 5, height: 5)), with: .color(Palette.sky))
            }
            .frame(width: 30, height: 30).padding(.trailing, 10)
            Text(verbatim: "Glance").fontWeight(.bold)
            Text(verbatim: " Remote").foregroundStyle(Palette.muted)
        }
        .font(.system(size: 21)).tracking(-0.65)
        .accessibilityElement(children: .combine)
    }
}

/// A static vector landscape. The repeatable details stay fixed when the form updates.
struct Twilight: View {
    var body: some View {
        Canvas { context, size in
            let w = size.width, h = size.height
            let center = CGPoint(x: w * 0.57, y: h * 0.53)
            let horizon = h * 0.735
            let span = min(w, h * 0.54)
            func rect(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat) -> CGRect {
                CGRect(x: x - r, y: y - r, width: 2 * r, height: 2 * r)
            }
            func dot(_ x: CGFloat, _ y: CGFloat, radius: CGFloat, color: Color) {
                context.fill(Path(ellipseIn: rect(x, y, radius)), with: .color(color))
            }
            func line(from a: CGPoint, to b: CGPoint, width: CGFloat, color: Color) {
                var path = Path()
                path.move(to: a)
                path.addLine(to: b)
                context.stroke(path, with: .color(color), lineWidth: width)
            }

            var random = Texture()
            let sky = Path(CGRect(origin: .zero, size: size))
            context.fill(sky, with: .linearGradient(Gradient(stops: [
                .init(color: Color(rgb: 0x0B152C), location: 0),
                .init(color: Color(rgb: 0x1B315D), location: 0.33),
                .init(color: Color(rgb: 0x536DA3), location: 0.60),
                .init(color: Color(rgb: 0xD39DA7), location: 0.80),
                .init(color: Palette.apricot, location: 1)
            ]), startPoint: .zero, endPoint: CGPoint(x: 0, y: horizon)))
            context.fill(sky, with: .radialGradient(Gradient(colors: [
                Palette.apricot.opacity(0.65), Palette.apricot.opacity(0.16), .clear
            ]), center: center, startRadius: 0, endRadius: span * 0.52))
            for _ in 0..<126 {
                let x = random.sample(), y = random.sample()
                dot(w * x, h * (0.18 + y * 0.39), radius: random.sample() * 0.85 + 0.23,
                    color: Palette.paper.opacity(Double((1 - y) * 0.8)))
            }
            for (index, fraction) in [0.26, 0.43, 0.68].enumerated() {
                let radius = span * fraction
                let orbit = Path(ellipseIn: rect(center.x, center.y, radius))
                context.stroke(orbit, with: .color(Palette.paper.opacity(0.30)), lineWidth: 0.65)
                let angle = [5.36, 4.12, 4.91][index]
                let x = center.x + radius * cos(angle), y = center.y + radius * sin(angle)
                dot(x, y, radius: 5.2, color: Palette.paper.opacity(0.16))
                dot(x, y, radius: 2.4, color: Palette.paper)
            }
            let sun = Path(ellipseIn: rect(center.x, center.y, span * 0.105))
            context.fill(sun, with: .linearGradient(Gradient(colors: [Color(rgb: 0xFFF2D8), Palette.apricot]),
                startPoint: CGPoint(x: 0, y: center.y - 30), endPoint: CGPoint(x: 0, y: center.y + 30)))

            func ridge(_ heights: [CGFloat], from: Int, to: Int, end: CGFloat, detail: CGFloat) {
                let count = heights.count - 1
                var path = Path()
                path.move(to: CGPoint(x: -1, y: end))
                for i in 0...420 {
                    let t = CGFloat(i) / 420
                    let k = t * CGFloat(count)
                    let j = min(Int(k), count - 1)
                    let base = heights[j] + (heights[j + 1] - heights[j]) * (k - CGFloat(j))
                    let noise = sin(27 * k) * 0.25 + sin(7 * k) * 0.55 + random.sample() - 0.5
                    path.addLine(to: CGPoint(x: t * (w + 2) - 1, y: min(end, h * base + detail * noise)))
                }
                path.addLine(to: CGPoint(x: w + 1, y: end))
                path.closeSubpath()
                context.fill(path, with: .linearGradient(Gradient(colors: [Color(rgb: from), Color(rgb: to)]),
                    startPoint: CGPoint(x: 0, y: path.boundingRect.minY), endPoint: CGPoint(x: 0, y: end)))
            }

            ridge([0.54,0.51,0.55,0.54,0.59,0.57,0.60,0.61,0.58,0.60,0.55,0.57,0.51,0.50],
                  from: 0x6C6DA0, to: 0xD196A5, end: horizon, detail: 4)
            ridge([0.61,0.59,0.62,0.60,0.65,0.63,0.66,0.65,0.60,0.62,0.59,0.61,0.58],
                  from: 0x474E85, to: 0xAEA0C5, end: horizon, detail: 3)
            ridge([0.55,0.59,0.61,0.65,0.66,0.69,0.68,0.69,0.65,0.64,0.61,0.60],
                  from: 0x243766, to: 0x6A7EAB, end: horizon, detail: 3)
            ridge([0.64,0.66,0.69,0.70,0.71,0.73,0.72,0.70,0.68,0.67,0.63],
                  from: 0x182548, to: 0x314977, end: horizon, detail: 2)
            let lake = Path(CGRect(x: 0, y: horizon, width: w, height: h - horizon))
            context.fill(lake, with: .linearGradient(Gradient(colors: [
                Color(rgb: 0xA3A6C8), Color(rgb: 0x526B9D), Color(rgb: 0x213860), Palette.ink
            ]), startPoint: CGPoint(x: 0, y: horizon), endPoint: CGPoint(x: 0, y: h)))
            for _ in 0..<242 {
                let t = random.sample()
                let y = horizon + t * (h - horizon), x = random.sample() * w
                let light = abs(x - center.x) < span * 0.08 && t < 0.47
                line(from: CGPoint(x: x, y: y), to: CGPoint(x: x + random.sample() * span * 0.11, y: y),
                     width: random.sample() + 0.4,
                     color: light ? Palette.apricot.opacity(0.67) : Palette.paper.opacity(0.15))
            }
            ridge([0.68,0.72,0.74,0.76,0.77,0.80,0.83,0.84,0.85,0.85,0.85,0.85,0.85],
                  from: 0x152744, to: 0x1A3054, end: h * 0.787, detail: 2)
            ridge([1.0,1.0,1.0,1.0,1.0,0.96,0.91,0.89,0.87,0.83,0.82,0.77,0.74],
                  from: 0x132344, to: 0x0D192F, end: h, detail: 3)
            ridge([0.81,0.85,0.86,0.90,0.92,0.94,0.96,0.95,0.91,0.87,0.86],
                  from: 0x0C1831, to: 0x080E1D, end: h, detail: 4)
        }
        .accessibilityHidden(true)
        .allowsHitTesting(false)
    }

    private struct Texture {
        private var value: UInt32 = 17
        mutating func sample() -> CGFloat {
            value = value &* 1664525 &+ 1013904223
            return CGFloat(value >> 8) / 16777216
        }
    }
}
