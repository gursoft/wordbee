package com.gursoft.wordbee.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gursoft.wordbee.AppConfig
import com.gursoft.wordbee.AppState
import com.gursoft.wordbee.Screen
import com.gursoft.wordbee.data.Guide
import com.gursoft.wordbee.data.GuideAction
import com.gursoft.wordbee.data.Peek
import com.gursoft.wordbee.data.Step
import com.gursoft.wordbee.data.guides
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.ui.Action
import com.gursoft.wordbee.ui.Bee
import com.gursoft.wordbee.ui.Divider
import com.gursoft.wordbee.ui.Edge
import com.gursoft.wordbee.ui.GroupTitle
import com.gursoft.wordbee.ui.Icons
import com.gursoft.wordbee.ui.MarkOnGround
import com.gursoft.wordbee.ui.Page
import com.gursoft.wordbee.ui.PageWidth
import com.gursoft.wordbee.ui.SettingRow
import com.gursoft.wordbee.ui.StepNumber
import com.gursoft.wordbee.ui.Tone
import com.gursoft.wordbee.ui.Txt

private fun guideIcon(id: String) = when (id) {
    "assistive" -> Icons.Hand
    "backtap", "tile" -> Icons.Smartphone
    "first", "why" -> Icons.Shield
    "update" -> Icons.RefreshCw
    "battery" -> Icons.BatteryCharging
    else -> Icons.ScanText
}

@Composable
fun SetupScreen(app: AppState) {
    val ios = app.platform.os == Os.Ios
    val list = guides(app.platform.os)
    val main = list.first()
    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = PageWidth).fillMaxSize().verticalScroll(rememberScrollState())) {
            Txt(if (ios) t("Kestirmeler", "Shortcuts") else t("Kurulum", "Setup"), Bee.type.title, modifier = Modifier.padding(horizontal = Edge).padding(top = 22.dp, bottom = 16.dp).semantics { heading() })
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Bee.colors.surface).padding(22.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    MarkOnGround(52.dp)
                    Column(Modifier.weight(1f)) {
                        Txt(main.title, Bee.type.heading)
                        Txt(main.summary, Bee.type.small, Bee.colors.muted)
                    }
                }
                Spacer(Modifier.height(4.dp))
                if (main.action == GuideAction.AddShortcut) {
                    Action(t("Kestirmeyi ekle", "Add the shortcut"), Modifier.fillMaxWidth(), icon = Icons.Plus) { app.platform.openUrl(AppConfig.SHORTCUT_URL) }
                    Action(t("Adımları göster", "Show the steps"), Modifier.fillMaxWidth(), Tone.Plain) { app.open(Screen.Guide(main.id)) }
                } else Action(t("Adımları göster", "Show the steps"), Modifier.fillMaxWidth()) { app.open(Screen.Guide(main.id)) }
            }
            GroupTitle(if (ios) t("Çalıştırma yolu ve yardım", "Ways to run it, and help") else t("Kolaylıklar ve yardım", "Extras and help"))
            list.drop(1).forEachIndexed { i, g ->
                SettingRow(g.title, icon = guideIcon(g.id), detail = g.summary, last = i == list.size - 2) { app.open(Screen.Guide(g.id)) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun GuideScreen(app: AppState, id: String) {
    val guide = guides(app.platform.os).first { it.id == id }
    Page(guide.title, app::back, bottom = guideButton(app, guide)?.let { b -> { b() } }) { GuideBody(guide) }
}

@Composable
fun GuideBody(guide: Guide) {
    Txt(guide.intro, color = Bee.colors.muted, modifier = Modifier.padding(horizontal = Edge).padding(bottom = 22.dp))
    Steps(guide.steps)
    if (guide.note != null) Txt(guide.note, Bee.type.small, Bee.colors.muted, Modifier.padding(horizontal = Edge, vertical = 6.dp))
}

fun guideButton(app: AppState, guide: Guide): (@Composable () -> Unit)? = when (guide.action) {
    GuideAction.AddShortcut -> ({ Action(t("Kestirmeyi ekle", "Add the shortcut"), Modifier.fillMaxWidth(), icon = Icons.Plus) { app.platform.openUrl(AppConfig.SHORTCUT_URL) } })
    GuideAction.OpenShortcuts -> ({ Action(t("Kestirmeler'i aç", "Open Shortcuts"), Modifier.fillMaxWidth(), icon = Icons.ExternalLink) { app.platform.openShortcuts() } })
    GuideAction.StartBubble -> ({
        if (app.platform.canDrawOverlay()) Action(t("Arı düğmesini aç", "Turn on the bee button"), Modifier.fillMaxWidth(), icon = Icons.ScanText) { app.platform.startBubble() }
        else Action(t("Arı düğmesine izin ver", "Allow the bee button"), Modifier.fillMaxWidth(), icon = Icons.Layers) { app.platform.requestOverlay() }
    })
    GuideAction.OpenSettings -> ({ Action(t("Uygulama ayarlarını aç", "Open app settings"), Modifier.fillMaxWidth(), Tone.Ink, Icons.ExternalLink) { app.platform.openAppSettings() } })
    GuideAction.None -> null
}

@Composable
fun Steps(steps: List<Step>) {
    Column(Modifier.padding(horizontal = Edge), Arrangement.spacedBy(20.dp)) {
        steps.forEachIndexed { i, s ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StepNumber(i + 1)
                Column(Modifier.weight(1f).padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
                    Txt(s.text)
                    if (s.peek != null) PeekCard(s.peek)
                }
            }
        }
    }
}

@Composable
private fun PeekCard(p: Peek) {
    val c = Bee.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).padding(vertical = 10.dp)) {
        Txt(p.title, Bee.type.small, c.muted, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        p.rows.forEachIndexed { i, (name, value) ->
            val on = i == p.highlight
            val shape = RoundedCornerShape(10.dp)
            Row(
                Modifier.padding(horizontal = 6.dp).fillMaxWidth()
                    .then(if (on) Modifier.clip(shape).background(c.honeySoft).border(2.dp, c.honey, shape) else Modifier)
                    .padding(horizontal = 10.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(name, Bee.type.body, modifier = Modifier.weight(1f))
                if (value.isNotEmpty()) Txt(value, Bee.type.small, if (on) c.text else c.muted)
            }
            if (!on && i + 1 != p.highlight && i != p.rows.lastIndex) Divider(Modifier.padding(horizontal = 16.dp))
        }
    }
}
