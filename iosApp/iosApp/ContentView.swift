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
            // Apple dillerini indirme izni yalnız görünür bir ekran üzerinden istenebiliyor
            // Paylaş › WordBee: wordbee://open?text=...
            .onOpenURL { url in
                let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems
                if url.scheme == "wordbee", let text = items?.first(where: { $0.name == "text" })?.value { MainViewControllerKt.openShared(text: text) }
            }
            .translationTask(apple.request) { session in await apple.run(session) }
    }
}
