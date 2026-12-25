package app.dinle.ui.reader

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** The phone gets its own brightness back, on phones that keep a window's level to the window and on HyperOS 4. */
class PhoneBrightnessTest {
    private val own = 0.2f

    /** [leaks]: a window level also lands in the phone's setting, as on HyperOS 4. */
    private inner class Phone(private val leaks: Boolean) {
        var setting: Float? = own
        val writes = mutableListOf<Float>()
        val brightness: PhoneBrightness = PhoneBrightness({ setting }, { writes.lastOrNull() ?: ReaderBrightness.AUTO }, ::put)

        private fun put(level: Float) {
            writes += level
            if (leaks && level != ReaderBrightness.AUTO) moveSetting(level)
        }

        fun moveSetting(level: Float) {
            setting = level
            brightness.onSettingChanged()
        }
    }

    @Test fun anOrdinaryPhoneIsLetGoAtOnce() = runTest {
        val phone = Phone(leaks = false)
        phone.brightness.show(0.01f)
        phone.brightness.show(1f)
        phone.brightness.handBackBeforeLeaving()
        phone.brightness.release()
        assertEquals(listOf(0.01f, 1f, ReaderBrightness.AUTO), phone.writes)
        assertEquals(0L, testScheduler.currentTime)
    }

    @Test fun aLeakyPhoneGetsItsOwnLevelBackBeforeItIsFollowed() = runTest {
        val phone = Phone(leaks = true)
        phone.brightness.show(0.01f)
        phone.brightness.show(1f)
        assertEquals(1f, phone.setting)
        phone.brightness.release()
        assertEquals(listOf(0.01f, 1f, own, ReaderBrightness.AUTO), phone.writes)
        assertEquals(own, phone.setting)
    }

    @Test fun leavingTheAppHandsBackAndReturningBorrowsAgain() = runTest {
        val phone = Phone(leaks = true)
        phone.brightness.show(1f)
        phone.brightness.handBackBeforeLeaving()
        assertEquals(own, phone.setting)
        phone.brightness.show(ReaderBrightness.AUTO)
        // Automatic brightness goes on while the reader is away: that is the level to give back next time.
        phone.moveSetting(0.5f)
        phone.brightness.show(1f)
        phone.brightness.release()
        assertEquals(0.5f, phone.setting)
    }

    /** The app was closed before the phone took its level back: the leftover is ours, not the phone's. */
    @Test fun ourLeftoverLevelIsNotTakenForThePhones() = runTest {
        val phone = Phone(leaks = true)
        phone.brightness.show(1f)
        phone.brightness.show(ReaderBrightness.AUTO)
        assertEquals(1f, phone.setting)
        phone.brightness.show(1f)
        phone.brightness.release()
        assertEquals(own, phone.setting)
    }

    @Test fun aNewTouchDuringTheHandBackWins() = runTest {
        val phone = Phone(leaks = true)
        phone.brightness.show(1f)
        val handBack = launch { phone.brightness.release() }
        advanceTimeBy(100)
        phone.brightness.show(0.6f)
        handBack.join()
        assertEquals(0.6f, phone.writes.last())
    }

    @Test fun aPhoneThatNeverTakesItBackIsStillLetGo() = runTest {
        val phone = Phone(leaks = false)
        phone.brightness.show(1f)
        phone.moveSetting(1f)
        phone.brightness.release()
        assertEquals(ReaderBrightness.AUTO, phone.writes.last())
        assertEquals(1_000L, testScheduler.currentTime)
    }
}
