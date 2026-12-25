package app.dinle.ui.reader

import androidx.lifecycle.Lifecycle.Event.ON_PAUSE
import androidx.lifecycle.Lifecycle.Event.ON_START
import androidx.lifecycle.Lifecycle.Event.ON_STOP
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemBarsHoldTest {
    private val calls = ArrayList<String>()
    private val hold = SystemBarsHold(hide = { calls += "hide" }, show = { calls += "show" })

    @Test
    fun aReaderNeverInFullscreenTouchesNoBar() {
        hold.want(false)
        hold.onEvent(ON_START)
        hold.reassert()
        hold.onEvent(ON_STOP)
        hold.release()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun theBarsAreGivenBackAtStopAndHiddenAgainOnReturn() {
        hold.want(true)
        assertEquals("not before the screen is started", emptyList<String>(), calls)
        hold.onEvent(ON_START)
        hold.onEvent(ON_PAUSE)
        hold.onEvent(ON_STOP)
        hold.onEvent(ON_START)
        assertEquals(listOf("hide", "show", "hide"), calls)
    }

    @Test
    fun leavingTheReaderGivesThemBackOnce() {
        hold.onEvent(ON_START)
        hold.want(true)
        hold.want(true)
        hold.release()
        hold.release()
        assertEquals(listOf("hide", "show"), calls)
    }

    @Test
    fun listenShowsThemAndSyncHidesThemAgain() {
        hold.onEvent(ON_START)
        hold.want(true)
        hold.want(false)
        hold.want(true)
        assertEquals(listOf("hide", "show", "hide"), calls)
    }

    @Test
    fun afterASheetTheyAreHiddenAgainOnlyIfTheyShouldBe() {
        hold.onEvent(ON_START)
        hold.reassert()
        hold.want(true)
        hold.reassert()
        assertEquals(listOf("hide", "hide"), calls)
    }
}
