package app.pillion.android.sdl

import android.content.Context
import android.view.KeyEvent
import app.pillion.core.PresetAction
import app.pillion.MainActivity
import java.lang.ref.WeakReference

/** Use local keys in Pillion and optional system actions outside it. */
internal object BikeInputBridge {
    private var target = WeakReference<MainActivity>(null)

    fun attach(activity: MainActivity) { target = WeakReference(activity) }
    fun detach(activity: MainActivity) {
        if (target.get() === activity) target.clear()
    }

    fun dispatchBikeButton(context: Context, name: String?, mode: String?): String {
        if (PopupPilot.blockControls) return "skipped=parked-app experiment"
        val action = PresetAction.fromSdl(name, mode) ?: return "skipped=only SHORT on PRESET_0..6"
        val activity = target.get()?.takeIf { it.hasWindowFocus() }
            ?: return HandlebarService.send(context, action)
        val code = when (action) {
            PresetAction.BACK -> KeyEvent.KEYCODE_BACK
            PresetAction.OK -> KeyEvent.KEYCODE_DPAD_CENTER
            PresetAction.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
            PresetAction.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
            PresetAction.UP -> KeyEvent.KEYCODE_DPAD_UP
            PresetAction.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
            PresetAction.NEXT -> KeyEvent.KEYCODE_TAB

        }
        if (code == KeyEvent.KEYCODE_BACK) {
            activity.onBackPressedDispatcher.onBackPressed()
            return "local=BACK dispatched"
        }
        val down = KeyEvent(KeyEvent.ACTION_DOWN, code)
        val handled = activity.dispatchKeyEvent(down)
        val up = activity.dispatchKeyEvent(KeyEvent.changeAction(down, KeyEvent.ACTION_UP))
        return "local=${KeyEvent.keyCodeToString(code)} down=$handled up=$up"
    }
}
