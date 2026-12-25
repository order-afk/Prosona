package app.dinle.ui.reader

import androidx.compose.ui.unit.dp
import app.dinle.ui.reader.paging.PagerOverlayLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the reader's overlays go. That the text never moves with them is `app.dinle.qa.FullscreenReaderTest`'s to show. */
class FullscreenLayoutTest {
    @Test
    fun aPortraitPhoneShowsEverythingAtBothFontScales() {
        // 740 dp less the top bar (64 + 24) and the Sync bars: 138 + 64 + 24 at 1.0x, 186 + 88 + 24 at 2.0x.
        for (free in listOf(740f - 88f - 226f, 740f - 88f - 298f)) {
            assertEquals(OverlayPlan(strip = true, pageRow = true, returnChip = true), overlayPlan(free, chipWanted = true))
        }
    }

    @Test
    fun whatIsShownAlwaysFitsAndLeavesAPlaceToTap() {
        for (free in 0..500) for (chip in listOf(true, false)) {
            val plan = overlayPlan(free.toFloat(), chip)
            val used = (if (plan.strip) 48 else 0) + (if (plan.pageRow) 48 else 0) + (if (plan.returnChip) 56 else 0)
            assertTrue("$free dp, $plan", used == 0 || used + OVERLAY_TAP_ROOM_DP <= free)
            assertTrue("$free dp: a chip nobody asked for", chip || !plan.returnChip)
        }
    }

    @Test
    fun inAShortWindowTheWayBackToTheAudioIsTheLastToGo() {
        assertEquals(OverlayPlan(strip = false, pageRow = false, returnChip = true), overlayPlan(110f, chipWanted = true))
        assertEquals(OverlayPlan(strip = true, pageRow = false, returnChip = false), overlayPlan(110f, chipWanted = false))
    }

    @Test
    fun theBarsStandSideBySideOnlyWhereTheStackWouldCoverThePage() {
        assertTrue(overlayBarsSideBySide(740f, 360f))
        assertFalse(overlayBarsSideBySide(360f, 740f))
        assertFalse(overlayBarsSideBySide(360f, 400f)) // split screen: too narrow for two
        assertFalse(overlayBarsSideBySide(800f, 1200f)) // tablet
    }

    @Test
    fun theChipFloatsAboveThePageRowOrAboveTheBarsWithoutOne() {
        val lift = 200.dp
        assertEquals(lift + PagerOverlayLayout.ROW_TOUCH_DP.dp + 8.dp, PageOverlay(0.dp, lift, row = true, chip = true).chipBottom)
        assertEquals(lift + 8.dp, PageOverlay(0.dp, lift, row = false, chip = true).chipBottom)
    }

    // --- follow mode's band (§3.1) ---

    @Test
    fun withTheChromeHiddenTheBandIsTheOneItAlwaysWas() {
        val band = followBand(1000f, coveredTop = 0f, coveredBottom = 0f, lineHeight = 40f)
        assertEquals(150f, band.start, 0.01f)
        assertEquals(750f, band.endInclusive, 0.01f)
    }

    @Test
    fun aSpokenLineUnderTheChromeIsOutsideTheBand() {
        val band = followBand(1000f, coveredTop = 180f, coveredBottom = 350f, lineHeight = 40f)
        assertEquals(180f, band.start, 0.01f)
        assertEquals("the whole line shows", 610f, band.endInclusive, 0.01f)
    }

    @Test
    fun withNoRoomBetweenTheBarsTheBandStaysAsItIs() {
        val band = followBand(300f, coveredTop = 140f, coveredBottom = 150f, lineHeight = 40f)
        assertEquals(45f, band.start, 0.01f)
        assertEquals(225f, band.endInclusive, 0.01f)
    }
}
