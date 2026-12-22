package com.gursoft.wordbee.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gursoft.wordbee.AppState
import com.gursoft.wordbee.PairStatus
import com.gursoft.wordbee.Screen
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.data.guides
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.ui.Action
import com.gursoft.wordbee.ui.ArchShape
import com.gursoft.wordbee.ui.Bee
import com.gursoft.wordbee.ui.Edge
import com.gursoft.wordbee.ui.FlightPath
import com.gursoft.wordbee.ui.IconAction
import com.gursoft.wordbee.ui.Icons
import com.gursoft.wordbee.ui.MarkOnGround
import com.gursoft.wordbee.ui.PageWidth
import com.gursoft.wordbee.ui.StepNumber
import com.gursoft.wordbee.ui.Tone
import com.gursoft.wordbee.ui.Txt

/** 0: karşılama, 1: diller, 2: izin / kestirme, 3: çalıştırma */
@Composable
fun OnboardingScreen(app: AppState, page: Int, onPage: (Int) -> Unit) {
    val c = Bee.colors
    val ios = app.platform.os == Os.Ios
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page > 0) IconAction(Icons.ChevronLeft, t("Geri", "Back")) { onPage(page - 1) } else Spacer(Modifier.size(48.dp))
            Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                if (page > 0) for (i in 1..3) Box(Modifier.size(14.dp, 16.dp).clip(ArchShape).background(if (i <= page) c.honey else c.line))
            }
            IconAction(Icons.X, t("Kurulumu geç", "Skip setup"), onClick = app::finishOnboarding)
        }
        Column(Modifier.widthIn(max = PageWidth).weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            when (page) {
                0 -> Welcome(ios)
                1 -> {
                    Head(t("Dillerinizi seçin", "Choose your languages"), t("Ekranda gördüğünüz dili ve okumak istediğiniz dili belirleyin.", "Set the language you see and the language you want to read."))
                    Column(Modifier.padding(horizontal = Edge, vertical = 10.dp)) {
                        FlightPath(
                            Languages.name(app.source), Languages.name(app.target), app.canSwap(),
                            { app.open(Screen.PickLanguage(true)) }, { app.open(Screen.PickLanguage(false)) }, app::swap,
                        )
                        Spacer(Modifier.height(28.dp))
                        when (app.pair) {
                            PairStatus.Ready -> Txt(t("Bu diller telefonunuzda, internet olmadan da çevirir.", "These languages are on your phone and work offline."), color = c.good)
                            PairStatus.Unsupported -> Txt(t("Bu iki dil arasında çeviri yok, birini değiştirin.", "There's no translation between these two. Change one."), color = c.bad)
                            PairStatus.Checking -> Txt(t("Denetleniyor", "Checking"), color = c.muted)
                            else -> Action(
                                if (app.pair == PairStatus.Downloading) t("İndiriliyor", "Downloading") else t("Dilleri indir", "Download languages"),
                                Modifier.fillMaxWidth(), Tone.Ink, Icons.Download, busy = app.pair == PairStatus.Downloading,
                            ) { app.downloadPair() }
                        }
                    }
                }
                else -> {
                    val list = guides(app.platform.os)
                    val g = if (page == 2) list[0] else list[1]
                    Head(g.title, null)
                    GuideBody(g)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.widthIn(max = PageWidth).fillMaxWidth().padding(horizontal = Edge, vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
            if (page == 2) {
                if (ios) guideButton(app, guides(Os.Ios)[0])?.invoke()
                else if (!app.platform.canDrawOverlay()) Action(t("Arı düğmesine izin ver", "Allow the bee button"), Modifier.fillMaxWidth(), icon = Icons.Layers) { app.platform.requestOverlay() }
            }
            val overlayPending = page == 2 && (ios || !app.platform.canDrawOverlay())
            Action(
                when (page) { 0 -> t("Kuruluma başla", "Start setup"); 3 -> t("Bitir", "Finish"); else -> t("Devam et", "Continue") },
                Modifier.fillMaxWidth(), if (overlayPending) Tone.Plain else Tone.Honey,
            ) { if (page == 3) app.finishOnboarding() else onPage(page + 1) }
        }
    }
}

@Composable
private fun Head(title: String, detail: String?) {
    Txt(title, Bee.type.title, modifier = Modifier.padding(horizontal = Edge).padding(top = 10.dp, bottom = 10.dp).semantics { heading() })
    if (detail != null) Txt(detail, color = Bee.colors.muted, modifier = Modifier.padding(horizontal = Edge).padding(bottom = 22.dp))
}

@Composable
private fun Welcome(ios: Boolean) {
    Box(Modifier.padding(start = Edge - 4.dp, top = 6.dp)) { MarkOnGround(112.dp) }
    Spacer(Modifier.height(14.dp))
    Head(
        t("Ekrandaki yazıyı okuduğunuz yerde çevirin", "Translate the text right where you read it"),
        t("Uygulama değiştirmeden, kopyalayıp yapıştırmadan. Üç adımda hazır.", "No switching apps, no copy and paste. Ready in three steps."),
    )
    val steps = listOf(
        t("Dillerinizi seçin", "Choose your languages") to t("Ekrandaki dil ve sizin diliniz", "The one on screen and yours"),
        if (ios) t("Kestirmeyi ekleyin", "Add the shortcut") to t("Ekranı WordBee'ye verir", "It passes the screen to WordBee")
        else t("Arı düğmesine izin verin", "Allow the bee button") to t("Uygulamaların üstünde durur", "It floats over your apps"),
        if (ios) t("Çift dokunmayı ayarlayın", "Set up double-tap") to t("Çevirmenin en hızlı yolu", "The fastest way to translate")
        else t("Kutucuğu ekleyin", "Add the tile") to t("Arıyı bildirim panelinden açın", "Turn the bee on from the shade"),
    )
    Column(Modifier.padding(horizontal = Edge), Arrangement.spacedBy(18.dp)) {
        steps.forEachIndexed { i, (a, b) ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                StepNumber(i + 1)
                Column { Txt(a, Bee.type.row); Txt(b, Bee.type.small, Bee.colors.muted) }
            }
        }
    }
}
