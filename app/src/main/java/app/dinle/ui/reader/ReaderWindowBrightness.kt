package app.dinle.ui.reader

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.dinle.data.Settings
import app.dinle.ui.theme.Palette
import kotlinx.coroutines.launch

/**
 * v1.4 spec §5: applies [ReaderBrightness.windowValue] to the reader window's `screenBrightness`, and restores
 * `BRIGHTNESS_OVERRIDE_NONE` when the reader leaves composition or the lifecycle leaves the screen. No system setting
 * is written (zero permissions).
 *
 * The only writer of the window's brightness. While the slider is touched its level ([hold]) wins over the settings,
 * and it stays until the settings hold the same value: a settings write that lands late never moves the screen.
 * Every write goes through [PhoneBrightness], which gives the phone its own level back where a window's level sticks.
 */
@Composable
internal fun ReaderWindowBrightness(settings: Settings, palette: Palette, hold: ManualHold) {
    val window = LocalActivity.current?.window ?: return
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestSettings by rememberUpdatedState(settings)
    val latestPalette by rememberUpdatedState(palette)
    val resolver = LocalContext.current.contentResolver
    val phone = remember(window, resolver) {
        PhoneBrightness(resolver::systemBrightness, { window.attributes.screenBrightness }, window::applyReaderBrightness)
    }
    DisposableEffect(resolver, phone) {
        val observer = resolver.observeSystemBrightness(phone::onSettingChanged)
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    DisposableEffect(phone, lifecycleOwner) {
        val lifecycle = lifecycleOwner.lifecycle
        // Registering replays ON_START when the screen is already started, so the first value is applied here too.
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                // ON_RESUME too: a pause without a stop (a system dialog, split screen) may have handed the level back.
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME ->
                    phone.show(BrightnessControls.windowTarget(true, latestSettings, latestPalette, hold.level))
                Lifecycle.Event.ON_PAUSE -> phone.handBackBeforeLeaving()
                Lifecycle.Event.ON_STOP -> phone.show(ReaderBrightness.AUTO)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            // Back to the library (or any other screen): the window follows the system again. Not in the effect's own
            // scope, which ends here.
            lifecycleOwner.lifecycleScope.launch { phone.release() }
        }
    }

    // A level belongs to the theme it was set under; the other slot's value shows after a switch.
    LaunchedEffect(palette) { hold.drop() }
    LaunchedEffect(settings, palette, hold.touching) { hold.settle(settings, palette) }

    // A slider step, or a settings or theme change while the reader is shown: apply it at once.
    val target = BrightnessControls.windowTarget(true, settings, palette, hold.level)
    LaunchedEffect(phone, target) {
        // Read when the effect runs, not during composition: while stopped the window keeps following the system,
        // and the ON_START above applies the newest value on return.
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@LaunchedEffect
        if (target == ReaderBrightness.AUTO) phone.release() else phone.show(target)
    }
}
