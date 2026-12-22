package com.gursoft.wordbee.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gursoft.wordbee.i18n.t

/** Logodaki "B" ve "e" harflerinin bal dolu gözleri: üstü yuvarlak, altı düz. */
val ArchShape = RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomStartPercent = 8, bottomEndPercent = 8)
val ButtonShape = RoundedCornerShape(14.dp)

/** Yazı alanı telefon genişliğinde kalsın (tablet ve yatay ekran). */
val PageWidth = 560.dp
val Edge = 24.dp

@Composable
fun Txt(
    text: String,
    style: TextStyle = Bee.type.body,
    color: Color = Bee.colors.text,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
) = BasicText(text, modifier, style.copy(color = color, textAlign = align), maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
fun Txt(text: AnnotatedString, style: TextStyle = Bee.type.body, color: Color = Bee.colors.text, modifier: Modifier = Modifier) =
    BasicText(text, modifier, style.copy(color = color))

@Composable
fun Glyph(icon: ImageVector, tint: Color = Bee.colors.text, size: Dp = 22.dp, modifier: Modifier = Modifier) =
    Image(icon, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))

@Composable
fun IconAction(icon: ImageVector, label: String, tint: Color = Bee.colors.text, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { Glyph(icon, tint) }
}

enum class Tone { Honey, Ink, Plain }

@Composable
fun Action(
    text: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Honey,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val c = Bee.colors
    val bg = when {
        !enabled -> c.line
        tone == Tone.Honey -> c.honey
        tone == Tone.Ink -> if (c.dark) c.text else c.ink
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> c.muted
        tone == Tone.Honey -> c.ink
        tone == Tone.Ink -> if (c.dark) c.ink else Color.White
        else -> c.text
    }
    Row(
        modifier.heightIn(min = 54.dp).clip(ButtonShape).background(bg)
            .then(if (tone == Tone.Plain && enabled) Modifier.border(1.5.dp, c.line, ButtonShape) else Modifier)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (busy) Spinner(fg) else if (icon != null) Glyph(icon, fg, 20.dp)
        Txt(text, Bee.type.row, fg, align = TextAlign.Center)
    }
}

@Composable
fun Spinner(tint: Color = Bee.colors.muted, size: Dp = 20.dp) {
    val a by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart))
    Glyph(Icons.RefreshCw, tint, size, Modifier.rotate(a))
}

@Composable
fun Divider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Bee.colors.line))

/** Çerçevesiz ayar satırı. Sağda ya değer ya da [end] içeriği. */
@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    detail: String? = null,
    value: String? = null,
    chevron: Boolean = true,
    last: Boolean = false,
    end: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = Bee.colors
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .heightIn(min = 60.dp).padding(horizontal = Edge, vertical = 11.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            if (icon != null) Glyph(icon, c.text)
            Column(Modifier.weight(1f)) {
                Txt(title, Bee.type.row)
                if (detail != null) Txt(detail, Bee.type.small, c.muted)
            }
            if (value != null) Txt(value, Bee.type.body, c.muted, Modifier.widthIn(max = 180.dp), align = TextAlign.End)
            end?.invoke(this)
            if (chevron && onClick != null) Glyph(Icons.ChevronRight, c.muted, 18.dp)
        }
        if (!last) Divider(Modifier.padding(start = if (icon != null) Edge + 36.dp else Edge))
    }
}

@Composable
fun GroupTitle(text: String) = Txt(
    text, Bee.type.heading,
    modifier = Modifier.padding(start = Edge, end = Edge, top = 30.dp, bottom = 6.dp).semantics { heading() },
)

/** İki ya da üç seçenekli anahtar. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val c = Bee.colors
    Row(modifier.clip(ButtonShape).background(c.line).padding(3.dp)) {
        for ((value, label) in options) {
            val on = value == selected
            val bg by animateColorAsState(if (on) c.surface else Color.Transparent, tween(160))
            Box(
                Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(11.dp)).background(bg)
                    .clickable(role = Role.RadioButton) { onSelect(value) }.semantics { this.selected = on }.padding(horizontal = 8.dp, vertical = 8.dp),
                Alignment.Center,
            ) { Txt(label, Bee.type.small.copy(fontWeight = Bee.type.row.fontWeight), if (on) c.text else c.muted, align = TextAlign.Center) }
        }
    }
}

@Composable
fun Toggle(on: Boolean, label: String) {
    val c = Bee.colors
    val x by animateDpAsState(if (on) 22.dp else 0.dp, tween(180))
    val bg by animateColorAsState(if (on) c.honey else c.muted.copy(alpha = .45f), tween(180))
    Box(
        Modifier.size(52.dp, 30.dp).clip(CircleShape).background(bg).padding(3.dp)
            .semantics { contentDescription = label; stateDescription = if (on) t("Açık", "On") else t("Kapalı", "Off") },
    ) { Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(if (on) c.ink else Color.White)) }
}

/** Alt sayfa düzeni: geri düğmesi, başlık, kaydırılan içerik, isteğe bağlı alt düğme. */
@Composable
fun Page(
    title: String,
    onBack: () -> Unit,
    scroll: Boolean = true,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Bee.colors.ground).windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
            IconAction(Icons.ChevronLeft, t("Geri", "Back"), onClick = onBack)
        }
        Column(
            Modifier.widthIn(max = PageWidth).weight(1f).fillMaxWidth().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
        ) {
            Txt(title, Bee.type.title, modifier = Modifier.padding(horizontal = Edge).padding(top = 2.dp, bottom = 12.dp).semantics { heading() })
            content()
            if (scroll) Spacer(Modifier.height(28.dp))
        }
        if (bottom != null) Column(
            Modifier.widthIn(max = PageWidth).fillMaxWidth().padding(horizontal = Edge, vertical = 14.dp), Arrangement.spacedBy(10.dp), content = bottom,
        )
    }
}

/** Alttan açılan seçim paneli. */
@Composable
fun BoxScope.Sheet(visible: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible, Modifier.matchParentSize(), enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
        Box(Modifier.fillMaxSize().background(Color(0x991C2127)).pointerInput(Unit) { detectTapGestures { onClose() } })
    }
    AnimatedVisibility(
        visible, Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(240)) { it }, exit = slideOutVertically(tween(200)) { it },
    ) {
        Column(
            Modifier.widthIn(max = PageWidth).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Bee.colors.surface)
                .pointerInput(Unit) { detectTapGestures { } }.windowInsetsPadding(WindowInsets.navigationBars).padding(vertical = 22.dp),
            content = content,
        )
    }
}

@Composable
fun Choice(title: String, detail: String?, selected: Boolean, last: Boolean = false, onClick: () -> Unit) = SettingRow(
    title, detail = detail, chevron = false, last = last, onClick = onClick,
    end = { if (selected) Box(Modifier.size(28.dp).clip(ArchShape).background(Bee.colors.honey), Alignment.Center) { Glyph(Icons.Check, Bee.colors.ink, 16.dp) } },
)

/** Numara, bal dolu harf gözünün içinde. */
@Composable
fun StepNumber(n: Int) = Box(Modifier.size(34.dp, 38.dp).clip(ArchShape).background(Bee.colors.honey), Alignment.Center) {
    Txt("$n", Bee.type.row, Bee.colors.ink, Modifier.padding(top = 3.dp))
}
