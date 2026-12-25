package app.dinle.ui.reader

import app.dinle.data.Settings
import app.dinle.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.4 spec §5 and edge case 3: what the strip shows, what the window gets, and the floor that is never 0. */
class BrightnessControlsTest {
    private val manual = Settings(brightnessAuto = false, lightBrightness = 0.7f, darkBrightness = 0.2f)

    @Test
    fun sliderRangeStartsAtTheFloorNotZero() {
        assertEquals(ReaderBrightness.MIN, BrightnessControls.valueAt(0f))
        assertEquals(ReaderBrightness.MAX, BrightnessControls.valueAt(1f), 1e-4f)
        assertTrue(BrightnessControls.valueAt(0f) > 0f)
    }

    @Test
    fun sliderShowsThePaletteSlot() {
        assertEquals(0.7f, BrightnessControls.sliderValue(manual, Palette.PAPER))
        assertEquals(0.7f, BrightnessControls.sliderValue(manual, Palette.SEPIA))
        assertEquals(0.2f, BrightnessControls.sliderValue(manual, Palette.NIGHT))
        assertEquals(0.2f, BrightnessControls.sliderValue(manual, Palette.BLACK))
    }

    @Test
    fun sliderFollowsThePhoneWhileAutoIsOn() {
        val auto = manual.copy(brightnessAuto = true)
        assertEquals(0.4f, BrightnessControls.shownValue(auto, Palette.PAPER, system = 0.4f))
        assertEquals(0.4f, BrightnessControls.shownValue(auto, Palette.NIGHT, system = 0.4f))
        assertEquals(0.7f, BrightnessControls.shownValue(manual, Palette.PAPER, system = 0.4f))
    }

    @Test
    fun sliderShowsTheSlotWhenThePhoneDoesNotSay() {
        val auto = manual.copy(brightnessAuto = true)
        assertEquals(0.7f, BrightnessControls.shownValue(auto, Palette.PAPER, system = null))
        assertEquals(0.2f, BrightnessControls.shownValue(auto, Palette.NIGHT, system = null))
    }

    @Test
    fun sliderValueIsClampedAndNanFallsBack() {
        val broken = Settings(lightBrightness = Float.NaN, darkBrightness = 0f)
        assertEquals(Settings.DEFAULT_LIGHT_BRIGHTNESS, BrightnessControls.sliderValue(broken, Palette.PAPER))
        assertEquals(ReaderBrightness.MIN, BrightnessControls.sliderValue(broken, Palette.NIGHT))
    }

    @Test
    fun stoppedScreenAlwaysFollowsTheSystem() {
        Palette.entries.forEach { p ->
            assertEquals(ReaderBrightness.AUTO, BrightnessControls.windowTarget(false, manual, p))
        }
    }

    @Test
    fun startedScreenUsesTheSetting() {
        assertEquals(0.7f, BrightnessControls.windowTarget(true, manual, Palette.PAPER))
        assertEquals(0.2f, BrightnessControls.windowTarget(true, manual, Palette.BLACK))
        assertEquals(ReaderBrightness.AUTO, BrightnessControls.windowTarget(true, manual.copy(brightnessAuto = true), Palette.PAPER))
    }

    @Test
    fun switchingThemeKindSwapsTheWindowValue() {
        val light = BrightnessControls.windowTarget(true, manual, Palette.SEPIA)
        val dark = BrightnessControls.windowTarget(true, manual, Palette.NIGHT)
        assertEquals(0.7f, light)
        assertEquals(0.2f, dark)
    }

    @Test
    fun autoToggleFlipsOnlyTheFlag() {
        val off = BrightnessControls.withAutoToggled(Settings())
        assertFalse(off.brightnessAuto)
        assertEquals(Settings().copy(brightnessAuto = false), off)
        assertTrue(BrightnessControls.withAutoToggled(off).brightnessAuto)
    }

    @Test
    fun aDragToZeroStoresTheFloorAndTurnsAutoOff() {
        val dragged = ReaderBrightness.withManual(Settings(), Palette.PAPER, 0f)
        assertFalse(dragged.brightnessAuto)
        assertEquals(ReaderBrightness.MIN, dragged.lightBrightness)
        assertEquals(ReaderBrightness.MIN, BrightnessControls.windowTarget(true, dragged, Palette.PAPER))
        assertTrue(BrightnessControls.windowTarget(true, dragged, Palette.PAPER) > 0f)
    }

    @Test
    fun percentNeverReadsZero() {
        assertEquals(1, BrightnessControls.percent(0f))
        assertEquals(1, BrightnessControls.percent(ReaderBrightness.MIN))
        assertEquals(50, BrightnessControls.percent(BrightnessControls.valueAt(0.5f)))
        assertEquals(100, BrightnessControls.percent(1f))
        assertEquals(100, BrightnessControls.percent(Float.NaN))
    }

    /** Android's slider at 25 %, 50 % and 75 % gives 1/48, 1/12 and about 0.265 of full light; here the floor is added. */
    @Test
    fun trackFollowsAndroidsBrightnessCurve() {
        fun level(light: Float) = ReaderBrightness.MIN + light * (ReaderBrightness.MAX - ReaderBrightness.MIN)
        assertEquals(level(1f / 48f), BrightnessControls.valueAt(0.25f), 1e-4f)
        assertEquals(level(1f / 12f), BrightnessControls.valueAt(0.5f), 1e-4f)
        assertEquals(level(0.265f), BrightnessControls.valueAt(0.75f), 1e-3f)
        val steps = (0..100).map { BrightnessControls.valueAt(it / 100f) }
        assertTrue(steps.zipWithNext().all { (a, b) -> b > a })
    }
}
