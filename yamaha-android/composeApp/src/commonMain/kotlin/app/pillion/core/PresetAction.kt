package app.pillion.core

enum class PresetAction {
    BACK, OK, LEFT, RIGHT, UP, DOWN, NEXT;

    companion object {
        fun fromSdl(name: String?, mode: String?): PresetAction? {
            if (mode != "SHORT") return null
            return when (name) {
                "PRESET_0" -> BACK
                "PRESET_1" -> OK
                "PRESET_2" -> LEFT
                "PRESET_3" -> RIGHT
                "PRESET_4" -> UP
                "PRESET_5" -> DOWN
                "PRESET_6" -> NEXT
                else -> null
            }
        }
    }
}

/** Outside Pillion only a live, unlocked, explicitly enabled mirror can forward a press. */
fun canForwardPreset(enabled: Boolean, broadcasting: Boolean, hasProjection: Boolean,
                     interactive: Boolean, locked: Boolean): Boolean =
    forwardingBlock(enabled, broadcasting, hasProjection, interactive, locked) == null

fun forwardingBlock(connected: Boolean, broadcasting: Boolean, hasProjection: Boolean,
                    interactive: Boolean, locked: Boolean): String? = when {
    !connected -> "service disconnected"
    !broadcasting -> "not broadcasting"
    !hasProjection -> "no projection"
    !interactive -> "screen off"
    locked -> "locked"
    else -> null
}

fun windowLabel(pkg: String?): String = when (pkg) {
    "com.garmin.android.apps.motorize" -> "Motorize"
    "nl.flitsmeister" -> "Flitsmeister"
    "app.pillion.yamahalab" -> "Pillion"
    null, "" -> "unknown"
    else -> "other"
}

fun shouldSubscribePresets(firstFrame: Boolean, fullHmi: Boolean, broadcasting: Boolean,
                           requested: Boolean, controls: Boolean, diagnostics: Boolean): Boolean =
    firstFrame && fullHmi && broadcasting && !requested && (controls || diagnostics)
