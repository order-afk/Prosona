package app.dinle.tts

import android.app.ActivityManager
import app.dinle.core.tts.PlaybackError

/** §3.4: estimate = 2.5 × the model's size; refuse if the system is low or the load would leave < 300 MB. */
class MemoryGuard(private val read: () -> Memory) {
    data class Memory(val availableBytes: Long, val low: Boolean)

    constructor(activityManager: ActivityManager) : this({
        val info = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        Memory(info.availMem, info.lowMemory)
    })

    fun check(modelBytes: Long) {
        val estimate = (modelBytes * 2.5).toLong()
        val memory = read()
        if (memory.low || memory.availableBytes - estimate < MIN_HEADROOM_BYTES) {
            throw EngineLoadException(
                PlaybackError.LOW_MEMORY,
                "not enough memory: need ~${estimate / MB} MB + ${MIN_HEADROOM_BYTES / MB} MB, available ${memory.availableBytes / MB} MB",
            )
        }
    }

    private companion object {
        const val MB = 1024L * 1024L
        const val MIN_HEADROOM_BYTES = 300L * MB
    }
}
