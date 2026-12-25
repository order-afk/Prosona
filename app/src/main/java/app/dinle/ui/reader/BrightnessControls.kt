package app.dinle.ui.reader

import app.dinle.data.Settings
import app.dinle.ui.theme.Palette
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * v1.4 spec §5: the decisions behind the brightness strip and the window effect, kept pure so the floor, the slots
 * and the lifecycle rule are JVM-tested. [ReaderBrightness] owns the value rules; this file owns what the UI shows.
 */
object BrightnessControls {
    /**
     * The value the slider shows: while auto is on the phone's own level [system], which is what the screen has, else
     * the slot. Without a reading from the phone the slot stands in.
     */
    fun shownValue(settings: Settings, palette: Palette, system: Float?): Float =
        system.takeIf { settings.brightnessAuto } ?: sliderValue(settings, palette)

    /** The manual level stored in the slot of the palette in force; kept while auto is on. */
    fun sliderValue(settings: Settings, palette: Palette): Float = if (ReaderBrightness.isLight(palette)) {
        ReaderBrightness.clamp(settings.lightBrightness, Settings.DEFAULT_LIGHT_BRIGHTNESS)
    } else {
        ReaderBrightness.clamp(settings.darkBrightness, Settings.DEFAULT_DARK_BRIGHTNESS)
    }

    /**
     * The window's `screenBrightness`: [ReaderBrightness.AUTO] whenever the screen is not started (the reader is in
     * the background), else [held], the level a slider touch is setting ahead of the settings, else the setting's
     * value. A stopped reader never holds the panel at its own level.
     */
    fun windowTarget(started: Boolean, settings: Settings, palette: Palette, held: Float? = null): Float = if (!started) {
        ReaderBrightness.AUTO
    } else {
        held ?: ReaderBrightness.windowValue(settings.brightnessAuto, palette, settings.lightBrightness, settings.darkBrightness)
    }

    /** True once [settings] hold the [held] level of a slider touch: auto off and that value in [palette]'s slot. */
    fun landed(held: Float?, settings: Settings, palette: Palette): Boolean =
        held != null && !settings.brightnessAuto && sliderValue(settings, palette) == held

    /** The `(A)` toggle: only the flag flips; both slots keep their values for when auto goes off again. */
    fun withAutoToggled(settings: Settings): Settings = settings.copy(brightnessAuto = !settings.brightnessAuto)

    /** The slider's spoken value, 1..100: where the thumb stands (the floor reads as 1 %, never 0 %). */
    fun percent(value: Float): Int = (fractionOf(value) * 100).roundToInt().coerceIn(1, 100)

    /** v1.5.1 §2.2: the single-canvas slider's sizes, in dp: a 2 dp track and a plain round thumb in a 48 dp box. */
    const val SLIDER_TOUCH_HEIGHT_DP: Float = 48f
    const val SLIDER_TRACK_DP: Float = 2f
    const val SLIDER_THUMB_DP: Float = 20f

    /**
     * The window level (floor..1) as the thumb's share of the track. `screenBrightness` is linear light, which the eye
     * is not: spread evenly, everything the phone's own slider does below its middle sat in the first 8 % of this one.
     * So the track follows the curve of Android's slider (Hybrid Log Gamma, SettingsLib's BrightnessUtils).
     */
    fun fractionOf(value: Float): Float {
        val light = 12f * (ReaderBrightness.clamp(value) - ReaderBrightness.MIN) / (ReaderBrightness.MAX - ReaderBrightness.MIN)
        val f = if (light <= 1f) HLG_R * sqrt(light) else HLG_A * ln(light - HLG_B) + HLG_C
        return f.coerceIn(0f, 1f)
    }

    /** The inverse of [fractionOf]: a touch can never go below the floor, so the panel never goes fully dark. */
    fun valueAt(fraction: Float): Float {
        val f = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)
        val light = if (f <= HLG_R) (f / HLG_R) * (f / HLG_R) else exp((f - HLG_C) / HLG_A) + HLG_B
        return ReaderBrightness.clamp(ReaderBrightness.MIN + light / 12f * (ReaderBrightness.MAX - ReaderBrightness.MIN))
    }

    private const val HLG_R: Float = 0.5f
    private const val HLG_A: Float = 0.17883277f
    private const val HLG_B: Float = 0.28466892f
    private const val HLG_C: Float = 0.55991073f

    /**
     * v1.5.1 §2.4: what a slider touch (its first frame while auto is on, and its release), a TalkBack adjustment or
     * an arrow key stores: auto off and [value] in the slot of the palette in force. The other slot is kept.
     */
    fun onSliderTouch(settings: Settings, palette: Palette, value: Float): Settings =
        ReaderBrightness.withManual(settings, palette, value)
}
