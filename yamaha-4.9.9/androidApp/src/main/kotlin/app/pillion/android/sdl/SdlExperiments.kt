package app.pillion.android.sdl

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow

internal object SdlExperiments {
    const val REQUESTING_FUEL = "Requesting fuel data…"
    private const val SHOW_BUTTONS = "show_buttons"
    private const val CONTROL_BUTTONS = "control_buttons"
    val buttons = MutableStateFlow<List<String>>(emptyList())
    val fuel = MutableStateFlow("Join an SDL session to test fuel.")
    var requestFuel: (() -> Unit)? = null
    var checkButtons: (() -> Unit)? = null
    var requestButtons: (() -> Unit)? = null
    val subscriptions = MutableStateFlow<Map<String, String>>(emptyMap())

    private fun prefs(context: Context) = context.getSharedPreferences("sdl_experiments", Context.MODE_PRIVATE)

    fun showButtons(context: Context) = prefs(context).getBoolean(SHOW_BUTTONS, true)
    fun controlButtons(context: Context) = prefs(context).getBoolean(CONTROL_BUTTONS, true)

    fun setControlButtons(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(CONTROL_BUTTONS, enabled).apply()
        if (enabled) checkButtons?.invoke() else DashPointer.stop()
    }

    fun setShowButtons(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(SHOW_BUTTONS, enabled).apply()
        if (enabled) checkButtons?.invoke()
        if (!enabled) buttons.value = emptyList()
    }

    fun recordButton(context: Context, name: String?, mode: String?) {
        if (!showButtons(context)) return
        val entry = "${android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis())} · ${name ?: "Unknown"} · ${mode ?: "unknown"}"
        buttons.value = (listOf(entry) + buttons.value).take(30)
    }
}

@Composable
internal fun SdlExperimentsPanel() {
    val context = LocalContext.current
    var show by remember { mutableStateOf(SdlExperiments.showButtons(context)) }
    var control by remember { mutableStateOf(SdlExperiments.controlButtons(context)) }
    var mouse by remember { mutableStateOf(DashPointer.mouse(context)) }
    var speed by remember { mutableStateOf(DashPointer.speed(context)) }
    androidx.compose.runtime.LaunchedEffect(context) {
        ScreenAwake.load(context)
        PopupPilot.load(context)
    }
    val awake by ScreenAwake.enabled.collectAsState()
    val awakeStatus by ScreenAwake.status.collectAsState()
    val park by PopupPilot.enabled.collectAsState()
    val parkStatus by PopupPilot.status.collectAsState()
    val fixed by LandscapeLock.enabled.collectAsState()
    val landscapeStatus by LandscapeLock.status.collectAsState()
    val connected by HandlebarService.connected.collectAsState()
    val actions by HandlebarService.available.collectAsState()
    val results by HandlebarService.results.collectAsState()
    var overlayAllowed by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var writeAllowed by remember { mutableStateOf(Settings.System.canWrite(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        overlayAllowed = Settings.canDrawOverlays(context)
        writeAllowed = Settings.System.canWrite(context)
        LandscapeLock.sync(context)
    }
    fun openPermission(action: String) {
        val intent = Intent(action)
        if (action != Settings.ACTION_ACCESSIBILITY_SETTINGS) intent.data = Uri.parse("package:${context.packageName}")
        runCatching { permission.launch(intent) }.onFailure {
            android.widget.Toast.makeText(context, "Open this permission in Android settings", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val log by app.pillion.core.Logger.connectionLog.collectAsState()
    val buttons by SdlExperiments.buttons.collectAsState()
    val fuel by SdlExperiments.fuel.collectAsState()
    val subscriptions by SdlExperiments.subscriptions.collectAsState()

    Column(Modifier.padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Pillion Test · SDL 4.9.9", style = MaterialTheme.typography.titleMedium)
        Text("Connect Bluetooth, wait for MyRide-Link, then join the bike Wi-Fi in Android. Retry if needed.")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Keep screen on during mirroring", Modifier.weight(1f))
            Switch(awake, { ScreenAwake.set(context, it) })
        }
        if (awakeStatus.isNotEmpty()) Text(awakeStatus, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("One app · Samsung popup parking (test)", Modifier.weight(1f))
            Switch(park, { on -> PopupPilot.set(context, on) })
        }
        if (park) {
            Text("Applies at next Start. Choose One app in Android. Confirm the detected app once at standstill. On the S24 Ultra, start with the phone upright and the selected app fullscreen. Pillion requests 2352 × 1323 through the app launcher, then parks the window. Recents is the fallback. Home or rotation can change the layout. Use the app launcher instead of Home. Mouse mode targets only accessible controls in the parked window. Back and D-pad are blocked.", style = MaterialTheme.typography.bodySmall)
        }
        if (parkStatus.isNotEmpty()) Text(parkStatus, style = MaterialTheme.typography.bodySmall)
        if (control && mouse && !connected) {
            Text("Handlebar disconnected. Pointer clicks unavailable.", color = MaterialTheme.colorScheme.error)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Fixed landscape during mirroring", Modifier.weight(1f))
            Switch(fixed, { on ->
                LandscapeLock.set(context, on)
                if (on && !overlayAllowed) openPermission(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            })
        }
        if (fixed) {
            Text("The overlay requests landscape without receiving taps. Some apps may enforce portrait.", style = MaterialTheme.typography.bodySmall)
            if (!overlayAllowed) Button(onClick = { openPermission(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }) {
                Text("Allow Appear on top")
            }
            if (!writeAllowed) Button(onClick = { openPermission(Settings.ACTION_MANAGE_WRITE_SETTINGS) }) {
                Text("Also allow rotation lock")
            }
            if (landscapeStatus.isNotEmpty()) Text(landscapeStatus, style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Enable handlebar input", Modifier.weight(1f))
            Switch(control, { on ->
                control = on
                SdlExperiments.setControlButtons(context, on)
            })
        }
        Text(if (connected) "Handlebar service connected" else "Handlebar service disconnected",
            style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (mouse) "Mouse pointer" else "D-pad", Modifier.weight(1f))
            Switch(mouse, { on ->
                mouse = on
                DashPointer.mode(context, on)
            })
        }
        if (mouse) {
            Text("Pointer speed · $speed / 5")
            androidx.compose.material3.Slider(value = speed.toFloat(), valueRange = 1f..5f, steps = 3,
                onValueChange = { value ->
                    speed = kotlin.math.round(value).toInt()
                    DashPointer.setSpeed(context, speed)
                })
            Text("2–5 move · hold to accelerate · 1 tap or hold for a long press · 0 Back · 6 centre. The pointer appears on the Yamaha only. Keep the shared app visible and in focus.",
                style = MaterialTheme.typography.bodySmall)
            Text("The accessibility service uses window bounds and sends taps to your phone. Yellow marks a sent tap. Switch Mouse off to use D-pad.",
                style = MaterialTheme.typography.bodySmall)
        } else {
            Text("0 Back · 1 OK · 2/3 Left/Right · 4/5 Up/Down · 6 Recents. In Pillion, 6 is Tab.",
                style = MaterialTheme.typography.bodySmall)
        }
        Button(onClick = { openPermission(Settings.ACTION_ACCESSIBILITY_SETTINGS) }) {
            Text(if (connected) "Manage accessibility service" else "Connect Pillion Test · Handlebar")
        }
        Text("Window labels identify Motorize, Flitsmeister or Pillion. Android accepted does not confirm an action in the app.",
            style = MaterialTheme.typography.bodySmall)
        if (connected) Text(actions, style = MaterialTheme.typography.bodySmall)
        results.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        Text(log.lastOrNull() ?: "No SDL activity yet.", style = MaterialTheme.typography.bodySmall)
        Button(enabled = log.isNotEmpty(), onClick = {
            val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Pillion Test SDL 4.9.9", log.joinToString("\n")))
            android.widget.Toast.makeText(context, "SDL log copied", android.widget.Toast.LENGTH_SHORT).show()
        }) { Text("Copy SDL log") }
        Text("Presets activate automatically after the first mirror frame and full dashboard activation.", style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Show received handlebar buttons", Modifier.weight(1f))
            Switch(show, { show = it; SdlExperiments.setShowButtons(context, it) })
        }
        if (show) {
            if (buttons.isEmpty()) Text("No button events received yet.")
            buttons.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        if (show || control) {
            Button(onClick = {
                val request = SdlExperiments.requestButtons
                if (request == null) {
                    SdlExperiments.subscriptions.value = mapOf("Session" to "Start projection first.")
                } else request()
            }) {
                Text("Retry preset subscriptions")
            }
            subscriptions.forEach { (name, result) ->
                Text("$name · $result", style = MaterialTheme.typography.bodySmall)
            }
        }
        Button(onClick = {
            val request = SdlExperiments.requestFuel
            if (request == null) SdlExperiments.fuel.value = "Start Pillion projection and select navigation on the dashboard."
            else request()
        }, enabled = fuel != SdlExperiments.REQUESTING_FUEL) {
            Text("Read fuel level")
        }
        Text(fuel, style = MaterialTheme.typography.bodySmall)
    }
}
