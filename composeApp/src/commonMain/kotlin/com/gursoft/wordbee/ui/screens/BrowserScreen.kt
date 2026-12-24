package com.gursoft.wordbee.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.gursoft.wordbee.AppState
import com.gursoft.wordbee.Browser
import com.gursoft.wordbee.PageStatus
import com.gursoft.wordbee.Screen
import com.gursoft.wordbee.core.WebAddress
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.ui.Action
import com.gursoft.wordbee.ui.Bee
import com.gursoft.wordbee.ui.ButtonShape
import com.gursoft.wordbee.ui.Divider
import com.gursoft.wordbee.ui.Edge
import com.gursoft.wordbee.ui.Glyph
import com.gursoft.wordbee.ui.IconAction
import com.gursoft.wordbee.ui.Icons
import com.gursoft.wordbee.ui.PageWidth
import com.gursoft.wordbee.ui.Segmented
import com.gursoft.wordbee.ui.SettingRow
import com.gursoft.wordbee.ui.Spinner
import com.gursoft.wordbee.ui.Tone
import com.gursoft.wordbee.ui.Txt
import kotlinx.coroutines.launch

/** Sayfayı gezerken yerinde çeviren tarayıcı. */
@Composable
fun BrowserScreen(app: AppState) {
    val c = Bee.colors
    val web = app.browser
    val page = web.page
    var editing by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(c.surface).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.X, t("Tarayıcıyı kapat", "Close the browser"), onClick = app::close)
            Box(Modifier.weight(1f)) {
                if (page == null || editing) AddressField(web, focus = true) { editing = false }
                else AddressLabel(web) { editing = true }
            }
            if (page != null && !editing) IconAction(Icons.RotateCw, t("Sayfayı yenile", "Reload"), onClick = web::reload)
            else Spacer(Modifier.padding(end = 12.dp))
        }
        if (page == null) StartPage(app)
        else {
            LanguageStrip(app)
            Box(Modifier.fillMaxWidth().height(2.dp).background(c.line)) {
                if (web.progress < 1f) Box(Modifier.fillMaxHeight().fillMaxWidth(web.progress.coerceIn(0.04f, 1f)).background(c.honey))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (web.failed) LoadError(web) else app.platform.PageHost(page, Modifier.fillMaxSize())
            }
            Divider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.ChevronLeft, t("Önceki sayfa", "Previous page"), if (web.canBack) c.text else c.line) { web.back() }
                IconAction(Icons.ChevronRight, t("Sonraki sayfa", "Next page"), if (web.canForward) c.text else c.line) { if (web.canForward) web.forward() }
                Segmented(
                    listOf(true to t("Çeviri", "Translation"), false to t("Özgün", "Original")), web.translated,
                    Modifier.weight(1f).padding(horizontal = 6.dp),
                ) { web.show(it) }
                IconAction(Icons.Share, t("Bağlantıyı paylaş", "Share the link"), if (web.isText) c.line else c.text) { if (!web.isText) app.platform.shareText(web.url) }
            }
        }
    }
}

@Composable
private fun AddressLabel(web: Browser, onClick: () -> Unit) {
    val c = Bee.colors
    val text = if (web.isText) t("Paylaşılan metin", "Shared text") else WebAddress.label(web.url)
    val hint = t("Adresi değiştir", "Change the address")
    Box(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(ButtonShape).background(c.ground).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$text. $hint" }.padding(horizontal = 14.dp),
        Alignment.Center,
    ) { Txt(text, Bee.type.body, maxLines = 1) }
}

@Composable
private fun AddressField(web: Browser, focus: Boolean, onDone: () -> Unit) {
    val c = Bee.colors
    var value by remember { mutableStateOf(TextFieldValue(web.url, TextRange(0, web.url.length))) }
    val requester = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    if (focus) LaunchedEffect(Unit) { requester.requestFocus() }
    val label = t("Adres ya da arama", "Address or search")
    fun go() {
        if (value.text.isBlank()) return
        manager.clearFocus()
        web.open(value.text)
        onDone()
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(ButtonShape).background(c.ground).padding(start = 14.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Glyph(Icons.Search, c.muted, 18.dp)
        Box(Modifier.weight(1f)) {
            if (value.text.isEmpty()) Txt(label, Bee.type.body, c.muted, maxLines = 1)
            BasicTextField(
                value, { value = it }, Modifier.fillMaxWidth().focusRequester(requester).semantics { contentDescription = label },
                textStyle = Bee.type.body.copy(color = c.text), singleLine = true, cursorBrush = SolidColor(c.honey),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go() }),
            )
        }
        if (web.page != null) IconAction(Icons.X, t("Vazgeç", "Cancel"), c.muted) { manager.clearFocus(); onDone() }
        else IconAction(Icons.ChevronRight, t("Aç", "Go"), if (value.text.isBlank()) c.line else c.text) { go() }
    }
}

/** Sayfanın dili, çevrildiği dil ve ne yapıldığı tek satırda. */
@Composable
private fun LanguageStrip(app: AppState) {
    val c = Bee.colors
    val web = app.browser
    val from = web.from?.let(Languages::name)
    val target = Languages.name(app.target)
    val pair = if (from == null) target else "$from › $target"
    val hint = t("Çevrilecek dili değiştir", "Change the target language")
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 16.dp, end = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(ButtonShape).clickable(role = Role.Button) { app.open(Screen.PickLanguage(false)) }
                .semantics { contentDescription = "$pair. $hint" }.padding(vertical = 10.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            Txt(pair, Bee.type.small.copy(fontWeight = Bee.type.row.fontWeight), maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            Glyph(Icons.ChevronDown, c.muted, 16.dp)
        }
        val note = when (web.status) {
            PageStatus.Same -> t("Zaten bu dilde", "Already in this language")
            PageStatus.Unsupported -> t("Bu motor çeviremiyor", "Not supported by this engine")
            PageStatus.Downloading -> t("İndiriliyor", "Downloading")
            else -> null
        }
        if (note != null) Txt(note, Bee.type.small, c.muted, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 1)
        when (web.status) {
            PageStatus.Needed -> StripButton(t("${from ?: target} indir", "Download ${from ?: target}"), Icons.Download, web::download)
            PageStatus.Failed -> StripButton(t("Yeniden dene", "Try again"), Icons.RotateCw, web::retry)
            else -> Box(Modifier.alpha(if (web.status == PageStatus.Downloading || web.working > 0) 1f else 0f)) { Spinner(c.muted, 16.dp) }
        }
    }
}

@Composable
private fun StripButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val c = Bee.colors
    Row(
        Modifier.heightIn(min = 44.dp).clip(ButtonShape).background(c.honey).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Glyph(icon, c.ink, 16.dp)
        Txt(text, Bee.type.small.copy(fontWeight = Bee.type.row.fontWeight), c.ink, maxLines = 1)
    }
}

@Composable
private fun StartPage(app: AppState) {
    val c = Bee.colors
    Box(Modifier.fillMaxSize().background(c.ground), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = PageWidth).fillMaxSize().verticalScroll(rememberScrollState())) {
            Txt(
                t("Sayfayı gezerken çevir", "Translate while you browse"), Bee.type.title,
                modifier = Modifier.padding(horizontal = Edge).padding(top = 28.dp, bottom = 10.dp).semantics { heading() },
            )
            Txt(
                t(
                    "Adresi yazın ya da arayın. Yazılar yerinde ${Languages.name(app.target)} diline çevrilir, kaydırdıkça devam eder.",
                    "Type an address or search. The text turns into ${Languages.name(app.target)} in place and keeps going as you scroll.",
                ),
                color = c.muted, modifier = Modifier.padding(horizontal = Edge),
            )
            Spacer(Modifier.height(22.dp))
            SettingRow(
                t("Paylaş menüsünden aç", "Open from the share menu"), icon = Icons.Share,
                detail = if (app.platform.os == Os.Ios) t("Safari ya da Chrome'da Paylaş'a, sonra WordBee'ye dokunun. İlk seferde Daha Fazla'nın içinde olabilir.", "In Safari or Chrome tap Share, then WordBee. The first time it may be under More.")
                else t("Chrome'da Paylaş'a, sonra WordBee'ye dokunun.", "In Chrome tap Share, then WordBee."),
            )
            SettingRow(
                t("Gezinme verilerini sil", "Clear browsing data"), icon = Icons.Trash2, last = true, chevron = false,
                detail = t("Çerezler ve önbellek. Sitelerde oturumunuz kapanır.", "Cookies and cache. You'll be signed out of sites."),
            ) {
                app.scope.launch { app.platform.clearWebData(); app.say(t("Gezinme verileri silindi", "Browsing data cleared")) }
            }
        }
    }
}

@Composable
private fun LoadError(web: Browser) {
    Column(Modifier.fillMaxSize().background(Bee.colors.ground).padding(Edge), Arrangement.Center, Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = PageWidth), Arrangement.spacedBy(10.dp)) {
            Txt(t("Sayfa açılmadı", "The page didn't open"), Bee.type.heading)
            Txt(t("Adresi ve internet bağlantınızı denetleyip yeniden deneyin.", "Check the address and your connection, then try again."), color = Bee.colors.muted)
            Action(t("Yeniden dene", "Try again"), Modifier.fillMaxWidth(), Tone.Honey, Icons.RotateCw, onClick = web::reload)
        }
    }
}
