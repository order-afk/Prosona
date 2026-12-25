package app.dinle.ui.reader

import app.dinle.data.Settings
import app.dinle.ui.theme.Palette

/**
 * v1.4 spec §5–§6: the reader window's brightness, as pure functions. Kept free of android imports so the floor and
 * the slot rules are JVM-tested; the window code writes [windowValue] to `LayoutParams.screenBrightness`.
 */
object ReaderBrightness {
    /** Never 0: some AMOLED panels switch fully off at 0 and the slider would be impossible to find again. */
    const val MIN: Float = 0.01f
    const val MAX: Float = 1.0f

    /** Equals `WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE`: the window follows the system setting. */
    const val AUTO: Float = -1f

    /** [value] within MIN..MAX; NaN (a corrupt store) becomes [default], itself kept in range. */
    fun clamp(value: Float, default: Float = MAX): Float {
        val v = if (value.isNaN()) default else value
        return if (v.isNaN()) MAX else v.coerceIn(MIN, MAX)
    }

    /** The top of the phone's own brightness setting, which starts at 1. */
    const val SYSTEM_MAX: Int = 255

    /** The phone's brightness setting [raw], on a 1..[max] scale, as a window level: both are linear light. Null when unset. */
    fun ofSystem(raw: Int, max: Int): Float? =
        if (raw < 0) null else clamp((raw - 1f) / (max.coerceAtLeast(SYSTEM_MAX) - 1f))

    /** Paper and Sepia share the light slot; Night and Black the dark one. */
    fun isLight(palette: Palette): Boolean = palette.isLight

    /** The window's `screenBrightness`: [AUTO] when auto, else the palette's slot, clamped. */
    fun windowValue(auto: Boolean, palette: Palette, light: Float, dark: Float): Float = when {
        auto -> AUTO
        isLight(palette) -> clamp(light, Settings.DEFAULT_LIGHT_BRIGHTNESS)
        else -> clamp(dark, Settings.DEFAULT_DARK_BRIGHTNESS)
    }

    /** A slider touch: auto goes off and [value] is stored in the slot of the palette in force. */
    fun withManual(settings: Settings, palette: Palette, value: Float): Settings = if (isLight(palette)) {
        settings.copy(brightnessAuto = false, lightBrightness = clamp(value, settings.lightBrightness))
    } else {
        settings.copy(brightnessAuto = false, darkBrightness = clamp(value, settings.darkBrightness))
    }
}
