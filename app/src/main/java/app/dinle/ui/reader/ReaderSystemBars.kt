package app.dinle.ui.reader

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Hides the status and navigation bars while [hidden] (fullscreen Read or Sync) and the reader is on screen. They are
 * given back in Listen, at ON_STOP and when the reader leaves composition; an edge swipe shows them for a moment.
 */
@Composable
internal fun ReaderSystemBars(hidden: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hold = remember(window, view) {
        val controller = WindowCompat.getInsetsController(window, view)
        val usual = controller.systemBarsBehavior
        SystemBarsHold(
            hide = {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            },
            show = {
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = usual
            },
        )
    }
    SideEffect { hold.want(hidden) }
    DisposableEffect(hold, lifecycleOwner) {
        // Registering replays ON_START when the screen is already started.
        val observer = LifecycleEventObserver { _, event -> hold.onEvent(event) }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            hold.release()
        }
    }
    // A sheet or dialog is a window with bars of its own, and before API 30 closing it can leave them up.
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(hold, focused) { if (focused) hold.reassert() }
}

/** When to hide and when to give back. [show] runs only after a [hide], so a reader never in fullscreen touches no bar. */
internal class SystemBarsHold(private val hide: () -> Unit, private val show: () -> Unit) {
    private var wanted = false
    private var started = false
    private var hidden = false

    fun want(hidden: Boolean) {
        wanted = hidden
        settle()
    }

    fun onEvent(event: Lifecycle.Event) {
        when (event) {
            Lifecycle.Event.ON_START -> started = true
            Lifecycle.Event.ON_STOP -> started = false
            else -> return
        }
        settle()
    }

    fun reassert() {
        if (hidden) hide()
    }

    fun release() {
        wanted = false
        settle()
    }

    private fun settle() {
        val target = wanted && started
        if (target == hidden) return
        hidden = target
        if (target) hide() else show()
    }
}
