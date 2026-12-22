package com.gursoft.wordbee.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

enum class Os { Android, Ios }

/** Ready: diller telefonda. Needed: indirilmeli. Unsupported: bu motor bu çifti çevirmiyor. */
enum class ModelState { Ready, Needed, Unsupported }

@Serializable
data class TranslationResult(
    val original: String,
    val translated: String,
    val source: String,
    val target: String,
    val sourceText: String,
    val translatedText: String,
    val engine: String,
)

/** error: "empty" (yazı yok), "same" (zaten hedef dilde), "model" (dil indirilmemiş), "failed" */
class TranslationOutcome(val result: TranslationResult?, val error: String? = null)

@Serializable
data class Attachment(val path: String, val name: String, val size: Long)

/** Telefona özgü her iş bu arayüzden geçer: AndroidPlatform.kt ve IosPlatform.kt. */
interface Platform {
    val os: Os
    val version: String
    fun systemLanguage(): String

    fun readSetting(key: String): String?
    fun writeSetting(key: String, value: String)

    /* Diller. Motorlar: "google" (ML Kit), "apple" (yalnız iOS) */
    val engines: List<String>
    /** Ekrandan okunabilen dillerin kodları */
    fun readableLanguages(): Set<String>
    suspend fun translatableLanguages(engine: String): Set<String>
    suspend fun modelState(engine: String, from: String, to: String): ModelState
    suspend fun download(engine: String, from: String, to: String): Boolean
    suspend fun installed(engine: String): List<String>
    /** Yalnız Google modelleri uygulamadan silinebilir. */
    suspend fun deleteModel(lang: String): Boolean

    /* Android: ekranın üstünde yüzen arı düğmesi (iOS'ta hep kapalı) */
    val bubbleRunning: StateFlow<Boolean>
    fun canDrawOverlay(): Boolean
    fun requestOverlay()
    fun canNotify(): Boolean
    fun requestNotify()
    fun startBubble()
    fun stopBubble()

    /* Görselden çeviri ve sonuç */
    suspend fun pickImage(): String?
    suspend fun translateImage(path: String): TranslationOutcome
    fun decodeImage(path: String): ImageBitmap?
    suspend fun saveToPhotos(path: String): Boolean

    fun copyText(text: String)
    fun shareText(text: String)
    fun openUrl(url: String)
    fun openAppSettings()
    /** iOS: Kestirmeler uygulaması */
    fun openShortcuts()

    suspend fun pickAttachments(max: Int): List<Attachment>
    /** Posta uygulamasını dolu bir taslakla açar; açılamazsa false. */
    suspend fun composeMail(to: String, subject: String, body: String, attachments: List<Attachment>): Boolean

    fun setLightStatusBar(darkIcons: Boolean)

    @Composable
    fun BackHandler(enabled: Boolean, onBack: () -> Unit)
}
