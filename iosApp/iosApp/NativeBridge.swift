import Foundation
import AVFoundation
import MessageUI
import PhotosUI
import UIKit
import UniformTypeIdentifiers
import ComposeApp

/// Kotlin'deki IosNative arayüzünün Swift uygulaması.
final class NativeBridge: NSObject, IosNative {
    static let shared = NativeBridge()

    /// Seçici ve posta ekranlarının delegeleri kapanana kadar tutulur.
    private var held: AnyObject?

    static func message(_ code: String?) -> String {
        switch code {
        case "empty": return L("Ekranda okunabilen yazı yok", "No readable text on this screen")
        case "same": return L("Yazılar zaten hedef dilde", "The text is already in the target language")
        case "model": return L("Bu dil henüz indirilmedi. WordBee'yi açıp Çevir sekmesinden indirin.", "This language isn't downloaded yet. Open WordBee and download it from the Translate tab.")
        default: return L("Çeviri tamamlanamadı. Yeniden deneyin.", "The translation didn't finish. Try again.")
        }
    }

    // MARK: Ayarlar

    func version() -> String { Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "" }
    func preferredLanguage() -> String { Locale.preferredLanguages.first ?? "en" }
    func readSetting(key: String) -> String? { UserDefaults.standard.string(forKey: key) }
    func writeSetting(key: String, value: String) { UserDefaults.standard.set(value, forKey: key) }

    // MARK: Diller

    func readableLanguages() -> [String] { ScreenTranslator.readable() }

    func appleLanguages(done: StringCallback) { reply(done) { await AppleLanguages.supported().joined(separator: ",") } }

    func modelState(engine: String, from: String, to: String, done: StringCallback) {
        reply(done) {
            if engine == "apple" { return await AppleLanguages.state(from, to) }
            return GoogleLanguages.shared.isInstalled(from) && GoogleLanguages.shared.isInstalled(to) ? "ready" : "needed"
        }
    }

    func download(engine: String, from: String, to: String, done: BoolCallback) {
        reply(done) { engine == "apple" ? await AppleLanguages.shared.download(from, to) : await GoogleLanguages.shared.download(from, to) }
    }

    func installed(engine: String, done: StringCallback) {
        reply(done) { (engine == "apple" ? await AppleLanguages.installed() : GoogleLanguages.shared.installed()).joined(separator: ",") }
    }

    func deleteModel(lang: String, done: BoolCallback) { reply(done) { await GoogleLanguages.shared.delete(lang) } }

    func identify(text: String, done: StringCallback) { reply(done) { Code.identify(text) } }

    func translateTexts(texts: [String], engine: String, from: String, to: String, done: StringCallback) {
        reply(done) {
            do {
                let out: [String]
                if engine == "apple" { out = try await AppleLanguages.translate(texts, from, to) }
                else { out = try await GoogleLanguages.shared.translate(texts, from, to) }
                return String(data: try JSONEncoder().encode(out), encoding: .utf8)
            } catch { return nil }
        }
    }

    // MARK: Tarayıcı

    func createPage(script: String, events: PageEvents) -> IosPage { BeePage(script: script, events: events) }
    func clearWebData(done: BoolCallback) { reply(done) { await BeePage.clearData(); return true } }

    private func reply(_ done: StringCallback, _ work: @escaping () async -> String?) {
        Task { let v = await work(); await MainActor.run { done.onResult(value: v) } }
    }

    private func reply(_ done: BoolCallback, _ work: @escaping () async -> Bool) {
        Task { let v = await work(); await MainActor.run { done.onResult(ok: v) } }
    }

    // MARK: Görseller

    func pickImage(done: StringCallback) {
        pick(limit: 1, filter: .images) { items in
            guard let item = items.first, item.canLoadObject(ofClass: UIImage.self) else { done.onResult(value: nil); return }
            item.loadObject(ofClass: UIImage.self) { object, _ in
                var path: String?
                if let data = (object as? UIImage)?.jpegData(compressionQuality: 0.97) {
                    let url = ScreenTranslator.folder.appendingPathComponent("picked.jpg")
                    if (try? data.write(to: url)) != nil { path = url.path }
                }
                DispatchQueue.main.async { done.onResult(value: path) }
            }
        }
    }

    func translateImage(path: String, done: StringCallback) {
        reply(done) {
            guard let image = UIImage(contentsOfFile: path) else { return "error:failed" }
            let screen = await MainActor.run { UIScreen.main.nativeBounds.size }
            let px = CGSize(width: image.size.width * image.scale, height: image.size.height * image.scale)
            do {
                let r = try await ScreenTranslator.translate(image, isScreen: px == screen)
                return IosPlatformKt.encodeResult(result: r)
            } catch { return "error:" + ((error as? TranslateFailure)?.code ?? "failed") }
        }
    }

    func readFile(path: String) -> Data? { FileManager.default.contents(atPath: path) }
    func saveToPhotos(path: String, done: BoolCallback) { reply(done) { await PhotoSaver.save(path) } }

    // MARK: Paylaşım ve bağlantılar

    func setClipboard(text: String) { UIPasteboard.general.string = text }

    func shareText(text: String) {
        DispatchQueue.main.async {
            guard let top = Self.top() else { return }
            let vc = UIActivityViewController(activityItems: [text], applicationActivities: nil)
            vc.popoverPresentationController?.sourceView = top.view
            vc.popoverPresentationController?.sourceRect = CGRect(x: top.view.bounds.midX, y: top.view.bounds.maxY - 80, width: 1, height: 1)
            top.present(vc, animated: true)
        }
    }

    func openUrl(url: String) {
        DispatchQueue.main.async { if let u = URL(string: url) { UIApplication.shared.open(u) } }
    }
    func openSettings() { openUrl(url: "app-settings:") }

    func setLightStatusBar(darkIcons: Bool) {
        DispatchQueue.main.async {
            // Info.plist: UIViewControllerBasedStatusBarAppearance = NO
            UIApplication.shared.setStatusBarStyle(darkIcons ? .darkContent : .lightContent, animated: true)
        }
    }

    static func top() -> UIViewController? {
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first { $0.activationState == .foregroundActive }
        var vc = scene?.keyWindow?.rootViewController
        while let next = vc?.presentedViewController { vc = next }
        return vc
    }

    // MARK: Bize ulaşın

    func pickAttachments(max: Int32, done: StringCallback) {
        pick(limit: Int(max), filter: .any(of: [.images, .videos])) { items in
            Task {
                var list: [Attachment] = []
                for (i, item) in items.enumerated() { if let a = await Self.attach(item, i) { list.append(a) } }
                let json = IosPlatformKt.encodeAttachments(items: list)
                await MainActor.run { done.onResult(value: json) }
            }
        }
    }

    private static var mailFolder: URL {
        let u = FileManager.default.temporaryDirectory.appendingPathComponent("mail")
        try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true)
        return u
    }

    private static func attach(_ item: NSItemProvider, _ index: Int) async -> Attachment? {
        let isVideo = item.hasItemConformingToTypeIdentifier(UTType.movie.identifier)
        let type = isVideo ? UTType.movie.identifier : UTType.image.identifier
        let base = (item.suggestedName ?? "WordBee").replacingOccurrences(of: "/", with: "-")
        let raw: URL? = await withCheckedContinuation { c in
            item.loadFileRepresentation(forTypeIdentifier: type) { url, _ in
                guard let url else { c.resume(returning: nil); return }
                let copy = mailFolder.appendingPathComponent("\(UUID().uuidString).\(url.pathExtension)")
                c.resume(returning: (try? FileManager.default.copyItem(at: url, to: copy)) == nil ? nil : copy)
            }
        }
        guard let raw else { return nil }
        let folder = mailFolder.appendingPathComponent(UUID().uuidString)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        var out = folder.appendingPathComponent("\(base)-\(index + 1).jpg")
        if isVideo {
            out = folder.appendingPathComponent("\(base)-\(index + 1).mp4")
            guard let export = AVAssetExportSession(asset: AVURLAsset(url: raw), presetName: AVAssetExportPresetMediumQuality) else { return nil }
            do { try await export.export(to: out, as: .mp4) } catch { return nil }
        } else {
            guard let image = UIImage(contentsOfFile: raw.path) else { return nil }
            let k = min(1, 2000 / max(image.size.width, image.size.height))
            let small = await image.byPreparingThumbnail(ofSize: CGSize(width: image.size.width * k, height: image.size.height * k)) ?? image
            guard let data = small.jpegData(compressionQuality: 0.82), (try? data.write(to: out)) != nil else { return nil }
        }
        try? FileManager.default.removeItem(at: raw)
        let size = (try? FileManager.default.attributesOfItem(atPath: out.path)[.size] as? NSNumber)?.int64Value ?? 0
        return Attachment(path: out.path, name: out.lastPathComponent, size: size)
    }

    func composeMail(to: String, subject: String, body: String, paths: [String], done: BoolCallback) {
        DispatchQueue.main.async {
            guard MFMailComposeViewController.canSendMail(), let top = Self.top() else {
                // Mail kurulu değilse varsayılan posta uygulaması (ekler bu yolla taşınamaz)
                var c = URLComponents(); c.scheme = "mailto"; c.path = to
                c.queryItems = [URLQueryItem(name: "subject", value: subject), URLQueryItem(name: "body", value: body)]
                guard paths.isEmpty, let url = c.url else { done.onResult(ok: false); return }
                UIApplication.shared.open(url, options: [:]) { ok in done.onResult(ok: ok) }
                return
            }
            let vc = MFMailComposeViewController()
            vc.setToRecipients([to]); vc.setSubject(subject); vc.setMessageBody(body, isHTML: false)
            for p in paths {
                let url = URL(fileURLWithPath: p)
                if let data = try? Data(contentsOf: url) {
                    vc.addAttachmentData(data, mimeType: UTType(filenameExtension: url.pathExtension)?.preferredMIMEType ?? "application/octet-stream", fileName: url.lastPathComponent)
                }
            }
            let d = MailDelegate { [weak self] in self?.held = nil }
            self.held = d
            vc.mailComposeDelegate = d
            top.present(vc, animated: true) { done.onResult(ok: true) }
        }
    }

    private func pick(limit: Int, filter: PHPickerFilter, _ done: @escaping ([NSItemProvider]) -> Void) {
        DispatchQueue.main.async {
            guard let top = Self.top() else { done([]); return }
            var config = PHPickerConfiguration(); config.selectionLimit = limit; config.filter = filter
            let vc = PHPickerViewController(configuration: config)
            let d = PickerDelegate { [weak self] items in self?.held = nil; done(items) }
            self.held = d
            vc.delegate = d
            vc.presentationController?.delegate = d
            top.present(vc, animated: true)
        }
    }
}

private final class PickerDelegate: NSObject, PHPickerViewControllerDelegate, UIAdaptivePresentationControllerDelegate {
    private var done: (([NSItemProvider]) -> Void)?
    init(_ done: @escaping ([NSItemProvider]) -> Void) { self.done = done }

    private func finish(_ items: [NSItemProvider]) { let d = done; done = nil; d?(items) }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        finish(results.map { $0.itemProvider })
    }

    func presentationControllerDidDismiss(_ presentationController: UIPresentationController) { finish([]) }
}

private final class MailDelegate: NSObject, MFMailComposeViewControllerDelegate {
    private let done: () -> Void
    init(_ done: @escaping () -> Void) { self.done = done }
    func mailComposeController(_ controller: MFMailComposeViewController, didFinishWith result: MFMailComposeResult, error: Error?) {
        controller.dismiss(animated: true)
        done()
    }
}
