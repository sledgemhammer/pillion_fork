package app.pillion.android.sdl

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.provider.Settings
import android.view.Surface
import android.widget.Toast
import app.pillion.core.Logger
import app.pillion.core.MirrorState
import kotlinx.coroutines.flow.MutableStateFlow

/** Main thread only. Keep the snapshot across a process restart. */
internal object LandscapeLock {
    private const val AUTO = Settings.System.ACCELEROMETER_ROTATION
    private const val ROT = Settings.System.USER_ROTATION
    private fun prefs(c: Context) = c.getSharedPreferences("sdl_rotation", Context.MODE_PRIVATE)
    val enabled = MutableStateFlow(false)

    val status = MutableStateFlow("")
    private var overlay: View? = null

    private fun attach(c: Context) {
        if (overlay != null) return
        val app = c.applicationContext
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= 26) LayoutParams.TYPE_APPLICATION_OVERLAY else LayoutParams.TYPE_PHONE
        val flags = LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE
        val params = LayoutParams(1, 1, type, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            screenOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            title = "Pillion Test landscape"
        }
        runCatching {
            val view = object : View(app) {
                override fun onConfigurationChanged(config: android.content.res.Configuration) {
                    super.onConfigurationChanged(config)
                    if (LandscapeLock.overlay !== this) return
                    status.value = if (config.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
                        "Landscape active" else "Android reports portrait"
                    Logger.d("sdl: " + status.value)
                }
            }
            app.getSystemService(WindowManager::class.java).addView(view, params)
            overlay = view
            status.value = "Landscape requested over other apps"
            Logger.d("sdl: landscape overlay attached")
            view.postDelayed({
                if (overlay === view) {
                    val landscape = view.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    status.value = if (landscape) "Landscape active" else "Android reports portrait"
                    Logger.d("sdl: " + status.value)
                }
            }, 1200)
        }.onFailure {
            status.value = "Android rejected the landscape overlay"
            Logger.e("sdl: landscape overlay failed", it)
        }
    }

    private fun detach() {
        val view = overlay ?: return
        runCatching { view.context.getSystemService(WindowManager::class.java).removeViewImmediate(view) }
            .onFailure { Logger.e("sdl: landscape overlay removal failed", it) }
        overlay = null
        status.value = ""
    }

    fun set(c: Context, value: Boolean) {
        prefs(c).edit().putBoolean("enabled", value).apply()
        sync(c)
    }

    fun sync(c: Context) {
        val p = prefs(c)
        enabled.value = p.getBoolean("enabled", false)
        if ((!enabled.value || PopupPilot.blockControls) || SdlSessionState.state.value != MirrorState.Broadcasting) {
            restore(c)
            return
        }
        if (Settings.canDrawOverlays(c)) attach(c) else {
            detach()
            status.value = "Allow Appear on top for other apps"
        }
        if (!Settings.System.canWrite(c) || p.contains(ROT)) return
        runCatching {
            val r = c.contentResolver
            val auto = Settings.System.getInt(r, AUTO, 1)
            val rotation = Settings.System.getInt(r, ROT, Surface.ROTATION_0)
            check(p.edit().putInt(AUTO, auto).putInt(ROT, rotation).commit())
            check(Settings.System.putInt(r, AUTO, 0))
            check(Settings.System.putInt(r, ROT, Surface.ROTATION_90))
            Logger.d("sdl: fixed landscape enabled")
        }.onFailure {
            Logger.e("sdl: cannot set landscape", it)
            restoreRotation(c)
            Toast.makeText(c, "Could not set landscape", Toast.LENGTH_LONG).show()
        }
    }

    fun restore(c: Context) {
        detach()
        status.value = ""
        restoreRotation(c)
    }

    private fun restoreRotation(c: Context) {
        val p = prefs(c)
        if (!p.contains(ROT) || !Settings.System.canWrite(c)) return
        runCatching {
            val r = c.contentResolver
            val rotationOk = Settings.System.putInt(r, ROT, p.getInt(ROT, 0))
            val autoOk = Settings.System.putInt(r, AUTO, p.getInt(AUTO, 1))
            check(rotationOk && autoOk)
            p.edit().remove(ROT).remove(AUTO).commit()
            Logger.d("sdl: previous rotation restored")
        }.onFailure { Logger.e("sdl: cannot restore rotation", it) }
    }
}
