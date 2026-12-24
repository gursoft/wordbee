package com.gursoft.wordbee

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.platform.Attachment
import com.gursoft.wordbee.platform.ModelState
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.platform.PageEvents
import com.gursoft.wordbee.platform.PageView
import com.gursoft.wordbee.platform.Platform
import com.gursoft.wordbee.platform.TranslationOutcome
import com.gursoft.wordbee.platform.TranslationResult
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.UIKit.UIView
import platform.posix.memcpy
import kotlin.coroutines.resume

interface StringCallback { fun onResult(value: String?) }
interface BoolCallback { fun onResult(ok: Boolean) }

/** Swift: BeePage.swift */
interface IosPage : PageView { fun view(): UIView }

/** Swift'te yazılan yerel işler: iosApp/iosApp/NativeBridge.swift bu arayüzü uygular. */
interface IosNative {
    fun version(): String
    fun preferredLanguage(): String
    fun readSetting(key: String): String?
    fun writeSetting(key: String, value: String)

    /** Vision'ın okuyabildiği dillerin tablodaki kodları */
    fun readableLanguages(): List<String>
    /** Virgülle ayrılmış kodlar */
    fun appleLanguages(done: StringCallback)
    /** "ready", "needed", "unsupported" */
    fun modelState(engine: String, from: String, to: String, done: StringCallback)
    fun download(engine: String, from: String, to: String, done: BoolCallback)
    fun installed(engine: String, done: StringCallback)
    fun deleteModel(lang: String, done: BoolCallback)

    fun identify(text: String, done: StringCallback)
    /** Çeviriler aynı sırayla JSON dizisi olarak döner; olmazsa null */
    fun translateTexts(texts: List<String>, engine: String, from: String, to: String, done: StringCallback)
    fun createPage(script: String, events: PageEvents): IosPage
    fun clearWebData(done: BoolCallback)

    fun pickImage(done: StringCallback)
    /** TranslationResult JSON'u ya da "error:kod" */
    fun translateImage(path: String, done: StringCallback)
    fun readFile(path: String): NSData?
    fun saveToPhotos(path: String, done: BoolCallback)

    fun setClipboard(text: String)
    fun shareText(text: String)
    fun openUrl(url: String)
    fun openSettings()
    /** Attachment listesi JSON */
    fun pickAttachments(max: Int, done: StringCallback)
    fun composeMail(to: String, subject: String, body: String, paths: List<String>, done: BoolCallback)
    fun setLightStatusBar(darkIcons: Boolean)
}

class IosPlatform(private val native: IosNative) : Platform {
    override val os = Os.Ios
    override val version: String get() = native.version()
    override fun systemLanguage(): String = native.preferredLanguage()
    override fun readSetting(key: String): String? = native.readSetting(key)
    override fun writeSetting(key: String, value: String) = native.writeSetting(key, value)

    override val engines = listOf("apple", "google")
    private val readable: Set<String> by lazy { native.readableLanguages().toSet() }
    override fun readableLanguages(): Set<String> = readable

    override suspend fun translatableLanguages(engine: String): Set<String> =
        if (engine == "google") Languages.google else codes { native.appleLanguages(it) }.toSet()

    override suspend fun modelState(engine: String, from: String, to: String): ModelState =
        when (string { native.modelState(engine, from, to, it) }) {
            "ready" -> ModelState.Ready
            "needed" -> ModelState.Needed
            else -> ModelState.Unsupported
        }

    override suspend fun download(engine: String, from: String, to: String): Boolean = bool { native.download(engine, from, to, it) }
    override suspend fun installed(engine: String): List<String> = codes { native.installed(engine, it) }
    override suspend fun deleteModel(lang: String): Boolean = bool { native.deleteModel(lang, it) }

    // iOS başka uygulamaların üstüne çizmeye izin vermez; bu iş Kestirmeler ile yapılır
    override val bubbleRunning = MutableStateFlow(false)
    override fun canDrawOverlay() = true
    override fun requestOverlay() {}
    override fun canNotify() = true
    override fun requestNotify() {}
    override fun startBubble() {}
    override fun stopBubble() {}

    override suspend fun identify(text: String): String? = string { native.identify(text, it) }

    override suspend fun translateTexts(texts: List<String>, engine: String, from: String, to: String): List<String>? =
        string { native.translateTexts(texts, engine, from, to, it) }?.let { Json.decodeFromString<List<String>>(it) }?.takeIf { it.size == texts.size }

    override fun createPage(script: String, events: PageEvents): PageView = native.createPage(script, events)

    @OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)
    @Composable
    override fun PageHost(page: PageView, modifier: Modifier) {
        val web = page as IosPage
        // Dokunuşlar gecikmeden sayfaya gider
        key(web) {
            UIKitView(
                factory = { web.view().also { it.removeFromSuperview() } }, modifier = modifier,
                properties = UIKitInteropProperties(interactionMode = UIKitInteropInteractionMode.NonCooperative, isNativeAccessibilityEnabled = true),
            )
        }
    }

    override suspend fun clearWebData() { bool { native.clearWebData(it) } }

    override suspend fun pickImage(): String? = string { native.pickImage(it) }

    override suspend fun translateImage(path: String): TranslationOutcome {
        val s = string { native.translateImage(path, it) } ?: return TranslationOutcome(null, "failed")
        if (s.startsWith("error:")) return TranslationOutcome(null, s.removePrefix("error:"))
        return TranslationOutcome(Json.decodeFromString<TranslationResult>(s))
    }

    override fun decodeImage(path: String): ImageBitmap? = native.readFile(path)?.let { data ->
        runCatching { Image.makeFromEncoded(data.toByteArray()).toComposeImageBitmap() }.getOrNull()
    }

    override suspend fun saveToPhotos(path: String): Boolean = bool { native.saveToPhotos(path, it) }
    override fun copyText(text: String) = native.setClipboard(text)
    override fun shareText(text: String) = native.shareText(text)
    override fun openUrl(url: String) = native.openUrl(url)
    override fun openAppSettings() = native.openSettings()
    override fun openShortcuts() = native.openUrl("shortcuts://create-shortcut")

    override suspend fun pickAttachments(max: Int): List<Attachment> =
        string { native.pickAttachments(max, it) }?.let { Json.decodeFromString<List<Attachment>>(it) } ?: emptyList()

    override suspend fun composeMail(to: String, subject: String, body: String, attachments: List<Attachment>): Boolean =
        bool { native.composeMail(to, subject, body, attachments.map { a -> a.path }, it) }

    override fun setLightStatusBar(darkIcons: Boolean) = native.setLightStatusBar(darkIcons)

    @Composable
    override fun BackHandler(enabled: Boolean, onBack: () -> Unit) {}

    private suspend fun string(call: (StringCallback) -> Unit): String? = suspendCancellableCoroutine { c ->
        call(object : StringCallback { override fun onResult(value: String?) { if (c.isActive) c.resume(value) } })
    }

    private suspend fun codes(call: (StringCallback) -> Unit): List<String> = string(call)?.split(',')?.filter { it.isNotEmpty() } ?: emptyList()

    private suspend fun bool(call: (BoolCallback) -> Unit): Boolean = suspendCancellableCoroutine { c ->
        call(object : BoolCallback { override fun onResult(ok: Boolean) { if (c.isActive) c.resume(ok) } })
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

/** Swift tarafı sonucu bununla JSON'a çevirir. */
fun encodeResult(result: TranslationResult): String = Json.encodeToString(result)
fun encodeAttachments(items: List<Attachment>): String = Json.encodeToString(items)
