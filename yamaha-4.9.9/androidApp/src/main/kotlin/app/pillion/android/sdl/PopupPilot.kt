package app.pillion.android.sdl

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import app.pillion.core.Logger
import app.pillion.core.MirrorState
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Experimental One UI parking. All work happens on the main thread.
 * MediaProjection does not expose the selected package or the selection scope.
 * Never guess and silently gesture: the user confirms the observed candidate once,
 * after using Android's original picker. Only the confirmed launcher package is eligible for a bounds request.
 */
internal object PopupPilot {
    private const val KEY = "popup_park49"
    // Do not call this "handler": View.handler shadows it in Button.apply and
    // becomes null when the confirmation overlay is detached.
    private val pilotHandler = Handler(Looper.getMainLooper())
    val enabled = MutableStateFlow(false)
    val status = MutableStateFlow("")
    private var session = false
    private var centeredCard = false
    private var attempted = false
    private var cw = 0
    private var ch = 0
    private var visible = false
    private var generation = 0
    private var overlay: View? = null
    private var overlayManager: WindowManager? = null
    private var screen = Point()
    private const val RATIO = 16f / 9f

    // In a parked single-app session, the focused phone app is not necessarily the shared app.
    // Block ALL handlebar system actions (including Back/Recents) for that whole projection.
    val blockControls: Boolean get() = session
    private data class Candidate(val pkg: String, val bounds: Rect)

    private fun prefs(c: Context) = c.getSharedPreferences("sdl_experiments", Context.MODE_PRIVATE)
    fun load(c: Context) { enabled.value = prefs(c).getBoolean(KEY, false) }
    fun set(c: Context, value: Boolean) {
        prefs(c).edit().putBoolean(KEY, value).apply()
        enabled.value = value
        if (!value && session) {
            attempted = true
            pause()
            report("Parking cancelled; input remains blocked until Stop.")
        }
    }
    fun begin(c: Context) {
        end()
        load(c)
        session = enabled.value
        if (session) report("Waiting for the shared app. Confirm only the app you selected.")
    }
    fun resize(w: Int, h: Int) {
        if (ParkedControl.launcher.value != null && (!closeEnough(w,cw) || !closeEnough(h,ch))) ParkedControl.clear()
        cw = w; ch = h
    }
    fun pointerReady() = active(generation) && visible && ParkedControl.launcher.value != null &&
        service()?.let { unlocked(it) && DashPointer.phoneSize(it) == screen } == true
    private var pressing = false
    private var interruptedAt: Long? = null
    private val expireTarget = Runnable {
        if (!visible && interruptedAt != null) {
            pause()
            report("OK cancelled: share remained hidden.")
        }
    }
    private fun restored(s: HandlebarService, pkg: String): Candidate? = runCatching {
        if (Build.VERSION.SDK_INT >= 33) s.clearCache()
        val w = s.windows.singleOrNull { it.isFocused && it.type == AccessibilityWindowInfo.TYPE_APPLICATION } ?: return null
        val node = w.root ?: return null
        if (node.packageName?.toString() != pkg || !ParkedControl.matches(node)) return null
        val b = Rect().also(node::getBoundsInScreen)
        if (full(b) || !captureMatches(b)) return null
        Candidate(pkg,b)
    }.getOrNull()
    fun validTarget(b: Rect): Boolean {
        val pkg = ParkedControl.launcher.value ?: return false
        val s = service() ?: return false
        return pointerReady() && restored(s, pkg)?.bounds == b
    }

    // One UI withdraws the stashed window from accessibility. Bring back only
    // the confirmed package and require the original window and root before OK.
    fun targetPress(point: app.pillion.core.PointerPoint, long: Boolean): String {
        if (!pointerReady() || pressing) return "skipped=parked target busy"
        val pkg = ParkedControl.launcher.value ?: return "skipped=no target"
        val s = service() ?: return "skipped=no service"
        val g = generation
        val i = s.packageManager.getLaunchIntentForPackage(pkg)
            ?.takeIf { it.component?.packageName == pkg } ?: return "skipped=no launcher"
        pressing = true
        if (restored(s,pkg) == null && runCatching { s.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) {
            pressing = false
            return "skipped=target unavailable"
        }
        fun check(left: Int, previous: Candidate?) {
          pilotHandler.postDelayed({
            if (active(g) && !visible && interruptedAt != null && left > 0) {
                check(left - 1, null)
                return@postDelayed
            }
            if (!active(g) || !pointerReady() || service() !== s || ParkedControl.launcher.value != pkg ||
                !DashPointer.mouse(s) || !SdlExperiments.controlButtons(s)) {
                pressing = false
                return@postDelayed
            }
            val c = restored(s, pkg)
            if (left > 0 && (c == null || c != previous)) {
                check(left - 1,c)
                return@postDelayed
            }
            if (c == null || c != previous) {
                pressing = false
                ParkedControl.feedback.value = "OK geblokkeerd: oorspronkelijk venster niet beschikbaar"
                report("OK blocked: original shared window unavailable.")
                return@postDelayed
            }
            DashPointer.resumeParked()
            report(ParkedControl.applyPress(point, long))
            pilotHandler.postDelayed({
                pressing = false
                if (active(g) && pointerReady() && service() === s) {
                    if (reachable(c.bounds) && restored(s, pkg) == c) park(s,g,c)
                    else report("After OK: check edge strip. Window changed or handle outside display.")
                }
            }, 550)
          }, 350)
        }
        check(10,null)
        return "parked=checking original window"
    }
    // One UI temporarily hides the projection when OK brings back the shared task.
    // Keep only the identity, never dispatch input while the projection is hidden.
    fun visibility(on: Boolean) {
        visible = on
        if (!on) {
            if (pressing && ParkedControl.launcher.value != null && active(generation)) {
                if (interruptedAt == null) {
                    interruptedAt = android.os.SystemClock.elapsedRealtime()
                    pilotHandler.postDelayed(expireTarget, 1200)
                }
            } else ParkedControl.clear()
            return
        }
        val start = interruptedAt ?: return
        pilotHandler.removeCallbacks(expireTarget)
        interruptedAt = null
        val elapsed = android.os.SystemClock.elapsedRealtime() - start
        if (elapsed >= 1200 || !pointerReady()) {
            pause()
            report("OK cancelled: interrupted share.")
        } else {
            report("Share visible again after ${elapsed}ms. Checking original window.")
            DashPointer.resumeParked()
        }
    }
    fun pause() {
        interruptedAt = null
        ParkedControl.clear()
        pressing = false
        generation++
        pilotHandler.removeCallbacksAndMessages(null)
        removeOverlay()
    }
    fun end() {
        pause()
        session = false
        attempted = false
        centeredCard = false
        visible = false
        cw = 0
        ch = 0
        status.value = ""
    }
    private fun report(s: String) {
        status.value = s
        Logger.d("sdl controls: popup $s")
    }
    private fun active(g: Int): Boolean =
        g == generation && session && ProjectionHolder.projection != null &&
            SdlSessionState.state.value == MirrorState.Broadcasting

    private fun service(): HandlebarService? = HandlebarService.popupService()
    private fun unlocked(s: Context): Boolean =
        s.getSystemService(PowerManager::class.java).isInteractive &&
            !s.getSystemService(KeyguardManager::class.java).isKeyguardLocked
    private fun dp(c: Context, value: Int) =
        (c.resources.displayMetrics.density * value).roundToInt().coerceAtLeast(1)
    private fun closeEnough(a: Int, b: Int) = a > 0 && b > 0 && abs(a - b) <= maxOf(12, b / 50)
    private fun captureMatches(r: Rect) =
        closeEnough(r.width(), cw) && closeEnough(r.height(), ch)
    private fun full(r: Rect) =
        r.width() >= screen.x * .9f && r.height() >= screen.y * .85f
    private const val LARGE_W = 2352
    private const val LARGE_H = 1323
    private fun largeMode() = screen.x == 3120 && screen.y == 1440
    private fun reachable(r: Rect) =
        r.centerX() in 1 until screen.x && r.top >= 0 && (r.bottom <= screen.y || largeMode()) &&
            r.right >= 3
    private fun ratioOk() = ch > 0 && abs(cw.toFloat() / ch - RATIO) <= .045f

    private fun candidate(s: HandlebarService, pkg: String? = null, focus: Boolean = true): Candidate? = runCatching {
        if (!unlocked(s)) return@runCatching null
        // Default-display interactive app windows only. Do not target settings, permission UI,
        // home, or Pillion. No reading app content; use only the root package and window bounds.
        val homes = s.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
        ).map { it.activityInfo.packageName }.toSet()
        s.windows.mapNotNull { w ->
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION || (focus && !w.isFocused)) return@mapNotNull null
            val name = w.root?.packageName?.toString() ?: return@mapNotNull null
            if (name == s.packageName || name == "android" || name in homes || name in recentsHosts ||
                name.startsWith("com.android.") || name.startsWith("com.samsung.android.settings") ||
                name.startsWith("com.google.android.permissioncontroller") ||
                (pkg != null && name != pkg)) return@mapNotNull null
            val r = Rect()
            w.getBoundsInScreen(r)
            if (r.width() <= 0 || r.height() <= 0) null else Candidate(name, r)
        }.singleOrNull()
    }.getOrNull()

    fun firstFrame() {
        if (!session || attempted) return
        attempted = true // only one run per grant, even after reconnect
        if (!Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            report("Only Samsung One UI is supported by this experiment.")
            return
        }
        val g = generation
        waitCandidate(g, 20, null)
    }
    private fun waitCandidate(g: Int, left: Int, previous: Candidate?) {
        pilotHandler.postDelayed({
            if (!active(g)) return@postDelayed
            val s = service()
            if (s == null) { report("Handlebar disconnected; park manually."); return@postDelayed }
            screen = DashPointer.phoneSize(s)
            val c = candidate(s)?.takeIf {
                screen.x > 0 && screen.y > 0 && visible && (captureMatches(it.bounds) ||
                    (full(it.bounds) && closeEnough(cw, screen.x) && closeEnough(ch, screen.y)))
            }
            if (c != null && c == previous) {
                confirm(s, g, c)
            } else if (left > 0) {
                waitCandidate(g, left - 1, c)
            } else report("No stable shared-app candidate; show the selected app and park manually.")
        }, 600)
    }

    @Suppress("DEPRECATION")
    private fun confirm(s: HandlebarService, g: Int, c: Candidate) {
        val label = runCatching {
            s.packageManager.getApplicationLabel(s.packageManager.getApplicationInfo(c.pkg, 0)).toString()
        }.getOrDefault(c.pkg)
        val box = LinearLayout(s).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(s, 12), dp(s, 6), dp(s, 12), dp(s, 6))
            setBackgroundColor(0xFF20252A.toInt())
            addView(TextView(s).apply {
                text = "Deelde je alléén $label (niet Hele scherm)? Bevestig alleen bij stilstand."
                setTextColor(android.graphics.Color.WHITE)
            })
            addView(Button(s).apply {
                text = "JA · Parkeer deze app"
                setOnClickListener {
                    report("Confirmation accepted; checking app and window.")
                    removeOverlay()
                    PopupPilot.pilotHandler.postDelayed({
                        if (!active(g) || !unlocked(s) || service() !== s) return@postDelayed
                        screen = DashPointer.phoneSize(s)
                        val now = candidate(s, c.pkg)
                        if (now == null || !visible ||
                            (!captureMatches(now.bounds) && !(full(now.bounds) &&
                                closeEnough(cw, screen.x) && closeEnough(ch, screen.y)))) {
                            report("App changed before confirmation; no gestures.")
                            return@postDelayed
                        }
                        if (full(now.bounds)) {
                            openSelected(s, g, c.pkg, label)
                        } else waitPopup(s, g, c.pkg, 20)
                    }, 350)
                }
            })
            addView(Button(s).apply {
                text = "Annuleren"
                setOnClickListener { pause(); report("Parking cancelled; mirror unchanged.") }
            })
        }
        val wm = s.getSystemService(WindowManager::class.java)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(s, 32); title = "Pillion popup confirmation" }
        runCatching {
            wm.addView(box, lp)
            overlay = box
            overlayManager = wm
            report("Confirm the candidate on the phone (Android does not supply selected package).")
            pilotHandler.postDelayed({
                if (active(g) && overlay === box) { removeOverlay(); report("Confirmation expired; no gestures.") }
            }, 20_000)
        }.onFailure { report("Confirmation unavailable; park manually.") }
    }
    // One UI's Recents lives in Samsung's launcher or System UI. Never search or
    // click in other apps. Only center a uniquely identified visible card.
    private val recentsHosts = setOf("com.sec.android.app.launcher", "com.android.systemui")
    private fun normalized(s: CharSequence?): String =
        s?.toString()?.lowercase(Locale.ROOT)?.filter { it.isLetterOrDigit() }.orEmpty()
    private val popupLabels = setOf(
        "Open in pop-up view", "Open in popup view", "Open as pop-up",
        "Openen in pop-upweergave", "In pop-upweergave openen", "Open in pop-upweergave",
        "Weergeven in pop-up", "In pop-up weergeven", "In pop-upvenster openen",
        "Openen in pop-upvenster", "Openen als pop-up", "Openen in pop-up",
        "Openen in pop-upweergave", "In pop-upweergave weergeven", "Pop-upweergave openen"
    ).map(::normalized).toSet()

    private fun liveRecentsRoots(s: HandlebarService): List<AccessibilityNodeInfo> =
        runCatching {
            val active = s.rootInActiveWindow
            val windowRoots = s.windows.filter { it.isActive || it.isFocused }
                .mapNotNull { it.root }
            (listOfNotNull(active) + windowRoots).filter {
                it.packageName?.toString().orEmpty() in recentsHosts
            }.distinct()
        }.getOrDefault(emptyList())

    private fun recentsNodes(s: HandlebarService): List<AccessibilityNodeInfo> =
        runCatching {
            val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
            liveRecentsRoots(s).forEach { queue.add(it) }
            val nodes = mutableListOf<AccessibilityNodeInfo>()
            // Bounded traversal of the visible trusted System UI tree only.
            while (queue.isNotEmpty() && nodes.size < 320) {
                val n = queue.removeFirst()
                if (n.packageName?.toString().orEmpty() !in recentsHosts) continue
                nodes.add(n)
                for (i in 0 until n.childCount.coerceAtMost(80)) {
                    n.getChild(i)?.let { queue.addLast(it) }
                    if (queue.size >= 320) break
                }
            }
            nodes.filter { it.isVisibleToUser && it.isEnabled }.distinct()
        }.getOrDefault(emptyList())

    private fun ownClick(n: AccessibilityNodeInfo): Boolean =
        n.isClickable || n.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }

    private fun clickTarget(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = n
        repeat(3) {
            val node = current ?: return null
            if (node.packageName?.toString().orEmpty() !in recentsHosts ||
                !node.isEnabled || !node.isVisibleToUser) return null
            if (ownClick(node)) return node
            current = node.parent
        }
        return null
    }

    // Samsung applies launch bounds to a fullscreen task, not to an existing popup.
    private fun openSelected(s: HandlebarService, g: Int, pkg: String, label: String) {
        if (!active(g) || !unlocked(s) || service() !== s || !visible ||
            candidate(s, pkg)?.bounds?.let(::full) != true) return
        if (screen.x != 1440 || screen.y != 3120 || DashPointer.phoneSize(s) != screen) {
            openRecents(s, g, pkg, label)
            return
        }
        val requested = Rect(0, 341, LARGE_W, 341 + LARGE_H)
        val launched = runCatching {
            val launch = s.packageManager.getLaunchIntentForPackage(pkg)
                ?.takeIf { it.component?.packageName == pkg } ?: return@runCatching false
            val options = android.app.ActivityOptions.makeBasic().setLaunchBounds(requested)
            s.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options.toBundle())
            true
        }.getOrDefault(false)
        if (!launched) {
            openRecents(s, g, pkg, label)
            return
        }
        report("Requested popup $requested for confirmed app.")
        pilotHandler.postDelayed({
            if (!active(g) || !unlocked(s) || service() !== s || DashPointer.phoneSize(s) != screen) return@postDelayed
            val now = candidate(s, pkg)
            if (now != null && full(now.bounds) && visible && captureMatches(now.bounds))
                openRecents(s, g, pkg, label)
            else waitPopup(s, g, pkg, 16)
        }, 1600)
    }

    private fun openRecents(s: HandlebarService, g: Int, pkg: String, label: String) {
        if (!active(g) || !unlocked(s) || candidate(s, pkg) == null) return
        val accepted = runCatching { s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) }
            .getOrDefault(false)
        report("Recents requested accepted=$accepted.")
        if (accepted) waitRecentsIcon(s, g, pkg, label, 12)
        else manualPopup(s, g, pkg, "Android rejected Recents.")
    }

    private fun waitRecentsIcon(s: HandlebarService, g: Int, pkg: String, label: String, left: Int) {
        pilotHandler.postDelayed({
            if (!active(g) || !unlocked(s) || service() !== s) return@postDelayed
            screen = DashPointer.phoneSize(s)
            val alreadyPopup = candidate(s, pkg)?.takeIf { !full(it.bounds) && reachable(it.bounds) && visible && captureMatches(it.bounds) }
            if (alreadyPopup != null) {
                waitPopup(s, g, pkg, 20)
                return@postDelayed
            }
            val name = normalized(label)
            val labels = setOf(name, name + "appicon", "appicon" + name,
                name + "apppictogram", "apppictogram" + name)
            val nodes = recentsNodes(s)
            // App labels can also appear on the card itself or a shortcut. Only an
            // explicitly icon-like node with that exact label can open the menu.
            val matches = runCatching {
                val recentsTree = nodes.any { n ->
                    val id = n.viewIdResourceName.orEmpty().lowercase(Locale.ROOT)
                    val cls = n.className?.toString().orEmpty().lowercase(Locale.ROOT)
                    id.contains("recents") || id.contains("overview") || id.contains("task_view") || id.endsWith(":id/taskview") ||
                        cls.contains("recents") || cls.contains("taskview")
                }
                if (!recentsTree) emptyList() else nodes.filter { node ->
                    val id = node.viewIdResourceName.orEmpty().lowercase(Locale.ROOT)
                    val cls = node.className?.toString().orEmpty()
                    val isIcon = id.contains("icon") || cls.endsWith("ImageButton") || cls.endsWith("ImageView")
                    val samsungIcon = id.endsWith(":id/task_icon") &&
                        node.parent?.viewIdResourceName?.endsWith(":id/taskView") == true &&
                        normalized(node.parent?.contentDescription) == name &&
                        normalized(node.contentDescription) in setOf(
                            "geavanceerdeopties" + name + "knop", "advancedoptions" + name + "button")
                    name.isNotEmpty() && isIcon && ownClick(node) && (samsungIcon ||
                        (normalized(node.text) in labels || normalized(node.contentDescription) in labels))
                }
            }.getOrDefault(emptyList())
            if (matches.isEmpty() && !centeredCard && left in 4..11 && name.isNotEmpty()) {
                val cards = nodes.filter { it.viewIdResourceName == "com.sec.android.app.launcher:id/taskView" }
                val target = cards.singleOrNull { normalized(it.contentDescription) == name }
                val current = nodes.singleOrNull { it.viewIdResourceName == "com.sec.android.app.launcher:id/task_icon" }?.parent
                if (target != null && current != null && current != target && current in cards) {
                    val from = Rect().also(target::getBoundsInScreen)
                    val to = Rect().also(current::getBoundsInScreen)
                    if (from.intersect(0, 0, screen.x, screen.y) && to.contains(screen.x / 2, from.centerY()) &&
                        abs(from.centerX() - to.centerX()) > screen.x / 4 && from.width() >= dp(s, 12)) {
                        centeredCard = true
                        report("Centering selected card $from towards $to.")
                        val path = Path().apply {
                            moveTo(from.exactCenterX(), from.exactCenterY())
                            lineTo(to.exactCenterX(), from.exactCenterY())
                        }
                        val drag = GestureDescription.StrokeDescription(path, 0, 320)
                        if (s.dispatchGesture(GestureDescription.Builder().addStroke(drag).build(), null, pilotHandler)) {
                            waitRecentsIcon(s, g, pkg, label, left - 1)
                            return@postDelayed
                        }
                    }
                }
            }
            if (matches.size == 1) {
                val clicked = runCatching { matches.single().performAction(AccessibilityNodeInfo.ACTION_CLICK) }
                    .getOrDefault(false)
                report("Recents: exact app icon identified; click accepted=$clicked.")
                if (clicked) waitRecentsMenu(s, g, pkg, 12)
                else manualPopup(s, g, pkg, "App icon click rejected.")
            } else if (left > 0) waitRecentsIcon(s, g, pkg, label, left - 1)
            else {
                // Do not log other app names or screen contents.
                report("Recents: ${nodes.size} visible trusted nodes, ${matches.size} matching app icons.")
                manualPopup(s, g, pkg, "No unique accessible app icon.")
            }
        }, 500)
    }

    private fun waitRecentsMenu(s: HandlebarService, g: Int, pkg: String, left: Int) {
        pilotHandler.postDelayed({
            if (!active(g) || !unlocked(s) || service() !== s) return@postDelayed
            screen = DashPointer.phoneSize(s)
            val alreadyPopup = candidate(s, pkg)?.takeIf { !full(it.bounds) && reachable(it.bounds) && visible && captureMatches(it.bounds) }
            if (alreadyPopup != null) {
                waitPopup(s, g, pkg, 20)
                return@postDelayed
            }
            val nodes = recentsNodes(s)
            val matches = runCatching {
                nodes.filter { n ->
                    normalized(n.text) in popupLabels || normalized(n.contentDescription) in popupLabels
                }.mapNotNull { clickTarget(it) }.distinct()
            }.getOrDefault(emptyList())
            if (matches.size == 1) {
                val clicked = runCatching { matches.single().performAction(AccessibilityNodeInfo.ACTION_CLICK) }
                    .getOrDefault(false)
                report("Recents: exact popup menu action identified; click accepted=$clicked.")
                if (clicked) waitPopup(s, g, pkg, 20, allowManualFallback = true)
                else manualPopup(s, g, pkg, "Popup menu click rejected.")
            } else if (left > 0) waitRecentsMenu(s, g, pkg, left - 1)
            else {
                report("Recents: ${nodes.size} visible trusted nodes, ${matches.size} matching popup actions.")
                manualPopup(s, g, pkg, "No unique popup menu action.")
            }
        }, 500)
    }

    private fun manualPopup(s: HandlebarService, g: Int, pkg: String, reason: String) {
        if (!active(g)) return
        report("$reason Open the same app via Recents > app icon > popup; waiting 30 s.")
        Toast.makeText(s, "Open dezelfde app zelf via Recente apps > app-icoon > pop-upweergave.", Toast.LENGTH_LONG).show()
        waitPopup(s, g, pkg, 66)
    }

    private fun removeOverlay() {
        val v = overlay
        val wm = overlayManager
        overlay = null
        overlayManager = null
        if (v != null && wm != null) runCatching { wm.removeViewImmediate(v) }
    }
    /** Each gesture needs an unchanged, uniquely focused candidate and fixed display geometry. */
    private fun gesture(s: HandlebarService, g: Int, c: Candidate,
                        x: Float, y: Float, ex: Float, ey: Float, duration: Long, next: () -> Unit) {
        if (!active(g) || !unlocked(s) || candidate(s, c.pkg) != c ||
            DashPointer.phoneSize(s) != screen ||
            listOf(x, ex).any { it < 0 || it >= screen.x } ||
            listOf(y, ey).any { it < 0 || it >= screen.y }) {
            report("Window or display changed; automation stopped.")
            return
        }
        val path = Path().apply { moveTo(x, y); lineTo(ex, ey) }
        val stroke = GestureDescription.StrokeDescription(path, 0, duration)
        val description = GestureDescription.Builder().addStroke(stroke).build()
        val accepted = runCatching {
            s.dispatchGesture(description, object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription) {
                    if (active(g)) next()
                }
                override fun onCancelled(gestureDescription: GestureDescription) {
                    if (active(g)) report("Samsung gesture cancelled; park manually.")
                }
            }, pilotHandler)
        }.getOrDefault(false)
        if (!accepted) report("Samsung gesture rejected; park manually.")
    }

    private fun waitPopup(s: HandlebarService, g: Int, pkg: String, left: Int, previous: Candidate? = null, allowManualFallback: Boolean = false) {
        pilotHandler.postDelayed({
            if (!active(g) || !unlocked(s) || service() !== s) return@postDelayed
            screen = DashPointer.phoneSize(s)
            val observed = candidate(s, pkg)
            val c = observed?.takeIf { !full(it.bounds) && reachable(it.bounds) && visible && captureMatches(it.bounds) }
            if (c != null && previous == c) {
                report("Popup verified bounds=${c.bounds} capture=${cw}x${ch}; target 16:9.")
                resizePopup(s, g, c)
            } else if (left > 0) waitPopup(s, g, pkg, left - 1, c, allowManualFallback)
            else if (allowManualFallback) manualPopup(s, g, pkg, "Popup action accepted but window not verified.")
            else report("Popup not verified: bounds=${observed?.bounds} capture=${cw}x${ch} visible=$visible. Resize/park manually.")
        }, 450)
    }

    private fun resizePopup(s: HandlebarService, g: Int, c: Candidate, step: Int = 0) {
        if (largeMode()) {
            resizeLandscape(s, g, c, step)
            return
        }
        if (ratioOk()) { park(s, g, c); return }
        val r = c.bounds
        val width = min(screen.x, ((screen.y - r.top - dp(s, 16)) * RATIO).toInt())
        val height = (width / RATIO).roundToInt()
        if (step >= 2 || width < dp(s, 260) || height < dp(s, 145)) {
            report("16:9 unavailable at $r. Adjust manually.")
            return
        }
        // Samsung enforces a minimum height. Use the other corner if the right edge
        // was reached before the task became wide enough.
        val left = r.left >= 0 && (r.right >= screen.x - dp(s, 2) || step == 1)
        val start = if (left) r.left + 2 else r.right - 2
        val end = if (left) maxOf(1, r.right - width + 2) else minOf(screen.x - 4, r.left + width - 2)
        val bottom = r.top + height - 2
        if (abs(start - end) < 4 && abs(r.bottom - 2 - bottom) < 4) {
            report("No usable corner movement at $r.")
            return
        }
        report("Resize $r from $start to $end bottom=$bottom.")
        gesture(s, g, c, start.toFloat(), (r.bottom - 2).toFloat(),
            end.toFloat(), bottom.toFloat(), 650L) {
            verifyResize(s, g, c, step, 10)
        }
    }

    // Measured on One UI, landscape 3120 x 1440. Each drag uses fresh task bounds.
    private fun resizeLandscape(s: HandlebarService, g: Int, c: Candidate, step: Int) {
        val r = c.bounds
        if (abs(r.width() - LARGE_W) <= 3 && abs(r.height() - LARGE_H) <= 3 && ratioOk()) {
            park(s, g, c)
            return
        }
        if (step >= 6) {
            report("Large layout not reached at $r. Adjust manually.")
            return
        }
        fun drag(x: Int, y: Int, tx: Int, ty: Int) {
            report("Landscape $r: ($x,$y) to ($tx,$ty), target 2352x1323.")
            gesture(s, g, c, x.toFloat(), y.toFloat(), tx.toFloat(), ty.toFloat(), 650L) {
                verifyResize(s, g, c, step, 10)
            }
        }
        val top = screen.y - LARGE_H - 4
        val left = 300
        val handle = dp(s, 12)
        when {
            r.bottom > screen.y && r.height() > screen.y - dp(s, 64) -> {
                // Shorten a rotated window whose bottom corners are inaccessible.
                val y = r.bottom - dp(s, 270)
                if (r.right <= screen.x) drag(r.right - 2, r.top + 2, min(screen.x - 4, r.left + 1450), y)
                else drag(r.left + 2, r.top + 2, r.left + 2, y)
            }
            r.bottom > screen.y || r.left < 0 || r.right > screen.x ||
                r.right - left < dp(s, 220) || r.left > screen.x - LARGE_W - 4 && r.top == top ->
                drag(r.centerX(), r.top + handle, screen.x / 2, dp(s, 56))
            r.top != top || r.left > screen.x - LARGE_W - 4 ->
                drag(r.left + 2, r.top + 2, left + 2, top + 2)
            else -> drag(r.right - 2, r.bottom - 2, r.left + LARGE_W - 2, top + LARGE_H - 2)
        }
    }

    private fun verifyResize(s: HandlebarService, g: Int, before: Candidate, step: Int,
                             retries: Int, previous: Candidate? = null) {
        pilotHandler.postDelayed({
            if (!active(g) || service() !== s || DashPointer.phoneSize(s) != screen) return@postDelayed
            val c = candidate(s, before.pkg)?.takeIf {
                it != before && !full(it.bounds) && reachable(it.bounds) && visible && captureMatches(it.bounds)
            }
            if (c != null && c == previous) resizePopup(s, g, c, step + 1)
            else if (retries > 0) verifyResize(s, g, before, step, retries - 1, c)
            else report("Resize not verified: bounds=${candidate(s, before.pkg)?.bounds} capture=${cw}x$ch.")
        }, 450)
    }

    private fun park(s: HandlebarService, g: Int, c: Candidate) {
        // Samsung floating caption is at the top centre, inside the task's bounds.
        // The exact One UI hitbox is device-dependent; one attempt, then check window/capture.
        val r = c.bounds
        val oldW = cw
        val oldH = ch
        ParkedControl.bind(s, c.pkg)
        report("Trying Samsung right-edge parking at ${oldW}x${oldH}.")
        gesture(s, g, c, r.centerX().toFloat(), (r.top + dp(s, 12)).toFloat(),
            (screen.x - 2).toFloat(), (r.top + dp(s, 12)).toFloat(), 650L) {
            pilotHandler.postDelayed({
                if (!active(g)) return@postDelayed
                val parked = candidate(s, c.pkg, focus = false)
                val b = parked?.bounds
                val strip = if (b == null) -1 else minOf(b.right, screen.x) - maxOf(b.left, 0)
                val atEdge = b != null && b.right >= screen.x - dp(s, 4) &&
                    strip in 1..maxOf(dp(s, 48), oldW / 4)
                val sizeKept = closeEnough(cw, oldW) && closeEnough(ch, oldH)
                if (visible && sizeKept && (atEdge || b == null)) ParkedControl.ready()
                if (visible && atEdge && sizeKept) report("Popup at right edge; capture ${cw}x${ch} retained. Check dash.")
                else if (b == null && visible && sizeKept) report("Share visible at ${cw}x${ch}. Check edge strip and dash. Samsung no longer reports bounds.")
                else report("Parking not confirmed: bounds=$b visibleStrip=$strip visible=$visible capture=${cw}x${ch}; adjust manually.")
            }, 900)
        }
    }
}