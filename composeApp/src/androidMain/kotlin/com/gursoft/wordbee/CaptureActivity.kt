package com.gursoft.wordbee

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import com.gursoft.wordbee.i18n.Lang
import com.gursoft.wordbee.i18n.t
import java.util.Locale

/** Görünmez etkinlik: ekran paylaşma iznini ister, izin verilirse arı düğmesini başlatır. */
class CaptureActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLanguage(this)
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Toast.makeText(this, t("Önce arı düğmesine izin verin", "Allow the bee button first"), Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (savedInstanceState != null) return
        val manager = getSystemService(MediaProjectionManager::class.java)
        @Suppress("DEPRECATION")
        startActivityForResult(
            if (Build.VERSION.SDK_INT >= 34) manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            else manager.createScreenCaptureIntent(),
            1,
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode == RESULT_OK && data != null) BubbleService.start(this, resultCode, data)
        else Toast.makeText(this, t("Ekran paylaşma izni olmadan arı düğmesi açılamaz", "The bee button needs screen sharing to work"), Toast.LENGTH_LONG).show()
        finish()
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}

fun applyLanguage(context: android.content.Context) {
    val prefs = context.getSharedPreferences(AndroidPlatform.PREFS, android.content.Context.MODE_PRIVATE)
    Lang.apply(prefs.getString(Keys.LANGUAGE, "") ?: "", Locale.getDefault().toLanguageTag())
}
