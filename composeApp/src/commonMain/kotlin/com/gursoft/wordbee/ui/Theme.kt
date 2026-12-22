package com.gursoft.wordbee.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.gursoft.wordbee.resources.Res
import com.gursoft.wordbee.resources.onest_bold
import com.gursoft.wordbee.resources.onest_regular
import com.gursoft.wordbee.resources.onest_semibold
import org.jetbrains.compose.resources.Font

/** Renkler logodan: antrasit yazı ve bal sarısı. Sarı yalnız dolgu olur, üstündeki yazı hep antrasittir. */
@Immutable
class Colors(
    val ground: Color,
    val surface: Color,
    val text: Color,
    val muted: Color,
    val line: Color,
    val honeySoft: Color,
    val good: Color,
    val bad: Color,
    val dark: Boolean,
) {
    val honey = Color(0xFFEBA115)
    val ink = Color(0xFF1C2127)
}

val LightColors = Colors(
    ground = Color(0xFFF3F5F7), surface = Color(0xFFFFFFFF), text = Color(0xFF1C2127), muted = Color(0xFF56616B),
    line = Color(0xFFD9DFE4), honeySoft = Color(0xFFFCE9BF), good = Color(0xFF1B7350), bad = Color(0xFFAE3324), dark = false,
)
val DarkColors = Colors(
    ground = Color(0xFF161B20), surface = Color(0xFF222930), text = Color(0xFFF1F4F6), muted = Color(0xFFA7B2BC),
    line = Color(0xFF36404A), honeySoft = Color(0xFF4A3A14), good = Color(0xFF6CCB9F), bad = Color(0xFFF2937F), dark = true,
)

@Immutable
class BeeType(family: FontFamily) {
    private fun s(size: Double, line: Double, w: FontWeight, spacing: Double = 0.0, f: FontFamily) =
        TextStyle(fontFamily = f, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = spacing.sp)

    val word = s(42.0, 56.0, FontWeight.Bold, -1.2, family)
    val title = s(30.0, 36.0, FontWeight.Bold, -0.6, family)
    val heading = s(20.0, 26.0, FontWeight.Bold, -0.2, family)
    val row = s(17.0, 23.0, FontWeight.SemiBold, 0.0, family)
    val body = s(16.0, 24.0, FontWeight.Normal, 0.0, family)
    val small = s(14.0, 20.0, FontWeight.Normal, 0.0, family)
    val tab = s(12.0, 16.0, FontWeight.SemiBold, 0.0, family)
}

val LocalColors = staticCompositionLocalOf { LightColors }
val LocalType = staticCompositionLocalOf { BeeType(FontFamily.Default) }

object Bee {
    val colors: Colors @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: BeeType @Composable @ReadOnlyComposable get() = LocalType.current
}

@Composable
fun BeeTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val family = FontFamily(
        Font(Res.font.onest_regular, FontWeight.Normal),
        Font(Res.font.onest_semibold, FontWeight.SemiBold),
        Font(Res.font.onest_bold, FontWeight.Bold),
    )
    CompositionLocalProvider(
        LocalColors provides if (dark) DarkColors else LightColors,
        LocalType provides BeeType(family),
        content = content,
    )
}
