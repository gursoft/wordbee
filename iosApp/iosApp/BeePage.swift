import UIKit
import WebKit
import ComposeApp

/// Tarayıcının web görünümü. Çeviri betiği ayrı bir "dünyada" çalışır: sayfa betiği göremez, betik yalnız sayfanın yazısını görür.
final class BeePage: NSObject, IosPage, WKNavigationDelegate, WKUIDelegate, WKScriptMessageHandler {
    private static let world = WKContentWorld.world(name: "WordBee")

    private let web: WKWebView
    private let events: PageEvents
    private var watchers: [NSKeyValueObservation] = []
    private var closed = false

    init(script: String, events: PageEvents) {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.userContentController.addUserScript(WKUserScript(source: script, injectionTime: .atDocumentEnd, forMainFrameOnly: true, in: Self.world))
        web = WKWebView(frame: .zero, configuration: config)
        self.events = events
        super.init()
        config.userContentController.add(self, contentWorld: Self.world, name: PageScript.shared.HANDLER)
        web.navigationDelegate = self
        web.uiDelegate = self
        web.allowsBackForwardNavigationGestures = true
        watchers = [
            web.observe(\.estimatedProgress) { [weak self] _, _ in self?.state() },
            web.observe(\.isLoading) { [weak self] _, _ in self?.state() },
            web.observe(\.title) { [weak self] _, _ in self?.state() },
            web.observe(\.url) { [weak self] _, _ in self?.state() },
            web.observe(\.canGoBack) { [weak self] _, _ in self?.state() },
            web.observe(\.canGoForward) { [weak self] _, _ in self?.state() },
        ]
    }

    private func state() {
        DispatchQueue.main.async { [weak self] in
            guard let self, !self.closed else { return }
            self.events.onState(
                url: self.web.url?.absoluteString ?? "", title: self.web.title ?? "",
                progress: self.web.isLoading ? Float(self.web.estimatedProgress) : 1,
                canBack: self.web.canGoBack, canForward: self.web.canGoForward
            )
        }
    }

    // MARK: Kotlin'den gelen istekler

    func view() -> UIView { web }
    func load(url: String) { if let u = URL(string: url) { web.load(URLRequest(url: u)) } else { events.onError() } }
    func loadHtml(html: String) { web.loadHTMLString(html, baseURL: nil) }
    func back() { web.goBack() }
    func forward() { web.goForward() }
    func reload() { web.reload() }
    func run(script: String) { if !closed { web.evaluateJavaScript(script, in: nil, in: Self.world, completionHandler: nil) } }

    func close() {
        closed = true
        watchers = []
        web.stopLoading()
        web.configuration.userContentController.removeAllScriptMessageHandlers()
        web.configuration.userContentController.removeAllUserScripts()
        web.navigationDelegate = nil
        web.uiDelegate = nil
        web.removeFromSuperview()
    }

    // MARK: Sayfadan gelenler

    func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
        guard !closed, let json = message.body as? String else { return }
        events.onMessage(json: json)
    }

    func webView(_ webView: WKWebView, didCommit navigation: WKNavigation!) { if !closed { events.onStart(); state() } }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        let e = error as NSError
        // İptal edilen istek ve indirmeye dönüşen bağlantı hata sayılmaz
        if closed || e.code == NSURLErrorCancelled || e.domain == "WebKitErrorDomain" { return }
        events.onError()
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) { if !closed { webView.reload() } }

    /// Telefon ve posta bağlantıları kendi uygulamasında açılır; öbür uygulama bağlantıları açılmaz.
    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        let scheme = action.request.url?.scheme?.lowercased() ?? ""
        if ["http", "https", "about", "data", "blob"].contains(scheme) { decisionHandler(.allow); return }
        if action.navigationType == .linkActivated, ["tel", "mailto", "sms"].contains(scheme), let url = action.request.url { UIApplication.shared.open(url) }
        decisionHandler(.cancel)
    }

    /// Yeni sekme isteyen bağlantılar aynı görünümde açılır.
    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration, for action: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if action.targetFrame == nil { webView.load(action.request) }
        return nil
    }

    static func clearData() async {
        await WKWebsiteDataStore.default().removeData(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(), modifiedSince: .distantPast)
    }
}
