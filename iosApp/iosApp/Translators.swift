import Foundation
import NaturalLanguage
import Translation
import MLKitTranslate
import MLKitCommon
import ComposeApp

/// Tablodaki kod ("zh", "no", "tl") ile Apple'ın kullandığı kod arasında çeviri.
enum Code {
    static func apple(_ code: String) -> Locale.Language {
        switch code {
        case "zh": return Locale.Language(identifier: "zh-Hans")
        case "no": return Locale.Language(identifier: "nb")
        case "tl": return Locale.Language(identifier: "fil")
        default: return Locale.Language(identifier: code)
        }
    }

    static func table(_ identifier: String) -> String? { Languages.shared.normalize(raw: identifier) }

    static func identify(_ text: String) -> String? {
        let r = NLLanguageRecognizer()
        r.processString(String(text.prefix(2000)))
        guard let l = r.dominantLanguage, l != .undetermined else { return nil }
        return table(l.rawValue)
    }
}

/// iPhone'un kendi çeviri dilleri (iOS 26: yüklü dillerle arka planda da çalışır).
@MainActor
final class AppleLanguages: ObservableObject {
    static let shared = AppleLanguages()
    @Published var request: TranslationSession.Configuration?
    private var waiting: CheckedContinuation<Void, Never>?

    nonisolated static func supported() async -> [String] {
        let all = await LanguageAvailability().supportedLanguages
        return Array(Set(all.compactMap { Code.table($0.maximalIdentifier) })).sorted()
    }

    nonisolated static func state(_ from: String, _ to: String) async -> String {
        switch await LanguageAvailability().status(from: Code.apple(from), to: Code.apple(to)) {
        case .installed: return "ready"
        case .supported: return "needed"
        default: return "unsupported"
        }
    }

    nonisolated static func installed() async -> [String] {
        var out = Set<String>()
        for code in await supported() where code != "en" {
            if await state(code, "en") == "ready" { out.insert(code); out.insert("en") }
        }
        return out.sorted()
    }

    nonisolated static func translate(_ texts: [String], _ from: String, _ to: String) async throws -> [String] {
        let session = TranslationSession(installedSource: Code.apple(from), target: Code.apple(to))
        let requests = texts.enumerated().map { TranslationSession.Request(sourceText: $0.element, clientIdentifier: String($0.offset)) }
        var out = texts
        for r in try await session.translations(from: requests) {
            if let id = r.clientIdentifier, let i = Int(id), out.indices.contains(i) { out[i] = r.targetText }
        }
        return out
    }

    /// Sistem indirme penceresini açar; pencere kapanınca döner.
    func download(_ from: String, _ to: String) async -> Bool {
        waiting?.resume()
        waiting = nil
        request = nil
        try? await Task.sleep(for: .milliseconds(80))
        await withCheckedContinuation { c in
            waiting = c
            request = TranslationSession.Configuration(source: Code.apple(from), target: Code.apple(to))
        }
        return await Self.state(from, to) == "ready"
    }

    func run(_ session: TranslationSession) async {
        try? await session.prepareTranslation()
        waiting?.resume()
        waiting = nil
    }
}

/// Google ML Kit ile telefonda çeviri.
final class GoogleLanguages {
    static let shared = GoogleLanguages()
    private var translators: [String: Translator] = [:]
    private let lock = NSLock()

    private func model(_ code: String) -> TranslateRemoteModel {
        TranslateRemoteModel.translateRemoteModel(language: TranslateLanguage(rawValue: code))
    }

    func isInstalled(_ code: String) -> Bool {
        code == "en" || ModelManager.modelManager().isModelDownloaded(model(code))
    }

    func installed() -> [String] {
        let list = ModelManager.modelManager().downloadedTranslateModels.map { $0.language.rawValue }
        return Array(Set(list + ["en"])).sorted()
    }

    private func translator(_ from: String, _ to: String) -> Translator {
        lock.lock(); defer { lock.unlock() }
        let key = "\(from)>\(to)"
        if let t = translators[key] { return t }
        let t = Translator.translator(options: TranslatorOptions(sourceLanguage: TranslateLanguage(rawValue: from), targetLanguage: TranslateLanguage(rawValue: to)))
        translators[key] = t
        return t
    }

    func download(_ from: String, _ to: String) async -> Bool {
        let t = translator(from, to)
        let conditions = ModelDownloadConditions(allowsCellularAccess: true, allowsBackgroundDownloading: true)
        return await withCheckedContinuation { c in
            t.downloadModelIfNeeded(with: conditions) { error in c.resume(returning: error == nil) }
        }
    }

    func delete(_ code: String) async -> Bool {
        lock.lock()
        translators = translators.filter { !$0.key.split(separator: ">").contains(Substring(code)) }
        lock.unlock()
        return await withCheckedContinuation { c in
            ModelManager.modelManager().deleteDownloadedModel(model(code)) { error in c.resume(returning: error == nil) }
        }
    }

    func translate(_ texts: [String], _ from: String, _ to: String) async throws -> [String] {
        let t = translator(from, to)
        var out: [String] = []
        for text in texts {
            out.append(try await withCheckedThrowingContinuation { (c: CheckedContinuation<String, Error>) in
                t.translate(text) { result, error in
                    if let result { c.resume(returning: result) } else { c.resume(throwing: error ?? CocoaError(.featureUnsupported)) }
                }
            })
        }
        return out
    }
}
