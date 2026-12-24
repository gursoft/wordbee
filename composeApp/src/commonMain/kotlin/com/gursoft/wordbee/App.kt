package com.gursoft.wordbee

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.ui.ArchShape
import com.gursoft.wordbee.ui.Bee
import com.gursoft.wordbee.ui.BeeTheme
import com.gursoft.wordbee.ui.ButtonShape
import com.gursoft.wordbee.ui.Edge
import com.gursoft.wordbee.ui.Glyph
import com.gursoft.wordbee.ui.Icons
import com.gursoft.wordbee.ui.PageWidth
import com.gursoft.wordbee.ui.Splash
import com.gursoft.wordbee.ui.Txt
import com.gursoft.wordbee.ui.screens.BrowserScreen
import com.gursoft.wordbee.ui.screens.ContactScreen
import com.gursoft.wordbee.ui.screens.DemoScreen
import com.gursoft.wordbee.ui.screens.DownloadsScreen
import com.gursoft.wordbee.ui.screens.GuideScreen
import com.gursoft.wordbee.ui.screens.LanguagePicker
import com.gursoft.wordbee.ui.screens.LegalScreen
import com.gursoft.wordbee.ui.screens.LegalTextScreen
import com.gursoft.wordbee.ui.screens.OnboardingScreen
import com.gursoft.wordbee.ui.screens.ResultScreen
import com.gursoft.wordbee.ui.screens.SettingsScreen
import com.gursoft.wordbee.ui.screens.SetupScreen
import com.gursoft.wordbee.ui.screens.TranslateScreen
import com.gursoft.wordbee.ui.screens.UiLanguageScreen

@Composable
fun App(app: AppState, splash: Boolean = true) {
    var showSplash by remember { mutableStateOf(splash) }
    BeeTheme(app.theme) {
        val dark = Bee.colors.dark
        LaunchedEffect(showSplash, dark) { app.platform.setLightStatusBar(showSplash || !dark) }
        Box(Modifier.fillMaxSize().background(Bee.colors.ground)) {
            if (!showSplash) Root(app)
            AnimatedVisibility(showSplash, enter = fadeIn(tween(0)), exit = fadeOut(tween(280))) { Splash { showSplash = false } }
        }
    }
}

@Composable
private fun Root(app: AppState) {
    var page by remember { mutableStateOf(0) }
    val top = app.stack.lastOrNull()
    app.platform.BackHandler(top != null || (app.onboarding && page > 0) || (!app.onboarding && app.tab != Tab.Translate)) {
        when {
            top != null -> app.back()
            app.onboarding -> page--
            else -> app.tab = Tab.Translate
        }
    }
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = app.stack.size to top,
            transitionSpec = {
                val forward = targetState.first > initialState.first
                (slideInHorizontally(tween(240)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(240)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(160)))
            },
        ) { (_, screen) ->
            if (screen != null) Detail(app, screen)
            else if (app.onboarding) OnboardingScreen(app, page) { page = it }
            else Tabs(app)
        }
        LaunchedEffect(app.onboarding) { if (app.onboarding) page = 0 }

        // iOS'taki alışkanlık: sol kenardan sürükleyince geri dön
        // Tarayıcıda bu hareket sayfanın kendisine aittir (önceki sayfa)
        if (top != null && top != Screen.Web && app.platform.os == Os.Ios) Box(
            Modifier.align(Alignment.CenterStart).fillMaxHeight().width(16.dp).pointerInput(top) {
                var total = 0f
                detectHorizontalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > 60.dp.toPx()) app.back() }) { _, d -> total += d }
            },
        )
        Message(app)
    }
}

@Composable
private fun Detail(app: AppState, s: Screen) = when (s) {
    is Screen.PickLanguage -> LanguagePicker(app, s.forSource)
    is Screen.Guide -> GuideScreen(app, s.id)
    is Screen.LegalText -> LegalTextScreen(app, s.id)
    is Screen.Result -> ResultScreen(app, s.result)
    Screen.Contact -> ContactScreen(app)
    Screen.Demo -> DemoScreen(app)
    Screen.Downloads -> DownloadsScreen(app)
    Screen.Legal -> LegalScreen(app)
    Screen.UiLanguage -> UiLanguageScreen(app)
    Screen.Web -> BrowserScreen(app)
}

@Composable
private fun Tabs(app: AppState) {
    val c = Bee.colors
    Column(Modifier.fillMaxSize()) {
        // Çevir sekmesinde üst alan panelle aynı renkte, durum çubuğuna kadar uzanır
        Box(Modifier.weight(1f).fillMaxWidth().background(if (app.tab == Tab.Translate) c.surface else c.ground).windowInsetsPadding(WindowInsets.statusBars)) {
            Box(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                when (app.tab) {
                    Tab.Translate -> TranslateScreen(app)
                    Tab.Setup -> SetupScreen(app)
                    Tab.Settings -> SettingsScreen(app)
                }
            }
        }
        Box(Modifier.fillMaxWidth().background(c.surface).windowInsetsPadding(WindowInsets.navigationBars), Alignment.Center) {
            Row(Modifier.widthIn(max = PageWidth).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                TabItem(app, Tab.Translate, Icons.Languages, t("Çevir", "Translate"), Modifier.weight(1f))
                TabItem(app, Tab.Setup, Icons.Grid2x2, if (app.platform.os == Os.Ios) t("Kestirmeler", "Shortcuts") else t("Kurulum", "Setup"), Modifier.weight(1f))
                TabItem(app, Tab.Settings, Icons.Settings, t("Ayarlar", "Settings"), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TabItem(app: AppState, tab: Tab, icon: ImageVector, label: String, modifier: Modifier) {
    val c = Bee.colors
    val on = app.tab == tab
    Column(
        modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { app.tab = tab }.semantics(mergeDescendants = true) { selected = on },
        Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(38.dp, 34.dp).clip(ArchShape).background(if (on) c.honey else Color.Transparent), Alignment.Center) {
            Glyph(icon, if (on) c.ink else c.muted, 21.dp, Modifier.padding(top = 2.dp))
        }
        Txt(label, Bee.type.tab, if (on) c.text else c.muted)
    }
}

@Composable
private fun Message(app: AppState) {
    var last by remember { mutableStateOf("") }
    app.message?.let { last = it }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = Edge).padding(bottom = 88.dp), Alignment.BottomCenter) {
        AnimatedVisibility(app.message != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
            Box(Modifier.widthIn(max = PageWidth).clip(ButtonShape).background(if (Bee.colors.dark) Bee.colors.text else Bee.colors.ink).padding(horizontal = 18.dp, vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Txt(last, Bee.type.small, if (Bee.colors.dark) Bee.colors.ink else Color.White)
            }
        }
    }
}
