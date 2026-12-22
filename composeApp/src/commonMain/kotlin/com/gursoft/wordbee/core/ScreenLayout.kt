package com.gursoft.wordbee.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Metin tanımadan gelen tek satır; koordinatlar görüntü pikseli. */
class OcrLine(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2
}

/** Birlikte çevrilecek ve tek kutuya yazılacak satırlar. */
class TextRegion(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    /** Kutu, altındaki yazıya değmeden buraya kadar uzayabilir. */
    val maxBottom: Float,
    /** Başlangıç yazı boyutu (piksel); sığmazsa çizen taraf küçültür. */
    val fontSize: Float,
    /** Özgün metnin satır aralığı; tek satırda 0 */
    val linePitch: Float,
    val lineCount: Int,
    val centered: Boolean,
)

class RegionColors(val background: Int, val foreground: Int)

/** Görüntünün piksellerine erişim (Android: Bitmap, iOS: CGContext). Sonuç 0xAARRGGBB. */
interface PixelReader {
    fun argb(x: Int, y: Int): Int
}

/** Sistem yazı tipiyle [size] piksel boyunda metnin genişliği. */
interface TextMeasurer {
    fun width(text: String, size: Float): Float
}

/**
 * Ekrandaki satırları cümle bütünlüğünü koruyan paragraflara toplar.
 * Satır satır çeviride cümleler ortadan bölünür; asıl çeviri hataları buradan çıkar.
 */
object ScreenLayout {

    /**
     * @param topInset durum çubuğunun yüksekliği; tamamen bunun içinde kalan yazılar çevrilmez
     */
    fun regions(lines: List<OcrLine>, imageWidth: Int, imageHeight: Int, topInset: Float, measurer: TextMeasurer): List<TextRegion> {
        val usable = withoutBanner(lines.filter { it.width > 1f && it.height > 1f && it.bottom > topInset && it.text.isNotBlank() }, imageHeight)
        val groups = group(joinRows(usable)).filter { g -> g.any { isTranslatable(it.text) } }
        val rects = groups.map { padded(it, imageWidth, imageHeight, topInset) }
        val sizes = evenOut(groups.map { fontSize(it, measurer) })
        return groups.mapIndexed { i, g ->
            val r = rects[i]
            var limit = imageHeight.toFloat()
            // Çevrilmeyen satırlar (ör. sayılar) da yer kaplar
            for ((j, o) in rects.withIndex()) if (j != i && o.top >= r.bottom - 1 && overlap(r, o) > 0) limit = min(limit, o.top)
            for (o in usable) if (o !in g && o.top >= r.bottom - 1 && overlap(r, o) > 0) limit = min(limit, o.top)
            val h = medianHeight(g)
            TextRegion(
                text = joinText(g), left = r.left, top = r.top, right = r.right, bottom = r.bottom,
                maxBottom = max(r.bottom, min(limit - 2f, r.bottom + h * 2.5f)),
                fontSize = sizes[i], linePitch = if (g.size > 1) (g.last().bottom - g.first().bottom) / (g.size - 1) else 0f, lineCount = g.size, centered = isCentered(g, imageWidth),
            )
        }
    }

    /** Kestirme çalışınca iPhone'un üstte gösterdiği "Arkaya Dokunma / WordBee" bildirimi sayfaya ait değildir. */
    private fun withoutBanner(lines: List<OcrLine>, imageHeight: Int): List<OcrLine> {
        val name = lines.firstOrNull { it.bottom < imageHeight * 0.12f && ' ' !in it.text.trim() && it.text.trim().startsWith("WordB") } ?: return lines
        return lines.filter { it !== name && !(it.top < name.top && name.top - it.bottom < name.height && overlap(it, name) > name.width * 0.5f) }
    }

    /** Yalnız sayı, adres ya da simge olan satırlar çevrilmeden kalır. */
    fun isTranslatable(text: String): Boolean {
        val s = text.trim()
        val letters = s.count { it.isLetter() }
        val wide = s.any { isCjk(it) }
        if (letters < (if (wide) 1 else 2)) return false
        if (letters * 3 < s.count { !it.isWhitespace() }) return false
        if (' ' !in s && ("://" in s || '@' in s)) return false
        if (' ' !in s && Regex("""^[\w-]+(\.[\w-]+)*\.[a-z]{2,6}(/\S*)?$""", RegexOption.IGNORE_CASE).matches(s)) return false
        return true
    }

    fun isCjk(c: Char): Boolean = c in '\u3040'..'\u30ff' || c in '\u3400'..'\u9fff' || c in '\uf900'..'\ufaff'

    /* ---- satırları toplama ---- */

    /** Tanıma motoru tek satırı parçalara ayırdıysa birleştirir. */
    private fun joinRows(lines: List<OcrLine>): List<OcrLine> {
        val rest = lines.sortedBy { it.left }.toMutableList()
        val out = mutableListOf<OcrLine>()
        while (rest.isNotEmpty()) {
            var cur = rest.removeAt(0)
            var i = 0
            while (i < rest.size) {
                val o = rest[i]
                val h = min(cur.height, o.height)
                val sameRow = min(cur.bottom, o.bottom) - max(cur.top, o.top) > h * 0.6f
                val gap = o.left - cur.right
                if (sameRow && gap > -h * 0.3f && gap < h * 0.55f && max(cur.height, o.height) < h * 1.4f) {
                    val sep = if (isCjk(cur.text.last()) && isCjk(o.text.first())) "" else " "
                    cur = OcrLine(cur.text.trim() + sep + o.text.trim(), cur.left, min(cur.top, o.top), max(cur.right, o.right), max(cur.bottom, o.bottom))
                    rest.removeAt(i)
                } else i++
            }
            out += cur
        }
        return out.sortedWith(compareBy({ it.top }, { it.left }))
    }

    private fun group(lines: List<OcrLine>): List<List<OcrLine>> {
        val groups = mutableListOf<MutableList<OcrLine>>()
        for (line in lines) {
            val home = groups.filter { continues(it, line, lines) }.minByOrNull { line.top - it.last().bottom }
            if (home != null) home += line else groups += mutableListOf(line)
        }
        return groups
    }

    private fun continues(group: List<OcrLine>, next: OcrLine, all: List<OcrLine>): Boolean {
        val prev = group.last()
        val h = (prev.height + next.height) / 2
        if (max(prev.height, next.height) > min(prev.height, next.height) * 1.5f) return false
        val gap = next.top - prev.bottom
        if (gap < -h * 0.4f || gap > h * 1.05f) return false
        // Satır aralığı paragraf boyunca değişmez
        if (group.size > 1) {
            val pitch = (prev.bottom - group.first().bottom) / (group.size - 1)
            if (next.bottom - prev.bottom > pitch * 1.4f) return false
        }
        if (overlap(prev, next) < min(prev.width, next.width) * 0.6f) return false
        val left = group.minOf { it.left }
        val leftAligned = abs(next.left - left) < h * 0.9f || (group.size == 1 && prev.left - next.left in 0f..h * 3.5f)
        val rightAligned = abs(next.right - group.maxOf { it.right }) < h * 0.5f
        val centered = abs(next.centerX - prev.centerX) < h * 0.8f
        if (!leftAligned && !rightAligned && !centered) return false
        if (startsItem(next.text)) return false
        val start = next.text.trim().first()
        val newSentence = start.isUpperCase() || start.isDigit()
        // Satır sonunda biten cümle: sıkı dizilmiş uzun satırlar aynı paragraftır, "Devamını oku" gibi kısa bağlantılar değildir
        if (prev.text.trim().trimEnd('"', '”', '’', '»').lastOrNull()?.let { it in ".!?…" } == true) {
            val prose = leftAligned && gap < h * 0.75f && words(prev.text) >= 4 && words(next.text) >= 4
            if (newSentence) return prose
        }
        // Büyük harfle başlayan kısa satırlar menü ya da düğmedir
        if (newSentence && words(prev.text) <= 2 && words(next.text) <= 2) return false
        // Aynı hizada yan yana sütunlar (tablo, düğme sırası): önceki satırın yanında başka yazı varsa birleştirme
        val crowded = all.any { o ->
            o !== prev && min(o.bottom, prev.bottom) - max(o.top, prev.top) > h * 0.6f && abs(o.left - prev.right) < h * 1.2f
        }
        if (crowded && group.size == 1 && prev.width < h * 6) return false
        // Küçük harfle başlayan satır, bitmemiş cümlenin devamıdır
        if (start.isLowerCase() && !isCjk(start)) return true
        // Alt satırın ilk sözcüğü önceki satıra sığardıysa bu bir satır kaydırması değil, ayrı bir yazıdır
        val column = max(group.maxOf { it.width }, next.width)
        val first = firstChunk(next.text)
        val charWidth = next.width / max(1, next.text.length)
        return prev.width + (first + 1) * charWidth > column * 0.97f
    }

    private fun words(text: String) = text.trim().split(' ').size

    private fun firstChunk(text: String): Int {
        val s = text.trim()
        if (s.isEmpty() || isCjk(s.first())) return 1
        val cut = s.indexOf(' ')
        return if (cut < 0) s.length else cut
    }

    private fun startsItem(text: String): Boolean {
        val s = text.trimStart()
        return s.isNotEmpty() && (s.first() in "•·▪◦‣–—*" || Regex("""^\(?\d{1,2}[.)]\s""").containsMatchIn(s))
    }

    private fun joinText(lines: List<OcrLine>): String {
        val sb = StringBuilder()
        for (l in lines) {
            val s = l.text.trim()
            if (sb.isEmpty()) { sb.append(s); continue }
            val last = sb.last()
            when {
                last == '-' && sb.length > 1 && sb[sb.length - 2].isLetter() && s.first().isLowerCase() -> {
                    sb.deleteAt(sb.length - 1); sb.append(s)
                }
                isCjk(last) || (isCjk(s.first()) && !last.isLetterOrDigit()) -> sb.append(s)
                else -> sb.append(' ').append(s)
            }
        }
        return sb.toString()
    }

    /* ---- ölçüler ---- */

    private fun medianHeight(g: List<OcrLine>) = g.map { it.height }.sorted()[g.size / 2]

    /**
     * Tanınan kutunun yüksekliği kısa sözcüklerde çok oynar, genişliği ise güvenilirdir.
     * Bu yüzden yazı boyu, özgün satırın genişliğinden hesaplanır; yükseklik yalnız sınır koyar.
     */
    private fun fontSize(g: List<OcrLine>, measurer: TextMeasurer): Float {
        val h = medianHeight(g)
        val byWidth = g.filter { it.text.trim().length >= 3 }.mapNotNull { l ->
            measurer.width(l.text.trim(), 100f).takeIf { it > 0f }?.let { l.width / it * 100f }
        }.sorted()
        if (byWidth.isEmpty()) return h * 0.86f
        return byWidth[byWidth.size / 2].coerceIn(h * 0.6f, h * 1.3f)
    }

    /** Birbirine yakın boydaki yazılar ekranda aynı boydur; ortak değere çekilir. */
    private fun evenOut(sizes: List<Float>): List<Float> {
        val out = sizes.toFloatArray()
        val order = sizes.indices.sortedBy { sizes[it] }
        var i = 0
        while (i < order.size) {
            var j = i
            while (j + 1 < order.size && sizes[order[j + 1]] <= sizes[order[i]] * 1.18f) j++
            val common = sizes[order[(i + j) / 2]]
            for (k in i..j) out[order[k]] = common
            i = j + 1
        }
        return out.toList()
    }

    /** Harflerin alt ve üst uzantıları kutudan taşmasın diye pay bırakılır. */
    private fun padded(g: List<OcrLine>, w: Int, h: Int, topInset: Float): OcrLine {
        val m = medianHeight(g)
        return OcrLine(
            "", max(0f, g.minOf { it.left } - m * 0.1f), max(topInset, g.minOf { it.top } - m * 0.12f),
            min(w.toFloat(), g.maxOf { it.right } + m * 0.1f), min(h.toFloat(), g.maxOf { it.bottom } + m * 0.18f),
        )
    }

    private fun isCentered(g: List<OcrLine>, imageWidth: Int): Boolean {
        val h = medianHeight(g)
        val c = g.first().centerX
        val sameCenter = g.all { abs(it.centerX - c) < h * 0.8f }
        val sameLeft = g.all { abs(it.left - g.first().left) < h * 0.5f }
        return if (g.size > 1) sameCenter && !sameLeft
        else abs(c - imageWidth / 2f) < h * 0.8f && g.first().left > imageWidth * 0.12f
    }

    private fun overlap(a: OcrLine, b: OcrLine) = min(a.right, b.right) - max(a.left, b.left)

    /* ---- renkler ---- */

    /** Kutunun zemin rengi çevresindeki piksellerden, yazı rengi zemine en uzak piksellerden alınır. */
    fun colors(region: TextRegion, imageWidth: Int, imageHeight: Int, reader: PixelReader): RegionColors {
        val l = region.left.toInt().coerceIn(0, imageWidth - 1)
        val r = region.right.toInt().coerceIn(l, imageWidth - 1)
        val tp = region.top.toInt().coerceIn(0, imageHeight - 1)
        val b = region.bottom.toInt().coerceIn(tp, imageHeight - 1)

        val counts = HashMap<Int, IntArray>()
        fun add(x: Int, y: Int) {
            val p = reader.argb(x, y)
            val key = (p shr 19 and 31 shl 10) or (p shr 11 and 31 shl 5) or (p shr 3 and 31)
            val c = counts.getOrPut(key) { IntArray(4) }
            c[0]++; c[1] += p shr 16 and 255; c[2] += p shr 8 and 255; c[3] += p and 255
        }
        val sx = max(1, (r - l) / 48)
        val sy = max(1, (b - tp) / 32)
        for (x in l..r step sx) { add(x, tp); add(x, b) }
        for (y in tp..b step sy) { add(l, y); add(r, y) }
        val top = counts.values.maxBy { it[0] }
        val bg = rgb(top[1] / top[0], top[2] / top[0], top[3] / top[0])

        val far = ArrayList<Pair<Int, Int>>()
        for (y in tp..b step max(1, (b - tp) / 40)) for (x in l..r step max(1, (r - l) / 160)) {
            val p = reader.argb(x, y)
            far += distance(p, bg) to p
        }
        far.sortByDescending { it.first }
        val pick = far.take(max(1, far.size / 25))
        val fg = rgb(
            pick.sumOf { it.second shr 16 and 255 } / pick.size,
            pick.sumOf { it.second shr 8 and 255 } / pick.size,
            pick.sumOf { it.second and 255 } / pick.size,
        )
        return RegionColors(bg, if (contrast(fg, bg) >= 3.0) fg else if (luminance(bg) > 0.35) rgb(28, 33, 39) else rgb(255, 255, 255))
    }

    /**
     * Tek satırlık yazının (düğme, bağlantı) çevresindeki düz zemin. Çeviri özgününden uzunsa
     * yazıyı küçültmek yerine bu boşluk kullanılır. Ortalı yazıda iki yana eşit, değilse yalnız sağa.
     */
    fun spare(region: TextRegion, background: Int, imageWidth: Int, imageHeight: Int, reader: PixelReader): Float {
        if (region.lineCount > 1) return 0f
        val rows = listOf(0.2f, 0.5f, 0.8f).map { (region.top + (region.bottom - region.top) * it).toInt().coerceIn(0, imageHeight - 1) }
        val limit = min(region.right - region.left, imageWidth * 0.4f).toInt()
        fun flat(from: Int, step: Int): Int {
            var n = 0
            while (n < limit) {
                val x = from + step * (n + 1)
                if (x < 0 || x >= imageWidth || rows.any { distance(reader.argb(x, it), background) > 36 }) break
                n++
            }
            return n
        }
        val right = flat(region.right.toInt().coerceAtMost(imageWidth - 1), 1)
        val free = if (region.centered) min(right, flat(region.left.toInt().coerceAtLeast(0), -1)) else right
        return max(0f, free - region.fontSize * 0.6f)
    }

    private fun rgb(r: Int, g: Int, b: Int) = (255 shl 24) or (r shl 16) or (g shl 8) or b

    private fun distance(a: Int, b: Int): Int =
        abs((a shr 16 and 255) - (b shr 16 and 255)) + abs((a shr 8 and 255) - (b shr 8 and 255)) + abs((a and 255) - (b and 255))

    fun contrast(a: Int, b: Int): Double {
        val x = luminance(a); val y = luminance(b)
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    private fun luminance(c: Int): Double {
        fun ch(v: Int): Double { val s = v / 255.0; return s * s * (0.6 * s + 0.4) }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    }
}
