package com.gursoft.wordbee

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gursoft.wordbee.data.AUTO
import com.gursoft.wordbee.data.Language
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.i18n.Lang
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.ModelState
import com.gursoft.wordbee.platform.Platform
import com.gursoft.wordbee.platform.TranslationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Tab { Translate, Setup, Settings }

sealed interface Screen {
    data class PickLanguage(val forSource: Boolean) : Screen
    data class Guide(val id: String) : Screen
    data object Downloads : Screen
    data object UiLanguage : Screen
    data object Demo : Screen
    data object Contact : Screen
    data object Legal : Screen
    data class LegalText(val id: String) : Screen
    /** Sayfayı yerinde çeviren tarayıcı */
    data object Web : Screen
    data class Result(val result: TranslationResult) : Screen
}

enum class PairStatus { Checking, Ready, Needed, Downloading, Failed, Unsupported }

/** Ayar anahtarları; Swift tarafı (ScreenTranslator.swift) aynı adlarla okur. */
object Keys {
    const val SOURCE = "source"
    const val TARGET = "target"
    const val ENGINE = "engine"
    const val DISPLAY = "display"
    const val LANGUAGE = "ui_language"
    const val THEME = "theme"
    const val ONBOARDED = "onboarded"
}

class AppState(val platform: Platform) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var source by mutableStateOf(platform.readSetting(Keys.SOURCE) ?: "en"); private set
    var target by mutableStateOf(platform.readSetting(Keys.TARGET) ?: defaultTarget()); private set
    var engine by mutableStateOf(platform.readSetting(Keys.ENGINE)?.takeIf { it in platform.engines } ?: platform.engines.first()); private set
    /** "full": çeviri ekranın üstüne oturur, "window": yüzen pencere */
    var display by mutableStateOf(platform.readSetting(Keys.DISPLAY) ?: "full"); private set
    /** "" = telefonun dili */
    var uiLanguage by mutableStateOf(platform.readSetting(Keys.LANGUAGE) ?: ""); private set
    /** "" = telefonun ayarı, "light", "dark" */
    var theme by mutableStateOf(platform.readSetting(Keys.THEME) ?: ""); private set
    var onboarding by mutableStateOf(platform.readSetting(Keys.ONBOARDED) != "1"); private set

    var tab by mutableStateOf(Tab.Translate)
    val stack = mutableStateListOf<Screen>()

    var pair by mutableStateOf(PairStatus.Checking); private set
    var translatable by mutableStateOf<Set<String>>(emptySet()); private set
    var working by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set

    val browser = Browser(this)

    private var pairJob: Job? = null
    private var messageJob: Job? = null

    init {
        Lang.apply(uiLanguage, platform.systemLanguage())
        // Ekran çevirisi uygulama açılmadan da çalıştığı için ilk değerler hemen yazılır
        listOf(Keys.SOURCE to source, Keys.TARGET to target, Keys.ENGINE to engine, Keys.DISPLAY to display)
            .forEach { (k, v) -> platform.writeSetting(k, v) }
        refreshPair()
    }

    private fun defaultTarget(): String {
        val sys = Languages.normalize(platform.systemLanguage()) ?: "tr"
        return if (sys == (platform.readSetting(Keys.SOURCE) ?: "en")) "tr" else sys
    }

    /* ---- gezinme ---- */

    fun open(s: Screen) { stack.add(s) }

    /** Tarayıcıda önce bir önceki sayfaya dönülür. */
    fun back() {
        if (stack.lastOrNull() == Screen.Web && browser.back()) return
        close()
    }

    fun close() {
        if (stack.isEmpty()) return
        if (stack.removeAt(stack.lastIndex) == Screen.Web) browser.close()
    }

    /** Paylaş › WordBee */
    fun openShared(text: String) {
        if (onboarding) finishOnboarding()
        if (Screen.Web !in stack) { stack.clear(); open(Screen.Web) } else while (stack.last() != Screen.Web) stack.removeAt(stack.lastIndex)
        browser.openShared(text)
    }

    fun finishOnboarding() {
        platform.writeSetting(Keys.ONBOARDED, "1")
        onboarding = false
    }

    fun restartOnboarding() {
        browser.close(); stack.clear(); tab = Tab.Translate
        onboarding = true
    }

    fun say(text: String) {
        messageJob?.cancel()
        message = text
        messageJob = scope.launch { delay(3200); message = null }
    }

    /* ---- diller ---- */

    fun sourceChoices(): List<Language> {
        val readable = platform.readableLanguages()
        return Languages.all.filter { it.code in readable && (translatable.isEmpty() || it.code in translatable) }.sortedBy { it.name }
    }

    fun targetChoices(): List<Language> =
        Languages.all.filter { if (translatable.isEmpty()) it.code in Languages.google else it.code in translatable }.sortedBy { it.name }

    fun canSwap(): Boolean = source != AUTO && target in platform.readableLanguages()

    fun pick(forSource: Boolean, code: String) {
        val oldSource = source; val oldTarget = target
        if (forSource) {
            source = code
            if (code == target) target = if (oldSource != AUTO && oldSource != code) oldSource else if (code == "en") "tr" else "en"
        } else {
            target = code
            if (code == source) source = if (oldTarget != code && oldTarget in platform.readableLanguages()) oldTarget else AUTO
        }
        savePair()
    }

    fun swap() {
        if (!canSwap()) {
            say(
                if (source == AUTO) t("Yer değiştirmek için kaynak dili seçin", "Choose a source language to swap")
                else t("${Languages.name(target)} ekrandan okunamıyor, kaynak olamaz", "${Languages.name(target)} can't be read from the screen")
            )
            return
        }
        val s = source; source = target; target = s
        savePair()
    }

    private fun savePair() {
        platform.writeSetting(Keys.SOURCE, source)
        platform.writeSetting(Keys.TARGET, target)
        refreshPair()
        browser.languageChanged()
    }

    fun chooseEngine(value: String) {
        engine = value
        platform.writeSetting(Keys.ENGINE, value)
        translatable = emptySet()
        refreshPair()
        browser.languageChanged()
    }

    /** Dili algıla seçiliyken en azından İngilizce'den çeviri hazır olsun. */
    private fun pairSource() = if (source == AUTO) (if (target == "en") "tr" else "en") else source

    fun refreshPair() {
        pairJob?.cancel()
        pair = PairStatus.Checking
        pairJob = scope.launch {
            if (translatable.isEmpty()) translatable = platform.translatableLanguages(engine)
            // Motor değişince seçili dillerden biri yeni motorda olmayabilir
            if (target !in translatable || (source != AUTO && source !in translatable)) { pair = PairStatus.Unsupported; return@launch }
            pair = when (platform.modelState(engine, pairSource(), target)) {
                ModelState.Ready -> PairStatus.Ready
                ModelState.Needed -> PairStatus.Needed
                ModelState.Unsupported -> PairStatus.Unsupported
            }
        }
    }

    fun downloadPair() {
        if (pair == PairStatus.Downloading) return
        pairJob?.cancel()
        pair = PairStatus.Downloading
        pairJob = scope.launch {
            val ok = platform.download(engine, pairSource(), target)
            pair = if (ok) PairStatus.Ready else PairStatus.Failed
            if (!ok) say(t("Dil indirilemedi. İnternet bağlantınızı denetleyip yeniden deneyin.", "Couldn't download the language. Check your connection and try again."))
        }
    }

    /* ---- diğer ayarlar ---- */

    fun chooseDisplay(value: String) { display = value; platform.writeSetting(Keys.DISPLAY, value) }

    fun chooseTheme(value: String) { theme = value; platform.writeSetting(Keys.THEME, value) }

    fun chooseUiLanguage(value: String) {
        uiLanguage = value
        platform.writeSetting(Keys.LANGUAGE, value)
        Lang.apply(value, platform.systemLanguage())
    }

    /* ---- görselden çeviri ---- */

    fun translatePicture() {
        if (working) return
        scope.launch {
            val path = platform.pickImage() ?: return@launch
            translateFile(path)
        }
    }

    fun translateFile(path: String) {
        if (working) return
        working = true
        scope.launch {
            val out = platform.translateImage(path)
            working = false
            if (out.result != null) open(Screen.Result(out.result)) else say(errorText(out.error))
        }
    }

    companion object {
        fun errorText(code: String?): String = when (code) {
            "empty" -> t("Bu görüntüde okunabilen yazı yok", "No readable text in this image")
            "same" -> t("Yazılar zaten hedef dilde", "The text is already in the target language")
            "model" -> t("Bu dil henüz indirilmedi. WordBee'de Çevir sekmesinden indirin.", "This language isn't downloaded yet. Download it from the Translate tab in WordBee.")
            else -> t("Çeviri tamamlanamadı. Yeniden deneyin.", "The translation didn't finish. Try again.")
        }
    }
}
