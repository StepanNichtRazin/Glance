import AppKit

let directory = URL(fileURLWithPath: "build/Glance.iconset")
try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
for base in [16, 32, 128, 256, 512] {
    for multiplier in [1, 2] {
        let size = base * multiplier
        let image = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: size, pixelsHigh: size,
                                     bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false,
                                     colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
        let context = NSGraphicsContext(bitmapImageRep: image)!.cgContext
        let unit = CGFloat(size) / 96
        context.scaleBy(x: unit, y: unit)
        context.setFillColor(CGColor(red: 0.043, green: 0.063, blue: 0.078, alpha: 1))
        context.addPath(CGPath(roundedRect: CGRect(x: 8, y: 8, width: 80, height: 80),
                               cornerWidth: 18, cornerHeight: 18, transform: nil))
        context.fillPath()
        let mint = CGColor(red: 0.59, green: 0.96, blue: 0.77, alpha: 1)
        context.setStrokeColor(mint)
        context.setLineCap(.round)
        context.setLineJoin(.round)
        context.setLineWidth(8)
        context.addArc(center: CGPoint(x: 48, y: 48), radius: 25.5,
                       startAngle: .pi / 4, endAngle: 2 * .pi, clockwise: false)
        context.addLine(to: CGPoint(x: 53, y: 48))
        context.strokePath()
        context.setFillColor(mint)
        context.fillEllipse(in: CGRect(x: 34, y: 43, width: 10, height: 10))
        let suffix = multiplier == 1 ? "" : "@2x"
        try image.representation(using: .png, properties: [:])!.write(
            to: directory.appendingPathComponent("icon_\(base)x\(base)\(suffix).png")
        )
    }
}
