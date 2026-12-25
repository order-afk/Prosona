package app.dinle.ui.reader

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.res.Resources
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings.System as SystemSettings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * The phone's own brightness as a window level, live, or null while [follow] is off or when the phone does not say.
 * Automatic brightness writes the level it picked back to this setting, so the value moves with the light in the room
 * as well as with the phone's own slider. Only read, never written: no permission is needed.
 */
@Composable
internal fun rememberSystemBrightness(follow: Boolean): Float? {
    val resolver = LocalContext.current.contentResolver
    var level by remember(resolver, follow) { mutableStateOf(if (follow) resolver.systemBrightness() else null) }
    DisposableEffect(resolver, follow) {
        if (!follow) return@DisposableEffect onDispose { }
        val observer = resolver.observeSystemBrightness { level = resolver.systemBrightness() }
        // It may have changed between the read above and the registration.
        level = resolver.systemBrightness()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return level
}

/** Calls [onChange] on the main thread whenever the phone's brightness setting moves; the caller unregisters it. */
internal fun ContentResolver.observeSystemBrightness(onChange: () -> Unit): ContentObserver {
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = onChange()
    }
    registerContentObserver(SystemSettings.getUriFor(SystemSettings.SCREEN_BRIGHTNESS), false, observer)
    return observer
}

internal fun ContentResolver.systemBrightness(): Float? =
    ReaderBrightness.ofSystem(SystemSettings.getInt(this, SystemSettings.SCREEN_BRIGHTNESS, -1), systemBrightnessMax)

/**
 * The setting runs to 255. MIUI on Android 9 to 12 stretched it to 1023, 2047, 4095 or 8192 and says so in this
 * framework resource. From Android 13 Xiaomi is back at 255, but the resource can still name the old maximum, so it is
 * not asked there (https://dev.mi.com/xiaomihyperos/documentation/detail?pId=1633).
 */
private val systemBrightnessMax: Int by lazy {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ReaderBrightness.SYSTEM_MAX else stretchedMax()
}

@SuppressLint("DiscouragedApi") // No public API tells the scale.
private fun stretchedMax(): Int {
    val resources = Resources.getSystem()
    val id = resources.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
    return if (id == 0) ReaderBrightness.SYSTEM_MAX else resources.getInteger(id)
}
