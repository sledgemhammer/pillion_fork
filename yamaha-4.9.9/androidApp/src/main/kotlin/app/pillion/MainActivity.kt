package app.pillion

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import app.pillion.android.AndroidDashSetup
import app.pillion.android.AndroidMirrorController
import app.pillion.android.AndroidSettingsStore
import app.pillion.android.AdbPairingCoordinator
import app.pillion.android.CaptureService
import app.pillion.android.GitHubUpdateChecker
import app.pillion.android.SdlMirrorController
import app.pillion.android.sdl.ProjectionHolder
import app.pillion.android.sdl.DashPointer
import app.pillion.android.sdl.HandlebarService
import app.pillion.android.sdl.SdlExperiments
import app.pillion.android.sdl.SdlService
import app.pillion.core.AppInfo
import app.pillion.core.MirrorController
import app.pillion.core.MirrorSettings
import app.pillion.core.headunit.HeadUnitProfile
import app.pillion.core.headunit.registerBuiltInHeadUnits
import app.pillion.ui.App

/**
 * Owns the Android framework plumbing for a session: runtime permissions, the MediaProjection consent
 * dialog, and starting/stopping the right foreground service for the selected head unit — the NaviLite
 * [CaptureService] (Bluetooth) or the [SdlService] (USB). The Compose UI only sees [MirrorController].
 */
class MainActivity : ComponentActivity() {

    override fun onResume() {
        super.onResume()
        app.pillion.android.sdl.LandscapeLock.sync(this)
        app.pillion.android.sdl.BikeInputBridge.attach(this)
    }

    override fun onPause() {
        app.pillion.android.sdl.BikeInputBridge.detach(this)
        super.onPause()
    }

    private var pendingSettings = MirrorSettings()
    private var pendingSdl = false // whether the in-flight projection grant is for the SDL/USB path
    private val settingsStore by lazy { AndroidSettingsStore(applicationContext) }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (pendingSdl) {
            if (!ProjectionHolder.gate.pending) return@registerForActivityResult
            val granted = result.resultCode == RESULT_OK && data != null
            ProjectionHolder.trace("consent granted=$granted service=${HandlebarService.connected.value}")
            if (!granted) ProjectionHolder.gate.finish()
        }
        if (result.resultCode == RESULT_OK && data != null) {
            if (pendingSdl) {
                // SDL path: hand the capture grant to the SDL stack; the session connects on USB attach
                // (or now, if the bike is already plugged in) and mirrors once the dash activates us.
                ProjectionHolder.resultCode = result.resultCode
                ProjectionHolder.resultData = data
                runCatching { startSdlService() }.onFailure {
                    ProjectionHolder.resultData = null
                    ProjectionHolder.resultCode = 0
                    ProjectionHolder.gate.finish()
                    warn("SDL start failed: ${it.javaClass.simpleName}")
                }
            } else {
                CaptureService.resultCode = result.resultCode
                CaptureService.resultData = data
                val intent = Intent(this, CaptureService::class.java)
                    .putExtra(CaptureService.EXTRA_QUALITY, pendingSettings.quality)
                    .putExtra(CaptureService.EXTRA_MAX_FPS, pendingSettings.maxFps)
                    .putExtra(CaptureService.EXTRA_DASH_ENABLED, settingsStore.dashEnabled())
                    .putExtra(CaptureService.EXTRA_DASH_WIDTH, pendingSettings.dashResolution.width)
                    .putExtra(CaptureService.EXTRA_DASH_HEIGHT, pendingSettings.dashResolution.height)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
                else startService(intent)
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.all { it }) requestProjection()
        else if (pendingSdl) ProjectionHolder.gate.finish()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) AdbPairingCoordinator.start(applicationContext)
    }

    private lateinit var dashSetup: AndroidDashSetup

    override fun onDestroy() {
        if (::dashSetup.isInitialized) dashSetup.close()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingSdl = savedInstanceState?.getBoolean("pendingSdl") == true
        registerBuiltInHeadUnits()
        val updateChecker = GitHubUpdateChecker(AppInfo.REPO)
        dashSetup = AndroidDashSetup(
            context = applicationContext,
            requestNotificationPermission = ::requestNotificationPermission,
        )
        setContent { App(::controllerFor, updateChecker, settingsStore, dashSetup) { app.pillion.android.sdl.SdlExperimentsPanel() }; app.pillion.android.sdl.ParkedLauncher() }
    }

    /** Resolve the [MirrorController] for the selected head unit (DIP — the UI doesn't know which). */
    private fun controllerFor(profile: HeadUnitProfile): MirrorController =
        if (profile.requiresUsb) {
            SdlMirrorController(
                onStart = { settings -> prepareSdl(settings) },
                onStop = ::stopSdl,
            )
        } else {
            AndroidMirrorController(
                onStart = { settings -> if (!ProjectionHolder.gate.pending) { pendingSdl = false; startMirroring(settings) } },
                onStop = ::stopMirroring,
            )
        }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("pendingSdl", pendingSdl)
        super.onSaveInstanceState(outState)
    }

    private fun warn(message: String) {
        ProjectionHolder.trace(message)
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
    }

    private fun prepareSdl(settings: MirrorSettings, allowDisconnected: Boolean = false) {
        if (ProjectionHolder.gate.blocked()) {
            warn("Screen sharing is starting or stopping. Please wait and try again.")
            return
        }
        if (ProjectionHolder.projection != null || ProjectionHolder.resultData != null) {
            stopSdl()
            warn("Closing previous capture. Wait for sharing to stop, then try again.")
            return
        }
        val connected = HandlebarService.connected.value
        ProjectionHolder.trace("preflight service=$connected override=$allowDisconnected")
        if (!allowDisconnected && !connected && DashPointer.mouse(this) && SdlExperiments.controlButtons(this)) {
            android.app.AlertDialog.Builder(this)
                .setTitle("Handlebar disconnected")
                .setMessage("Pointer clicks are unavailable. Enable Pillion Test · Handlebar in Accessibility, then start again.")
                .setPositiveButton("Accessibility") { _, _ ->
                    startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                .setNeutralButton("Mirror anyway") { _, _ -> prepareSdl(settings, true) }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            return
        }
        if (!ProjectionHolder.gate.begin()) return
        pendingSdl = true
        startMirroring(settings)
    }

    private fun startMirroring(settings: MirrorSettings) {
        pendingSettings = settings
        val missing = requiredPermissions().filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) requestProjection() else permissionLauncher.launch(missing.toTypedArray())
    }

    private fun requestProjection() {
        val mpm = getSystemService(MediaProjectionManager::class.java)
        if (pendingSdl) {
            if (!ProjectionHolder.gate.pending) return
            ProjectionHolder.trace("request consent")
        }
        runCatching {
            // Android alone asks for the capture scope. Guard both modes.
            if (pendingSdl) ProjectionHolder.guardFirstFrame = Build.VERSION.SDK_INT >= 34
            val request = mpm.createScreenCaptureIntent()
            projectionLauncher.launch(request)
        }.onFailure {
            if (pendingSdl) ProjectionHolder.gate.finish()
            warn("Capture request failed: ${it.javaClass.simpleName}")
        }
    }

    private fun stopMirroring() {
        startService(Intent(this, CaptureService::class.java).setAction(CaptureService.ACTION_STOP))
    }

    private fun startSdlService() {
        val intent = Intent(this, SdlService::class.java)
            .putExtra(SdlService.EXTRA_APP_ID, SdlService.APP_ID_GARMIN)
            .putExtra(SdlService.EXTRA_MIRROR, true)
            // Wireless: when a TCP host is configured, the SDL session streams over Wi-Fi to the
            // bike's SDL endpoint instead of USB AOA.
            .apply {
                pendingSettings.tcpHost?.let { host ->
                    putExtra(SdlService.EXTRA_TCP_HOST, host)
                    putExtra(SdlService.EXTRA_TCP_PORT, pendingSettings.tcpPort)
                }
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
    }

    private fun stopSdl() {
        ProjectionHolder.gate.stopping()
        ProjectionHolder.trace("stop requested")
        // ACTION_STOP (not stopService) so the service latches "user stopped" and the receiver won't
        // auto-revive it while the USB cable is still connected.
        startService(Intent(this, SdlService::class.java).setAction(SdlService.ACTION_STOP))
    }

    private fun requiredPermissions(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
