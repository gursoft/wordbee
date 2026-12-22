package com.gursoft.wordbee

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.gursoft.wordbee.data.Languages
import com.gursoft.wordbee.i18n.t
import com.gursoft.wordbee.platform.TranslationResult
import kotlinx.coroutines.launch
import kotlin.math.hypot

/** Diğer uygulamaların üstündeki her şey: arı, kapatma hedefi ve sonuç. */
class BubbleOverlay(private val service: Service, private val onTap: () -> Unit, private val onDismiss: () -> Unit) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val prefs = service.getSharedPreferences(AndroidPlatform.PREFS, 0)
    private val density = service.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private val ink = 0xFF1C2127.toInt()
    private val honey = 0xFFEBA115.toInt()

    private val bubbleSize = dp(58)
    private var bubble: ImageView? = null
    private var bubbleParams = params(bubbleSize, bubbleSize, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_NO_LIMITS)
    private var trash: ImageView? = null
    private var result: View? = null
    private var flutter: ValueAnimator? = null
    private var snap: ValueAnimator? = null

    private fun params(w: Int, h: Int, flags: Int) = LayoutParams(w, h, LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 30) { layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; fitInsetsTypes = 0 }
        else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    private fun screen(): Point =
        if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds.let { Point(it.width(), it.height()) }
        else Point().also { @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(it) }

    private fun round(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); if (stroke != null) setStroke(dp(2), stroke)
    }

    /* ---- arı ---- */

    fun showBubble() {
        bubble?.let { it.visibility = View.VISIBLE; return }
        val s = screen()
        bubbleParams.x = if (prefs.getBoolean("bubble_left", false)) dp(8) else s.x - bubbleSize - dp(8)
        bubbleParams.y = (prefs.getFloat("bubble_y", 0.62f) * s.y).toInt()
        val v = ImageView(service).apply {
            setImageResource(R.drawable.bee_mark)
            background = round(Color.WHITE, 29, ink)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            elevation = dp(6).toFloat()
            contentDescription = t("Ekranı çevir", "Translate the screen")
            setOnClickListener { onTap() }
        }
        attachDrag(v)
        wm.addView(v, bubbleParams)
        bubble = v
    }

    fun hideBubble() { bubble?.visibility = View.INVISIBLE }

    /** Çeviri sürerken arı kanat çırpar gibi salınır. */
    fun setWorking(on: Boolean) {
        flutter?.cancel(); flutter = null
        val b = bubble ?: return
        b.rotation = 0f
        if (on) flutter = ObjectAnimator.ofFloat(b, View.ROTATION, -14f, 14f).apply {
            duration = 130; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator(); start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(v: View) {
        val slop = ViewConfiguration.get(service).scaledTouchSlop
        var startX = 0; var startY = 0; var downX = 0f; var downY = 0f; var moved = false; var over = false
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snap?.cancel()
                    startX = bubbleParams.x; startY = bubbleParams.y; downX = e.rawX; downY = e.rawY; moved = false; over = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!moved && hypot(dx, dy) > slop) { moved = true; showTrash() }
                    if (moved) {
                        val s = screen()
                        bubbleParams.x = (startX + dx).toInt().coerceIn(0, s.x - bubbleSize)
                        bubbleParams.y = (startY + dy).toInt().coerceIn(statusBarHeight(service), s.y - bubbleSize - dp(16))
                        wm.updateViewLayout(v, bubbleParams)
                        val cx = bubbleParams.x + bubbleSize / 2f; val cy = bubbleParams.y + bubbleSize / 2f
                        val near = hypot(cx - s.x / 2f, cy - (s.y - dp(96))) < dp(74)
                        if (near != over) {
                            over = near
                            trash?.animate()?.scaleX(if (near) 1.25f else 1f)?.scaleY(if (near) 1.25f else 1f)?.setDuration(120)?.start()
                            if (near) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    hideTrash()
                    if (!moved) v.performClick() else if (over) onDismiss() else settle(v)
                }
                MotionEvent.ACTION_CANCEL -> { hideTrash(); if (moved) settle(v) }
            }
            true
        }
    }

    /** Arı en yakın kenara konar, yeri hatırlanır. */
    private fun settle(v: View) {
        val s = screen()
        val left = bubbleParams.x + bubbleSize / 2 < s.x / 2
        prefs.edit().putBoolean("bubble_left", left).putFloat("bubble_y", bubbleParams.y.toFloat() / s.y).apply()
        snap = ValueAnimator.ofInt(bubbleParams.x, if (left) dp(8) else s.x - bubbleSize - dp(8)).apply {
            duration = 180
            addUpdateListener { a -> bubbleParams.x = a.animatedValue as Int; if (v.isAttachedToWindow) wm.updateViewLayout(v, bubbleParams) }
            start()
        }
    }

    private fun showTrash() {
        if (trash != null) return
        val s = screen(); val size = dp(60)
        val v = ImageView(service).apply {
            setImageResource(R.drawable.ic_close); background = round(ink, 30); setPadding(dp(16), dp(16), dp(16), dp(16))
            contentDescription = t("Kapatmak için buraya bırakın", "Drop here to turn off")
        }
        // Büyüyünce kırpılmasın diye pencere simgeden geniş
        val box = dp(90)
        val holder = FrameLayout(service).apply { addView(v, FrameLayout.LayoutParams(size, size, Gravity.CENTER)) }
        val p = params(box, box, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_LAYOUT_NO_LIMITS).apply {
            x = (s.x - box) / 2; y = s.y - dp(96) - box / 2
        }
        wm.addView(holder, p)
        trash = v
    }

    private fun hideTrash() { (trash?.parent as? View)?.let { wm.removeViewImmediate(it) }; trash = null }

    fun onScreenChanged() {
        closeResult()
        val v = bubble ?: return
        val s = screen()
        bubbleParams.y = bubbleParams.y.coerceIn(statusBarHeight(service), s.y - bubbleSize - dp(16))
        settle(v)
        wm.updateViewLayout(v, bubbleParams)
    }

    /* ---- sonuç ---- */

    private inner class Root : FrameLayout(service) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) { if (event.action == KeyEvent.ACTION_UP) closeResult(); return true }
            return super.dispatchKeyEvent(event)
        }
    }

    fun showResult(before: Bitmap, after: Bitmap, info: TranslationResult, full: Boolean) {
        closeResult()
        hideBubble()
        val s = screen()
        val root = Root()
        val picture = ImageView(service).apply { setImageBitmap(after); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_XY; contentDescription = info.translatedText }

        val toggle = TextView(service).apply {
            text = t("Özgün", "Original"); setTextColor(ink); textSize = 15f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); gravity = Gravity.CENTER
            background = RippleDrawable(ColorStateList.valueOf(0x33000000), round(honey, 16), null)
        }
        var translated = true
        toggle.setOnClickListener {
            translated = !translated
            picture.setImageBitmap(if (translated) after else before)
            picture.contentDescription = if (translated) info.translatedText else info.sourceText
            toggle.text = if (translated) t("Özgün", "Original") else t("Çeviri", "Translation")
        }
        val bar = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = round(ink, 22); setPadding(dp(7), dp(7), dp(7), dp(7)); elevation = dp(8).toFloat()
            addView(toggle, LinearLayout.LayoutParams(0, dp(48), 1f))
            addView(button(R.drawable.ic_copy, t("Çeviriyi kopyala", "Copy translation")) {
                AppGraph.get(service).first.copyText(info.translatedText); toast(t("Çeviri kopyalandı", "Translation copied"))
            })
            addView(button(R.drawable.ic_save, t("Fotoğraflara kaydet", "Save to photos")) {
                val (platform, app) = AppGraph.get(service)
                app.scope.launch {
                    val ok = platform.saveToPhotos(if (translated) info.translated else info.original)
                    toast(if (ok) t("Fotoğraflara kaydedildi", "Saved to photos") else t("Kaydedilemedi", "Couldn't save it"))
                }
            })
            addView(button(R.drawable.ic_share, t("Çeviriyi paylaş", "Share translation")) {
                closeResult()
                service.startActivity(
                    Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, info.translatedText), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            })
            addView(button(R.drawable.ic_close, t("Kapat", "Close")) { closeResult() })
        }

        if (full) {
            root.setBackgroundColor(Color.BLACK)
            root.addView(picture, FrameLayout.LayoutParams(s.x, s.y))
            val width = minOf(s.x - dp(32), dp(420))
            root.addView(bar, FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(44) })
        } else {
            root.setOnClickListener { closeResult() }
            val panel = LinearLayout(service).apply {
                orientation = LinearLayout.VERTICAL; background = round(Color.WHITE, 26); setPadding(dp(12), dp(12), dp(12), dp(12)); elevation = dp(14).toFloat()
                isClickable = true
            }
            panel.addView(TextView(service).apply {
                text = t("${Languages.name(info.source)} dilinden ${Languages.name(info.target)} diline", "${Languages.name(info.source)} to ${Languages.name(info.target)}")
                setTextColor(0xFF56616B.toInt()); textSize = 14f; setPadding(dp(8), dp(2), dp(8), dp(10))
            })
            val clip = FrameLayout(service).apply { background = round(Color.WHITE, 16); clipToOutline = true }
            clip.addView(ScrollView(service).apply { addView(picture, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)) })
            panel.addView(clip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            panel.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
            val width = minOf(s.x - dp(16), dp(460))
            root.addView(panel, FrameLayout.LayoutParams(width, (s.y * 0.6f).toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = statusBarHeight(service) + dp(6) })
        }
        root.alpha = 0f
        wm.addView(root, params(s.x, s.y, LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_LAYOUT_IN_SCREEN))
        root.animate().alpha(1f).setDuration(160).start()
        result = root
    }

    private fun button(icon: Int, label: String, action: () -> Unit) = ImageView(service).apply {
        setImageResource(icon); contentDescription = label; scaleType = ImageView.ScaleType.CENTER
        background = RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), null, round(Color.WHITE, 16))
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
    }

    private fun toast(text: String) = Toast.makeText(service, text, Toast.LENGTH_SHORT).show()

    private fun closeResult() {
        val r = result ?: return
        result = null
        wm.removeViewImmediate(r)
        bubble?.visibility = View.VISIBLE
    }

    fun removeAll() {
        flutter?.cancel(); snap?.cancel()
        hideTrash()
        result?.let { wm.removeViewImmediate(it) }; result = null
        bubble?.let { wm.removeViewImmediate(it) }; bubble = null
    }
}
