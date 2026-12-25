package app.dinle.ui.reader

import app.dinle.data.Settings
import app.dinle.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A slider level stays on the screen until its own settings write lands; an older write never moves it. */
class ManualHoldTest {
    private val auto = Settings(brightnessAuto = true, lightBrightness = 0.6f, darkBrightness = 0.3f)
    private val hold = ManualHold()

    private fun window(settings: Settings, palette: Palette = Palette.PAPER): Float =
        BrightnessControls.windowTarget(true, settings, palette, hold.level)

    /** What reaching the settings does on screen: the write arrives, then the hold may hand over. */
    private fun arrives(settings: Settings, palette: Palette = Palette.PAPER): Float {
        hold.settle(settings, palette)
        return window(settings, palette)
    }

    /** The bug: a drag that starts while auto is on stores its first level at once, and that write lands mid-drag. */
    @Test fun firstTouchsWriteLandingMidDragDoesNotMoveTheScreen() {
        hold.touching = true
        hold.show(0.2f)
        val firstWrite = BrightnessControls.onSliderTouch(auto, Palette.PAPER, 0.2f)
        hold.show(0.8f)
        assertEquals(0.8f, arrives(firstWrite), 0f)
        hold.touching = false
        assertEquals(0.8f, arrives(firstWrite), 0f)
        val lastWrite = BrightnessControls.onSliderTouch(firstWrite, Palette.PAPER, 0.8f)
        assertEquals(0.8f, arrives(lastWrite), 0f)
        assertNull(hold.level)
    }

    @Test fun aQuickSecondTouchIsNotPulledBackByTheFirst() {
        val manual = auto.copy(brightnessAuto = false)
        hold.show(0.2f)
        val firstWrite = BrightnessControls.onSliderTouch(manual, Palette.PAPER, 0.2f)
        hold.touching = true
        hold.show(0.8f)
        assertEquals(0.8f, arrives(firstWrite), 0f)
        assertTrue(hold.held)
    }

    @Test fun theSunGoesBackToAutoWhileAWriteIsStillOnItsWay() {
        hold.show(0.2f)
        assertEquals(SunFace.MANUAL, SunIcon.face(auto.brightnessAuto, hold.held))
        hold.drop()
        assertFalse(hold.held)
        assertEquals(ReaderBrightness.AUTO, arrives(auto), 0f)
    }

    @Test fun aLevelNeverOutlivesItsThemeOrTheScreen() {
        hold.show(0.8f)
        assertEquals(ReaderBrightness.AUTO, BrightnessControls.windowTarget(false, auto, Palette.PAPER, hold.level), 0f)
        hold.drop()
        val manual = auto.copy(brightnessAuto = false)
        assertEquals(0.3f, arrives(manual, Palette.NIGHT), 0f)
    }

    @Test fun landedNeedsAutoOffAndTheSameValueInTheSameSlot() {
        val stored = Settings(brightnessAuto = false, lightBrightness = 0.8f, darkBrightness = 0.2f)
        assertTrue(BrightnessControls.landed(0.8f, stored, Palette.SEPIA))
        assertFalse(BrightnessControls.landed(0.8f, stored, Palette.BLACK))
        assertFalse(BrightnessControls.landed(0.8f, stored.copy(brightnessAuto = true), Palette.SEPIA))
        assertFalse(BrightnessControls.landed(null, stored, Palette.SEPIA))
    }

    @Test fun neverBelowTheFloor() {
        hold.show(0f)
        assertEquals(ReaderBrightness.MIN, window(auto), 0f)
    }
}
