package com.gursoft.wordbee

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gursoft.wordbee.core.PageScript
import com.gursoft.wordbee.core.ScreenLayout
import com.gursoft.wordbee.core.WebAddress
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.ModelState
import com.gursoft.wordbee.platform.PageEvents
import com.gursoft.wordbee.platform.PageView
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class PageStatus { Idle, Reading, Translating, Same, Needed, Downloading, Unsupported, Failed }

/** Sayfayı gezerken yerinde çeviren tarayıcı. Metin telefondan çıkmaz: betik gönderir, motor çevirir, betik yazar. */
class Browser(private val app: AppState) : PageEvents {
    var page by mutableStateOf<PageView?>(null); private set
    var url by mutableStateOf(""); private set
    var title by mutableStateOf(""); private set
    /** Paylaşılan düz metin gösteriliyor; adresi yok */
    var isText by mutableStateOf(false); private set
    var progress by mutableStateOf(1f); private set
    var canBack by mutableStateOf(false); private set
    var canForward by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set

    var status by mutableStateOf(PageStatus.Idle); private set
    /** Sayfanın algılanan dili */
    var from by mutableStateOf<String?>(null); private set
    var translated by mutableStateOf(true); private set
    /** Şu anda çevrilen paket sayısı */
    var working by mutableStateOf(0); private set

    private var doc = ""
    private var hello: Message? = null
    private var pairJob: Job? = null
    private var session = 0
    private val cache = LinkedHashMap<String, String>()

    @Serializable
    private class Message(val t: String, val doc: String, val lang: String = "", val sample: String = "", val id: Int = 0, val items: List<String> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }

    /* ---- gezinme ---- */

    fun open(input: String) {
        val target = WebAddress.resolve(input, AppConfig.SEARCH_URL) ?: return
        isText = false; failed = false; url = target
        view().load(target)
    }

    /** Paylaş menüsünden gelen metin: içinde bağlantı varsa sayfa, yoksa metnin kendisi açılır. */
    fun openShared(text: String) {
        val link = WebAddress.find(text)
        if (link != null) { open(link); return }
        if (text.isBlank()) return
        isText = true; failed = false; url = ""
        view().loadHtml(WebAddress.page(text.take(40_000)))
    }

    private fun view(): PageView = page ?: app.platform.createPage(PageScript.source, this).also { page = it }

    fun back(): Boolean {
        if (page == null || !canBack) return false
        page?.back(); return true
    }
    fun forward() { page?.forward() }
    fun reload() {
        if (failed && url.isNotEmpty()) { failed = false; page?.load(url) } else page?.reload()
    }

    fun close() {
        page?.close(); page = null
        url = ""; title = ""; isText = false; canBack = false; canForward = false; progress = 1f; failed = false; translated = true
        reset()
    }

    /** Sayfa süreci kapandı (bellek yetmedi): aynı adres yeni bir görünümde açılır. */
    fun crashed() {
        val again = url
        close()
        if (again.isNotEmpty()) open(again)
    }

    private fun reset() {
        session++
        pairJob?.cancel()
        doc = ""; hello = null; from = null; working = 0
        status = PageStatus.Idle
    }

    /* ---- çeviri ---- */

    fun show(translation: Boolean) {
        translated = translation
        page?.run("window.__wordbee&&__wordbee.show($translation)")
    }

    /** Hedef dil ya da motor değişince sayfa özgününden yeniden çevrilir. */
    fun languageChanged() {
        cache.clear()
        if (page == null) return
        reset()
        status = PageStatus.Reading
        page?.run("window.__wordbee&&__wordbee.restart()")
    }

    fun retry() = languageChanged()

    override fun onStart() { reset(); failed = false; status = PageStatus.Reading }

    override fun onState(url: String, title: String, progress: Float, canBack: Boolean, canForward: Boolean) {
        if (!isText && url.startsWith("http")) this.url = url
        this.title = title; this.progress = progress; this.canBack = canBack; this.canForward = canForward
        if (progress >= 1f && status == PageStatus.Reading && hello == null && page != null) status = PageStatus.Idle
    }

    override fun onError() { reset(); progress = 1f; failed = true }

    override fun onMessage(json: String) {
        if (page == null || json.length > 400_000) return
        val m = runCatching { this.json.decodeFromString<Message>(json) }.getOrNull() ?: return
        when (m.t) {
            "hello" -> { reset(); doc = m.doc; hello = m; prepare(m) }
            "tr" -> if (m.doc == doc && m.items.size <= 400) translate(m)
        }
    }

    private fun prepare(m: Message) {
        status = PageStatus.Reading
        val s = session
        pairJob = app.scope.launch {
            val source = app.platform.identify(m.sample) ?: Languages.normalize(m.lang) ?: app.source
            if (s != session) return@launch
            from = source
            if (source == app.target) { status = PageStatus.Same; return@launch }
            val state = app.platform.modelState(app.engine, source, app.target)
            if (s != session) return@launch
            when (state) {
                ModelState.Ready -> begin(m)
                ModelState.Needed -> status = PageStatus.Needed
                ModelState.Unsupported -> status = PageStatus.Unsupported
            }
        }
    }

    private fun begin(m: Message) {
        status = PageStatus.Translating
        page?.run("window.__wordbee&&__wordbee.start(${quote(m.doc)},${quote(app.target)},${app.target in RTL})")
        if (!translated) show(false)
    }

    fun download() {
        val m = hello ?: return
        val source = from ?: return
        val s = session
        status = PageStatus.Downloading
        pairJob = app.scope.launch {
            val ok = app.platform.download(app.engine, source, app.target)
            app.refreshPair()
            if (s != session) return@launch
            if (ok) begin(m) else {
                status = PageStatus.Needed
                app.say(t("Dil indirilemedi. İnternet bağlantınızı denetleyip yeniden deneyin.", "Couldn't download the language. Check your connection and try again."))
            }
        }
    }

    private fun translate(m: Message) {
        val source = from ?: return
        val s = session
        working++
        app.scope.launch {
            // Satır sonları korunur, her satır ayrı çevrilir
            val lines = m.items.map { it.split('\n') }
            val wanted = lines.flatten().filter { it !in cache && ScreenLayout.isTranslatable(it) }.distinct()
            val out = if (wanted.isEmpty()) emptyList() else app.platform.translateTexts(wanted, app.engine, source, app.target)
            if (s != session) return@launch
            working--
            if (out == null) {
                status = PageStatus.Failed
                page?.run("window.__wordbee&&__wordbee.done(${quote(m.doc)},${m.id},null)")
                return@launch
            }
            wanted.forEachIndexed { i, text -> cache[text] = out[i] }
            val result = lines.map { l -> l.joinToString("\n") { cache[it] ?: it } }
            page?.run("window.__wordbee&&__wordbee.done(${quote(m.doc)},${m.id},${json.encodeToString(result)})")
            if (cache.size > 4000) cache.keys.take(2000).forEach { cache.remove(it) }
        }
    }

    private fun quote(s: String) = json.encodeToString(s)

    private companion object { val RTL = setOf("ar", "fa", "he", "ur") }
}
