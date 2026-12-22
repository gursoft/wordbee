package com.gursoft.wordbee.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.gursoft.wordbee.AppState
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.TranslationResult
import com.gursoft.wordbee.ui.Bee
import com.gursoft.wordbee.ui.IconAction
import com.gursoft.wordbee.ui.Icons
import com.gursoft.wordbee.ui.PageWidth
import com.gursoft.wordbee.ui.Segmented
import com.gursoft.wordbee.ui.Txt
import kotlinx.coroutines.launch

@Composable
fun ResultScreen(app: AppState, result: TranslationResult) {
    val c = Bee.colors
    var translated by remember { mutableStateOf(true) }
    val before = remember(result) { app.platform.decodeImage(result.original) }
    val after = remember(result) { app.platform.decodeImage(result.translated) }
    var scale by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.X, t("Kapat", "Close"), onClick = app::back)
            Txt(
                t("${Languages.name(result.source)} dilinden ${Languages.name(result.target)} diline", "${Languages.name(result.source)} to ${Languages.name(result.target)}"),
                Bee.type.small, c.muted, Modifier.weight(1f).padding(horizontal = 6.dp), maxLines = 2,
            )
            IconAction(Icons.Copy, t("Çeviriyi kopyala", "Copy translation")) {
                app.platform.copyText(result.translatedText); app.say(t("Çeviri kopyalandı", "Translation copied"))
            }
            IconAction(Icons.Share, t("Çeviriyi paylaş", "Share translation")) { app.platform.shareText(result.translatedText) }
            IconAction(Icons.ImageDown, t("Fotoğraflara kaydet", "Save to photos")) {
                app.scope.launch {
                    val ok = app.platform.saveToPhotos(if (translated) result.translated else result.original)
                    app.say(if (ok) t("Fotoğraflara kaydedildi", "Saved to photos") else t("Kaydedilemedi. Fotoğraf iznini Ayarlar'dan açın.", "Not saved. Allow photo access in Settings."))
                }
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds().pointerInput(Unit) {
                detectTransformGestures { _, move, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    val limit = Offset(size.width * (scale - 1) / 2, size.height * (scale - 1) / 2)
                    val next = pan + move
                    pan = Offset(next.x.coerceIn(-limit.x, limit.x), next.y.coerceIn(-limit.y, limit.y))
                }
            },
            Alignment.Center,
        ) {
            val image = if (translated) after else before
            if (image != null) Image(
                image, if (translated) result.translatedText else result.sourceText,
                Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = pan.x; translationY = pan.y },
                contentScale = ContentScale.Fit,
            ) else Txt(t("Görüntü artık telefonda değil. Ekranı yeniden çevirin.", "The image is no longer on the phone. Translate the screen again."), color = c.muted, modifier = Modifier.padding(32.dp))
        }
        Segmented(
            listOf(true to t("Çeviri", "Translation"), false to t("Özgün", "Original")), translated,
            Modifier.widthIn(max = PageWidth).fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
        ) { translated = it }
    }
}
