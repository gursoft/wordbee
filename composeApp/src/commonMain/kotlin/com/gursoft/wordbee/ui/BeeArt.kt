package com.gursoft.wordbee.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.resources.Res
import com.gursoft.wordbee.resources.bee_mark
import com.gursoft.wordbee.resources.splash_bee
import com.gursoft.wordbee.resources.splash_dash1
import com.gursoft.wordbee.resources.splash_dash2
import com.gursoft.wordbee.resources.splash_dash3
import com.gursoft.wordbee.resources.splash_wings
import com.gursoft.wordbee.resources.splash_word
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Açılış: "Word" yazısından çıkan arı, logodaki kesik çizgiyi çizerek yerine uçar ve kanat çırpar.
 * Verilen animasyonlu logonun katmanlara ayrılmış, yüksek çözünürlüklü hâlidir.
 */
@Composable
fun Splash(onDone: () -> Unit) {
    val word = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    val time by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart))
    LaunchedEffect(Unit) {
        word.animateTo(1f, tween(260))
        fly.animateTo(1f, tween(950, easing = FastOutSlowInEasing))
        delay(1300)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(Color.White), Alignment.Center) { SplashFrame(word.value, fly.value, time) }
}

/** Tek kare; time 0..1 kanat ve süzülme döngüsü. */
@Composable
fun SplashFrame(word: Float, fly: Float, time: Float) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(28.dp), Alignment.Center) {
        val size = minOf(maxWidth, 380.dp)
        Box(Modifier.size(size)) {
            val full = Modifier.fillMaxSize()
            Image(painterResource(Res.drawable.splash_word), "WordBee", full.graphicsLayer { alpha = word })
            listOf(Res.drawable.splash_dash1, Res.drawable.splash_dash2, Res.drawable.splash_dash3).forEachIndexed { i, d ->
                Image(painterResource(d), null, full.graphicsLayer { alpha = ((fly - 0.28f - i * 0.2f) * 6f).coerceIn(0f, 1f) })
            }
            val rest = 1f - fly
            val angle = time * 2 * PI.toFloat()
            Box(full.graphicsLayer {
                alpha = (fly * 8f).coerceIn(0f, 1f)
                translationX = this.size.width * 0.43f * (1f - fly * fly)
                translationY = this.size.height * (0.36f * rest * rest + 0.008f * sin(angle * 2))
                scaleX = 0.35f + 0.65f * fly
                scaleY = scaleX
                rotationZ = 26f * rest + 1.6f * sin(angle)
                transformOrigin = TransformOrigin(0.46f, 0.3f)
            }) {
                Image(painterResource(Res.drawable.splash_wings), null, full.graphicsLayer {
                    transformOrigin = TransformOrigin(0.35f, 0.252f)
                    rotationZ = 5f * sin(angle * 7)
                })
                Image(painterResource(Res.drawable.splash_bee), null, full)
            }
        }
    }
}

@Composable
fun BeeMark(size: Dp, modifier: Modifier = Modifier) = Image(painterResource(Res.drawable.bee_mark), null, modifier.size(size))

/**
 * Çevir ekranının ana parçası: kaynak dilden çıkan kesik uçuş çizgisi hedef dile döner.
 * Arıya dokununca diller yer değiştirir ve arı yolu yeniden uçar.
 */
@Composable
fun FlightPath(
    source: String,
    target: String,
    swapEnabled: Boolean,
    onSource: () -> Unit,
    onTarget: () -> Unit,
    onSwap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Bee.colors
    val density = LocalDensity.current
    var sourceEnd by remember { mutableStateOf(Offset.Zero) }
    var targetEnd by remember { mutableStateOf(Offset.Zero) }
    var width by remember { mutableStateOf(0) }
    var flights by remember { mutableStateOf(0) }
    val fly = remember { Animatable(1f) }
    LaunchedEffect(flights) {
        if (flights > 0) { fly.snapTo(0f); fly.animateTo(1f, tween(760, easing = FastOutSlowInEasing)) }
    }
    val bee = 58.dp
    val beePx = with(density) { bee.toPx() }
    val gap = with(density) { 12.dp.toPx() }

    // Arı hedef dilin hemen sağında bekler, sığmazsa sağ kenarda
    val rest = Offset(minOf(targetEnd.x + gap, width - beePx - gap * 1.6f), targetEnd.y - beePx * 0.56f)
    val path = remember(sourceEnd, rest, width) {
        Path().apply {
            val right = width - gap * 0.4f
            val end = Offset(rest.x + beePx * 0.94f, rest.y + beePx * 0.62f)
            moveTo(sourceEnd.x + gap, sourceEnd.y)
            val bend = (end.y - sourceEnd.y) / 2
            val corner = right - bend * 0.9f
            if (corner > sourceEnd.x + gap) lineTo(corner, sourceEnd.y)
            cubicTo(right + bend * 0.15f, sourceEnd.y, right + bend * 0.15f, end.y, maxOf(corner, end.x), end.y)
            if (corner > end.x) lineTo(end.x, end.y)
        }
    }
    val measure = remember(path) { PathMeasure().apply { setPath(path, false) } }

    Box(modifier.fillMaxWidth().onGloballyPositioned { width = it.size.width }) {
        Canvas(Modifier.matchParentSize()) {
            if (width == 0 || targetEnd == Offset.Zero) return@Canvas
            val shown = Path()
            measure.getSegment(0f, measure.length * fly.value, shown, true)
            drawPath(shown, c.text, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 9.dp.toPx()))))
        }
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp)) {
            LanguageWord(t("Ekrandaki dil", "Language on screen"), source, onSource) { sourceEnd = it }
            LanguageWord(t("Çevrilecek dil", "Translate to"), target, onTarget) { targetEnd = it }
        }
        if (width > 0 && targetEnd != Offset.Zero) {
            val at = if (fly.value >= 1f) rest else {
                val p = measure.getPosition(measure.length * fly.value)
                // Yolun sonunda arının gövdesi çizginin önüne geçer
                Offset(p.x - beePx * 0.94f * fly.value - beePx * 0.5f * (1 - fly.value), p.y - beePx * 0.62f)
            }
            Box(
                Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }.size(bee)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                        if (swapEnabled) flights++
                        onSwap()
                    }
                    .semantics { contentDescription = t("Dilleri değiştir", "Swap languages") },
                Alignment.Center,
            ) { MarkOnGround(bee, Modifier.graphicsLayer { rotationZ = if (fly.value < 1f) 10f * sin(fly.value * 30f) else 0f }) }
        }
    }
}

/** Koyu temada logonun antrasit çizgileri kaybolmasın diye arının altına açık bir zemin konur. */
@Composable
fun MarkOnGround(size: Dp, modifier: Modifier = Modifier) {
    if (Bee.colors.dark) Box(modifier.size(size).background(Color.White, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { BeeMark(size * 0.72f) }
    else BeeMark(size, modifier)
}

@Composable
private fun LanguageWord(label: String, name: String, onClick: () -> Unit, onEnd: (Offset) -> Unit) {
    val type = Bee.type
    val style = when {
        name.length <= 10 -> type.word
        name.length <= 14 -> type.word.copy(fontSize = 34.sp, lineHeight = 56.sp)
        else -> type.word.copy(fontSize = 23.sp, lineHeight = 56.sp, letterSpacing = (-0.4).sp)
    }
    var row by remember { mutableStateOf(Offset.Zero) }
    Column(
        Modifier.onGloballyPositioned { row = it.positionInParent() }
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { },
    ) {
        Txt(label, type.small, Bee.colors.muted)
        Row(
            Modifier.onGloballyPositioned {
                val p = it.positionInParent()
                onEnd(Offset(row.x + p.x + it.size.width, row.y + p.y + it.size.height * 0.54f))
            }.height(58.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            Txt(name, style, modifier = Modifier.widthIn(max = 290.dp), maxLines = 1)
            Glyph(Icons.ChevronDown, Bee.colors.muted, 20.dp, Modifier.padding(top = 4.dp))
        }
    }
}
