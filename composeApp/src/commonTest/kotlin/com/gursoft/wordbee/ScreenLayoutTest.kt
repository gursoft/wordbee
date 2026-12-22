package com.gursoft.wordbee

import com.gursoft.wordbee.core.OcrLine
import com.gursoft.wordbee.core.PixelReader
import com.gursoft.wordbee.core.ScreenLayout
import com.gursoft.wordbee.core.TextMeasurer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenLayoutTest {
    private fun line(text: String, left: Int, top: Int, right: Int, bottom: Int) = OcrLine(text, left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    /** Her harf yazı boyunun yarısı kadar geniş sayılır. */
    private val measurer = object : TextMeasurer { override fun width(text: String, size: Float) = text.length * size * 0.5f }

    private fun texts(vararg l: OcrLine, w: Int = 1170, h: Int = 2532, inset: Float = 110f) = ScreenLayout.regions(l.toList(), w, h, inset, measurer).map { it.text }

    /** Örnek ekran görüntüsündeki ortalanmış paragraf: tek cümle bütünü olarak çevrilmeli. */
    @Test fun centeredParagraphStaysWhole() {
        val r = ScreenLayout.regions(
            listOf(
                line("13:43", 125, 58, 258, 97),
                line("determination to gain freedom. From his", 105, 1455, 1064, 1505),
                line("early separation from his mother to brutal", 91, 1536, 1078, 1586),
                line("physical abuse under various masters,", 122, 1617, 1046, 1667),
                line("Douglass recounts the dehumanizing", 139, 1698, 1030, 1748),
                line("realities of slavery. His secret pursuit of", 115, 1779, 1054, 1829),
                line("literacy becomes a turning point, opening", 91, 1860, 1078, 1910),
                line("his mind to the possibility of escape ...", 127, 1941, 1040, 1991),
                line("Read more", 452, 2022, 718, 2066),
                line("Read online now", 377, 2220, 791, 2262),
            ),
            1170, 2532, 110f, measurer,
        )
        assertEquals(3, r.size, r.joinToString("\n") { it.text })
        assertTrue(r[0].text.startsWith("determination to gain freedom. From his early separation"))
        assertTrue(r[0].text.endsWith("escape ..."))
        assertTrue(r[0].centered)
        assertEquals("Read more", r[1].text)
        assertTrue(r[0].maxBottom <= r[1].top)
    }

    /** Telefonda görülen hata: "is a memoir" önceki satıra sığar gibi göründüğü için cümle bölünüyordu. */
    @Test fun lowercaseLineContinuesTheSentence() = assertEquals(
        1, texts(line("\"Narrative of the Life of Frederick", 100, 1000, 1070, 1052), line("Douglass, an American Slave\" by F.D.", 130, 1081, 1010, 1133), line("is a memoir written in 1845", 190, 1162, 980, 1214)).size,
    )

    @Test fun buttonTextMayUseTheButton() {
        val r = ScreenLayout.regions(listOf(line("Read online now", 400, 200, 770, 240)), 1170, 400, 0f, measurer).single()
        val reader = object : PixelReader { override fun argb(x: Int, y: Int) = if (x in 300..870) 0xFF527A90.toInt() else -1 }
        val spare = ScreenLayout.spare(r, 0xFF527A90.toInt(), 1170, 400, reader)
        assertTrue(spare > 40f && r.left - spare > 300f && r.right + spare < 870f, "$spare")
    }

    /** Telefonda görülen hata: aynı boydaki tablo başlıkları farklı boyda çiziliyordu. */
    @Test fun sameSizeTextsGetOneSize() {
        val r = ScreenLayout.regions(
            listOf(line("Author", 80, 300, 215, 334), line("Title", 80, 500, 190, 536), line("Reading Level", 80, 700, 380, 756), line("Language", 80, 900, 262, 938)),
            1170, 2532, 110f, measurer,
        )
        assertEquals(1, r.map { it.fontSize }.distinct().size, r.joinToString { "${it.fontSize}" })
    }

    /** Telefonda görülen hata: cümlesi satır sonunda biten paragraf üç parçaya bölünüyordu. */
    @Test fun sentencesOfOneParagraphStayTogether() = assertEquals(
        2, texts(
            line("One night the lamp went out during a storm.", 100, 1422, 1052, 1470), line("Clara lit a candle and opened the window.", 100, 1494, 998, 1542),
            line("The bees were humming so loudly that a", 100, 1566, 976, 1614), line("fishing boat heard them.", 100, 1638, 640, 1686),
            line("The next day, the captain came ashore with", 100, 1758, 1036, 1806),
        ).size,
    )

    @Test fun shortcutBannerIsSkipped() = assertEquals(
        listOf("Every morning Clara climbed the stairs"),
        texts(line("Arkaya Dokunma", 455, 175, 710, 210), line("WordBee", 516, 222, 654, 250), line("Every morning Clara climbed the stairs", 100, 420, 1000, 468)),
    )

    @Test fun colonDoesNotEndTheSentence() = assertEquals(
        1, texts(line("E300: History: America:", 564, 1890, 1070, 1938), line("Revolution to the Civil", 564, 1962, 1030, 2010), line("War (1783-1861)", 564, 2034, 925, 2082)).size,
    )

    @Test fun titleAndSubtitleAreSeparate() = assertEquals(
        listOf("Photos", "Add Photos Only", "Cellular Data"),
        texts(line("Photos", 230, 480, 390, 522), line("Add Photos Only", 230, 552, 600, 594), line("Cellular Data", 230, 706, 530, 748)),
    )

    @Test fun menuItemsAreSeparate() = assertEquals(
        listOf("General", "Accessibility", "Camera"),
        texts(line("General", 276, 1440, 400, 1480), line("Accessibility", 276, 1500, 524, 1540), line("Camera", 276, 1560, 420, 1600)),
    )

    @Test fun columnsAreNotMixed() = assertEquals(
        listOf("The left column has a sentence that wraps here", "The right column also has text that wraps"),
        texts(
            line("The left column has a", 60, 500, 520, 540), line("The right column also", 620, 500, 1090, 540),
            line("sentence that wraps here", 60, 552, 560, 592), line("has text that wraps", 620, 552, 1040, 592),
        ),
    )

    @Test fun listItemsAreSeparate() = assertEquals(
        2, texts(line("• The first item is long enough to fill the row", 60, 500, 1100, 545), line("• The second item is long enough to fill it", 60, 560, 1080, 605)).size,
    )

    @Test fun hyphenAndCjkJoin() {
        assertEquals(listOf("The dehumanizing realities of the past"), texts(line("The dehuman-", 60, 500, 400, 540), line("izing realities", 60, 555, 410, 595), line("of the past", 60, 610, 330, 650)))
        assertEquals(listOf("これは日本語の文章で次の行に続きます"), texts(line("これは日本語の文章で", 60, 500, 460, 540), line("次の行に続きます", 60, 555, 380, 595)))
    }

    @Test fun skipsNumbersAddressesAndStatusBar() {
        for (s in listOf("58", "13:44", "gutenberg.org", "https://a.b/c", "info@gursoft.com", "12.50 €", "x")) assertFalse(ScreenLayout.isTranslatable(s), s)
        for (s in listOf("OK", "Read more", "日", "Version 2")) assertTrue(ScreenLayout.isTranslatable(s), s)
        assertEquals(emptyList(), texts(line("Carrier name", 100, 50, 300, 95)))
    }

    @Test fun colorsFollowTheScreen() {
        val r = ScreenLayout.regions(listOf(line("Read online now", 100, 200, 500, 240)), 600, 400, 0f, measurer).single()
        val teal = 0xFF527A90.toInt()
        val c = ScreenLayout.colors(r, 600, 400, object : PixelReader {
            override fun argb(x: Int, y: Int) = if (y in 206..234 && x in 100..500 && x % 12 < 4) -1 else teal
        })
        assertEquals(teal, c.background)
        assertEquals(-1, c.foreground)
    }
}
