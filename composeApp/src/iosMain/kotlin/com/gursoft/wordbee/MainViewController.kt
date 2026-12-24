package com.gursoft.wordbee

import androidx.compose.ui.window.ComposeUIViewController
import com.gursoft.wordbee.platform.TranslationResult
import kotlinx.serialization.json.Json
import platform.UIKit.UIViewController

private object Graph { var app: AppState? = null }

private var pendingResult: String? = null
private var pendingShared: String? = null

/** Swift: MainViewControllerKt.MainViewController(native: NativeBridge.shared) */
fun MainViewController(native: IosNative): UIViewController {
    val app = Graph.app ?: AppState(IosPlatform(native)).also { Graph.app = it }
    val pending = pendingResult
    pendingResult = null
    if (pending != null) show(app, pending)
    val shared = pendingShared
    pendingShared = null
    if (shared != null) app.openShared(shared)
    return ComposeUIViewController { App(app, splash = pending == null && shared == null) }
}

/** Kestirme penceresindeki "Tam ekran" düğmesi son çeviriyi uygulamada açar. */
fun openResult(json: String) {
    val app = Graph.app
    if (app == null) pendingResult = json else show(app, json)
}

/** Paylaş › WordBee eklentisinin gönderdiği bağlantı ya da metin */
fun openShared(text: String) {
    val app = Graph.app
    if (app == null) pendingShared = text else app.openShared(text)
}

private fun show(app: AppState, json: String) {
    val r = runCatching { Json.decodeFromString<TranslationResult>(json) }.getOrNull() ?: return
    app.stack.clear()
    app.open(Screen.Result(r))
}
