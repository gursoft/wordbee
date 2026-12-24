import UIKit
import UniformTypeIdentifiers

/// Paylaş › WordBee: sayfanın bağlantısını (ya da seçili metni) alıp WordBee'nin tarayıcısında açar.
@objc(ShareViewController)
final class ShareViewController: UIViewController {
    private var started = false

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        if started { return }
        started = true
        Task { @MainActor in
            guard let text = await shared(), let url = link(text) else { show(L("WordBee yalnız bağlantı ve metin açabilir.", "WordBee can only open links and text.")); return }
            open(url) { [weak self] ok in
                if ok { self?.extensionContext?.completeRequest(returningItems: nil); return }
                // iOS uygulamayı açmazsa bağlantı kaybolmasın
                UIPasteboard.general.string = text
                self?.show(L("Kopyalandı. WordBee'yi açın, \"Web sayfasında gez\"e dokunup yapıştırın.", "Copied. Open WordBee, tap \"Browse a web page\" and paste it."))
            }
        }
    }

    private func shared() async -> String? {
        let items = (extensionContext?.inputItems ?? []).compactMap { $0 as? NSExtensionItem }
        let all = items.flatMap { $0.attachments ?? [] }
        for p in all where p.hasItemConformingToTypeIdentifier(UTType.url.identifier) {
            if let u = try? await p.loadItem(forTypeIdentifier: UTType.url.identifier) as? URL, !u.isFileURL { return u.absoluteString }
        }
        for p in all where p.hasItemConformingToTypeIdentifier(UTType.plainText.identifier) {
            if let s = try? await p.loadItem(forTypeIdentifier: UTType.plainText.identifier) as? String, !s.isEmpty { return s }
        }
        return items.compactMap { $0.attributedContentText?.string }.first { !$0.isEmpty }
    }

    private func link(_ text: String) -> URL? {
        var c = URLComponents()
        c.scheme = "wordbee"
        c.host = "open"
        c.queryItems = [URLQueryItem(name: "text", value: String(text.prefix(20_000)))]
        return c.url
    }

    private func open(_ url: URL, _ done: @escaping (Bool) -> Void) {
        var responder: UIResponder? = self
        while let r = responder {
            if let app = r as? UIApplication { app.open(url, options: [:], completionHandler: done); return }
            responder = r.next
        }
        done(false)
    }

    private func show(_ text: String) {
        view.backgroundColor = .systemBackground
        let label = UILabel()
        label.text = text
        label.numberOfLines = 0
        label.textAlignment = .center
        label.font = .preferredFont(forTextStyle: .body)
        label.adjustsFontForContentSizeCategory = true
        var config = UIButton.Configuration.filled()
        config.title = L("Kapat", "Close")
        config.baseBackgroundColor = UIColor(red: 235 / 255, green: 161 / 255, blue: 21 / 255, alpha: 1)
        config.baseForegroundColor = UIColor(red: 28 / 255, green: 33 / 255, blue: 39 / 255, alpha: 1)
        config.contentInsets = NSDirectionalEdgeInsets(top: 14, leading: 28, bottom: 14, trailing: 28)
        let button = UIButton(configuration: config, primaryAction: UIAction { [weak self] _ in self?.extensionContext?.completeRequest(returningItems: nil) })
        let stack = UIStackView(arrangedSubviews: [label, button])
        stack.axis = .vertical
        stack.alignment = .center
        stack.spacing = 24
        stack.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(stack)
        NSLayoutConstraint.activate([
            stack.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            stack.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 32),
            stack.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -32),
        ])
    }
}

private func L(_ tr: String, _ en: String) -> String { (Locale.preferredLanguages.first ?? "en").hasPrefix("tr") ? tr : en }
