package app.pillion.android.sdl

import android.content.Context
import android.graphics.*
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.View
import app.pillion.core.*

/** Lives on the main looper. Coordinates are fractions of the captured content, not the black bars. */
internal object DashPointer {
    private val handler = Handler(Looper.getMainLooper())
    private var view: DashPointerView? = null
    private var pos = PointerPoint()
    private var cw = 0
    private var ch = 0
    private var visible = false
    private var held: String? = null
    private var since = 0L
    private var lastRaw: String? = null
    private var lastRawAt = 0L
    private var flashUntil = 0L
    private var shown = false
    private var okArmed = false
    private var okHandled = false
    private var factor = 3
    private fun prefs(c: Context) = c.getSharedPreferences("sdl_experiments", Context.MODE_PRIVATE)
    fun mouse(c: Context) = prefs(c).getBoolean("mouse43", true)
    fun speed(c: Context) = prefs(c).getInt("pointerSpeed", 3).coerceIn(1,5)
    fun setSpeed(c: Context, speed: Int) {
        factor = speed.coerceIn(1,5)
        prefs(c).edit().putInt("pointerSpeed", factor).apply()
    }
    fun mode(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("mouse43", on).apply()
        stop()
        if (on && !PopupPilot.blockControls && SdlExperiments.controlButtons(c)) reveal()
        log("mouse=$on")
    }

    @Suppress("DEPRECATION")
    fun phoneSize(c: Context): Point = Point().also {
        c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.getRealSize(it)
    }
    private fun log(msg: String) = Logger.d("sdl controls: pointer $msg")

    fun begin(c: Context) {
        stop()
        pos = PointerPoint()
        val size = phoneSize(c)
        cw = size.x
        ch = size.y
        visible = Build.VERSION.SDK_INT < 34
        factor = speed(c)
    }
    fun resize(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        if (cw != w || ch != h) stop()
        cw = w
        ch = h
        log("capture=${w}x$h")
        refresh()
    }
    fun visibility(on: Boolean) {
        visible = on
        log("capture visible=$on")
        if (on) refresh() else stop()
    }
    fun bind(v: DashPointerView) {
        view = v
        refresh()
    }
    fun unbind(v: DashPointerView?) {
        if (v !== view) return
        stop()
        view = null
    }
    private fun refresh() {
        val c = view?.context ?: return
        if (!PopupPilot.blockControls && visible && mouse(c) && SdlExperiments.controlButtons(c)) reveal()
    }
    private fun area(v: View) = PointerArea.fit(v.width, v.height, cw, ch)
    private val hide = Runnable {
        shown = false
        view?.invalidate()
    }
    private val unflash = Runnable { view?.invalidate() }
    private fun reveal() {
        shown = true
        view?.invalidate()
        handler.removeCallbacks(hide)
        handler.postDelayed(hide, 5000)
    }
    // stop() cancels held keys and hides the arrow, but preserves pos.
    fun resumeParked() {
        val c = view?.context ?: return
        if (visible && PopupPilot.pointerReady() && mouse(c) && SdlExperiments.controlButtons(c)) {
            reveal()
            log("resumed ${location()}")
        }
    }

    fun stop() {
        held = null
        lastRaw = null
        okArmed = false
        okHandled = false
        flashUntil = 0
        handler.removeCallbacks(repeatMove)
        handler.removeCallbacks(hide)
        handler.removeCallbacks(unflash)
        hide.run()
    }
    private fun move(key: String, ms: Long) {
        val v = view ?: return
        val box = area(v) ?: return
        val direction = pointerDirection(key) ?: return
        val distance = pointerStep(factor, ms) * v.width / 640f
        pos = pos.move(direction, distance, box)
        reveal()
    }
    private val repeatMove = object : Runnable {
        override fun run() {
            val key = held ?: return
            val elapsed = SystemClock.uptimeMillis() - since
            if (elapsed > 5000 || !visible || view == null ||
                SdlSessionState.state.value != MirrorState.Broadcasting || ProjectionHolder.projection == null) {
                held = null
                return
            }
            move(key, elapsed)
            handler.postDelayed(this, 40)
        }
    }
    private fun location(): String {
        val p = view?.let { area(it)?.map(pos) } ?: return "dash unavailable"
        return "dash=(${p.x.toInt()},${p.y.toInt()})"
    }

    fun raw(name: String?, event: String?): String {
        if (PopupPilot.blockControls && !PopupPilot.pointerReady()) return "skipped=parked input unavailable"
        if (name == null || !visible || view == null) return "skipped=hidden"
        val now = SystemClock.uptimeMillis()
        if (name == "PRESET_1" && event == "BUTTONDOWN") {
            okArmed = true
            okHandled = false
            reveal()
        }
        if (pointerDirection(name) == null) return "raw-only"
        when (event) {
            "BUTTONDOWN" -> {
                if (held == name) return "already moving"
                handler.removeCallbacks(repeatMove)
                held = name
                since = now
                move(name, 0)
                handler.postDelayed(repeatMove, 320)
            }
            "BUTTONUP" -> if (held == name) {
                held = null
                handler.removeCallbacks(repeatMove)
            }
            else -> return "raw-only"
        }
        lastRaw = name
        lastRawAt = now
        return location()
    }

    fun press(c: Context, name: String?, mode: String?, seq: Long): String {
        if (PopupPilot.blockControls && !PopupPilot.pointerReady()) return "skipped=parked input unavailable"
        if (!visible || view?.isAttachedToWindow != true || ProjectionHolder.projection == null ||
            SdlSessionState.state.value != MirrorState.Broadcasting) return "skipped=mirror not visible"
        if (mode != "SHORT" && mode != "LONG") return "skipped=unknown mode"
        if (name == "PRESET_1") {
            if (!okArmed || okHandled) return "skipped=no fresh OK down"
            okHandled = true
            okArmed = false
            held = null
            handler.removeCallbacks(repeatMove)
            val result = if (PopupPilot.blockControls) ParkedControl.click(pos, mode == "LONG") else HandlebarService.tap(c, pos, cw, ch, mode == "LONG", seq)
            if (result.startsWith("tap=sent")) {
                flashUntil = SystemClock.uptimeMillis() + 330
                handler.removeCallbacks(unflash)
                handler.postDelayed(unflash, 350)
            }
            reveal()
            return "${location()} $result"
        }
        if (pointerDirection(name) != null && name != null) {
            if (mode == "SHORT" && held != name &&
                (lastRaw != name || SystemClock.uptimeMillis() - lastRawAt > 600)) move(name, 0)
            return location()
        }
        if (mode != "SHORT") return "skipped=long"
        return when (name) {
            "PRESET_0" -> if (PopupPilot.blockControls) "skipped=global back blocked" else BikeInputBridge.dispatchBikeButton(c, name, mode)
            "PRESET_6" -> {
                stop()
                pos = PointerPoint()
                reveal()
                "center ${location()}"
            }
            else -> "skipped=unmapped"
        }
    }

    fun draw(v: DashPointerView, canvas: Canvas, paint: Paint, path: Path) {
        if (v !== view || !shown || !visible) return
        val p = area(v)?.map(pos) ?: return
        val scale = v.width / 640f
        canvas.save()
        canvas.translate(p.x, p.y)
        canvas.scale(scale, scale)
        if (SystemClock.uptimeMillis() < flashUntil) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = Color.YELLOW
            canvas.drawCircle(0f,0f,13f,paint)
        }
        canvas.scale(if (p.x > v.width - 22*scale) -1f else 1f, if (p.y > v.height - 26*scale) -1f else 1f)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawPath(path,paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.8f
        paint.color = Color.BLACK
        canvas.drawPath(path,paint)
        canvas.restore()
    }
}

internal class DashPointerView(context: Context) : View(context) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    private val arrow = Path().apply {
        moveTo(0f,0f); lineTo(2f,19f); lineTo(6.5f,14.5f); lineTo(11f,23f)
        lineTo(15f,21f); lineTo(10f,13f); lineTo(17f,13f); close()
    }
    override fun onDraw(canvas: Canvas) = DashPointer.draw(this, canvas, brush, arrow)
}