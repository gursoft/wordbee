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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gursoft.wordbee.AppConfig
import com.gursoft.wordbee.AppState
import com.gursoft.wordbee.Screen
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.data.legalTexts
import com.gursoft.wordbee.i18n.Lang
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.Attachment
import com.gursoft.wordbee.platform.Os
import com.gursoft.wordbee.ui.Action
import com.gursoft.wordbee.ui.Bee
import com.gursoft.wordbee.ui.Choice
import com.gursoft.wordbee.ui.Edge
import com.gursoft.wordbee.ui.GroupTitle
import com.gursoft.wordbee.ui.IconAction
import com.gursoft.wordbee.ui.Icons
import com.gursoft.wordbee.ui.Page
import com.gursoft.wordbee.ui.PageWidth
import com.gursoft.wordbee.ui.Segmented
import com.gursoft.wordbee.ui.SettingRow
import com.gursoft.wordbee.ui.Tone
import com.gursoft.wordbee.ui.Txt
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(app: AppState) {
    val c = Bee.colors
    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = PageWidth).fillMaxSize().verticalScroll(rememberScrollState())) {
            Txt(t("Ayarlar", "Settings"), Bee.type.title, modifier = Modifier.padding(horizontal = Edge).padding(top = 22.dp, bottom = 14.dp).semantics { heading() })
            Txt(t("Görünüm", "Appearance"), Bee.type.small, c.muted, Modifier.padding(horizontal = Edge).padding(bottom = 6.dp))
            Segmented(
                listOf("" to t("Telefon gibi", "Match phone"), "light" to t("Açık", "Light"), "dark" to t("Koyu", "Dark")),
                app.theme, Modifier.fillMaxWidth().padding(horizontal = Edge).padding(bottom = 12.dp),
            ) { app.chooseTheme(it) }
            SettingRow(
                t("Uygulama dili", "App language"), icon = Icons.Globe,
                value = if (app.uiLanguage.isEmpty()) t("Telefonun dili", "Phone language") else Languages[app.uiLanguage]?.endonym,
            ) { app.open(Screen.UiLanguage) }
            SettingRow(t("Yüklü diller", "Downloaded languages"), icon = Icons.Download) { app.open(Screen.Downloads) }
            SettingRow(t("İzinler", "Permissions"), icon = Icons.Shield, detail = t("Telefonun WordBee ayarlarını açar", "Opens WordBee in your phone's settings"), last = true) { app.platform.openAppSettings() }

            GroupTitle(t("Yardım", "Help"))
            SettingRow(t("Nasıl çalıştığını izle", "See how it works"), icon = Icons.Play) { app.open(Screen.Demo) }
            SettingRow(t("Kurulumu yeniden göster", "Show setup again"), icon = Icons.BookOpen) { app.restartOnboarding() }
            SettingRow(t("Bize ulaşın", "Contact us"), icon = Icons.Mail, last = true) { app.open(Screen.Contact) }

            GroupTitle(t("Hakkında", "About"))
            SettingRow(t("WordBee'yi paylaş", "Share WordBee"), icon = Icons.Share) {
                val store = if (app.platform.os == Os.Ios) AppConfig.APP_STORE_URL else AppConfig.PLAY_STORE_URL
                app.platform.shareText(t("Ekrandaki yazıyı olduğu yerde çeviren uygulama: WordBee", "WordBee translates the text on your screen, right where it is:") + " " + store.ifEmpty { AppConfig.WEBSITE })
            }
            SettingRow(t("Yasal bilgiler", "Legal"), icon = Icons.FileText, last = true) { app.open(Screen.Legal) }
            Txt("WordBee ${app.platform.version}", Bee.type.small, c.muted, Modifier.padding(horizontal = Edge, vertical = 22.dp))
        }
    }
}

@Composable
fun UiLanguageScreen(app: AppState) = Page(t("Uygulama dili", "App language"), app::back) {
    Choice(t("Telefonun dili", "Phone language"), t("Türkçe değilse İngilizce açılır", "English unless your phone is in Turkish"), app.uiLanguage.isEmpty()) { app.chooseUiLanguage("") }
    Lang.supported.forEachIndexed { i, code ->
        val l = Languages[code] ?: return@forEachIndexed
        Choice(l.endonym, l.name.takeIf { it != l.endonym }, app.uiLanguage == code, i == Lang.supported.lastIndex) { app.chooseUiLanguage(code) }
    }
}

@Composable
fun DownloadsScreen(app: AppState) {
    val c = Bee.colors
    var google by remember { mutableStateOf<List<String>?>(null) }
    var apple by remember { mutableStateOf<List<String>>(emptyList()) }
    var version by remember { mutableStateOf(0) }
    LaunchedEffect(version) {
        google = app.platform.installed("google").sortedBy { Languages.name(it) }
        if ("apple" in app.platform.engines) apple = app.platform.installed("apple").sortedBy { Languages.name(it) }
    }
    Page(t("Yüklü diller", "Downloaded languages"), app::back) {
        if ("apple" in app.platform.engines) Txt("Google", Bee.type.heading, modifier = Modifier.padding(horizontal = Edge, vertical = 6.dp))
        val list = google
        if (list == null) Txt(t("Denetleniyor", "Checking"), color = c.muted, modifier = Modifier.padding(horizontal = Edge, vertical = 10.dp))
        else {
            list.forEachIndexed { i, code ->
                SettingRow(
                    Languages.name(code), last = i == list.lastIndex, chevron = false,
                    detail = if (code == "en") t("Çeviri motorunun parçası, silinemez", "Part of the engine, can't be deleted") else null,
                    end = {
                        if (code != "en") IconAction(Icons.Trash2, t("${Languages.name(code)} dilini sil", "Delete ${Languages.name(code)}"), c.muted) {
                            app.scope.launch {
                                val ok = app.platform.deleteModel(code)
                                app.say(if (ok) t("${Languages.name(code)} silindi", "${Languages.name(code)} deleted") else t("Silinemedi, yeniden deneyin", "Couldn't delete it, try again"))
                                version++
                                app.refreshPair()
                            }
                        }
                    },
                )
            }
            Txt(
                t("Her dil yaklaşık 30 MB. Yeni dil eklemek için Çevir sekmesinde dili seçip indirin.", "Each language is about 30 MB. To add one, pick it in the Translate tab and download it."),
                Bee.type.small, c.muted, Modifier.padding(horizontal = Edge, vertical = 14.dp),
            )
        }
        if ("apple" in app.platform.engines) {
            GroupTitle("Apple")
            apple.forEachIndexed { i, code -> SettingRow(Languages.name(code), last = i == apple.lastIndex) }
            Txt(
                (if (apple.isEmpty()) t("Yüklü Apple dili yok. ", "No Apple languages yet. ") else "") +
                    t("Apple dillerini iPhone yönetir: Ayarlar > Uygulamalar > Çeviri > Diller.", "Your iPhone manages Apple languages: Settings > Apps > Translate > Languages."),
                Bee.type.small, c.muted, Modifier.padding(horizontal = Edge, vertical = 14.dp),
            )
        }
    }
}

private const val MAX_FILES = 3
private const val MAX_BYTES = 15L * 1024 * 1024

@Composable
fun ContactScreen(app: AppState) {
    val c = Bee.colors
    val topics = listOf(
        t("Çeviri yanlış ya da eksik", "Wrong or missing translation"), t("Kurulumda takıldım", "Stuck in setup"),
        t("Uygulama hata veriyor", "Something is broken"), t("Öneri", "Suggestion"), t("Diğer", "Something else"),
    )
    var topic by remember { mutableStateOf(-1) }
    var text by remember { mutableStateOf("") }
    val files = remember { mutableStateListOf<Attachment>() }
    val ready = topic >= 0 && text.isNotBlank()
    Page(t("Bize ulaşın", "Contact us"), app::back, bottom = {
        Action(t("E-postayı hazırla", "Prepare the email"), Modifier.fillMaxWidth(), icon = Icons.Mail, enabled = ready) {
            app.scope.launch {
                val info = "\n\n—\nWordBee ${app.platform.version}, ${app.platform.os.name}, ${app.source} > ${app.target}, ${app.engine}"
                val ok = app.platform.composeMail(AppConfig.SUPPORT_EMAIL, "WordBee: ${topics[topic]}", text.trim() + info, files.toList())
                if (!ok) app.say(t("Posta uygulaması bulunamadı. ${AppConfig.SUPPORT_EMAIL} adresine yazabilirsiniz.", "No mail app found. You can write to ${AppConfig.SUPPORT_EMAIL}."))
            }
        }
        Txt(
            if (ready) t("Göndermeden önce posta uygulamasında gözden geçirirsiniz.", "You can review it in your mail app before sending.")
            else t("Devam etmek için konu seçip mesajınızı yazın.", "Choose a topic and write your message to continue."),
            Bee.type.small, c.muted,
        )
    }) {
        Txt(t("Konu", "Topic"), Bee.type.heading, modifier = Modifier.padding(horizontal = Edge, vertical = 4.dp))
        topics.forEachIndexed { i, s -> Choice(s, null, topic == i, i == topics.lastIndex) { topic = i } }
        GroupTitle(t("Mesajınız", "Your message"))
        Box(
            Modifier.padding(horizontal = Edge, vertical = 6.dp).fillMaxWidth().heightIn(min = 150.dp).clip(RoundedCornerShape(16.dp)).background(c.surface).padding(16.dp).imePadding(),
        ) {
            if (text.isEmpty()) Txt(t("Ne oldu, ne bekliyordunuz? Hangi uygulamada olduğunu yazarsanız daha hızlı çözeriz.", "What happened, and what did you expect? Naming the app you were in helps us fix it faster."), color = c.muted)
            BasicTextField(
                text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 118.dp).semantics { contentDescription = t("Mesajınız", "Your message") },
                textStyle = Bee.type.body.copy(color = c.text), cursorBrush = SolidColor(c.honey),
            )
        }
        GroupTitle(t("Ekran görüntüsü", "Screenshots"))
        files.forEachIndexed { i, f ->
            SettingRow(f.name, icon = Icons.Image, detail = sizeText(f.size), chevron = false, last = i == files.lastIndex, end = {
                IconAction(Icons.X, t("${f.name} dosyasını çıkar", "Remove ${f.name}"), c.muted) { files.remove(f) }
            })
        }
        if (files.size < MAX_FILES) Action(
            t("Görüntü ya da video ekle", "Add an image or video"), Modifier.padding(horizontal = Edge, vertical = 8.dp).fillMaxWidth(), Tone.Plain, Icons.Paperclip,
        ) {
            app.scope.launch {
                for (a in app.platform.pickAttachments(MAX_FILES - files.size)) {
                    if (files.size >= MAX_FILES) break
                    if (files.sumOf { it.size } + a.size > MAX_BYTES) { app.say(t("${a.name} eklenmedi, toplam 15 MB'ı geçiyor", "${a.name} wasn't added, the total would pass 15 MB")); continue }
                    files += a
                }
            }
        }
        Txt(t("En fazla 3 dosya, toplam 15 MB. Fotoğraflar küçültülerek eklenir.", "Up to 3 files, 15 MB in total. Photos are made smaller when added."), Bee.type.small, c.muted, Modifier.padding(horizontal = Edge, vertical = 4.dp))
        Spacer(Modifier.height(8.dp))
    }
}

private fun sizeText(bytes: Long): String =
    if (bytes >= 1024 * 1024) "${(bytes * 10 / (1024 * 1024)).let { "${it / 10}${t(",", ".")}${it % 10}" }} MB" else "${maxOf(1, bytes / 1024)} KB"

@Composable
fun LegalScreen(app: AppState) = Page(t("Yasal bilgiler", "Legal"), app::back) {
    val list = legalTexts()
    list.forEachIndexed { i, l -> SettingRow(l.title, last = i == list.lastIndex) { app.open(Screen.LegalText(l.id)) } }
}

@Composable
fun LegalTextScreen(app: AppState, id: String) {
    val l = legalTexts().first { it.id == id }
    Page(l.title, app::back) {
        Column(Modifier.padding(horizontal = Edge), Arrangement.spacedBy(20.dp)) {
            for ((head, body) in l.parts) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Txt(head, Bee.type.row)
                Txt(body, color = Bee.colors.muted)
            }
        }
    }
}
