package com.gursoft.wordbee.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.gursoft.wordbee.AppState
import com.gursoft.wordbee.PairStatus
import com.gursoft.wordbee.Screen
import com.gursoft.wordbee.Tab
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.ui.Action
import com.gursoft.wordbee.ui.Bee
import com.gursoft.wordbee.ui.Choice
import com.gursoft.wordbee.ui.Edge
import com.gursoft.wordbee.ui.FlightPath
import com.gursoft.wordbee.ui.Icons
import com.gursoft.wordbee.ui.PageWidth
import com.gursoft.wordbee.ui.SettingRow
import com.gursoft.wordbee.ui.Sheet
import com.gursoft.wordbee.ui.Spinner
import com.gursoft.wordbee.ui.Tone
import com.gursoft.wordbee.ui.Txt

fun engineName(id: String) = if (id == "apple") "Apple" else "Google"

@Composable
fun TranslateScreen(app: AppState) {
    val c = Bee.colors
    val android = app.platform.os == Os.Android
    val running by app.platform.bubbleRunning.collectAsState()
    var sheet by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = PageWidth).fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)).background(c.surface)
                    .padding(horizontal = Edge).padding(top = 22.dp, bottom = 26.dp),
            ) {
                FlightPath(
                    Languages.name(app.source), Languages.name(app.target), app.canSwap(),
                    onSource = { app.open(Screen.PickLanguage(true)) }, onTarget = { app.open(Screen.PickLanguage(false)) }, onSwap = app::swap,
                )
                Spacer(Modifier.height(30.dp))
                MainAction(app, android, running)
                Spacer(Modifier.height(10.dp))
                Action(
                    if (app.working) t("Çevriliyor", "Translating") else t("Fotoğraftan çevir", "Translate a photo"),
                    Modifier.fillMaxWidth(), Tone.Plain, Icons.Image, busy = app.working,
                ) { app.translatePicture() }
                Spacer(Modifier.height(10.dp))
                Action(t("Web sayfasında gez", "Browse a web page"), Modifier.fillMaxWidth(), Tone.Plain, Icons.Globe) { app.open(Screen.Web) }
            }
            Spacer(Modifier.height(10.dp))
            StatusRow(app)
            SettingRow(
                t("Çeviri motoru", "Translation engine"), value = engineName(app.engine), chevron = app.platform.engines.size > 1, last = !android,
                onClick = if (app.platform.engines.size > 1) ({ sheet = "engine" }) else null,
            )
            if (android) SettingRow(
                t("Sonucu göster", "Show result"), last = true,
                value = if (app.display == "full") t("Ekranın üstünde", "Over the screen") else t("Yüzen pencerede", "In a window"),
            ) { sheet = "display" }
            Row(Modifier.padding(horizontal = Edge, vertical = 16.dp)) {
                Txt(
                    t("Çeviri telefonunuzda yapılır, ekran görüntünüz hiçbir yere gönderilmez.", "Translation runs on your phone. Your screen is never sent anywhere."),
                    Bee.type.small, c.muted,
                )
            }
        }
        Sheet(sheet != null, { sheet = null }) {
            if (sheet == "engine") {
                Txt(t("Çeviri motoru", "Translation engine"), Bee.type.heading, modifier = Modifier.padding(horizontal = Edge, vertical = 8.dp))
                app.platform.engines.forEachIndexed { i, e ->
                    Choice(
                        engineName(e),
                        if (e == "apple") t("iPhone'un kendi dilleri. Daha az dil, uzun cümlelerde daha doğal.", "iPhone's own languages. Fewer languages, smoother on long sentences.")
                        else t("${Languages.google.size} dil. Her dil yaklaşık 30 MB yer kaplar.", "${Languages.google.size} languages. Each takes about 30 MB."),
                        app.engine == e, i == app.platform.engines.lastIndex,
                    ) { app.chooseEngine(e); sheet = null }
                }
            } else {
                Txt(t("Sonucu göster", "Show result"), Bee.type.heading, modifier = Modifier.padding(horizontal = Edge, vertical = 8.dp))
                Choice(t("Ekranın üstünde", "Over the screen"), t("Çeviri, asıl yazının tam yerine oturur.", "The translation sits exactly where the text was."), app.display == "full") { app.chooseDisplay("full"); sheet = null }
                Choice(t("Yüzen pencerede", "In a window"), t("Asıl ekran arkada görünür kalır.", "The original screen stays visible behind it."), app.display == "window", true) { app.chooseDisplay("window"); sheet = null }
            }
        }
    }
}

@Composable
private fun MainAction(app: AppState, android: Boolean, running: Boolean) {
    val wide = Modifier.fillMaxWidth()
    when {
        !android -> Action(t("Kestirmeyi kur", "Set up the shortcut"), wide, icon = Icons.ScanText) { app.tab = Tab.Setup }
        running -> Action(t("Arı düğmesini kapat", "Turn off the bee button"), wide, Tone.Ink, Icons.Power) { app.platform.stopBubble() }
        !app.platform.canDrawOverlay() -> Action(t("Arı düğmesine izin ver", "Allow the bee button"), wide, icon = Icons.Layers) { app.platform.requestOverlay() }
        else -> Action(t("Arı düğmesini aç", "Turn on the bee button"), wide, icon = Icons.ScanText) { app.platform.startBubble() }
    }
}

@Composable
private fun StatusRow(app: AppState) {
    val c = Bee.colors
    val (value, color) = when (app.pair) {
        PairStatus.Checking -> t("Denetleniyor", "Checking") to c.muted
        PairStatus.Ready -> t("Hazır", "Ready") to c.good
        PairStatus.Needed -> t("İndir", "Download") to c.text
        PairStatus.Downloading -> t("İndiriliyor", "Downloading") to c.muted
        PairStatus.Failed -> t("Yeniden dene", "Try again") to c.bad
        PairStatus.Unsupported -> t("Desteklenmiyor", "Not supported") to c.bad
    }
    val needs = app.pair == PairStatus.Needed || app.pair == PairStatus.Failed
    SettingRow(
        t("Dil dosyaları", "Language files"),
        detail = if (app.pair == PairStatus.Unsupported) t("Bu motor bu iki dil arasında çevirmiyor.", "This engine doesn't translate between these two.") else null,
        chevron = false,
        end = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (app.pair == PairStatus.Downloading || app.pair == PairStatus.Checking) Spinner(c.muted, 16.dp)
                if (needs) com.gursoft.wordbee.ui.Glyph(Icons.Download, color, 18.dp)
                Txt(value, Bee.type.row, color)
            }
        },
        onClick = if (needs) ({ app.downloadPair() }) else null,
    )
}
