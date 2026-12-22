package com.gursoft.wordbee

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.gursoft.wordbee.core.PixelReader
import com.gursoft.wordbee.core.ScreenLayout
import com.gursoft.wordbee.core.TextMeasurer
import com.gursoft.wordbee.core.TextRegion
import com.gursoft.wordbee.data.AUTO
import com.gursoft.wordbee.platform.TranslationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** result boşsa error dolu: "empty", "same", "model", "failed" (AppState.errorText ile gösterilir). */
class ScreenOutcome(val result: TranslationResult?, val image: Bitmap?, val error: String?)

/** Görüntüyü okur, paragrafları çevirir ve çeviriyi asıl yazının yerine çizer. */
class ScreenTranslator(private val context: Context) {
    private val prefs = context.getSharedPreferences(AndroidPlatform.PREFS, Context.MODE_PRIVATE)

    suspend fun translate(source: Bitmap, topInset: Int): ScreenOutcome = withContext(Dispatchers.Default) {
        try {
            val chosen = prefs.getString(Keys.SOURCE, "en") ?: "en"
            val to = prefs.getString(Keys.TARGET, "tr") ?: "tr"
            val lines = Ocr.read(source, chosen.takeIf { it != AUTO })
            val regions = ScreenLayout.regions(lines, source.width, source.height, topInset.toFloat(), measurer)
            if (regions.isEmpty()) return@withContext ScreenOutcome(null, null, "empty")

            val from = if (chosen != AUTO) chosen
            else GoogleTranslate.identify(regions.joinToString("\n") { it.text })?.replace("zh-Hant", "zh") ?: "en"
            if (from == to) return@withContext ScreenOutcome(null, null, "same")
            if (!GoogleTranslate.isInstalled(from) || !GoogleTranslate.isInstalled(to)) return@withContext ScreenOutcome(null, null, "model")

            val texts = GoogleTranslate.translate(regions.map { it.text }, from, to)
            val image = draw(source, regions, texts)
            val dir = File(context.cacheDir, "results").apply { mkdirs() }
            // Her çeviride yeni ad: arayüz eski görüntüyü bellekte tutmasın, eskiler silinsin
            dir.listFiles()?.filter { it.name.startsWith("r_") }?.forEach { it.delete() }
            val stamp = System.currentTimeMillis()
            val before = File(dir, "r_${stamp}_o.jpg"); val after = File(dir, "r_${stamp}_t.jpg")
            before.outputStream().use { source.compress(Bitmap.CompressFormat.JPEG, 94, it) }
            after.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 94, it) }
            ScreenOutcome(
                TranslationResult(before.path, after.path, from, to, regions.joinToString("\n\n") { it.text }, texts.joinToString("\n\n"), "google"),
                image, null,
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("WordBee", "translate", e)
            ScreenOutcome(null, null, "failed")
        }
    }

    private val measurer = object : TextMeasurer {
        private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT }
        override fun width(text: String, size: Float): Float { paint.textSize = size; return paint.measureText(text) }
    }

    private fun draw(source: Bitmap, regions: List<TextRegion>, texts: List<String>): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val reader = object : PixelReader { override fun argb(x: Int, y: Int) = source.getPixel(x, y) }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        // Önce bütün zeminler, sonra bütün yazılar: bir kutu komşusunun harflerini örtmesin
        val writing = ArrayList<() -> Unit>()
        regions.forEachIndexed { i, r ->
            val text = texts[i].trim()
            if (text.isEmpty() || text == r.text) return@forEachIndexed
            val colors = ScreenLayout.colors(r, source.width, source.height, reader)
            val pad = r.fontSize * 0.1f
            val spare = ScreenLayout.spare(r, colors.background, source.width, source.height, reader)
            val left = if (r.centered) r.left - spare else r.left
            val right = r.right + spare
            val width = (right - left - pad * 2).coerceAtLeast(r.fontSize)
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { color = colors.foreground; typeface = Typeface.DEFAULT }
            // Önce kendi kutusuna, sonra altındaki boşluğa sığdır; gerekirse yazıyı küçült
            // Tanınan kutu dar olabilir; tek satır kutudan biraz taşarsa küçültülmez, ortalanır
            val tall = maxOf(r.bottom - r.top, r.fontSize * 1.25f)
            var size = r.fontSize
            var layout = layout(text, paint, size, width, r.centered, 0f)
            while (size > r.fontSize * 0.5f && size > 14f && (layout.height > tall || widest(layout) > width)) {
                if (layout.height <= r.maxBottom - r.top && size <= r.fontSize * 0.78f && widest(layout) <= width) break
                size *= 0.94f
                layout = layout(text, paint, size, width, r.centered, 0f)
            }
            // Boş yer kaldıysa satır aralığı özgün metne yaklaşır
            val room = (r.bottom - r.top - layout.height) / layout.lineCount
            val extra = minOf(room, r.linePitch - layout.height.toFloat() / layout.lineCount)
            if (layout.lineCount > 1 && extra > 0f) layout = layout(text, paint, size, width, r.centered, extra)
            val bottom = maxOf(r.bottom, minOf(r.top + layout.height, maxOf(r.maxBottom, r.bottom)))
            // Zemin yalnız özgün yazıyı ve çevirinin kapladığı yeri örter
            val used = widest(layout)
            val x0 = if (r.centered) minOf(r.left, (left + right - used) / 2 - pad) else r.left
            val x1 = if (r.centered) maxOf(r.right, (left + right + used) / 2 + pad) else maxOf(r.right, r.left + used + pad * 2)
            fill.color = colors.background
            canvas.drawRoundRect(RectF(x0, r.top, x1, bottom), pad, pad, fill)
            val ready = layout
            writing += {
                canvas.save()
                canvas.translate(left + pad, r.top + (bottom - r.top - ready.height) / 2f)
                ready.draw(canvas)
                canvas.restore()
            }
        }
        writing.forEach { it() }
        return out
    }

    private fun widest(l: StaticLayout): Float = (0 until l.lineCount).maxOf { l.getLineWidth(it) }

    private fun layout(text: String, paint: TextPaint, size: Float, width: Float, centered: Boolean, extra: Float): StaticLayout {
        paint.textSize = size
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt())
            .setAlignment(if (centered) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).setLineSpacing(extra, 1.02f).build()
    }
}
