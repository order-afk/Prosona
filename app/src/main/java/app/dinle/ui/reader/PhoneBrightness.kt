package app.dinle.ui.reader

import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * Borrows the screen's brightness from the phone and hands it back as it was.
 *
 * A window's level should end with the window. HyperOS 4 (Android 17) writes it into the phone's own setting too, so
 * after a manual level "follow the phone" would follow that same level, in the reader and in every other app. The way
 * back uses the same path: the window holds the level the phone had before, the phone stores it, and only then does the
 * window let go. No permission is needed.
 *
 * Whether a phone does this is learnt from its setting ([onSettingChanged]), never from its brand. On a phone that
 * keeps the two apart, [release] lets go at once and nothing else here runs.
 */
internal class PhoneBrightness(
    /** The phone's own setting as a window level, or null when it does not say. */
    private val setting: () -> Float?,
    private val window: () -> Float,
    private val setWindow: (Float) -> Unit,
) {
    /** The phone's level from before the reader set its own. */
    private var own: Float? = setting()

    /** The last level the reader set, or null before the first. */
    private var ours: Float? = null
    private var borrowed: Boolean = false
    private var leaks: Boolean = false

    /** Puts [level] on the window at once; [ReaderBrightness.AUTO] lets go without handing anything back. */
    fun show(level: Float) {
        if (level == ReaderBrightness.AUTO) {
            borrowed = false
        } else {
            if (!borrowed) {
                borrowed = true
                // Still our own level from last time (the app was closed before the phone took its level back): not the phone's.
                val now = setting()
                if (!(leaks && near(now, ours))) own = now
            }
            ours = level
        }
        setWindow(level)
    }

    /** The phone's setting moved: its own doing while it has the screen, a leak when it moves to our level. */
    fun onSettingChanged() {
        val now = setting() ?: return
        if (!borrowed) own = now else if (near(now, ours) && !near(now, own)) leaks = true
    }

    /** Lets the window follow the phone again, once the phone has its own level back. */
    suspend fun release() {
        val level = own
        if (borrowed && leaks && level != null) {
            setWindow(level)
            var waited = 0L
            while (waited < HAND_BACK_MIN_MS || (waited < HAND_BACK_MAX_MS && !near(setting(), level))) {
                delay(HAND_BACK_STEP_MS)
                waited += HAND_BACK_STEP_MS
            }
            // The reader was opened again meanwhile and has set its level.
            if (window() != level) return
        }
        show(ReaderBrightness.AUTO)
    }

    /** The app is about to leave the screen: the last moment its window still counts. */
    fun handBackBeforeLeaving() {
        val level = own
        if (borrowed && leaks && level != null) setWindow(level)
    }

    /** Compared as the slider shows them: the setting has 255 steps, and a phone may round or cap what it stores. */
    private fun near(a: Float?, b: Float?): Boolean =
        a != null && b != null && abs(BrightnessControls.fractionOf(a) - BrightnessControls.fractionOf(b)) <= SAME

    private companion object {
        const val SAME: Float = 0.04f
        const val HAND_BACK_STEP_MS: Long = 50
        const val HAND_BACK_MIN_MS: Long = 300
        const val HAND_BACK_MAX_MS: Long = 1_000
    }
}
