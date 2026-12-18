package app.pillion.core

/** Main thread only. A timeout is never proof Android released a projection. */
class CaptureGate(private val now: () -> Long) {
    var pending = false
        private set
    private var retiring: Any? = null
    private var destroying = false
    private var readyAt = 0L

    fun blocked() = pending || retiring != null || destroying || now() < readyAt
    fun begin(): Boolean {
        if (blocked()) return false
        pending = true
        return true
    }
    fun finish() { pending = false }
    fun stopping() { destroying = true; finish() }
    fun retire(token: Any) { retiring = token }
    fun stopped(token: Any) {
        if (retiring !== token) return
        retiring = null
        readyAt = now() + 2000
    }
    fun destroyed() {
        if (destroying) readyAt = now() + 2000
        destroying = false
    }
}

/** Only the pending video request that armed the timeout can stop its projection. */
fun missingTrialFrame(
    requestedCapture: Any, currentCapture: Any?, requestedStream: Any, currentStream: Any?,
    frameReady: Boolean, stopping: Boolean,
): Boolean = !stopping && !frameReady && requestedCapture === currentCapture && requestedStream === currentStream
