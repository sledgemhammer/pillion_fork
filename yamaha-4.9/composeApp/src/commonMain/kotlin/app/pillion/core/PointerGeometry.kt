package app.pillion.core

import kotlin.math.abs

/** Normalised coordinates stay inside the captured pixels, excluding black bars. */
data class PointerPoint(val x: Float = .5f, val y: Float = .5f) {
    fun move(direction: PresetAction, step: Float, area: PointerArea): PointerPoint {
        val dx = when (direction) { PresetAction.LEFT -> -step; PresetAction.RIGHT -> step; else -> 0f }
        val dy = when (direction) { PresetAction.UP -> -step; PresetAction.DOWN -> step; else -> 0f }
        return PointerPoint((x + dx / area.w).coerceIn(0f, 1f), (y + dy / area.h).coerceIn(0f, 1f))
    }
}

data class PointerArea(val left: Float, val top: Float, val w: Float, val h: Float) {
    fun map(p: PointerPoint) = PointerPoint(left + (w - 1) * p.x, top + (h - 1) * p.y)
    fun matches(width: Int, height: Int) = abs(w - width) <= 2 && abs(h - height) <= 2
    fun fitsInside(width: Int, height: Int) =
        left >= 0 && top >= 0 && w > 0 && h > 0 && left + w <= width && top + h <= height

    companion object {
        fun fit(width: Int, height: Int, sourceWidth: Int, sourceHeight: Int): PointerArea? {
            if (minOf(width, height, sourceWidth, sourceHeight) <= 0) return null
            val scale = minOf(width.toFloat() / sourceWidth, height.toFloat() / sourceHeight)
            val w = sourceWidth * scale
            val h = sourceHeight * scale
            return PointerArea((width - w) / 2, (height - h) / 2, w, h)
        }

        fun target(sw: Int, sh: Int, cw: Int, ch: Int, window: PointerArea?): PointerArea? {
            if (minOf(sw, sh, cw, ch) <= 0) return null
            val screen = PointerArea(0f, 0f, sw.toFloat(), sh.toFloat())
            if (screen.matches(cw, ch)) return screen
            return window?.takeIf { it.fitsInside(sw, sh) && it.matches(cw, ch) }
        }
    }
}

fun pointerStep(speed: Int, heldMs: Long): Float =
    (speed.coerceIn(1, 5) * 2f + 1f) * (1f + ((heldMs - 350L) / 650f).coerceIn(0f, 2f))

fun pointerDirection(name: String?) = when (name) {
    "PRESET_2" -> PresetAction.LEFT
    "PRESET_3" -> PresetAction.RIGHT
    "PRESET_4" -> PresetAction.UP
    "PRESET_5" -> PresetAction.DOWN
    else -> null
}
