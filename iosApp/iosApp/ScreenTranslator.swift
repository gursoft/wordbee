import Foundation
import UIKit
import Vision
import ComposeApp

/// Hata kodları Kotlin'deki AppState.errorText ile aynı: empty, same, model, failed.
struct TranslateFailure: Error { let code: String }

/// Ayarlar Kotlin ile ortak (AppState.kt içindeki Keys).
enum Setting {
    static func read(_ key: String, _ fallback: String) -> String { UserDefaults.standard.string(forKey: key) ?? fallback }
}

/// Uygulamanın dilinde metin; Kotlin'deki t() ile aynı kural.
func L(_ tr: String, _ en: String) -> String {
    let chosen = Setting.read("ui_language", "")
    let lang = chosen.isEmpty ? String((Locale.preferredLanguages.first ?? "en").prefix(2)) : chosen
    return lang == "tr" ? tr : en
}

/// Görüntüyü okur, paragrafları çevirir, çeviriyi asıl yazının yerine çizer.
enum ScreenTranslator {
    static var folder: URL {
        let u = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("results")
        try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true)
        return u
    }

    static func translate(_ input: UIImage, isScreen: Bool) async throws -> TranslationResult {
        guard let cg = upright(input).cgImage else { throw TranslateFailure(code: "failed") }
        let chosen = Setting.read("source", "en"), to = Setting.read("target", "tr"), engine = Setting.read("engine", "apple")

        let lines = try await read(cg, language: chosen == "auto" ? nil : chosen)
        let w = Int32(cg.width), h = Int32(cg.height)
        // Saat, pil ve sinyal satırı çevrilmesin
        let inset: Float = isScreen ? Float(h) * (cg.height * 10 > cg.width * 19 ? 0.046 : 0.026) : 0
        let regions = ScreenLayout.shared.regions(lines: lines, imageWidth: w, imageHeight: h, topInset: inset, measurer: Measurer())
        if regions.isEmpty { throw TranslateFailure(code: "empty") }

        var from = chosen
        if chosen == "auto" {
            from = Code.identify(regions.map { $0.text }.joined(separator: "\n")) ?? "en"
            if engine == "google" && from == "zh-Hant" { from = "zh" }
        }
        if from == to { throw TranslateFailure(code: "same") }

        let texts: [String]
        if engine == "apple" {
            guard await AppleLanguages.state(from, to) == "ready" else { throw TranslateFailure(code: "model") }
            texts = try await AppleLanguages.translate(regions.map { $0.text }, from, to)
        } else {
            guard GoogleLanguages.shared.isInstalled(from), GoogleLanguages.shared.isInstalled(to) else { throw TranslateFailure(code: "model") }
            texts = try await GoogleLanguages.shared.translate(regions.map { $0.text }, from, to)
        }

        let after = draw(cg, regions, texts)
        for f in (try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? [] where f.lastPathComponent.hasPrefix("r_") {
            try? FileManager.default.removeItem(at: f)
        }
        let stamp = Int(Date().timeIntervalSince1970 * 1000)
        let a = folder.appendingPathComponent("r_\(stamp)_o.jpg"), b = folder.appendingPathComponent("r_\(stamp)_t.jpg")
        try UIImage(cgImage: cg).jpegData(compressionQuality: 0.94)?.write(to: a)
        try after.jpegData(compressionQuality: 0.94)?.write(to: b)
        return TranslationResult(
            original: a.path, translated: b.path, source: from, target: to,
            sourceText: regions.map { $0.text }.joined(separator: "\n\n"), translatedText: texts.joined(separator: "\n\n"), engine: engine
        )
    }

    /// Fotoğrafı döndürme bilgisini uygulayarak ve en çok 4096 piksele indirerek düzleştirir.
    private static func upright(_ image: UIImage) -> UIImage {
        let px = CGSize(width: image.size.width * image.scale, height: image.size.height * image.scale)
        let k = min(1, 4096 / max(px.width, px.height))
        if image.imageOrientation == .up && k == 1 { return image }
        let f = UIGraphicsImageRendererFormat(); f.scale = 1; f.opaque = true
        let size = CGSize(width: (px.width * k).rounded(), height: (px.height * k).rounded())
        return UIGraphicsImageRenderer(size: size, format: f).image { _ in image.draw(in: CGRect(origin: .zero, size: size)) }
    }

    // MARK: Metin tanıma

    private static let recognition: [String] = {
        let r = VNRecognizeTextRequest(); r.recognitionLevel = .accurate
        return (try? r.supportedRecognitionLanguages()) ?? ["en-US"]
    }()

    static func readable() -> [String] { Array(Set(recognition.compactMap { Code.table($0) })).sorted() }

    private static func read(_ cg: CGImage, language: String?) async throws -> [OcrLine] {
        try await withCheckedThrowingContinuation { c in
            DispatchQueue.global(qos: .userInitiated).async {
                let request = VNRecognizeTextRequest()
                request.recognitionLevel = .accurate
                request.usesLanguageCorrection = true
                if let language, let match = recognition.first(where: { Code.table($0) == language }) {
                    // İngilizce sözcükler her ekranda geçtiği için ikinci dil olarak kalır
                    request.recognitionLanguages = match.hasPrefix("en") ? [match] : [match, "en-US"]
                } else {
                    request.automaticallyDetectsLanguage = true
                }
                do {
                    try VNImageRequestHandler(cgImage: cg, options: [:]).perform([request])
                    let w = CGFloat(cg.width), h = CGFloat(cg.height)
                    let lines = (request.results ?? []).compactMap { o -> OcrLine? in
                        guard let t = o.topCandidates(1).first, t.confidence > 0.25 else { return nil }
                        let b = o.boundingBox
                        return OcrLine(text: t.string, left: Float(b.minX * w), top: Float((1 - b.maxY) * h), right: Float(b.maxX * w), bottom: Float((1 - b.minY) * h))
                    }
                    c.resume(returning: lines)
                } catch { c.resume(throwing: error) }
            }
        }
    }

    // MARK: Çizim

    private final class Measurer: TextMeasurer {
        func width(text: String, size: Float) -> Float {
            Float((text as NSString).size(withAttributes: [.font: UIFont.systemFont(ofSize: CGFloat(size))]).width)
        }
    }

    private final class Pixels: PixelReader {
        private let data: [UInt8]; private let width: Int
        init(_ cg: CGImage) {
            width = cg.width
            var bytes = [UInt8](repeating: 0, count: cg.width * cg.height * 4)
            bytes.withUnsafeMutableBytes { p in
                let ctx = CGContext(data: p.baseAddress, width: cg.width, height: cg.height, bitsPerComponent: 8, bytesPerRow: cg.width * 4,
                                    space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)
                ctx?.draw(cg, in: CGRect(x: 0, y: 0, width: cg.width, height: cg.height))
            }
            data = bytes
        }
        func argb(x: Int32, y: Int32) -> Int32 {
            let i = (Int(y) * width + Int(x)) * 4
            return Int32(bitPattern: 0xFF00_0000 | UInt32(data[i]) << 16 | UInt32(data[i + 1]) << 8 | UInt32(data[i + 2]))
        }
    }

    private static func color(_ argb: Int32) -> UIColor {
        let v = UInt32(bitPattern: argb)
        return UIColor(red: CGFloat(v >> 16 & 255) / 255, green: CGFloat(v >> 8 & 255) / 255, blue: CGFloat(v & 255) / 255, alpha: 1)
    }

    private static func draw(_ cg: CGImage, _ regions: [TextRegion], _ texts: [String]) -> UIImage {
        let pixels = Pixels(cg)
        let size = CGSize(width: cg.width, height: cg.height)
        let f = UIGraphicsImageRendererFormat(); f.scale = 1; f.opaque = true
        return UIGraphicsImageRenderer(size: size, format: f).image { _ in
            UIImage(cgImage: cg).draw(in: CGRect(origin: .zero, size: size))
            // Önce bütün zeminler, sonra bütün yazılar: bir kutu komşusunun harflerini örtmesin
            var writing: [() -> Void] = []
            for (r, raw) in zip(regions, texts) {
                let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
                if text.isEmpty || text == r.text { continue }
                let colors = ScreenLayout.shared.colors(region: r, imageWidth: Int32(cg.width), imageHeight: Int32(cg.height), reader: pixels)
                let base = CGFloat(r.fontSize), pad = base * 0.1
                let top = CGFloat(r.top), bottom = CGFloat(r.bottom), limit = max(bottom, CGFloat(r.maxBottom))
                let spare = CGFloat(ScreenLayout.shared.spare(region: r, background: colors.background, imageWidth: Int32(cg.width), imageHeight: Int32(cg.height), reader: pixels))
                let left = CGFloat(r.left) - (r.centered ? spare : 0), right = CGFloat(r.right) + spare
                let width = max(base, right - left - pad * 2)

                func string(_ s: CGFloat, _ extra: CGFloat = 0) -> NSAttributedString {
                    let p = NSMutableParagraphStyle()
                    p.alignment = r.centered ? .center : .natural
                    p.lineBreakMode = .byWordWrapping
                    p.lineSpacing = extra
                    return NSAttributedString(string: text, attributes: [.font: UIFont.systemFont(ofSize: s), .foregroundColor: color(colors.foreground), .paragraphStyle: p])
                }
                func measure(_ a: NSAttributedString) -> CGSize {
                    a.boundingRect(with: CGSize(width: width, height: .greatestFiniteMagnitude), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil).size
                }
                // Önce kendi kutusuna, sonra altındaki boşluğa sığdır; gerekirse yazıyı küçült
                // Tanınan kutu dar olabilir; tek satır kutudan biraz taşarsa küçültülmez, ortalanır
                let tall = max(bottom - top, base * 1.25)
                var s = base, a = string(s), m = measure(a)
                while s > base * 0.5 && s > 14 && (m.height > tall || m.width > width + 1) {
                    if m.height <= limit - top && s <= base * 0.78 && m.width <= width + 1 { break }
                    s *= 0.94
                    a = string(s); m = measure(a)
                }
                // Boş yer kaldıysa satır aralığı özgün metne yaklaşır
                let line = UIFont.systemFont(ofSize: s).lineHeight
                let count = max(1, (m.height / line).rounded())
                let extra = min((bottom - top - m.height) / count, CGFloat(r.linePitch) - line)
                if count > 1 && extra > 0 { a = string(s, extra); m = measure(a) }
                let end = max(bottom, min(top + m.height, limit))
                // Zemin yalnız özgün yazıyı ve çevirinin kapladığı yeri örter
                let x0 = r.centered ? min(CGFloat(r.left), (left + right - m.width) / 2 - pad) : CGFloat(r.left)
                let x1 = r.centered ? max(CGFloat(r.right), (left + right + m.width) / 2 + pad) : max(CGFloat(r.right), CGFloat(r.left) + m.width + pad * 2)
                let box = CGRect(x: x0, y: top, width: x1 - x0, height: end - top)
                let shape = UIBezierPath(roundedRect: box, cornerRadius: pad)
                color(colors.background).setFill(); shape.fill()
                let ready = a, size = m
                writing.append { ready.draw(with: CGRect(x: left + pad, y: top + (box.height - size.height) / 2, width: width, height: size.height + base), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil) }
            }
            writing.forEach { $0() }
        }
    }
}
