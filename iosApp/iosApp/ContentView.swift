import SwiftUI
import UIKit
import Translation
import ComposeApp

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(native: NativeBridge.shared)
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    @ObservedObject private var apple = AppleLanguages.shared

    var body: some View {
        ComposeView()
            .ignoresSafeArea(.all)
            // Paylaş › WordBee: wordbee://open?text=...
            .onOpenURL { url in
                let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems
                if url.scheme == "wordbee", let text = items?.first(where: { $0.name == "text" })?.value { MainViewControllerKt.openShared(text: text) }
            }
            #if targetEnvironment(simulator)
            // .github/workflows/ios-check.yml: "-share <bağlantı>" ile açılınca paylaşılmış gibi davranır
            .onAppear {
                if let text = UserDefaults.standard.string(forKey: "share") { DispatchQueue.main.asyncAfter(deadline: .now() + 1) { MainViewControllerKt.openShared(text: text) } }
            }
            #endif
            // Apple dillerini indirme izni yalnız görünür bir ekran üzerinden istenebiliyor
            .translationTask(apple.request) { session in await apple.run(session) }
    }
}
