package com.gursoft.wordbee.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.wordbee.AppState
import com.gursoft.wordbee.i18n.Lang
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.ui.Action
import com.gursoft.wordbee.ui.Bee
import com.gursoft.wordbee.ui.BeeMark
import com.gursoft.wordbee.ui.Edge
import com.gursoft.wordbee.ui.Page
import com.gursoft.wordbee.ui.Tone
import com.gursoft.wordbee.ui.Txt
import kotlinx.coroutines.delay

/** Video yerine canlı canlandırma: 0 sayfa, 1 dokunma, 2 okuma, 3 çeviri. */
@Composable
fun DemoScreen(app: AppState, startAt: Int = 0) {
    var phase by remember { mutableStateOf(startAt) }
    var run by remember { mutableStateOf(0) }
    val ios = app.platform.os == Os.Ios
    LaunchedEffect(run) {
        if (startAt != 0) return@LaunchedEffect
        phase = 0; delay(1900)
        phase = 1; delay(900)
        phase = 2; delay(1300)
        phase = 3
    }
    val caption = when (phase) {
        0 -> t("Yabancı dilde bir sayfa okuyorsunuz.", "You're reading a page in another language.")
        1 -> if (ios) t("Yüzen düğmeye çift dokunun.", "Double-tap the floating button.") else t("Arıya dokunun.", "Tap the bee.")
        2 -> t("WordBee ekrandaki yazıyı okur.", "WordBee reads the text on screen.")
        else -> t("Çeviri, yazının yerine oturur.", "The translation takes the text's place.")
    }
    Page(t("Nasıl çalışır", "How it works"), app::back, bottom = {
        Action(t("Yeniden oynat", "Play again"), Modifier.fillMaxWidth(), Tone.Ink, enabled = phase == 3) { run++ }
    }) {
        Txt(caption, Bee.type.heading, modifier = Modifier.padding(horizontal = Edge).heightIn(min = 56.dp))
        DemoPhone(phase, ios)
    }
}

private class DemoText(val foreign: String, val style: TextStyle, val local: () -> String)

@Composable
private fun DemoPhone(phase: Int, ios: Boolean) {
    val ink = Bee.colors.ink
    val base = Bee.type.body
    val head = Bee.type.title.copy(fontSize = 25.sp, lineHeight = 31.sp)
    // Türkçe arayüzde de İngilizce arayüzde de yabancı kalan bir dil
    val texts = remember(Lang.current, base) {
        listOf(
            DemoText("Les abeilles de la ville", head) { t("Şehrin arıları", "The bees of the city") },
            DemoText("Sur les toits de Paris, des milliers de ruches produisent du miel chaque été.", base) { t("Paris'in çatılarında binlerce kovan her yaz bal üretir.", "On the rooftops of Paris, thousands of hives make honey every summer.") },
            DemoText("Une abeille peut voler jusqu'à trois kilomètres pour trouver des fleurs.", base) { t("Bir arı çiçek bulmak için üç kilometreye kadar uçabilir.", "A bee can fly up to three kilometres to find flowers.") },
        )
    }
    val press by animateFloatAsState(if (phase == 1) 0.8f else 1f, tween(180))
    val scan = remember { Animatable(0f) }
    LaunchedEffect(phase) { if (phase == 2) { scan.snapTo(0f); scan.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) } else scan.snapTo(0f) }

    Box(
        Modifier.padding(horizontal = 44.dp, vertical = 12.dp).fillMaxWidth().height(430.dp).clip(RoundedCornerShape(34.dp)).background(Color.White)
            .border(3.dp, if (Bee.colors.dark) Bee.colors.line else ink, RoundedCornerShape(34.dp)),
    ) {
        Column(Modifier.padding(horizontal = 24.dp).padding(top = 30.dp), Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFFCE9BF)), Alignment.Center) {
                Box(Modifier.size(38.dp, 44.dp).clip(com.gursoft.wordbee.ui.ArchShape).background(Color(0xFFEBA115)))
            }
            for (x in texts) Crossfade(phase == 3, animationSpec = tween(380)) { done ->
                if (done) Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFFFF3D3))) { Txt(x.local(), x.style, ink, Modifier.padding(horizontal = 4.dp)) }
                else Txt(x.foreign, x.style, ink, Modifier.padding(horizontal = 4.dp))
            }
        }
        if (phase == 2) Box(Modifier.fillMaxWidth().height(3.dp).offset(y = 424.dp * scan.value).background(Color(0xFFEBA115)))
        Box(Modifier.align(Alignment.BottomEnd).padding(16.dp).graphicsLayer { scaleX = press; scaleY = press }.size(56.dp)) {
            if (ios) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xB31C2127)), Alignment.Center) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0x59FFFFFF)), Alignment.Center) { Box(Modifier.size(24.dp).clip(CircleShape).background(Color(0xE6FFFFFF))) }
                }
            } else Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White).border(2.dp, ink, CircleShape), Alignment.Center) { BeeMark(38.dp) }
        }
    }
}
