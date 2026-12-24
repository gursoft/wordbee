package com.gursoft.wordbee

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.platform.Attachment
import com.gursoft.wordbee.platform.ModelState
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.platform.PageEvents
import com.gursoft.wordbee.platform.PageView
import com.gursoft.wordbee.platform.Platform
import com.gursoft.wordbee.platform.TranslationOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@SuppressLint("StaticFieldLeak") // yalnız uygulama bağlamı ve onDestroy'da bırakılan etkinlik
class AndroidPlatform(private val context: Context) : Platform {
    companion object { const val PREFS = "wordbee" }

    var activity: MainActivity? = null
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val translator by lazy { ScreenTranslator(context) }

    override val os = Os.Android
    override val version: String by lazy { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }
    override fun systemLanguage(): String = Locale.getDefault().toLanguageTag()

    override fun readSetting(key: String): String? = prefs.getString(key, null)
    override fun writeSetting(key: String, value: String) { prefs.edit().putString(key, value).apply() }

    /* ---- diller ---- */

    override val engines = listOf("google")
    override fun readableLanguages() = Ocr.languages
    override suspend fun translatableLanguages(engine: String) = Languages.google

    override suspend fun modelState(engine: String, from: String, to: String): ModelState =
        if (GoogleTranslate.isInstalled(from) && GoogleTranslate.isInstalled(to)) ModelState.Ready else ModelState.Needed

    override suspend fun download(engine: String, from: String, to: String): Boolean =
        GoogleTranslate.download(from) && GoogleTranslate.download(to)

    override suspend fun installed(engine: String): List<String> = GoogleTranslate.installed()
    override suspend fun deleteModel(lang: String): Boolean = GoogleTranslate.delete(lang)

    /* ---- arı düğmesi ---- */

    override val bubbleRunning get() = BubbleService.running

    private var overlayAllowed by mutableStateOf(Settings.canDrawOverlays(context))
    fun refreshPermissions() { overlayAllowed = Settings.canDrawOverlays(context) }

    override fun canDrawOverlay() = overlayAllowed
    override fun requestOverlay() = open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))

    override fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    override fun requestNotify() {
        if (Build.VERSION.SDK_INT >= 33) AppGraph.get(context).second.scope.launch { activity?.ask(Manifest.permission.POST_NOTIFICATIONS) }
    }

    /** Bildirim izni reddedilse de düğme çalışır; izin yalnız kapatma bildirimini gösterir. */
    override fun startBubble() {
        val a = activity ?: return
        AppGraph.get(context).second.scope.launch {
            if (Build.VERSION.SDK_INT >= 33 && !canNotify()) a.ask(Manifest.permission.POST_NOTIFICATIONS)
            a.startActivity(Intent(a, CaptureActivity::class.java))
        }
    }

    override fun stopBubble() = BubbleService.stop(context)

    /* ---- metin çevirisi ve tarayıcı ---- */

    override suspend fun identify(text: String): String? = GoogleTranslate.identify(text)

    override suspend fun translateTexts(texts: List<String>, engine: String, from: String, to: String): List<String>? =
        runCatching { GoogleTranslate.translate(texts, from, to) }.getOrNull()

    override fun createPage(script: String, events: PageEvents): PageView = WebPage(activity ?: context, script, events)

    @Composable
    override fun PageHost(page: PageView, modifier: Modifier) {
        val web = page as WebPage
        key(web) { AndroidView({ c -> web.attach(c); web.view }, modifier) }
    }

    override suspend fun clearWebData() = WebPage.clearData(context)

    /* ---- görseller ---- */

    override suspend fun pickImage(): String? = activity?.pickImage()?.let { importImage(it) }

    /** Seçilen görseli döndürülmüş ve en çok 4096 piksel olacak şekilde geçici klasöre alır. */
    suspend fun importImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decode(uri, 4096)
            val f = File(context.cacheDir, "results").apply { mkdirs() }.resolve("picked.png")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            f.path
        }.getOrNull()
    }

    private fun decode(uri: Uri, max: Int): Bitmap =
        if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val side = maxOf(info.size.width, info.size.height)
            if (side > max) d.setTargetSize(info.size.width * max / side, info.size.height * max / side)
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > max) sample *= 2
            context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }!!
        }

    override suspend fun translateImage(path: String): TranslationOutcome {
        val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) } ?: return TranslationOutcome(null, "failed")
        val screen = context.resources.displayMetrics
        // Bu telefonun ekran görüntüsüyse durum çubuğu çevrilmez
        val isScreenshot = bmp.width == screen.widthPixels && bmp.height > bmp.width * 1.7f
        val out = translator.translate(bmp, if (isScreenshot) statusBarHeight(context) else 0)
        return TranslationOutcome(out.result, out.error)
    }

    override fun decodeImage(path: String): ImageBitmap? = BitmapFactory.decodeFile(path)?.asImageBitmap()

    override suspend fun saveToPhotos(path: String): Boolean {
        if (Build.VERSION.SDK_INT < 29 && context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            if (activity?.ask(Manifest.permission.WRITE_EXTERNAL_STORAGE) != true) return false
        }
        return withContext(Dispatchers.IO) { runCatching { insertPhoto(File(path)) }.getOrDefault(false) }
    }

    private fun insertPhoto(file: File): Boolean {
        val name = "WordBee_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/WordBee")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "WordBee").apply { mkdirs() }
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, File(dir, name).path)
            }
        }
        val r = context.contentResolver
        val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        r.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        if (Build.VERSION.SDK_INT >= 29) r.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        return true
    }

    /* ---- paylaşım ve bağlantılar ---- */

    override fun copyText(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("WordBee", text))
    }

    override fun shareText(text: String) =
        open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

    override fun openUrl(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    override fun openAppSettings() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    override fun openShortcuts() {}

    private fun open(intent: Intent) {
        runCatching { (activity ?: context).startActivity(intent.apply { if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
    }

    override suspend fun pickAttachments(max: Int): List<Attachment> {
        val uris = activity?.pickMedia()?.take(max) ?: return emptyList()
        return withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { attach(it) }.getOrNull() } }
    }

    private fun attach(uri: Uri): Attachment {
        val dir = File(context.cacheDir, "mail").apply { mkdirs() }
        val raw = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "dosya"
        val name = raw.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
        val image = context.contentResolver.getType(uri)?.startsWith("image/") == true
        val f = File(dir, if (image) name.substringBeforeLast('.') + ".jpg" else name)
        if (image) f.outputStream().use { decode(uri, 2000).compress(Bitmap.CompressFormat.JPEG, 82, it) }
        else context.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        return Attachment(f.path, f.name, f.length())
    }

    override suspend fun composeMail(to: String, subject: String, body: String, attachments: List<Attachment>): Boolean {
        val mailto = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        val intent = Intent(if (attachments.isEmpty()) Intent.ACTION_SENDTO else Intent.ACTION_SEND_MULTIPLE).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            if (attachments.isEmpty()) data = Uri.parse("mailto:")
            else {
                type = "*/*"
                selector = mailto
                val uris = ArrayList(attachments.map { FileProvider.getUriForFile(context, "${context.packageName}.files", File(it.path)) })
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = ClipData.newRawUri(null, uris[0]).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val a: Activity = activity ?: return false
        return runCatching { a.startActivity(intent) }.isSuccess
    }

    override fun setLightStatusBar(darkIcons: Boolean) {
        val w = activity?.window ?: return
        WindowCompat.getInsetsController(w, w.decorView).apply { isAppearanceLightStatusBars = darkIcons; isAppearanceLightNavigationBars = darkIcons }
    }

    @Composable
    override fun BackHandler(enabled: Boolean, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)
}

@SuppressLint("InternalInsetResource", "DiscouragedApi")
fun statusBarHeight(context: Context): Int {
    val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
    return if (id > 0) context.resources.getDimensionPixelSize(id) else 0
}
