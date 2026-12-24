package com.gursoft.wordbee.core

/** Adres çubuğuna yazılan ve başka uygulamadan paylaşılan metnin çözülmesi. */
object WebAddress {
    private val link = Regex("""https?://[^\s<>"“”]+""", RegexOption.IGNORE_CASE)
    private val host = Regex("""^([\p{L}\p{N}](?:[\p{L}\p{N}-]*[\p{L}\p{N}])?\.)+\p{L}{2,}(:\d+)?([/?#]\S*)?$""")

    /** Adresse https ile, değilse arama olarak açılır. Boşsa null. */
    fun resolve(input: String, search: String): String? {
        val s = input.trim()
        return when {
            s.isEmpty() -> null
            link.matches(s) -> s
            host.matches(s) -> "https://$s"
            else -> search + encode(s)
        }
    }

    /** Metindeki ilk bağlantı; sonuna yapışan noktalama ve kapanan parantez alınmaz. */
    fun find(text: String): String? {
        var u = link.find(text)?.value ?: return null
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
        val body = text.trim().split(Regex("\n\\s*\n")).joinToString("") { "<p>" + escape(it.trim()).replace("\n", "<br>") + "</p>" }
        return "<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><style>" +
            ":root{color-scheme:light dark}body{font:19px/1.6 -apple-system,Roboto,sans-serif;margin:24px;overflow-wrap:break-word}" +
            "</style></head><body>$body</body></html>"
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
