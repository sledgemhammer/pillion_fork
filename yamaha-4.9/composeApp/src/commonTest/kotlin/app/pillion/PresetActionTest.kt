package app.pillion

import app.pillion.core.PresetAction
import app.pillion.core.canForwardPreset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PresetActionTest {
    @Test fun windowLabelsLimitLoggedNames() {
        assertEquals("Motorize", app.pillion.core.windowLabel("com.garmin.android.apps.motorize"))
        assertEquals("Flitsmeister", app.pillion.core.windowLabel("nl.flitsmeister"))
        assertEquals("other", app.pillion.core.windowLabel("private.app"))
        assertEquals("unknown", app.pillion.core.windowLabel(null))
    }

    @Test fun threeRightPressCyclesProduceThreeActions() {
        val events = listOf("BUTTONDOWN", "BUTTONUP", "SHORT")
        val sequence = events + events + events + listOf("BUTTONDOWN", "LONG", "BUTTONUP")
        assertEquals(List(3) { PresetAction.RIGHT },
            sequence.mapNotNull { PresetAction.fromSdl("PRESET_3", it) })
    }

    @Test fun disconnectedAndLockedHaveDistinctReasons() {
        assertEquals("service disconnected", app.pillion.core.forwardingBlock(false, true, true, true, false))
        assertEquals("locked", app.pillion.core.forwardingBlock(true, true, true, true, true))
        assertNull(app.pillion.core.forwardingBlock(true, true, true, true, false))
    }

    @Test fun autoSubscribeOnlyOnceAfterVideoAndFullHmi() {
        fun ready(frame: Boolean = true, full: Boolean = true, live: Boolean = true,
                  sent: Boolean = false, controls: Boolean = true, diagnostics: Boolean = true) =
            app.pillion.core.shouldSubscribePresets(frame, full, live, sent, controls, diagnostics)
        assertEquals(false, ready(frame = false))
        assertEquals(false, ready(full = false))
        assertEquals(false, ready(live = false))
        assertEquals(false, ready(sent = true))
        assertEquals(false, ready(controls = false, diagnostics = false))
        assertEquals(true, ready(controls = false))
        assertEquals(true, ready(diagnostics = false))
        assertEquals(true, ready())
    }

    @Test fun onlyUnlockedLiveMirrorsCanForward() {
        for (mask in 0..31) {
            val result = canForwardPreset(
                enabled = mask and 1 != 0, broadcasting = mask and 2 != 0,
                hasProjection = mask and 4 != 0, interactive = mask and 8 != 0,
                locked = mask and 16 != 0,
            )
            assertEquals(mask == 15, result, "gate mask $mask")
        }
    }

    @Test fun onlyCompletedShortPresetsActuate() {
        PresetAction.entries.forEachIndexed { index, expected ->
            val name = "PRESET_$index"
            assertEquals(expected, PresetAction.fromSdl(name, "SHORT"))
            for (mode in listOf("LONG", "BUTTONDOWN", "BUTTONUP", null))
                assertNull(PresetAction.fromSdl(name, mode))
        }
        for (name in listOf("PRESET_7", "OK", "CUSTOM_BUTTON", null))
            assertNull(PresetAction.fromSdl(name, "SHORT"))
    }
}
