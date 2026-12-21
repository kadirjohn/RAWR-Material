package com.rawr.camera.renderer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.rawr.camera.ui.CaptureTheme
import com.rawr.camera.ui.configurePeakDisplayMode
import com.rawr.camera.ui.pokeTouchRefreshBoost

class RendererActivity : ComponentActivity() {
    private val viewModel: RendererViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) extractIncomingDngUri(intent, contentResolver::getType)?.let(viewModel::import)
        setContent { CaptureTheme { RendererRoute(viewModel, onExit = ::finish) } }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        configurePeakDisplayMode()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        pokeTouchRefreshBoost(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingDngUri(intent, contentResolver::getType)?.let(viewModel::import)
    }

    override fun onStart() { super.onStart(); configurePeakDisplayMode(); viewModel.onVisible() }
    override fun onStop() { viewModel.onHidden(); super.onStop() }
}

/** Single incoming DNG from Open, Edit, or Share. The importer copies the granted
 * URI into app storage, so later editing does not depend on the sender's grant. */
internal fun extractIncomingDngUri(intent: Intent?, resolveType: (Uri) -> String? = { null }): Uri? {
    val uri =
        when (intent?.action) {
            Intent.ACTION_SEND -> intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> intent.data
            else -> return null
        } ?: return null
    if (uri.scheme != "content" && uri.scheme != "file") return null
    // Galleries often send a generic type (image/*) for a DNG, so ask the provider when the
    // intent's own type is not a DNG one.
    if (isDngMime(intent.type) || isDngMime(runCatching { resolveType(uri) }.getOrNull())) return uri
    return null
}

private fun isDngMime(mime: String?): Boolean =
    when (mime?.substringBefore(';')?.trim()?.lowercase(java.util.Locale.ROOT)) {
        "image/x-adobe-dng", "image/dng", "image/x-dng" -> true
        else -> false
    }
