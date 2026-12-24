package com.gursoft.wordbee

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.gursoft.wordbee.core.PageScript
import com.gursoft.wordbee.platform.PageEvents
import com.gursoft.wordbee.platform.PageView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Android WebView; ekran değişse de (dil seçimi gibi) sayfa açık kalır. */
@SuppressLint("SetJavaScriptEnabled")
class WebPage(context: Context, private val script: String, private val events: PageEvents) : PageView {
    private val wrapper = MutableContextWrapper(context)
    private val main = Handler(Looper.getMainLooper())
    private var closed = false
    private var progress = 1f

    val view: WebView = WebView(wrapper)

    /** Sayfanın görebildiği tek kapı: çevrilecek metni verir, karşılığında yalnız çeviriyi alır. */
    private inner class Gate {
        @JavascriptInterface
        fun post(json: String) { main.post { if (!closed) events.onMessage(json) } }
    }

    init {
        view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = false
        }
        view.addJavascriptInterface(Gate(), PageScript.HANDLER)
        view.webViewClient = object : WebViewClient() {
            override fun onPageStarted(v: WebView, url: String?, icon: Bitmap?) { progress = 0.05f; events.onStart(); state() }
            override fun onPageCommitVisible(v: WebView, url: String?) = run(script)
            override fun onPageFinished(v: WebView, url: String?) { run(script); progress = 1f; state() }
            override fun doUpdateVisitedHistory(v: WebView, url: String?, isReload: Boolean) = state()

            override fun onReceivedError(v: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame && !closed) main.post { if (!closed) events.onError() }
            }

            /** Telefon ve posta bağlantıları kendi uygulamasında açılır; öbür uygulama bağlantıları açılmaz. */
            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") return false
                if (request.hasGesture() && scheme in setOf("tel", "mailto", "sms"))
                    runCatching { wrapper.baseContext.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                return true
            }

            override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                main.post { if (!closed) AppGraph.get(wrapper.applicationContext).second.browser.crashed() }
                return true
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, value: Int) { progress = value / 100f; state() }
            override fun onReceivedTitle(v: WebView, title: String?) = state()
        }
    }

    fun attach(context: Context) {
        wrapper.baseContext = context
        (view.parent as? ViewGroup)?.removeView(view)
    }

    private fun state() { if (!closed) events.onState(view.url ?: "", view.title ?: "", progress, view.canGoBack(), view.canGoForward()) }

    override fun load(url: String) = view.loadUrl(url)
    override fun loadHtml(html: String) = view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    override fun back() = view.goBack()
    override fun forward() = view.goForward()
    override fun reload() = view.reload()
    override fun run(script: String) { if (!closed) view.evaluateJavascript(script, null) }

    override fun close() {
        closed = true
        (view.parent as? ViewGroup)?.removeView(view)
        view.stopLoading()
        view.destroy()
    }

    companion object {
        suspend fun clearData(context: Context) {
            WebStorage.getInstance().deleteAllData()
            WebView(context).apply { clearCache(true); destroy() }
            suspendCancellableCoroutine { c -> CookieManager.getInstance().removeAllCookies { if (c.isActive) c.resume(Unit) } }
            CookieManager.getInstance().flush()
        }
    }
}
