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
            .translationTask(apple.request) { session in await apple.run(session) }
    }
}
