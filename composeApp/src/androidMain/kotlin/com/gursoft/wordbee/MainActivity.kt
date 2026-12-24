package com.gursoft.wordbee

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

/** Uygulama boyunca tek durum nesnesi; etkinlik yeniden kurulsa da korunur. */
object AppGraph {
    private var holder: Pair<AndroidPlatform, AppState>? = null

    fun get(context: android.content.Context): Pair<AndroidPlatform, AppState> =
        holder ?: AndroidPlatform(context.applicationContext).let { p -> (p to AppState(p)).also { holder = it } }
}

class MainActivity : ComponentActivity() {
    private lateinit var platform: AndroidPlatform
    private lateinit var app: AppState

    private var pickOne: CompletableDeferred<Uri?>? = null
    private var pickMany: CompletableDeferred<List<Uri>>? = null
    private var permission: CompletableDeferred<Boolean>? = null

    private val oneLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { pickOne?.complete(it) }
    private val manyLauncher = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { pickMany?.complete(it) }
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { permission?.complete(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = AppGraph.get(this)
        platform = graph.first
        app = graph.second
        platform.activity = this
        val shared = savedInstanceState == null && takeShared(intent)
        setContent { App(app, splash = savedInstanceState == null && !shared) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeShared(intent)
    }

    override fun onResume() {
        super.onResume()
        platform.activity = this
        platform.refreshPermissions()
    }

    override fun onDestroy() {
        if (platform.activity === this) platform.activity = null
        super.onDestroy()
    }

    private fun takeShared(intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_SEND) return false
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        if (intent.type?.startsWith("text/") == true && !text.isNullOrBlank()) {
            intent.action = null
            app.openShared(text)
            return true
        }
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return false
        intent.action = null
        app.scope.launch { platform.importImage(uri)?.let(app::translateFile) }
        return true
    }

    suspend fun pickImage(): Uri? {
        val d = CompletableDeferred<Uri?>().also { pickOne = it }
        oneLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        return d.await()
    }

    suspend fun pickMedia(): List<Uri> {
        val d = CompletableDeferred<List<Uri>>().also { pickMany = it }
        manyLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        return d.await()
    }

    suspend fun ask(name: String): Boolean {
        val d = CompletableDeferred<Boolean>().also { permission = it }
        permissionLauncher.launch(name)
        return d.await()
    }
}
