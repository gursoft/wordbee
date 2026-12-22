package com.gursoft.wordbee

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import com.gursoft.wordbee.i18n.t
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Arı düğmesini ekranda tutan ön plan hizmeti.
 * Ekran yalnız arıya dokunulduğunda okunur: yüzey o an bağlanır, tek kare alınıp ayrılır.
 */
class BubbleService : Service() {
    companion object {
        private const val STOP = "com.gursoft.wordbee.STOP"
        private const val CODE = "code"
        private const val DATA = "data"
        private const val CHANNEL = "bubble"

        private val state = MutableStateFlow(false)
        val running: StateFlow<Boolean> = state

        fun start(context: Context, code: Int, data: Intent) {
            context.startForegroundService(Intent(context, BubbleService::class.java).putExtra(CODE, code).putExtra(DATA, data))
        }

        fun stop(context: Context) { context.stopService(Intent(context, BubbleService::class.java)) }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private val translator by lazy { ScreenTranslator(this) }
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var overlay: BubbleOverlay? = null
    private var size = Point()
    private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopSelf(); return START_NOT_STICKY }
        applyLanguage(this)
        val data = intent?.let { IntentCompat.getParcelableExtra(it, DATA, Intent::class.java) }
        val note = notification()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(1, note)
        if (data == null) { stopSelf(); return START_NOT_STICKY }

        release()
        val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(intent.getIntExtra(CODE, 0), data)
        if (p == null) { stopSelf(); return START_NOT_STICKY }
        p.registerCallback(object : MediaProjection.Callback() {
            // Kullanıcı durum çubuğundan paylaşımı kesti ya da (Android 15) ekranı kilitledi
            override fun onStop() { if (projection === p) stopSelf() }
        }, handler)
        projection = p
        size = screenSize()
        display = p.createVirtualDisplay("WordBee", size.x, size.y, resources.displayMetrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, handler)
        overlay = BubbleOverlay(this, onTap = ::translateScreen, onDismiss = { stopSelf() }).also { it.showBubble() }
        state.value = true
        return START_NOT_STICKY
    }

    private fun translateScreen() {
        val ui = overlay ?: return
        if (busy) return
        busy = true
        scope.launch {
            try {
                ui.hideBubble()
                delay(120) // arı görüntüye girmesin
                val shot = capture()
                ui.showBubble()
                if (shot == null) { toast(AppState.errorText("failed")); return@launch }
                ui.setWorking(true)
                val out = translator.translate(shot, statusBarHeight(this@BubbleService))
                ui.setWorking(false)
                val image = out.image
                if (out.result != null && image != null) {
                    val full = getSharedPreferences(AndroidPlatform.PREFS, MODE_PRIVATE).getString(Keys.DISPLAY, "full") == "full"
                    ui.showResult(shot, image, out.result, full)
                } else toast(if (out.error == "empty") t("Ekranda okunabilen yazı yok", "No readable text on this screen") else AppState.errorText(out.error))
            } finally {
                ui.setWorking(false)
                busy = false
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private suspend fun capture(): Bitmap? {
        val d = display ?: return null
        val now = screenSize()
        if (now != size) { size = now; d.resize(now.x, now.y, resources.displayMetrics.densityDpi) }
        val reader = ImageReader.newInstance(size.x, size.y, PixelFormat.RGBA_8888, 3)
        return try {
            val ready = CompletableDeferred<Unit>()
            reader.setOnImageAvailableListener({ ready.complete(Unit) }, handler)
            d.surface = reader.surface
            withTimeoutOrNull(2500) { ready.await() } ?: return null
            delay(70)
            withContext(Dispatchers.Default) { reader.acquireLatestImage()?.use(::toBitmap) }
        } finally {
            d.surface = null
            reader.close()
        }
    }

    private fun toBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val stride = plane.rowStride / plane.pixelStride
        val wide = Bitmap.createBitmap(stride, image.height, Bitmap.Config.ARGB_8888)
        wide.copyPixelsFromBuffer(plane.buffer)
        return if (stride == image.width) wide else Bitmap.createBitmap(wide, 0, 0, image.width, image.height).also { wide.recycle() }
    }

    private fun screenSize(): Point {
        val wm = getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds.let { Point(it.width(), it.height()) }
        else Point().also { @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(it) }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.onScreenChanged()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, t("Arı düğmesi", "Bee button"), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, BubbleService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_bee)
            .setContentTitle(t("Arı düğmesi açık", "The bee button is on"))
            .setContentText(t("Çevirmek için arıya dokunun", "Tap the bee to translate"))
            .setColor(0xFFEBA115.toInt()).setOngoing(true).setContentIntent(open)
            .addAction(0, t("Kapat", "Turn off"), stop).build()
    }

    private fun release() {
        overlay?.removeAll(); overlay = null
        display?.release(); display = null
        val p = projection; projection = null
        p?.stop()
    }

    override fun onDestroy() {
        scope.cancel()
        release()
        state.value = false
        super.onDestroy()
    }
}
