package app.pillion.android.sdl

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import app.pillion.core.PointerPoint
import app.pillion.core.Logger
import kotlinx.coroutines.flow.MutableStateFlow

internal object ParkedControl {
    private var root: AccessibilityNodeInfo? = null
    private var target = ""
    private var window = -1
    val launcher = MutableStateFlow<String?>(null)
    val feedback = MutableStateFlow("")
    fun clear() {
        root = null
        target = ""
        window = -1
        launcher.value = null
        feedback.value = ""
    }
    fun bind(service: HandlebarService, pkg: String) {
        clear()
        target = pkg
        root = service.windows.singleOrNull { it.isFocused && it.root?.packageName?.toString() == pkg }?.root
        window = root?.windowId ?: -1
    }
    fun ready() {
        if (target.isBlank()) return
        launcher.value = target
        val available = current() != null
        feedback.value = if (available) "OK: alleen toegankelijke knoppen" else "OK kan de gedeelde app naar voren brengen. Controleer daarna de schermrand."
        Logger.d("sdl controls: parked target accessible=$available")
    }
    private fun current() = runCatching {
        root?.takeIf { it.refresh() && same(it) }
    }.getOrNull()
    fun matches(n: AccessibilityNodeInfo?):Boolean {
        return n != null && same(n) && n == root
    }
    private fun same(n: AccessibilityNodeInfo) = n.windowId == window && n.packageName?.toString() == target

    // Never inject a screen gesture. Resolve the control again on every press.
    fun click(point: PointerPoint, long: Boolean): String {
        return PopupPilot.targetPress(point, long)
    }
    fun applyPress(point: PointerPoint, long: Boolean): String {
        val result = runCatching { resolve(point, long) }.getOrDefault("Venster niet beschikbaar")
        feedback.value = result
        return "parked=$result"
    }
    private fun resolve(point: PointerPoint, long: Boolean): String {
        val r = HandlebarService.popupService()?.windows?.singleOrNull { it.isFocused && it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }?.root?.takeIf(::matches) ?: return "Geen toegang tot het geparkeerde venster"
        val box = Rect().also(r::getBoundsInScreen)
        if (box.isEmpty || !PopupPilot.validTarget(box)) return "Venster gewijzigd"
        val x = box.left + (point.x * box.width()).toInt()
        val y = box.top + (point.y * box.height()).toInt()
        val action = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        queue.add(r)
        var hit: AccessibilityNodeInfo? = null
        var count = 0
        while (queue.isNotEmpty()) {
            if (++count > 400) return "Te veel bedieningselementen"
            val n = queue.removeFirst()
            if (!same(n)) continue
            val b = Rect().also(n::getBoundsInScreen)
            if (n != r && (b.width() < box.width() * .9f || b.height() < box.height() * .9f) && b.contains(x,y) && n.isEnabled && n.isVisibleToUser &&
                n.actionList.any { it.id == action }) {
                if (hit != null) return "Meerdere knoppen onder aanwijzer"
                hit = n
            }
            if (queue.size + n.childCount > 400) return "Te veel bedieningselementen"
            for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
        }
        val button = hit ?: return "Geen toegankelijke knop"
        if (!button.refresh() || !same(button) || !button.isEnabled || !button.isVisibleToUser ||
            !Rect().also(button::getBoundsInScreen).contains(x,y) || !PopupPilot.validTarget(box))
            return "Knop gewijzigd"
        return if (button.performAction(action)) "OK verzonden" else "OK geweigerd"
    }
}

