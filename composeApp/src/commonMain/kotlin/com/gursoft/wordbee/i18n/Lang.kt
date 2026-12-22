package com.gursoft.wordbee.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Arayüz dili. Metinler kullanıldıkları yerde iki dilde durur: t("Türkçe", "English").
 * Yeni bir dil eklemek için [extra] tablosuna İngilizce metin -> çeviri eşlemesi koymak yeterlidir;
 * tabloda olmayan metinler İngilizce görünür.
 */
object Lang {
    /** "tr" ya da "en" (veya [extra] içindeki bir dil) */
    var current by mutableStateOf("en")

    val extra: Map<String, Map<String, String>> = emptyMap()

    val supported: List<String> get() = listOf("tr", "en") + extra.keys

    /** Ayar boşsa telefonun dili; Türkçe dışındaki her dilde İngilizce. */
    fun apply(setting: String, system: String) {
        val wanted = setting.ifEmpty { system.lowercase().substringBefore('-').substringBefore('_') }
        current = if (wanted in supported) wanted else "en"
    }
}

fun t(tr: String, en: String): String = when (Lang.current) {
    "tr" -> tr
    "en" -> en
    else -> Lang.extra[Lang.current]?.get(en) ?: en
}
