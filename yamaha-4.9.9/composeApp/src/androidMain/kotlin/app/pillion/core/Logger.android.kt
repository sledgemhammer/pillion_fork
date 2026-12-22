package app.pillion.core

import android.util.Log
import java.io.File
import java.util.concurrent.Executors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object Logger {
    private const val TAG = "Pillion"
    private val recent = MutableStateFlow<List<String>>(emptyList())
    val connectionLog = recent.asStateFlow()

    private val clock = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private val writer = Executors.newSingleThreadExecutor()
    private var archive: File? = null

    /** Keep only input diagnostics in app-private storage outside Android backups. */
    @Synchronized fun startControlLog(dir: File) {
        if (archive != null) return
        val file = File(dir, "handlebar-4.2.log")
        archive = file
        writer.execute {
            runCatching {
                if (file.exists()) {
                    val previous = file.readLines().takeLast(400)
                    synchronized(this) { recent.value = (previous + recent.value).takeLast(600) }
                }
            }.onFailure { Log.w(TAG, "Reading control log failed", it) }
        }
    }

    @Synchronized private fun record(message: String) {
        if (!(message.startsWith("sdl", true) || message.startsWith("screen mirror") ||
                message.startsWith("dash video surface")) || message.contains("BIKE BUTTON")) return
        val line = "${clock.format(Date())} ${message.take(300).replace('\n', ' ')}"
        recent.value = recent.value.takeLast(599) + line
        if (!message.startsWith("sdl controls:")) return
        val file = archive ?: return
        writer.execute {
            runCatching {
                if (file.length() > 192 * 1024) {
                    file.writeText(file.readLines().takeLast(400).joinToString("\n", postfix = "\n"))
                }
                file.appendText(line + "\n")
            }.onFailure { Log.w(TAG, "Writing control log failed", it) }
        }
    }

    actual fun d(message: String) {
        Log.d(TAG, message)
        record(message)
    }
    actual fun e(message: String, error: Throwable?) {
        Log.e(TAG, message, error)
        record(if (error == null) message else "$message · $error")
    }
}
