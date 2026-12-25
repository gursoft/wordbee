package com.gursoft.wordbee.core

/** Adres çubuğuna yazılan ve başka uygulamadan paylaşılan metnin çözülmesi. */
object WebAddress {
    // Düzenli ifade kullanılmaz: Android'de geçen \p{L} kalıbı iPhone'da uygulamayı açılırken düşürüyordu

    /** [text] içinde [from] konumundan sonraki ilk bağlantı */
    private fun link(text: String, from: Int = 0): String? {
        for (i in from until text.length) {
            val head = listOf("https://", "http://").firstOrNull { text.startsWith(it, i, ignoreCase = true) } ?: continue
            var end = i + head.length
            while (end < text.length && !text[end].isWhitespace() && text[end] !in "<>\"“”") end++
            if (end > i + head.length) return text.substring(i, end)
        }
        return null
    }

    /** "bbc.com", "en.wikipedia.org/wiki/Bee?x=1", "site.com:8080" */
    private fun isHost(s: String): Boolean {
        if (s.any { it.isWhitespace() }) return false
        val name = s.takeWhile { it !in "/?#" }
        val port = name.substringAfter(':', "0")
        val labels = name.substringBefore(':').split('.')
        return port.isNotEmpty() && port.all { it in '0'..'9' } && labels.size > 1 &&
            labels.all { l -> l.isNotEmpty() && l.first() != '-' && l.last() != '-' && l.all { it.isLetterOrDigit() || it == '-' } } &&
            labels.last().let { l -> l.length > 1 && l.all { it.isLetter() } }
    }

    /** Adresse https ile, değilse arama olarak açılır. Boşsa null. */
    fun resolve(input: String, search: String): String? {
        val s = input.trim()
        return when {
            s.isEmpty() -> null
            link(s) == s -> s
            isHost(s) -> "https://$s"
            else -> search + encode(s)
        }
    }

    /** Metindeki ilk bağlantı; sonuna yapışan noktalama ve kapanan parantez alınmaz. */
    fun find(text: String): String? {
        var u = link(text) ?: return null
        while (u.isNotEmpty() && (u.last() in ".,;:!?'…" || (u.last() == ')' && u.count { it == '(' } < u.count { it == ')' }))) u = u.dropLast(1)
        return u
    }

    /** Adres çubuğunda gösterilen kısa hâl */
    fun label(url: String): String = url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")

    fun encode(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 255
            if (c < 128 && (c.toChar().isLetterOrDigit() || c.toChar() in "-_.~")) append(c.toChar())
            else append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
        }
    }

    /** Paylaşılan düz metni okunur bir sayfa yapar. */
    fun page(text: String): String {
        // Boş satırlar paragrafları, tek satır sonları satırları ayırır
        val paragraphs = mutableListOf(mutableListOf<String>())
        for (line in text.lines()) if (line.isBlank()) { if (paragraphs.last().isNotEmpty()) paragraphs.add(mutableListOf()) } else paragraphs.last().add(escape(line.trim()))
        val body = paragraphs.filter { it.isNotEmpty() }.joinToString("") { "<p>" + it.joinToString("<br>") + "</p>" }
        return "<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><style>" +
            ":root{color-scheme:light dark}body{font:19px/1.6 -apple-system,Roboto,sans-serif;margin:24px;overflow-wrap:break-word}" +
            "</style></head><body>$body</body></html>"
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
