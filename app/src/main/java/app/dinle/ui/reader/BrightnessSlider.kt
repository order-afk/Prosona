package app.dinle.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.dinle.R
import app.dinle.data.Settings
import app.dinle.ui.reader.paging.ScrubberGeometry
import app.dinle.ui.theme.LocalPalette
import app.dinle.ui.theme.Palette

/** One arrow key press moves the thumb by 5 percentage points of the track. */
private const val KEY_STEP: Float = 0.05f

/**
 * The brightness the user is setting right now, ahead of the stored settings. A slider write is asynchronous
 * (DataStore), so the write of an earlier touch can arrive while the finger is already somewhere else. The thumb, the
 * reader window and the sun's face all read [level] before the settings, so such a late value never pulls the screen
 * back. Hoisted to ReaderScreen: the window effect and the strip share one.
 */
@Stable
internal class ManualHold {
    var touching: Boolean by mutableStateOf(false)

    /** The level on the screen, or null when the stored settings are the truth. */
    var level: Float? by mutableStateOf(null)
        private set

    /** v1.5.1 §2.4: the sun keeps its manual face meanwhile. Derived, so a drag does not recompose the strip per step. */
    val held: Boolean by derivedStateOf { level != null }

    fun show(value: Float) {
        level = ReaderBrightness.clamp(value, level ?: ReaderBrightness.MAX)
    }

    /** Hands over to [settings] once they hold [level]; until then an older write is still on its way. */
    fun settle(settings: Settings, palette: Palette) {
        if (!touching && BrightnessControls.landed(level, settings, palette)) level = null
    }

    /** The stored settings count again at once: the sun was tapped or the theme changed. */
    fun drop() {
        touching = false
        level = null
    }
}

/**
 * v1.5.1 §2.2: the brightness slider: a 2 dp ember track and a plain round ember thumb drawn in one [Canvas], both on
 * the 48 dp box's centre line ([ScrubberGeometry.centreY]). The sun is the strip's leftmost button, not the thumb.
 *
 * A touch moves [hold], which the thumb and the reader window ([ReaderWindowBrightness]) both follow frame by frame.
 * Settings get a write on the first touch while auto is on (auto off and the value in the palette's slot at once,
 * §2.4) and one on release; writing per drag step would mean a file write per frame for a value only the release
 * needs. The semantics stay a slider's: description, `N %`, and TalkBack's adjust and the arrow keys move it.
 */
@Composable
internal fun BrightnessSlider(
    settings: Settings,
    onUpdate: ((Settings) -> Settings) -> Unit,
    hold: ManualHold,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val palette = LocalPalette.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // While auto is on the thumb stands where the phone's own brightness is, and moves with it.
    val system = rememberSystemBrightness(follow = settings.brightnessAuto)
    val stored by rememberUpdatedState(BrightnessControls.shownValue(settings, palette, system))
    val shown = hold.level ?: stored
    val auto by rememberUpdatedState(settings.brightnessAuto)
    val update by rememberUpdatedState(onUpdate)
    val currentPalette by rememberUpdatedState(palette)

    val commit: () -> Unit = {
        hold.level?.let { level -> update { BrightnessControls.onSliderTouch(it, currentPalette, level) } }
    }

    val description = stringResource(R.string.cd_brightness_slider)
    val percent = stringResource(R.string.percent_value, BrightnessControls.percent(shown))
    val activeTrack = colors.primary
    val inactiveTrack = colors.surfaceContainerHighest
    val thumbColor = colors.primary

    Canvas(
        modifier
            .fillMaxWidth()
            .height(BrightnessControls.SLIDER_TOUCH_HEIGHT_DP.dp)
            .pointerInput(rtl) {
                val thumbPx = BrightnessControls.SLIDER_THUMB_DP.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val width = size.width.toFloat()
                    val at = { x: Float -> BrightnessControls.valueAt(ScrubberGeometry.fractionAt(x, width, thumbPx, rtl)) }
                    hold.touching = true
                    // Like a slider, the press itself moves the thumb under the finger.
                    hold.show(at(down.position.x))
                    // §2.4: a touch while auto is on turns auto off now and stores the level, not only at release.
                    if (auto) commit()
                    drag(down.id) { change ->
                        hold.show(at(change.position.x))
                        change.consume()
                    }
                    commit()
                    hold.touching = false
                }
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val step = when (event.key) {
                    Key.DirectionRight -> if (rtl) -KEY_STEP else KEY_STEP
                    Key.DirectionLeft -> if (rtl) KEY_STEP else -KEY_STEP
                    else -> return@onKeyEvent false
                }
                hold.show(BrightnessControls.valueAt(BrightnessControls.fractionOf(hold.level ?: stored) + step))
                commit()
                true
            }
            .focusable()
            .semantics {
                contentDescription = description
                stateDescription = percent
                progressBarRangeInfo = ProgressBarRangeInfo(BrightnessControls.fractionOf(shown), 0f..1f)
                setProgress { fraction ->
                    hold.show(BrightnessControls.valueAt(fraction))
                    commit()
                    true
                }
            },
    ) {
        val y = ScrubberGeometry.centreY(size.height)
        val thumbPx = BrightnessControls.SLIDER_THUMB_DP.dp.toPx()
        val trackPx = BrightnessControls.SLIDER_TRACK_DP.dp.toPx()
        val fraction = BrightnessControls.fractionOf(shown)
        val (start, end) = ScrubberGeometry.trackSpan(size.width, thumbPx)
        drawLine(inactiveTrack, Offset(start, y), Offset(end, y), trackPx, StrokeCap.Round)
        val (from, to) = ScrubberGeometry.activeSpan(fraction, size.width, thumbPx, rtl)
        if (to > from) drawLine(activeTrack, Offset(from, y), Offset(to, y), trackPx, StrokeCap.Round)
        drawCircle(thumbColor, radius = thumbPx / 2f, center = Offset(ScrubberGeometry.thumbCentreX(fraction, size.width, thumbPx, rtl), y))
    }
}
