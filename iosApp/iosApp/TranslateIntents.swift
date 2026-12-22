import AppIntents
import Photos
import SwiftUI
import UIKit
import UniformTypeIdentifiers
import ComposeApp

/// Pencerede gösterilen son çeviri. Pencere açıkken uygulama bellekte kalır.
@MainActor
final class ResultStore {
    static let shared = ResultStore()
    var result: TranslationResult?
    var showsOriginal = false
    var saved = false
    var copied = false

    func set(_ r: TranslationResult) { result = r; showsOriginal = false; saved = false; copied = false }
}

struct IntentMessage: Error, CustomLocalizedStringResourceConvertible {
    let text: String
    var localizedStringResource: LocalizedStringResource { LocalizedStringResource(stringLiteral: text) }
}

/// Kestirmeler'de görünen eylem: "Ekran Resmi Çek" -> "Ekran resmini çevir".
struct TranslateScreenshotIntent: AppIntent {
    static let title: LocalizedStringResource = "Translate screenshot"
    static let description = IntentDescription("Translates the text in a screenshot and shows it in a floating window.")

    @Parameter(title: "Screenshot", supportedContentTypes: [.image], inputConnectionBehavior: .connectToPreviousIntentResult)
    var image: IntentFile

    static var parameterSummary: some ParameterSummary { Summary("Translate \(\.$image)") }

    func perform() async throws -> some IntentResult & ReturnsValue<IntentFile> & ShowsSnippetIntent {
        guard let picture = UIImage(data: image.data) else { throw IntentMessage(text: L("Bu dosya bir görüntü değil", "This file isn't an image")) }
        let result: TranslationResult
        do {
            result = try await ScreenTranslator.translate(picture, isScreen: true)
        } catch {
            throw IntentMessage(text: NativeBridge.message((error as? TranslateFailure)?.code))
        }
        await ResultStore.shared.set(result)
        let file = IntentFile(fileURL: URL(fileURLWithPath: result.translated), filename: "WordBee.jpg", type: .jpeg)
        return .result(value: file, snippetIntent: ShowResultIntent())
    }
}

struct ShowResultIntent: SnippetIntent {
    static let title: LocalizedStringResource = "Show last translation"
    static let isDiscoverable: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult & ShowsSnippetView {
        .result(view: ResultSnippet(result: ResultStore.shared.result, original: ResultStore.shared.showsOriginal, saved: ResultStore.shared.saved, copied: ResultStore.shared.copied))
    }
}

struct ToggleOriginalIntent: AppIntent {
    static let title: LocalizedStringResource = "Switch between translation and original"
    static let isDiscoverable: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult {
        ResultStore.shared.showsOriginal.toggle()
        return .result()
    }
}

struct CopyTranslationIntent: AppIntent {
    static let title: LocalizedStringResource = "Copy translation"
    static let isDiscoverable: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult {
        UIPasteboard.general.string = ResultStore.shared.result?.translatedText
        ResultStore.shared.copied = true
        return .result()
    }
}

struct SaveTranslationIntent: AppIntent {
    static let title: LocalizedStringResource = "Save translation to Photos"
    static let isDiscoverable: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult {
        guard let r = ResultStore.shared.result else { return .result() }
        ResultStore.shared.saved = await PhotoSaver.save(ResultStore.shared.showsOriginal ? r.original : r.translated)
        return .result()
    }
}

struct OpenResultIntent: AppIntent {
    static let title: LocalizedStringResource = "Open translation in WordBee"
    static let isDiscoverable: Bool = false
    static let openAppWhenRun: Bool = true

    @MainActor
    func perform() async throws -> some IntentResult {
        if let r = ResultStore.shared.result { MainViewControllerKt.openResult(json: IosPlatformKt.encodeResult(result: r)) }
        return .result()
    }
}

enum PhotoSaver {
    static func save(_ path: String) async -> Bool {
        let status = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
        guard status == .authorized || status == .limited else { return false }
        do {
            try await PHPhotoLibrary.shared().performChanges {
                PHAssetCreationRequest.forAsset().addResource(with: .photo, fileURL: URL(fileURLWithPath: path), options: nil)
            }
            return true
        } catch { return false }
    }
}

// MARK: - Pencere

struct ResultSnippet: View {
    let result: TranslationResult?
    let original: Bool
    let saved: Bool
    let copied: Bool

    private let ink = Color(red: 28 / 255, green: 33 / 255, blue: 39 / 255)
    private let honey = Color(red: 235 / 255, green: 161 / 255, blue: 21 / 255)

    var body: some View {
        if let result {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 4) {
                    Button(intent: ToggleOriginalIntent()) {
                        Text(original ? L("Çeviri", "Translation") : L("Özgün", "Original"))
                            .font(.subheadline.weight(.semibold)).foregroundStyle(ink)
                            .padding(.horizontal, 16).frame(height: 44)
                            .background(honey, in: RoundedRectangle(cornerRadius: 14))
                    }
                    Spacer(minLength: 8)
                    icon(copied ? "checkmark" : "doc.on.doc", L("Çeviriyi kopyala", "Copy translation"), CopyTranslationIntent())
                    icon(saved ? "checkmark" : "square.and.arrow.down", L("Fotoğraflara kaydet", "Save to photos"), SaveTranslationIntent())
                    icon("arrow.up.left.and.arrow.down.right", L("Tam ekran", "Full screen"), OpenResultIntent())
                }
                .buttonStyle(.plain)
                if let image = Self.load(original ? result.original : result.translated) {
                    Image(uiImage: image).resizable().scaledToFit()
                        .clipShape(RoundedRectangle(cornerRadius: 16))
                        .accessibilityLabel(original ? result.sourceText : result.translatedText)
                }
            }
            .padding(14)
        } else {
            Text(L("Gösterilecek çeviri yok. Kestirmeyi yeniden çalıştırın.", "There's no translation to show. Run the shortcut again.")).padding()
        }
    }

    private func icon<I: AppIntent>(_ name: String, _ label: String, _ intent: I) -> some View {
        Button(intent: intent) {
            Image(systemName: name).font(.system(size: 17, weight: .medium)).frame(width: 44, height: 44).contentShape(Rectangle())
        }
        .accessibilityLabel(label)
    }

    /// Pencere sistem sürecinde çizildiği için görüntü küçük tutulur.
    private static func load(_ path: String) -> UIImage? {
        guard let full = UIImage(contentsOfFile: path) else { return nil }
        let k = min(1, 900 / full.size.width)
        return full.preparingThumbnail(of: CGSize(width: full.size.width * k, height: full.size.height * k)) ?? full
    }
}
