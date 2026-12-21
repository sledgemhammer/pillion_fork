package app.pillion.android.sdl

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityWindowInfo
import app.pillion.core.PointerArea
import app.pillion.core.PointerPoint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import app.pillion.core.Logger
import app.pillion.core.forwardingBlock
import app.pillion.core.windowLabel
import android.os.SystemClock
import app.pillion.core.MirrorState
import app.pillion.core.PresetAction
import kotlinx.coroutines.flow.MutableStateFlow

/** Window labels and gestures for SDL, including confirmed Samsung popup parking. */
class HandlebarService : AccessibilityService() {
    companion object {
        private var current: HandlebarService? = null
        internal fun popupService(): HandlebarService? = current
        internal val connected = MutableStateFlow(false)
        internal val available = MutableStateFlow("Service disconnected")
        internal val results = MutableStateFlow<List<String>>(emptyList())

        private var window = "unknown"
        private var windowAt = 0L
        internal fun resetWindow() {
            window = "unknown"
            windowAt = 0L
        }
        internal fun windowHint(): String {
            if (windowAt == 0L) return "unknown"
            return "$window ageMs=${SystemClock.elapsedRealtime() - windowAt}"
        }

        internal fun send(c: Context, action: PresetAction): String {
            val service = current
            val label = if (action == PresetAction.NEXT) "RECENTS" else action.name
            val blocked = forwardingBlock(
                connected = service != null,
                broadcasting = SdlSessionState.state.value == MirrorState.Broadcasting,
                hasProjection = ProjectionHolder.projection != null,
                interactive = c.getSystemService(PowerManager::class.java).isInteractive,
                locked = c.getSystemService(KeyguardManager::class.java).isKeyguardLocked,
            )
            if (blocked != null || service == null) return "global=$label skipped=$blocked"
            val id = actions.getValue(action)
            val result = runCatching { service.performGlobalAction(id) }.fold(
                onSuccess = { if (it) "Android accepted" else "Android rejected" },
                onFailure = { "error=${it.javaClass.simpleName}" }
            )
            return "global=$label id=$id $result"
        }

        private var pending: GestureDescription? = null

        internal fun tap(c: Context, point: PointerPoint, cw: Int, ch: Int, long: Boolean, seq: Long): String {
            val svc = current
            val block = forwardingBlock(svc != null, SdlSessionState.state.value == MirrorState.Broadcasting,
                ProjectionHolder.projection != null, c.getSystemService(PowerManager::class.java).isInteractive,
                c.getSystemService(KeyguardManager::class.java).isKeyguardLocked)
            if (block != null || svc == null) return "skipped=$block"
            if (pending != null) return "skipped=gesture busy"
            return runCatching {
                val screen = DashPointer.phoneSize(c)
                val windows = svc.windows
                val active = windows.firstOrNull {
                    it.isFocused && it.type == AccessibilityWindowInfo.TYPE_APPLICATION
                } ?: return "skipped=no focused app"
                val bounds = Rect()
                active.getBoundsInScreen(bounds)
                val app = PointerArea(bounds.left.toFloat(), bounds.top.toFloat(), bounds.width().toFloat(), bounds.height().toFloat())
                val area = PointerArea.target(screen.x, screen.y, cw, ch, app)
                    ?: return "skipped=geometry capture=${cw}x$ch screen=$screen app=$bounds"
                val xy = area.map(point)
                val x = xy.x.toInt()
                val y = xy.y.toInt()
                if (!bounds.contains(x, y)) return "skipped=outside focused app ($x,$y) $bounds"
                for (other in windows) {
                    if (other.layer <= active.layer || other.id == active.id) continue
                    val rect = Rect()
                    other.getBoundsInScreen(rect)
                    if (rect.contains(x, y)) return "skipped=covered by window type=${other.type}"
                }
                val path = Path().apply { moveTo(xy.x, xy.y) }
                val ms = if (long) ViewConfiguration.getLongPressTimeout().toLong() + 180 else 70L
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build()
                val result = object : GestureResultCallback() {
                    override fun onCompleted(g: GestureDescription) = finish("completed")
                    override fun onCancelled(g: GestureDescription) = finish("cancelled")
                    private fun finish(status: String) {
                        if (pending === gesture) pending = null
                        record("#$seq tap=$status phone=($x,$y)")
                    }
                }
                if (!svc.dispatchGesture(gesture, result, null)) return "skipped=gesture rejected"
                pending = gesture
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    if (pending === gesture) {
                        pending = null
                        record("#$seq tap=timeout")
                    }
                }, ms + 2000)
                "tap=sent phone=($x,$y) ms=$ms capture=${cw}x$ch screen=$screen app=$bounds"
            }.getOrElse { "skipped=gesture error ${it.javaClass.simpleName}" }
        }

        internal fun record(line: String) {
            results.value = (listOf(line) + results.value).take(7)
            Logger.d("sdl controls: $line")
        }
        private val actions = mapOf(
            PresetAction.BACK to GLOBAL_ACTION_BACK,
            PresetAction.OK to GLOBAL_ACTION_DPAD_CENTER,
            PresetAction.LEFT to GLOBAL_ACTION_DPAD_LEFT,
            PresetAction.RIGHT to GLOBAL_ACTION_DPAD_RIGHT,
            PresetAction.UP to GLOBAL_ACTION_DPAD_UP,
            PresetAction.DOWN to GLOBAL_ACTION_DPAD_DOWN,
            PresetAction.NEXT to GLOBAL_ACTION_RECENTS,
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        current = this
        connected.value = true
        Logger.d("sdl controls: Handlebar connected")
        onSystemActionsChanged()
    }

    override fun onSystemActionsChanged() {
        if (current !== this) return
        val ids = if (Build.VERSION.SDK_INT >= 30) runCatching { systemActions.map { it.id } }.getOrNull() else null
        available.value = if (ids == null) "System action list unavailable" else {
            val names = actions.filterValues { it in ids }.keys.joinToString { if (it == PresetAction.NEXT) "Recents" else it.name }
            "Listed by Android: " + names.ifBlank { "none" }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            current !== this || SdlSessionState.state.value != MirrorState.Broadcasting) return
        val label = windowLabel(event.packageName?.toString())
        if (label != window) Logger.d("sdl controls: window=$label")
        window = label
        windowAt = SystemClock.elapsedRealtime()
    }
    override fun onInterrupt() { PopupPilot.pause(); Logger.d("sdl controls: service interrupt") }
    private fun disconnect() {
        if (current === this) {
            PopupPilot.pause()
            current = null
            pending = null
            resetWindow()
            Logger.d("sdl controls: Handlebar disconnected")
            connected.value = false
            available.value = "Service disconnected"
        }
    }
    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }
    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }
}
