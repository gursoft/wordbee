package com.gursoft.wordbee

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.gursoft.wordbee.core.OcrLine
import com.gursoft.wordbee.data.Languages
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { if (c.isActive) c.resume(it) }
    addOnFailureListener { if (c.isActive) c.resumeWithException(it) }
    addOnCanceledListener { c.cancel() }
}

/** Metin tanıma: her yazı sistemi için ayrı model, hepsi uygulamanın içinde. */
object Ocr {
    private enum class Script { Latin, Chinese, Japanese, Korean, Devanagari }

    private val cache = HashMap<Script, TextRecognizer>()

    @Synchronized
    private fun recognizer(s: Script): TextRecognizer = cache.getOrPut(s) {
        TextRecognition.getClient(
            when (s) {
                Script.Latin -> TextRecognizerOptions.DEFAULT_OPTIONS
                Script.Chinese -> ChineseTextRecognizerOptions.Builder().build()
                Script.Japanese -> JapaneseTextRecognizerOptions.Builder().build()
                Script.Korean -> KoreanTextRecognizerOptions.Builder().build()
                Script.Devanagari -> DevanagariTextRecognizerOptions.Builder().build()
            }
        )
    }

    private val notLatin = setOf(
        "ar", "be", "bg", "bn", "fa", "gu", "ka", "he", "kn", "mk", "ru", "ta", "te", "th", "uk", "ur", "el", "zh-Hant",
    )
    val languages: Set<String> = Languages.google - notLatin

    suspend fun read(bitmap: Bitmap, language: String?): List<OcrLine> = when (language) {
        null -> readUnknown(bitmap)
        "zh" -> run(bitmap, Script.Chinese)
        "ja" -> run(bitmap, Script.Japanese)
        "ko" -> run(bitmap, Script.Korean)
        "hi", "mr" -> run(bitmap, Script.Devanagari)
        else -> run(bitmap, Script.Latin)
    }

    /** Dil bilinmiyorsa önce hangi alfabenin baskın olduğuna bakılır. */
    private suspend fun readUnknown(bitmap: Bitmap): List<OcrLine> = coroutineScope {
        val (latin, han, hangul, deva) = listOf(Script.Latin, Script.Chinese, Script.Korean, Script.Devanagari)
            .map { s -> async { run(bitmap, s) } }.awaitAll()
        when {
            share(hangul) { it in '\uac00'..'\ud7a3' } > 0.2f -> hangul
            share(deva) { it in '\u0900'..'\u097f' } > 0.2f -> deva
            share(han) { it in '\u3040'..'\u9fff' } > 0.2f -> {
                val ja = run(bitmap, Script.Japanese)
                if (share(ja) { it in '\u3040'..'\u30ff' } > 0.08f) ja else han
            }
            else -> latin
        }
    }

    private fun share(lines: List<OcrLine>, test: (Char) -> Boolean): Float {
        val letters = lines.sumOf { l -> l.text.count { it.isLetter() } }
        return if (letters == 0) 0f else lines.sumOf { l -> l.text.count(test) }.toFloat() / letters
    }

    private suspend fun run(bitmap: Bitmap, script: Script): List<OcrLine> =
        recognizer(script).process(InputImage.fromBitmap(bitmap, 0)).await().textBlocks.flatMap { it.lines }.mapNotNull { l ->
            val b = l.boundingBox ?: return@mapNotNull null
            OcrLine(l.text, b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        }
}

/** Google ML Kit ile telefonda çeviri. */
object GoogleTranslate {
    private val manager get() = RemoteModelManager.getInstance()
    private val translators = HashMap<String, Translator>()
    private val identifier by lazy { LanguageIdentification.getClient() }

    private fun model(code: String) = TranslateRemoteModel.Builder(code).build()

    suspend fun isInstalled(code: String): Boolean = code == "en" || runCatching { manager.isModelDownloaded(model(code)).await() }.getOrDefault(false)

    suspend fun installed(): List<String> =
        (runCatching { manager.getDownloadedModels(TranslateRemoteModel::class.java).await().map { it.language } }.getOrDefault(emptyList()) + "en").distinct()

    suspend fun download(code: String): Boolean =
        code == "en" || runCatching { manager.download(model(code), DownloadConditions.Builder().build()).await() }.isSuccess

    suspend fun delete(code: String): Boolean = runCatching { manager.deleteDownloadedModel(model(code)).await() }.isSuccess

    suspend fun identify(text: String): String? =
        runCatching { Languages.normalize(identifier.identifyLanguage(text.take(1500)).await()) }.getOrNull()

    @Synchronized
    private fun translator(from: String, to: String): Translator = translators.getOrPut("$from>$to") {
        Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build())
    }

    suspend fun translate(texts: List<String>, from: String, to: String): List<String> = coroutineScope {
        val t = translator(from, to)
        texts.map { async { t.translate(it).await() } }.awaitAll()
    }
}
