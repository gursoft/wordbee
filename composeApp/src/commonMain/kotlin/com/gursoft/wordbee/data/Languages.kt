package com.gursoft.wordbee.data

import com.gursoft.wordbee.i18n.Lang
import com.gursoft.wordbee.i18n.t

const val AUTO = "auto"

class Language(val code: String, val endonym: String, private val tr: String, private val en: String) {
    val name: String get() = if (Lang.current == "tr") tr else en
}

object Languages {
    private const val TABLE = """
af|Afrikaans|Afrikaanca|Afrikaans
sq|Shqip|Arnavutça|Albanian
de|Deutsch|Almanca|German
ar|العربية|Arapça|Arabic
be|Беларуская|Belarusça|Belarusian
bn|বাংলা|Bengalce|Bengali
bg|Български|Bulgarca|Bulgarian
ca|Català|Katalanca|Catalan
cs|Čeština|Çekçe|Czech
zh|简体中文|Çince (basitleştirilmiş)|Chinese (simplified)
zh-Hant|繁體中文|Çince (geleneksel)|Chinese (traditional)
da|Dansk|Danca|Danish
id|Bahasa Indonesia|Endonezce|Indonesian
eo|Esperanto|Esperanto|Esperanto
et|Eesti|Estonca|Estonian
fa|فارسی|Farsça|Persian
nl|Nederlands|Felemenkçe|Dutch
tl|Tagalog|Tagalogca|Tagalog
fi|Suomi|Fince|Finnish
fr|Français|Fransızca|French
gl|Galego|Galiçyaca|Galician
cy|Cymraeg|Galce|Welsh
gu|ગુજરાતી|Güceratça|Gujarati
ka|ქართული|Gürcüce|Georgian
ht|Kreyòl ayisyen|Haiti Kreyolu|Haitian Creole
hr|Hrvatski|Hırvatça|Croatian
hi|हिन्दी|Hintçe|Hindi
he|עברית|İbranice|Hebrew
en|English|İngilizce|English
ga|Gaeilge|İrlandaca|Irish
es|Español|İspanyolca|Spanish
sv|Svenska|İsveççe|Swedish
it|Italiano|İtalyanca|Italian
is|Íslenska|İzlandaca|Icelandic
ja|日本語|Japonca|Japanese
kn|ಕನ್ನಡ|Kannadaca|Kannada
ko|한국어|Korece|Korean
pl|Polski|Lehçe|Polish
lv|Latviešu|Letonca|Latvian
lt|Lietuvių|Litvanca|Lithuanian
hu|Magyar|Macarca|Hungarian
mk|Македонски|Makedonca|Macedonian
ms|Bahasa Melayu|Malayca|Malay
mt|Malti|Maltaca|Maltese
mr|मराठी|Marathice|Marathi
no|Norsk|Norveççe|Norwegian
pt|Português|Portekizce|Portuguese
ro|Română|Rumence|Romanian
ru|Русский|Rusça|Russian
sk|Slovenčina|Slovakça|Slovak
sl|Slovenščina|Slovence|Slovenian
sw|Kiswahili|Svahili|Swahili
ta|தமிழ்|Tamilce|Tamil
te|తెలుగు|Teluguca|Telugu
th|ไทย|Tayca|Thai
tr|Türkçe|Türkçe|Turkish
uk|Українська|Ukraynaca|Ukrainian
ur|اردو|Urduca|Urdu
vi|Tiếng Việt|Vietnamca|Vietnamese
el|Ελληνικά|Yunanca|Greek
"""

    val all: List<Language> = TABLE.trim().lines().map { row ->
        val p = row.split('|')
        Language(p[0], p[1], p[2], p[3])
    }

    private val byCode = all.associateBy { it.code }

    operator fun get(code: String): Language? = byCode[code]

    fun name(code: String): String = if (code == AUTO) t("Dili algıla", "Detect language") else byCode[code]?.name ?: code

    /** Çince türleri dışında Google ML Kit'in çevirdiği bütün diller tabloda. */
    val google: Set<String> = byCode.keys - "zh-Hant"

    /** "zh-Hans-CN", "nb", "iw", "in" gibi kodları tablodaki koda çevirir. */
    fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "und") return null
        val l = raw.replace('_', '-').lowercase()
        if (l.startsWith("zh")) return if ("hant" in l || l.endsWith("-tw") || l.endsWith("-hk")) "zh-Hant" else "zh"
        val base = when (val b = l.substringBefore('-')) {
            "nb", "nn" -> "no"
            "iw" -> "he"
            "in" -> "id"
            "fil" -> "tl"
            else -> b
        }
        return base.takeIf { it in byCode }
    }

    /** Arama: yerel ad, arayüz dilindeki ad ve kod; aksan ve büyük/küçük harf duyarsız. */
    fun search(items: List<Language>, query: String): List<Language> {
        val q = fold(query)
        return if (q.isEmpty()) items
        else items.filter { l -> fold(l.name).contains(q) || fold(l.endonym).contains(q) || l.code.lowercase() == q }
    }

    private fun fold(s: String): String = buildString {
        for (c in s.trim()) append(
            when (c) {
                'İ', 'I', 'ı', 'î' -> 'i'
                'Ş', 'ş' -> 's'
                'Ç', 'ç' -> 'c'
                'Ğ', 'ğ' -> 'g'
                'Ü', 'ü' -> 'u'
                'Ö', 'ö' -> 'o'
                else -> c.lowercaseChar()
            }
        )
    }
}
