package app.pillion.android.sdl

import android.content.Context
import android.os.PowerManager
import app.pillion.core.Logger
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Screen-only lifetime follows the SDL video session. Do not edit SCREEN_OFF_TIMEOUT.
 * A screen wake lock is deliberately used rather than an Activity window flag:
 * the shared app, not Pillion, is on the physical display. Android may dim it.
 * No ACQUIRE_CAUSES_WAKEUP: the power button remains an explicit stop.
 */
@Suppress("DEPRECATION")
internal object ScreenAwake {
    private const val KEY = "keep_screen_on"
    private const val LIMIT = 8 * 60 * 60 * 1000L
    private var lock: PowerManager.WakeLock? = null
    val enabled = MutableStateFlow(true)
    val status = MutableStateFlow("")
    private fun prefs(c: Context) = c.getSharedPreferences("sdl_experiments", Context.MODE_PRIVATE)

    @Synchronized fun load(c: Context) {
        enabled.value = prefs(c).getBoolean(KEY, true)
    }

    @Synchronized fun set(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean(KEY, on).apply()
        enabled.value = on
        if (!on) stop()
        else sync(c, SdlSessionState.state.value == app.pillion.core.MirrorState.Broadcasting &&
            ProjectionHolder.projection != null)
    }

    @Synchronized fun sync(c: Context, streaming: Boolean) {
        load(c)
        if (!enabled.value || !streaming) {
            stop()
            return
        }
        if (lock != null) return // one bounded acquire per continuous video session
        val pm = c.getSystemService(PowerManager::class.java)
        if (!pm.isInteractive || !pm.isWakeLockLevelSupported(PowerManager.SCREEN_DIM_WAKE_LOCK)) {
            status.value = "Screen wake lock unavailable on this device."
            Logger.d("sdl controls: screen awake unavailable")
            return
        }
        runCatching {
            pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, "pillion:sdl-screen").apply {
                setReferenceCounted(false)
                acquire(LIMIT)
                lock = this
            }
            status.value = "Screen wake lock requested (until stream stops; max. 8 h)."
            Logger.d("sdl controls: screen awake acquired")
        }.onFailure {
            status.value = "Screen wake lock rejected."
            Logger.e("sdl controls: screen awake failed", it)
        }
    }

    @Synchronized fun stop() {
        val old = lock
        lock = null
        if (old != null) {
            runCatching { if (old.isHeld) old.release() }
                .onFailure { Logger.e("sdl controls: screen awake release failed", it) }
            Logger.d("sdl controls: screen awake released")
        }
        status.value = ""
    }
}
