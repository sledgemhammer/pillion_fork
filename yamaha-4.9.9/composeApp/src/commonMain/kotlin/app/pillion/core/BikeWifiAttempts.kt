package app.pillion.core

/** One series per stable Bluetooth connection. */
class BikeWifiAttempts {
    private var remaining = 3
    fun next(): Int? = if (remaining > 0) 4 - remaining-- else null
    fun finish() { remaining = 0 }
}

class BikeLink {
    private var since: Long? = null
    private var triggered = false
    fun sample(connected: Boolean, now: Long): Boolean {
        if (!connected) {
            since = null
            triggered = false
            return false
        }
        if (since == null) since = now
        if (triggered || now - since!! < 5000L) return false
        triggered = true
        return true
    }
}

fun sameBikeSsid(expected: String, actual: String?) =
    expected.isNotBlank() && expected == actual
