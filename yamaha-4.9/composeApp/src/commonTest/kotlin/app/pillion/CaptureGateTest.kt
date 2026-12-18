package app.pillion

import app.pillion.core.CaptureGate
import kotlin.test.*

class CaptureGateTest {
    private var time = 0L
    private val gate = CaptureGate { time }
    private val token = Any()

    @Test fun duplicateConsentAndCancel() {
        assertTrue(gate.begin())
        assertFalse(gate.begin())
        gate.finish()
        assertTrue(gate.begin())
    }
    @Test fun missingCallbackNeverExpires() {
        gate.stopping()
        gate.retire(token)
        gate.destroyed()
        time = 60000
        gate.stopped(Any())
        assertFalse(gate.begin())
        gate.stopped(token)
        time += 1999
        assertFalse(gate.begin())
        time++
        assertTrue(gate.begin())
    }
    @Test fun callbackBeforeDestroy() {
        gate.stopping()
        gate.retire(token)
        gate.stopped(token)
        time = 5000
        assertFalse(gate.begin())
        gate.destroyed()
        assertFalse(gate.begin())
        time += 2000
        assertTrue(gate.begin())
    }
}

class TrialFrameTest {
    private val capture = Any()
    private val stream = Any()
    private fun timeout(active: Any? = capture, callback: Any? = stream, ready: Boolean = false, stopping: Boolean = false) =
        app.pillion.core.missingTrialFrame(capture, active, stream, callback, ready, stopping)

    @Test fun onlyMissingFrameStopsActiveRequest() {
        assertTrue(timeout())
        assertFalse(timeout(ready = true))
        assertFalse(timeout(stopping = true))
    }

    @Test fun delayedTimeoutCannotStopNextStream() {
        assertFalse(timeout(active = Any()))
        assertFalse(timeout(callback = Any()))
        assertFalse(timeout(active = null))
        assertFalse(timeout(callback = null))
    }
}
