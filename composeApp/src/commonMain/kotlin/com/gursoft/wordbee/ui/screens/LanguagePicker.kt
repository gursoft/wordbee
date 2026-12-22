package com.gursoft.wordbee.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gursoft.wordbee.AppState
import com.gursoft.wordbee.data.AUTO
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.ui.Bee
import com.gursoft.wordbee.ui.ButtonShape
import com.gursoft.wordbee.ui.Choice
import com.gursoft.wordbee.ui.Edge
import com.gursoft.wordbee.ui.Glyph
import com.gursoft.wordbee.ui.Icons
import com.gursoft.wordbee.ui.Page
import com.gursoft.wordbee.ui.Txt

@Composable
fun LanguagePicker(app: AppState, forSource: Boolean) {
    val c = Bee.colors
    var query by remember { mutableStateOf("") }
    val all = remember(forSource, app.translatable) { if (forSource) app.sourceChoices() else app.targetChoices() }
    val shown = Languages.search(all, query)
    val current = if (forSource) app.source else app.target
    Page(if (forSource) t("Ekrandaki dil", "Language on screen") else t("Çevrilecek dil", "Translate to"), app::back, scroll = false) {
        Row(
            Modifier.padding(horizontal = Edge).padding(bottom = 8.dp).fillMaxWidth().heightIn(min = 50.dp).clip(ButtonShape).background(c.surface).padding(horizontal = 14.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Glyph(Icons.Search, c.muted, 20.dp)
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Txt(t("Dil ara", "Search languages"), color = c.muted)
                BasicTextField(
                    query, { query = it }, Modifier.fillMaxWidth().semantics { contentDescription = t("Dil ara", "Search languages") },
                    textStyle = Bee.type.body.copy(color = c.text), singleLine = true, cursorBrush = SolidColor(c.honey),
                )
            }
        }
        LazyColumn(Modifier.fillMaxSize().imePadding()) {
            if (forSource && query.isEmpty()) item {
                Choice(Languages.name(AUTO), t("Ekranda birden çok dil görüyorsanız", "When you see more than one language"), current == AUTO) { app.pick(true, AUTO); app.back() }
            }
            items(shown, key = { it.code }) { l ->
                Choice(l.name, l.endonym.takeIf { it != l.name }, current == l.code) { app.pick(forSource, l.code); app.back() }
            }
            item {
                Txt(
                    when {
                        shown.isEmpty() -> t("Bu adla bir dil yok.", "No language with that name.")
                        forSource && app.platform.os == Os.Android -> t("Kiril, Arap ve Yunan alfabesi Android'de ekrandan okunamadığı için listede yok. Bu dillere çeviri yapılabilir.", "Cyrillic, Arabic and Greek scripts can't be read from the screen on Android, so they aren't listed. You can still translate to them.")
                        else -> ""
                    },
                    Bee.type.small, c.muted, Modifier.padding(horizontal = Edge, vertical = 18.dp),
                )
            }
        }
    }
}
