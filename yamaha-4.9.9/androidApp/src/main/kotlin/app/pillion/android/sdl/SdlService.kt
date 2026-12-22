package app.pillion.android.sdl

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.usb.UsbManager
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import app.pillion.android.AndroidSettingsStore
import app.pillion.android.DashHelper
import app.pillion.android.DashLockSwitcher
import app.pillion.android.DashStreamScreenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import app.pillion.core.Logger
import app.pillion.core.MirrorState
import com.smartdevicelink.managers.SdlManager
import com.smartdevicelink.managers.SdlManagerListener
import com.smartdevicelink.managers.lifecycle.LifecycleConfigurationUpdate
import com.smartdevicelink.managers.lifecycle.OnSystemCapabilityListener
import com.smartdevicelink.protocol.enums.FunctionID
import com.smartdevicelink.proxy.RPCNotification
import com.smartdevicelink.proxy.RPCResponse
import com.smartdevicelink.proxy.rpc.GetVehicleData
import com.smartdevicelink.proxy.rpc.GetVehicleDataResponse
import com.smartdevicelink.proxy.rpc.SubscribeButton
import com.smartdevicelink.proxy.rpc.enums.ButtonName
import com.smartdevicelink.proxy.rpc.listeners.OnRPCResponseListener
import com.smartdevicelink.proxy.rpc.OnButtonPress
import com.smartdevicelink.proxy.rpc.OnButtonEvent
import com.smartdevicelink.proxy.rpc.OnHMIStatus
import com.smartdevicelink.proxy.rpc.OnTouchEvent
import com.smartdevicelink.proxy.rpc.VideoStreamingCapability
import com.smartdevicelink.proxy.rpc.enums.AppHMIType
import com.smartdevicelink.proxy.rpc.enums.HMILevel
import com.smartdevicelink.proxy.rpc.enums.Language
import com.smartdevicelink.proxy.rpc.enums.SystemCapabilityType
import com.smartdevicelink.proxy.rpc.listeners.OnRPCNotificationListener
import com.smartdevicelink.streaming.video.SdlRemoteDisplay
import com.smartdevicelink.streaming.video.VideoStreamingParameters
import com.smartdevicelink.transport.BaseTransportConfig
import com.smartdevicelink.transport.MultiplexTransportConfig
import com.smartdevicelink.transport.TCPTransportConfig
import com.smartdevicelink.transport.enums.TransportType
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.math.pow
import com.smartdevicelink.util.SystemInfo
import java.util.Vector

/**
 * The SDL "Path B" session: registers with the head unit as an SDL NAVIGATION app and, once the unit
 * activates us (HMI FULL), screen-mirrors the phone over H.264 to the dash. Proven on a real Tracer
 * (see streetcross/sdlprobe). State is published to [SdlSessionState] for the Compose UI.
 *
 * Started by [SdlReceiver] on USB connect (auto, as Garmin Motorize) or explicitly with extras.
 */
class SdlService : Service() {

    private var sdlManager: SdlManager? = null
    private var currentKey: String? = null
    private var autoDiscoveryPending = false
    @Volatile private var videoStarted = false
    @Volatile private var controlsHmiActive = false
    private var mirrorMode = false
    private var hmiFull = false // dash has activated us (FULL/LIMITED) — video may start once we have capture
    @Volatile private var stopping = false // user-initiated stop in progress — resolve async callbacks to Idle, not reconnect
    // Session health (Tracer field hardening, 2026-10): distinguishes a live session from a dead-but
    // non-null sdlManager object, so re-attach/retry logic rebuilds instead of silently no-op'ing.
    private var regOk = false // listener.onStart fired — the head unit accepted this session
    private var sessionFailed = false // transport/registration error seen on the current session
    private var lastBuildAt = 0L
    private var retryCount = 0
    private val retryHandler = Handler(Looper.getMainLooper())
    private var lastAppId: String? = null
    private var lastTcpHost: String? = null
    private var lastTcpPort = 12345
    // v4: when the dash leaves HMI FULL/LIMITED (NONE), stream frames into a dead UI for a while —
    // tear the video down after a 5 s grace so a quick flicker doesn't cut the stream; re-arm on FULL.
    private val videoHandler = Handler(Looper.getMainLooper())
    private val hmiTeardown = Runnable {
        if (!hmiFull && videoStarted) {
            Logger.d("sdl: dash stayed off FULL for 5 s — tearing video down (will re-arm automatically on FULL)")
            try {
                val vsm = sdlManager?.videoStreamManager
                if (vsm != null && vsm.isStreaming) vsm.stopStreaming()
            } catch (t: Throwable) {
                Logger.e("sdl: stopStreaming on HMI NONE err", t)
            }
            videoStarted = false
            SdlSessionState.state.value = MirrorState.Connecting
        }
    }
    private var videoCapability: VideoStreamingCapability? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var fuelRequestId = 0L
    private var fuelTimeout: Runnable? = null
    private val requestFuelAction: () -> Unit = ::readFuel
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var dashFeed: SdlDashFeed? = null
    private var dashLock: DashLockSwitcher? = null
    @Volatile private var projectionLost = false // capture ended while the dash covered the video
    private val requestButtonsAction: () -> Unit = ::subscribeToGarminButtons
    private var buttonsRequested = false
    @Volatile private var frameReady = false
    private val retryAutoButtons: () -> Unit = { videoHandler.post { autoSubscribe() } }

    private fun autoSubscribe() {
        if (stopping || projectionLost || !regOk || !videoStarted || sdlManager == null ||
            ProjectionHolder.projection == null) return
        if (!app.pillion.core.shouldSubscribePresets(
                frameReady, controlsHmiActive, SdlSessionState.state.value == MirrorState.Broadcasting,
                buttonsRequested, SdlExperiments.controlButtons(this), SdlExperiments.showButtons(this)
            )) return
        Logger.d("sdl: first frame ready, requesting PRESET_0..6")
        subscribeToGarminButtons()
    }
    private var buttonTestId = 0L
    private var inputSequence = 0L

    private fun finishFuel(message: String) {
        fuelTimeout?.let(videoHandler::removeCallbacks)
        fuelTimeout = null
        fuelRequestId++
        SdlExperiments.fuel.value = message
    }

    private fun readFuel() {
        val manager = sdlManager
        if (manager == null || !regOk || !hmiFull || stopping) {
            finishFuel("Select navigation on the dashboard while Pillion is connected.")
            return
        }

        val id = ++fuelRequestId
        SdlExperiments.fuel.value = SdlExperiments.REQUESTING_FUEL
        fuelTimeout = Runnable { finishFuel("No fuel response from the dashboard.") }
            .also { videoHandler.postDelayed(it, 10_000) }
        val request = GetVehicleData().setFuelLevel(true).setFuelLevelState(true)
        request.setOnRPCResponseListener(object : OnRPCResponseListener() {
            override fun onResponse(correlationId: Int, response: RPCResponse) {
                videoHandler.post {
                    if (id != fuelRequestId) return@post
                    if (sdlManager !== manager || !regOk || stopping) {
                        finishFuel("SDL session ended during the fuel test.")
                        return@post
                    }
                    val data = response as? GetVehicleDataResponse
                    val fields = listOfNotNull(
                        data?.fuelLevel?.let { "Raw fuel value: $it" },
                        data?.fuelLevelState?.let { "Status: $it" },
                    )
                    val result = if (response.success == true) {
                        fields.joinToString(" · ").ifEmpty { "Dashboard replied without fuel data." }
                    } else {
                        (listOfNotNull(response.resultCode?.toString(), response.info) + fields)
                            .joinToString(" · ").ifEmpty { "Dashboard rejected the fuel request." }
                    }
                    finishFuel(result)
                }
            }
        })
        runCatching { manager.sendRPC(request) }
            .onFailure { finishFuel("Could not send fuel request.") }
    }

    private fun subscribeToGarminButtons() {
        if (!SdlExperiments.showButtons(this) && !SdlExperiments.controlButtons(this)) return
        val manager = sdlManager
        if (manager == null || !regOk || !hmiFull || stopping) {
            SdlExperiments.subscriptions.value = mapOf("Session" to "Activate navigation on the dashboard first.")
            return
        }
        if (!frameReady || !controlsHmiActive || !videoStarted || SdlSessionState.state.value != MirrorState.Broadcasting) {
            SdlExperiments.subscriptions.value = mapOf("Session" to "Wait for full-screen mirroring first.")
            return
        }
        Logger.d("sdl: sending PRESET_0..6 subscriptions")
        buttonsRequested = true
        val id = ++buttonTestId
        val buttons = listOf(
            ButtonName.PRESET_0, ButtonName.PRESET_1, ButtonName.PRESET_2, ButtonName.PRESET_3,
            ButtonName.PRESET_4, ButtonName.PRESET_5, ButtonName.PRESET_6,
        )
        SdlExperiments.subscriptions.value = buttons.associate { it.toString() to "Waiting for reply" }
        fun report(button: ButtonName, status: String) {
            if (buttonTestId == id && sdlManager === manager) {
                Logger.d("sdl controls: subscribe $button result=$status")
                SdlExperiments.subscriptions.value += button.toString() to status
            }
        }
        videoHandler.postDelayed({
            if (buttonTestId == id && sdlManager === manager) {
                SdlExperiments.subscriptions.value = SdlExperiments.subscriptions.value.mapValues {
                    if (it.value == "Waiting for reply") {
                        Logger.d("sdl controls: subscribe ${it.key} timeout")
                        "No reply"
                    } else it.value
                }
            }
        }, 8_000)
        for (button in buttons) {
            val request = SubscribeButton(button)
            request.setOnRPCResponseListener(object : OnRPCResponseListener() {
                override fun onResponse(correlationId: Int, response: RPCResponse) {
                    val result = listOfNotNull(response.resultCode?.toString(), response.info)
                        .joinToString(" — ").ifEmpty { if (response.success == true) "Accepted" else "Rejected" }
                    videoHandler.post { report(button, result) }
                }
            })
            runCatching { manager.sendRPC(request) }
                .onFailure { report(button, "Could not send request") }
        }
    }

    override fun onCreate() {
        super.onCreate()

        scope.launch(Dispatchers.Main.immediate) {
            SdlSessionState.state.collect { state ->
                ScreenAwake.sync(this@SdlService, state == MirrorState.Broadcasting &&
                    ProjectionHolder.projection != null && !stopping)
                if (state != MirrorState.Broadcasting) PopupPilot.pause()
                // Avoid changing orientation while Android is attaching the selected task.
                if (state != MirrorState.Broadcasting || !ProjectionHolder.guardFirstFrame || frameReady) {
                    LandscapeLock.sync(this@SdlService)
                }
                if (state != MirrorState.Broadcasting) {
                    HandlebarService.resetWindow()
                    DashPointer.stop()
                }
                Logger.d("sdl controls: state=${state.javaClass.simpleName} service=${HandlebarService.connected.value} input=${SdlExperiments.controlButtons(this@SdlService)}")
            }
        }
        SdlExperiments.requestFuel = requestFuelAction
        SdlExperiments.requestButtons = requestButtonsAction
        SdlExperiments.checkButtons = retryAutoButtons
        // Promote once, with the type selected by the first start intent.
        // Wi-Fi behaves like USB from here: join the bike hotspot -> auto-discover -> auto-connect.
        startWifiWatch()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // The router auto-fires this whenever a transport (re)connects. If a session is already
        // running (especially a user-chosen screen-mirror), don't let the auto-start tear it down.
        // User tapped Stop: dispose and remember it, so the receiver doesn't auto-revive us on the
        // still-connected USB transport (which made Stop bounce back to "connecting").
        if (intent?.action == ACTION_STOP) {
            if (!foregroundStarted) startInForeground(false)
            ProjectionHolder.gate.stopping()
            ProjectionHolder.trace("service stop")
    
            Logger.d("sdl: user stopped — disabling auto-restart until next Start")
            stopping = true // so the async projection-stop callback resolves to Idle, not Connecting
            ScreenAwake.stop()
            PopupPilot.end()
            setUserStopped(this, true)
            stopDash()
            sdlManager?.dispose()
            sdlManager = null
            releaseCapture() // user Stop must also give back the MediaProjection + shared VirtualDisplay
            SdlSessionState.state.value = MirrorState.Idle
            stopSelf()
            return START_NOT_STICKY
        }
        val auto = intent?.getBooleanExtra(EXTRA_AUTO, false) == true
        // Honour the user's Stop: ignore auto-revival from the receiver while stopped.
        if (auto && isUserStopped(this)) {
            if (!foregroundStarted) startInForeground(false)
            Logger.d("sdl: auto-start suppressed — user stopped")
            stopSelf()
            return START_NOT_STICKY
        }
        // Any explicit (non-auto) start = the user wants it on again; clear the stop latch.
        if (!auto) setUserStopped(this, false)
        stopping = false // a start is proceeding — no longer stopping
        if (auto && sdlManager != null) {
            val healthy = regOk && !sessionFailed
            val tcpLive = !lastTcpHost.isNullOrEmpty()
            val staleWaiting =
                !regOk && !sessionFailed &&
                SystemClock.elapsedRealtime() - lastBuildAt > 15_000
            // v4 USB-priority policy (Settings toggle "USB overrides Wi-Fi", default ON): a USB attach
            // on a LIVE TCP session tears the TCP session down and rebuilds on USB (Motorize-like).
            // Toggle OFF = the healthy TCP session ignores the plug-in (charging / flaky-cable safety).
            if (healthy && tcpLive && isUsbOverride(this)) {
                Logger.d("sdl: ==== USB attached while TCP live + override ON -> switching session to USB ====")
                intentionalDispose()
                retryCount = 0 // a plug-in is a user gesture, not a failure retry
            } else if (healthy || (!sessionFailed && !staleWaiting)) {
                // Healthy (or freshly pending) session; re-asserting foreground here would churn the
                // FGS type and (on Android 14+) can stop an active screen capture. Leave it untouched.
                Logger.d("sdl: auto-start ignored — session already active" +
                    (if (healthy && tcpLive) " (TCP live, USB override OFF)" else ""))
                return START_STICKY
            } else {
                // Field lesson (Tracer, 2026-10): after ONE failed registration every later plug-in was a
                // silent no-op, because this guard accepted a dead sdlManager object as "active". A plug-in
                // on a failed or hung session must dispose + rebuild — that is the Motorize-like
                // "plug in and it keeps retrying" behaviour. The rebuild below uses THIS intent's transport
                // (auto intent = no tcpHost = USB), so a dead TCP session becomes a USB one.
                Logger.d("sdl: ==== auto-start on dead session -> disposing for rebuild ====")
                intentionalDispose()
                retryCount = 0
            }
        }
        // Mirror intent is sticky: once the user grants capture, keep streaming even if the router later
        // re-fires an auto-start without the flag.
        if (intent?.getBooleanExtra(EXTRA_MIRROR, false) == true) mirrorMode = true
        startInForeground(mirrorMode)
        if (mirrorMode) ensureProjection()
        if (intent?.getBooleanExtra(EXTRA_MIRROR, false) == true && ProjectionHolder.projection == null) {
            ProjectionHolder.gate.stopping()
            stopSelf()
            return START_NOT_STICKY
        }
        val appId = intent?.getStringExtra(EXTRA_APP_ID) ?: APP_ID_GENERIC
        var tcpHost = intent?.getStringExtra(EXTRA_TCP_HOST)
        val tcpPort = intent?.getIntExtra(EXTRA_TCP_PORT, 12345) ?: 12345
        // v4 transport policy on manual Start:
        //  - cable already in + override ON  -> USB wins even if an IP was typed (incl. "auto" scan)
        //  - blank IP, no cable             -> arm only: no TCP, no scan; the attach builds the session
        if (isUsbOverride(this) && accessoryConnected() && !tcpHost.isNullOrEmpty()) {
            Logger.d("sdl: USB accessory present + override ON — starting on USB, ignoring IP $tcpHost")
            tcpHost = null
        }
        if (!auto && sdlManager == null && tcpHost == null && !accessoryConnected()) {
            Logger.d("sdl: armed (mirror ready) — no IP and no cable; waiting for USB attach or a Wi-Fi network to build the session")
            SdlSessionState.state.value = MirrorState.Connecting
            return START_STICKY
        }
        // The screen-capture grant is deliberately NOT part of the key: granting capture must reuse the
        // live SDL registration and just add video — never tear it down and re-register.
        val key = appId + "|" + (tcpHost ?: "mux") + (if (tcpHost != null) ":$tcpPort" else "")
        if (sdlManager != null && key != currentKey) {
            Logger.d("sdl: transport/appId changed -> disposing previous session")
            intentionalDispose()
        }
        if (sdlManager == null) {
            currentKey = key
            buildAndStart(appId, tcpHost, tcpPort)
        } else if (mirrorMode && projectionLost) {
            // New capture grant while the app was held on the dash after unlock: back to mirroring.
            resumeMirrorAfterLoss()
        } else if (mirrorMode) {
            // Capture granted on an already-registered session — stream now if the dash has activated us.
            maybeStartVideo()
        }
        return START_STICKY
    }

    private var projectionCallback: CaptureCallback? = null

    // The framework can retain its binder callback beyond Service.onDestroy.
    // Keep only weak owners and a separate identity token for the stop acknowledgement.
    private class CaptureCallback(service: SdlService, projection: MediaProjection) : MediaProjection.Callback() {
        val token = Any()
        val owner = java.lang.ref.WeakReference(service)
        private val source = java.lang.ref.WeakReference(projection)

        private fun current(): Boolean {
            val mp = source.get() ?: return false
            return ProjectionHolder.projection === mp && owner.get()?.projectionCallback === this
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (current()) {
                DashPointer.resize(width, height)
                PopupPilot.resize(width, height)
            }
        }

        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
            if (current()) {
                DashPointer.visibility(isVisible)
                PopupPilot.visibility(isVisible)
            }
        }

        override fun onStop() {
            val service = owner.get()?.takeIf { current() }
            source.get()?.unregisterCallback(this)
            owner.clear()
            ProjectionHolder.trace("onStop current=${service != null}, callback removed")
            try {
                if (service != null) {
                    service.projectionCallback = null
                    ProjectionHolder.gate.retire(token)
                    service.handleProjectionStopped()
                }
            } finally {
                ProjectionHolder.gate.stopped(token)
            }
        }
    }

    private fun ensureProjection() {
        if (ProjectionHolder.projection != null) return
        val data = ProjectionHolder.resultData
        if (data == null) {
            Logger.d("sdl mirror: no screen-capture grant — grant screen capture first")
            return
        }
        try {
            val mpm = applicationContext.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            ProjectionHolder.trace("acquiring")
            val mp = mpm.getMediaProjection(ProjectionHolder.resultCode, data)
                ?: error("Screen capture permission expired. Start mirroring again.")
            // Android 14+ requires a registered callback before createVirtualDisplay.
            ProjectionHolder.projection = mp
            val callback = CaptureCallback(this, mp)
            mp.registerCallback(callback, Handler(Looper.getMainLooper()))
            projectionCallback = callback
            DashPointer.begin(this)
            PopupPilot.begin(this)
            ProjectionHolder.gate.finish()
            ProjectionHolder.trace("acquired service=${HandlebarService.connected.value}")
        } catch (t: Throwable) {
            ProjectionHolder.trace("failed ${t.javaClass.simpleName}")
            ProjectionHolder.gate.finish()
            releaseCapture()
            Logger.e("sdl mirror: failed to acquire MediaProjection", t)
        }
    }

    /** Give the capture back on every stop path: stop the live MediaProjection (kills the system
     *  "screen being cast" indicator) and free the process-level shared VirtualDisplay. Idempotent —
     *  safe when already null or already revoked by the system. */
    private fun releaseCapture() {
        ScreenAwake.stop()
        PopupPilot.end()
        val projection = ProjectionHolder.projection
        ProjectionHolder.projection = null
        ProjectionHolder.resultCode = 0
        ProjectionHolder.resultData = null
        val callback = projectionCallback
        projectionCallback = null
        callback?.owner?.clear()
        // Leave the detached callback registered until Android acknowledges stop.
        if (projection != null && callback != null) ProjectionHolder.gate.retire(callback.token)
        ScreenMirrorDisplay.releaseShared()
        if (projection != null) {
            ProjectionHolder.trace("display released, requesting projection stop")
            runCatching { projection.stop() }.onFailure {
                callback?.let { projection.unregisterCallback(it) }
                ProjectionHolder.trace("stop failed ${it.javaClass.simpleName}")
            }
        }
    }

    /** True when a USB accessory (the CCU in accessory mode) is currently open on this device. */
    private fun accessoryConnected(): Boolean = try {
        (getSystemService(Context.USB_SERVICE) as UsbManager).accessoryList?.isNotEmpty() == true
    } catch (_: Throwable) {
        false
    }

    // ---- Wi-Fi auto-connect (v4.0.4) -------------------------------------------------------------
    // Joining the bike's Wi-Fi hotspot should behave like a USB attach — no Start re-tap — but only
    // for users who OPT IN via the persisted tcp_host tri-state: blank = USB-only (no scan at all),
    // a literal IP/hostname = connect DIRECT to that host, "auto" = gateway-first probe + one /24
    // sweep per network (the hotspot's gateway is the bike: DHCP server + SDL host on the same box).

    private var wifiCallback: ConnectivityManager.NetworkCallback? = null
    private var scannedSubnet: String? = null // one bounded subnet sweep per joined network

    private fun startWifiWatch() {
        if (wifiCallback != null) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = wifiArrived(network)
                override fun onLost(network: Network) {
                    videoHandler.post { if (!stopping) wifiLost() }
                }
            }
            cm.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build(),
                cb,
            )
            wifiCallback = cb
            Logger.d("sdl: Wi-Fi watch armed — joining an SDL-capable hotspot auto-connects")
            // Already on Wi-Fi when the service (re)starts — probe that network right away.
            wifiArrived(cm.activeNetwork)
        } catch (t: Throwable) {
            Logger.e("sdl: Wi-Fi watch failed to register", t)
        }
    }

    private fun stopWifiWatch() {
        wifiCallback?.let {
            try {
                (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(it)
            } catch (_: Throwable) {
            }
        }
        wifiCallback = null
    }

    private fun wifiArrived(network: Network?) {
        if (stopping || isUserStopped(this) || sdlManager != null) return
        // A live USB session outranks Wi-Fi (Motorize-like); the USB toggle policy already handled
        // attach-time switching, so here we simply don't let Wi-Fi race in behind a real cable.
        if (accessoryConnected() && isUsbOverride(this)) return
        val prefs = getSharedPreferences("pillion.settings", Context.MODE_PRIVATE)
        val port = try {
            prefs.getInt("tcp_port", 12345)
        } catch (_: Throwable) {
            12345
        }
        // Tri-state opt-in (the persisted store IS the Start-time choice — App writes it on Start):
        // blank = USB-only, literal host = direct dial, "auto" = explicit gateway+sweep scan.
        val configuredHost = try {
            AndroidSettingsStore(this).tcpHost()
        } catch (_: Throwable) {
            ""
        }
        val autoScan = configuredHost.equals("auto", ignoreCase = true)
        if (!autoScan && configuredHost.isNotBlank()) {
            // Literal IP/hostname: probe ONLY that host — no gateway probe, no /24 sweep.
            Logger.d("sdl: Wi-Fi up — dialling configured host $configuredHost:$port directly")
            Thread {
                if (!probeTcp(configuredHost, port, 2500)) {
                    Logger.d("sdl: configured SDL host $configuredHost does not answer on port $port — staying armed")
                    return@Thread
                }
                Handler(Looper.getMainLooper()).post {
                    if (stopping || isUserStopped(this) || sdlManager != null) return@post
                    Logger.d("sdl: ==== configured SDL host $configuredHost:$port answers — building session (USB-style) ====")
                    retryCount = 0
                    buildAndStart(lastAppId ?: APP_ID_GARMIN, configuredHost, port)
                }
            }.start()
            return
        }
        if (!autoScan) {
            Logger.d("transport: USB-only (blank host) — join scan skipped")
            return
        }
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val lp = network?.let { cm.getLinkProperties(it) } ?: return
        // Hotspot truth: the DHCP *server* is the hotspot host = the bike (also serving SDL).
        // No public LinkProperties.getGateways() on this SDK; a default route's gateway is the fallback.
        val gateway: InetAddress = lp.dhcpServerAddress
            ?: lp.routes.firstOrNull { it.gateway != null }?.gateway
            ?: return
        val prefix = linkPrefix(lp) ?: return
        Logger.d("sdl: Wi-Fi up via $prefix.0 gateway $gateway — probing SDL port $port")
        Thread {
            val host = discoverSdlHost(gateway, prefix, port)
            if (host == null) {
                Logger.d("sdl: Wi-Fi hotspot has no answering SDL port — staying armed")
                return@Thread
            }
            // Back on the main thread: building sessions is main-thread work (as everywhere here).
            Handler(Looper.getMainLooper()).post {
                if (stopping || isUserStopped(this) || sdlManager != null) return@post
                Logger.d("sdl: ==== Wi-Fi SDL host found at $host:$port — building session (USB-style) ====")
                retryCount = 0
                buildWithTransport(lastAppId ?: APP_ID_GARMIN, host, port)
            }
        }.start()
    }

    private fun wifiLost() {
        // Network gone = cable unplugged in USB semantics: drop the TCP session and wait for the
        // next onAvailable (which rediscovers) instead of letting the suite reconnect into nothing.
        if (!lastTcpHost.isNullOrEmpty() && sdlManager != null) {
            SdlSessionState.state.value = MirrorState.Connecting
            Logger.d("sdl: Wi-Fi lost — disposing TCP session, waiting for the network to return")
            intentionalDispose()
            retryCount = 0
        }
    }

    /** IPv4 /24 the phone holds on this network, e.g. "192.168.0" — the sweep scope. */
    private fun linkPrefix(lp: android.net.LinkProperties): String? = try {
        val addr = lp.linkAddresses.firstOrNull { it.address is java.net.Inet4Address }?.address ?: return null
        addr.hostAddress?.split('.')?.dropLast(1)?.joinToString(".")
    } catch (_: Throwable) {
        null
    }

    /** Gateway first (the hotspot IS the bike), then one bounded /24 sweep — returns first live SDL host. */
    private fun discoverSdlHost(gateway: InetAddress, prefix: String, port: Int): String? {
        if (probeTcp(gateway.hostAddress, port, 2500)) return gateway.hostAddress
        if (scannedSubnet == prefix) return null // already swept this network; don't spam the LAN
        scannedSubnet = prefix
        val pool = Executors.newFixedThreadPool(24)
        try {
            val probes: List<Future<Boolean>> =
                (1..254).map { host -> pool.submit<Boolean> { probeTcp("$prefix.$host", port, 1200) } }
            // First address that answers the SDL port is treated as the Core.
            for ((idx, ff) in probes.withIndex()) {
                try {
                    if (ff.get(30, TimeUnit.SECONDS)) {
                        val host = "$prefix.${idx + 1}"
                        Logger.d("sdl: subnet sweep hit $host:$port")
                        return host
                    }
                } catch (_: Throwable) {
                }
            }
        } finally {
            pool.shutdownNow()
        }
        return null
    }

    private fun probeTcp(host: String, port: Int, timeoutMs: Int): Boolean = try {
        Socket().use {
            it.connect(InetSocketAddress(host, port), timeoutMs)
            true
        }
    } catch (_: Throwable) {
        false
    }

    private var foregroundStarted = false
    private var projectionForeground = false
    private fun startInForeground(mirror: Boolean, heldOnDash: Boolean = false) {
        if (mirror && projectionForeground) return
        ProjectionHolder.trace("foreground mirror=$mirror held=$heldOnDash")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Pillion SDL", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(if (heldOnDash) "Pillion Test — app kept on the bike dash" else "Pillion Test — connecting to dash")
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
        if (heldOnDash) {
            // Android ends screen capture at lock; only a fresh grant (Start mirroring) mirrors the phone again.
            builder.setContentText("Tap, then Start mirroring, to show the phone screen again")
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                builder.setContentIntent(PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE))
            }
        }
        val n = builder.build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Pass the EXACT type — the no-arg startForeground validates ALL manifest types, and
            // mediaProjection without a projection grant throws (that was the crash).
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            // mirror mode ALWAYS requests the projection type — on FIRST grant the projection object
            // does not exist yet yet the type must already be registered for ensureProjection() to be
            // legal (Android 14+). If Android refuses (no grant held) the catch below falls back.
            val wantProjection = mirror
            if (wantProjection) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            try {
                startForeground(1, n, type)
                projectionForeground = wantProjection
            } catch (t: Throwable) {
                // Never crash on FGS churn: fall back to the safe connectedDevice type.
                if (wantProjection) {
                    Logger.e("sdl: FGS mediaProjection type refused — falling back to connectedDevice", t)
                    try {
                        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
                        projectionForeground = false
                    } catch (_: Throwable) {
                    }
                } else {
                    throw t
                }
            }
        } else {
            startForeground(1, n)
        }
        foregroundStarted = true
    }

    private fun buildAndStart(appId: String, tcpHost: String?, tcpPort: Int) {
        SdlSessionState.state.value = MirrorState.Connecting
        if (tcpHost == "auto") {
            // No manual IP — scan the current Wi-Fi subnet for an open SDL port.
            val main = Handler(Looper.getMainLooper())
            if (autoDiscoveryPending) {
                Logger.d("sdl: auto-discovery already running — ignoring re-fire")
                return
            }
            autoDiscoveryPending = true
            Thread {
                Logger.d("sdl: auto-discovering dash on :$tcpPort …")
                val host = TcpDiscovery.discover(tcpPort)
                main.post {
                    autoDiscoveryPending = false
                    if (host == null) {
                        Logger.d("sdl: auto-discovery found nothing — waiting for manual IP or USB")
                        SdlSessionState.state.value = MirrorState.Idle
                    } else if (sdlManager != null || stopping || isUserStopped(this)) {
                        // Bug 9 (v4): a late scan result must NEVER replace a live session — that
                        // orphaned an active USB/mux registration behind a fresh TCP one.
                        Logger.d("sdl: late discovery result skipped — session already exists")
                    } else {
                        buildWithTransport(appId, host, tcpPort)
                    }
                }
            }.start()
        } else {
            buildWithTransport(appId, tcpHost, tcpPort)
        }
    }

    /** Re-arm a fresh SDL session after a failure without waiting for a re-plug (Motorize-like retry).
     *  Escalating backoff: 8 s, 24 s, 72 s, then 3-minute steps, capped at [MAX_SESSION_RETRY] tries;
     *  a successful registration resets the series. Explicit delayMs overrides the first attempt. */
    private fun scheduleRebuild(delayMs: Long = -1L) {
        if (retryCount >= MAX_SESSION_RETRY) {
            Logger.d("sdl: session rebuild cap reached — waiting for manual Start or re-plug")
            return
        }
        val delay = if (delayMs >= 0) delayMs
        else minOf(8_000L * 3.0.pow(retryCount.toDouble()).toLong(), 180_000L)
        retryCount++
        retryHandler.removeCallbacksAndMessages(null)
        Logger.d("sdl: rebuilding SDL session in ${delay / 1000} s (attempt $retryCount/$MAX_SESSION_RETRY)")
        retryHandler.postDelayed({
            if (!stopping && !isUserStopped(this) && !regOk) {
                Logger.d("sdl: ==== REBUILDING SDL SESSION ====")
                sdlManager?.dispose()
                sdlManager = null
                buildWithTransport(lastAppId ?: APP_ID_GENERIC, lastTcpHost, lastTcpPort)
            }
        }, delay)
    }

    /** Policy-driven dispose (USB switch, dead session, key change, Wi-Fi loss): SdlManager.dispose()
     *  fires the listener's onDestroy SYNCHRONOUSLY, which self-arms a 20 s rebuild against the very
     *  session we are intentionally replacing. Dispose is synchronous, so scrubbing the retry queue
     *  right AFTER it is airtight (video/HMI handlers untouched). */
    private fun intentionalDispose() {
        controlsHmiActive = false
        stopDash()
        sdlManager?.dispose()
        sdlManager = null
        retryHandler.removeCallbacksAndMessages(null)
    }

    private fun buildWithTransport(appId: String, tcpHost: String?, tcpPort: Int) {
        // A fresh build always wins: cancel any rebuild still pending from the previous session so it
        // can't stomp this one mid-registration (see intentionalDispose).
        retryHandler.removeCallbacksAndMessages(null)
        regOk = false
        sessionFailed = false
        // Fresh session = fresh video gate: the old session's VideoStreamManager died with it, so
        // maybeStartVideo() must be allowed to start a new one when the dash goes HMI FULL again.
        videoStarted = false
        hmiFull = false
        lastBuildAt = SystemClock.elapsedRealtime()
        lastAppId = appId
        lastTcpHost = tcpHost
        lastTcpPort = tcpPort
        val garmin = APP_ID_GARMIN == appId
        val appTypes = Vector<AppHMIType>().apply { add(AppHMIType.NAVIGATION) }

        val transport: BaseTransportConfig
        if (!tcpHost.isNullOrEmpty()) {
            Logger.d("sdl: building SdlManager — NAVIGATION, TCP $tcpHost:$tcpPort, appId=$appId")
            transport = TCPTransportConfig(tcpPort, tcpHost, true)
        } else {
            Logger.d("sdl: building SdlManager — NAVIGATION, USB, appId=$appId" + if (garmin) " (Motorize)" else " (generic)")
            val mux = MultiplexTransportConfig(this, appId, MultiplexTransportConfig.FLAG_MULTI_SECURITY_OFF)
            if (garmin) {
                // Match Garmin Motorize's exact transport profile (USB-only + high-bandwidth) — the
                // Tracer identifies the video app by this; a BT/low-bandwidth registration isn't
                // recognised as Motorize (→ "Connection Error" on HOME-hold).
                mux.setPrimaryTransports(listOf(TransportType.USB))
                mux.setRequiresHighBandwidth(true)
            } else {
                mux.setPrimaryTransports(listOf(TransportType.USB, TransportType.BLUETOOTH))
                mux.setRequiresHighBandwidth(false)
            }
            transport = mux
        }

        val listener = object : SdlManagerListener {
            override fun onStart() {
                regOk = true
                retryAutoButtons()
                sessionFailed = false
                retryCount = 0
                Logger.d("sdl: ==== REGISTERED — head unit accepted us ====")
                Logger.d("sdl: now activate the app on the dash (HMI FULL) — video starts then")
            }

            override fun onDestroy() {
                Logger.d("sdl: session ended (onDestroy)")
                sessionFailed = true
                regOk = false
                sdlManager = null
                SdlSessionState.state.value = MirrorState.Idle
                // Unexpected end while the user still wants the link: the suite's own transport
                // auto-reconnect gets first refusal (it revives the live session in seconds); if it
                // hasn't re-registered within 20 s, force a full session rebuild ourselves.
                if (isUserStopped(this@SdlService) || stopping) {
                    stopSelf()
                } else {
                    scheduleRebuild(20_000)
                }
            }

            override fun onError(info: String?, e: Exception?) {
                Logger.d("sdl ERROR: $info ${e?.message ?: ""}")
                if (stopping || isUserStopped(this@SdlService)) {
                    SdlSessionState.state.value = MirrorState.Idle
                    return
                }
                sessionFailed = true
                regOk = false
                SdlSessionState.state.value = MirrorState.Error(info ?: "SDL error")
                scheduleRebuild()
            }

            override fun managerShouldUpdateLifecycle(language: Language?, hmiLanguage: Language?): LifecycleConfigurationUpdate? = null

            override fun onSystemInfoReceived(systemInfo: SystemInfo?): Boolean {
                if (systemInfo != null) {
                    Logger.d("sdl systemInfo: vehicleType=${systemInfo.vehicleType} sw=${systemInfo.systemSoftwareVersion}")
                }
                return true // accept the connection
            }
        }

        videoStarted = false
        controlsHmiActive = false
        // The Tracer has no app icons — HOME-hold matches the SDL app by NAME + ID, so with the Garmin
        // ID we must also send Garmin's exact label ("Motorize") or the bike won't recognise us.
        val appName = if (garmin) "Motorize" else APP_NAME
        buttonsRequested = false
        frameReady = false
        ScreenMirrorDisplay.onFirstFrame = null
        SdlExperiments.subscriptions.value = emptyMap()
        val builder = SdlManager.Builder(this, appId, appName, transport, listener)
        builder.setAppTypes(appTypes)

        val notifs = HashMap<FunctionID, OnRPCNotificationListener>()
        notifs[FunctionID.ON_HMI_STATUS] = object : OnRPCNotificationListener() {
            override fun onNotified(notification: RPCNotification) {
                val lvl = (notification as OnHMIStatus).hmiLevel
                Logger.d("sdl HMI status: $lvl")
                hmiFull = lvl == HMILevel.HMI_FULL || lvl == HMILevel.HMI_LIMITED
                controlsHmiActive = lvl == HMILevel.HMI_FULL
                if (controlsHmiActive) retryAutoButtons() else videoHandler.post { DashPointer.stop() }
                if (hmiFull) {
                    videoHandler.removeCallbacks(hmiTeardown)
                    maybeStartVideo()
                } else if (videoStarted) {
                    videoHandler.removeCallbacks(hmiTeardown)
                    videoHandler.postDelayed(hmiTeardown, 5_000)
                }
            }
        }
        // Log the bike's joystick/controls so we can see what comes through (zoom/scroll/buttons).
        notifs[FunctionID.ON_TOUCH_EVENT] = object : OnRPCNotificationListener() {
            override fun onNotified(notification: RPCNotification) {
                val te = notification as OnTouchEvent
                Logger.d("sdl BIKE TOUCH/JOYSTICK: type=${te.type} events=${te.event}")
                videoHandler.post { SdlExperiments.recordButton(this@SdlService, "Touch", te.type?.toString()) }
            }
        }
        notifs[FunctionID.ON_BUTTON_EVENT] = object : OnRPCNotificationListener() {
            override fun onNotified(notification: RPCNotification) {
                val button = notification as OnButtonEvent
                val name = button.buttonName?.toString()
                val event = button.buttonEventMode?.toString()
                videoHandler.post {
                    val rawResult = if (DashPointer.mouse(this@SdlService) && buttonsRequested &&
                        controlsHmiActive && videoStarted && !stopping && !projectionLost &&
                        SdlExperiments.controlButtons(this@SdlService) && (!PopupPilot.blockControls || PopupPilot.pointerReady()) && SdlSessionState.state.value == MirrorState.Broadcasting)
                        DashPointer.raw(name, event) else "raw-only"
                    Logger.d("sdl controls: #${++inputSequence} event=$name $event window=${HandlebarService.windowHint()} $rawResult")
                    SdlExperiments.recordButton(this@SdlService, name, event)
                }
            }
        }
        notifs[FunctionID.ON_BUTTON_PRESS] = object : OnRPCNotificationListener() {
            override fun onNotified(notification: RPCNotification) {
                val bp = notification as OnButtonPress
                Logger.d("sdl BIKE BUTTON: ${bp.buttonName} (${bp.buttonPressMode})")
                // Only a completed press can actuate the phone. Keep raw events available separately.
                val name = bp.buttonName?.toString()
                val mode = bp.buttonPressMode?.toString()
                videoHandler.post {
                    SdlExperiments.recordButton(this@SdlService, name, mode)
                    val hint = HandlebarService.windowHint()
                    val seq = ++inputSequence
                    val reason = when {
                        !buttonsRequested -> "no subscriptions requested"
                        !controlsHmiActive -> "HMI not FULL"
                        !videoStarted -> "video inactive"
                        stopping -> "stopping"
                        projectionLost -> "projection lost"
                        PopupPilot.blockControls && (!DashPointer.mouse(this@SdlService) || !PopupPilot.pointerReady()) -> "parked input unavailable"
                        !SdlExperiments.controlButtons(this@SdlService) -> "input off"
                        else -> null
                    }
                    val result = if (reason != null) "skipped=$reason"
                        else if (DashPointer.mouse(this@SdlService)) DashPointer.press(this@SdlService, name, mode, seq)
                        else BikeInputBridge.dispatchBikeButton(this@SdlService, name, mode)
                    HandlebarService.record("#$seq press=$name $mode window=$hint $result")
                }
            }
        }
        builder.setRPCNotificationListeners(notifs)
        val mgr = builder.build()
        sdlManager = mgr
        mgr.start()
        Logger.d("sdl: SdlManager.start() called — waiting for the head unit…")
    }

    /**
     * Start video only when BOTH conditions hold, in whichever order they arrive: the dash has activated
     * us (HMI FULL/LIMITED) AND the user has granted screen capture. This lets the session register on
     * plug-in (no capture yet) and begin streaming the moment capture is granted in-app — no reconnect.
     */
    private fun maybeStartVideo() {
        if (videoStarted || !hmiFull) return
        if (ProjectionHolder.resultData == null) {
            Logger.d("sdl: dash activated us, but no screen capture yet — open Pillion and tap Start mirroring to grant it")
            return
        }
        videoStarted = true
        Logger.d("sdl: activated + capture granted -> querying video + starting stream")
        queryVideoCapability()
    }

    private fun queryVideoCapability() {
        try {
            sdlManager?.systemCapabilityManager?.getCapability(
                SystemCapabilityType.VIDEO_STREAMING,
                object : OnSystemCapabilityListener {
                    override fun onCapabilityRetrieved(capability: Any?) {
                        if (capability is VideoStreamingCapability) {
                            videoCapability = capability
                            Logger.d("sdl: ==== VIDEO STREAMING SUPPORTED ====")
                            Logger.d("sdl: preferredResolution=${capability.preferredResolution} maxBitrate=${capability.maxBitrate} formats=${capability.supportedFormats}")
                            attemptVideoStream()
                        } else {
                            Logger.d("sdl: VIDEO_STREAMING capability not as expected: $capability")
                        }
                    }

                    override fun onError(info: String?) {
                        Logger.d("sdl: ==== NO VIDEO STREAMING ($info) ==== — this dash has no SDL video")
                        SdlSessionState.state.value = MirrorState.Error("dash has no SDL video")
                    }
                },
                false,
            )
        } catch (t: Throwable) {
            Logger.e("sdl: queryVideoCapability failed", t)
        }
    }

    private fun attemptVideoStream() {
        try {
            val vsm = sdlManager?.videoStreamManager
            if (vsm == null) {
                Logger.d("sdl: videoStreamManager is null — cannot stream")
                return
            }
            if (ProjectionHolder.resultData == null) {
                Logger.d("sdl: no screen-capture grant — registered, not streaming (grant capture then reconnect)")
                return
            }
            mirrorMode = true
            // Consent is consumed exactly once on the main thread in onStartCommand.
            val capture = ProjectionHolder.projection ?: run { videoStarted = false; return }
            acquireWakeLock()
            val params = buildVideoParams()
            Logger.d("sdl: starting VideoStreamManager (screen-mirror${if (params != null) ", bitrate=${params.bitrate}" else ""})…")
            vsm.start { success ->
                if (stopping || ProjectionHolder.projection !== capture) return@start
                if (success) {
                    val displayClass: Class<out SdlRemoteDisplay> = ScreenMirrorDisplay::class.java
                    frameReady = false
                    val first: () -> Unit = {
                        ProjectionHolder.trace("first frame")
                        frameReady = true
                        if (ProjectionHolder.guardFirstFrame) videoHandler.post {
                            if (!stopping && ProjectionHolder.projection === capture && frameReady &&
                                SdlSessionState.state.value == MirrorState.Broadcasting) {
                                LandscapeLock.sync(this@SdlService)
                                PopupPilot.firstFrame()
                            }
                        }
                        retryAutoButtons()
                    }
                    ScreenMirrorDisplay.onFirstFrame = first
                    if (ProjectionHolder.guardFirstFrame) {
                        videoHandler.postDelayed({
                            if (app.pillion.core.missingTrialFrame(
                                    capture, ProjectionHolder.projection, first, ScreenMirrorDisplay.onFirstFrame,
                                    frameReady, stopping,
                                )) {
                                ProjectionHolder.trace("no first frame after 15s, stopping")
                                android.widget.Toast.makeText(this@SdlService, "Geen beeld. Delen gestopt.", android.widget.Toast.LENGTH_LONG).show()
                                startService(Intent(this@SdlService, SdlService::class.java).setAction(ACTION_STOP))
                            }
                        }, 15_000L)
                    }
                    vsm.startRemoteDisplayStream(applicationContext, displayClass, params, false)
                    startDash(params)
                    SdlSessionState.state.value = MirrorState.Broadcasting
                    retryAutoButtons()
                    Logger.d("sdl: screen-mirror stream requested — look at the dash")
                } else {
                    Logger.d("sdl: VideoStreamManager.start() reported failure")
                    videoStarted = false
                    SdlSessionState.state.value = MirrorState.Error("video stream failed to start")
                }
            }
        } catch (t: Throwable) {
            Logger.e("sdl: attemptVideoStream failed", t)
        }
    }

    /** Stream at the dash's preferred resolution + full bitrate budget (sharper than the low default). */
    private fun buildVideoParams(): VideoStreamingParameters? {
        val cap = videoCapability ?: return null
        return try {
            VideoStreamingParameters().apply {
                cap.preferredResolution?.let { resolution = it }
                cap.maxBitrate?.let { bitrate = it }
            }
        } catch (t: Throwable) {
            Logger.e("sdl: buildVideoParams failed", t)
            null
        }
    }

    /**
     * Screen turned off (or the system pulled capture). Stop the video cleanly and drop the
     * mediaProjection FGS type so the OS doesn't kill the whole service — that kill is what was
     * hanging the bike. The SDL session itself stays registered.
     */
    private fun handleProjectionStopped() {
        ScreenAwake.stop()
        PopupPilot.end()
        val feed = dashFeed
        if (!stopping && feed != null && (feed.active || !isScreenInteractive())) {
            // Locked with the dash covering (or about to cover) the video: keep streaming it. Android 14+
            // ends capture as the screen locks, before the SCREEN_OFF promotion lands, so give that
            // promotion a moment. The dead capture only matters once the phone is unlocked (onDashDemoted).
            Logger.d("sdl mirror: projection stopped while locked — dedicated dash keeps the video")
            projectionLost = true
            ProjectionHolder.projection = null
            ProjectionHolder.resultData = null
            ScreenMirrorDisplay.releaseShared()
            // Drop the mediaProjection FGS type with the dead grant, as the stop path does. After unlock the
            // app stays on the dash (see DashLockSwitcher.holdOnDash); the notification offers the way back.
            runCatching { startInForeground(false, heldOnDash = true) }.onFailure { Logger.e("sdl: FGS downgrade err", it) }
            // Not "Broadcasting": the home button must offer Start (a new grant), not Stop.
            SdlSessionState.state.value = MirrorState.Error(HELD_ON_DASH_MESSAGE)
            if (!feed.active) {
                videoHandler.postDelayed({
                    if (projectionLost && dashFeed === feed && !feed.active) {
                        Logger.d("sdl dash: nothing promoted after lock — stopping video")
                        projectionLost = false
                        stopMirrorVideo()
                    }
                }, PROMOTION_WAIT_MS)
            }
            return
        }
        stopMirrorVideo()
    }

    private fun isScreenInteractive(): Boolean =
        (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive

    private fun stopMirrorVideo() {
        ScreenAwake.stop()
        PopupPilot.end()
        stopDash()
        Logger.d("sdl mirror: projection stopped (screen off?) — stopping video, keeping session")
        try {
            val vsm = sdlManager?.videoStreamManager
            if (vsm != null && vsm.isStreaming) vsm.stopStreaming()
        } catch (t: Throwable) {
            Logger.e("sdl: stopStreaming err", t)
        }
        ProjectionHolder.projection = null
        // The projection token is spent: a new capture needs a brand-new consent, so drop the stale
        // result too, and free the process-level mirror display that belonged to the dead grant.
        ProjectionHolder.resultData = null
        ScreenMirrorDisplay.releaseShared()
        mirrorMode = false
        videoStarted = false // allow video to restart if the user grants capture again
        releaseWakeLock()
        if (stopping) {
            // Deliberate Stop: don't bounce to Connecting — the service is going Idle.
            SdlSessionState.state.value = MirrorState.Idle
            return
        }
        SdlSessionState.state.value = MirrorState.Connecting
        try {
            startInForeground(false)
        } catch (t: Throwable) {
            Logger.e("sdl: FGS downgrade err", t)
        }
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            // v4: timeout as a belt-and-braces — if a projection-stop path ever misses the release,
            // the phone still falls asleep eventually instead of draining overnight (8 h > any ride).
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pillion:sdl-cast")
                .also { it.acquire(8 * 60 * 60 * 1000L) }
        } catch (t: Throwable) {
            Logger.e("sdl: wakeLock acquire err", t)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) {
        }
        wakeLock = null
    }

    /**
     * Dedicated dash (Settings → Dash): while the phone is locked, stream the foreground app from the
     * shell helper's trusted display instead of the mirror, which goes dark with the screen. Same
     * helper as the NaviLite dash mode; needs the one-time Wireless debugging setup.
     */
    private fun startDash(params: VideoStreamingParameters?) {
        val settings = AndroidSettingsStore(this)
        if (dashFeed != null || !settings.dashEnabled()) return
        val width = params?.resolution?.resolutionWidth ?: DEFAULT_VIDEO_WIDTH
        val height = params?.resolution?.resolutionHeight ?: DEFAULT_VIDEO_HEIGHT
        // The helper renders 2:1; keep that aspect inside the dash's video size (the display letterboxes).
        val outWidth = minOf(width, height * 2)
        val outHeight = outWidth / 2
        val feed = SdlDashFeed(
            DashStreamScreenSource(this),
            ::onDashDemoted,
        )
        feed.start(outWidth, outHeight)
        dashFeed = feed
        SdlDashFeed.current = feed
        dashLock = DashLockSwitcher(this, scope, feed, holdOnDash = { projectionLost && !stopping })
            .also { it.start() }
        val resolution = settings.dashResolution()
        Logger.d("sdl dash: enabled — helper ${resolution.width}x${resolution.height} -> ${outWidth}x$outHeight on lock")
        scope.launch(Dispatchers.IO) {
            runCatching {
                // Respawn when ADB is reachable so the helper runs this APK's code (it outlives app
                // updates); falls back to a running helper when it isn't.
                DashHelper.ensureRunning(this@SdlService, DashHelper.DEFAULT_QUALITY, resolution)
            }.onFailure { Logger.e("sdl dash: helper unavailable — screen-off streaming disabled", it) }
            if (dashFeed === feed) DashHelper.startWatchdog(this@SdlService, DashHelper.DEFAULT_QUALITY, resolution)
        }
    }

    /**
     * App moved back to the phone. With a dead capture this only happens on a forced return (holdOnDash
     * keeps it on the dash otherwise), and the mirror can't resume until Start.
     */
    private fun onDashDemoted() {
        if (!projectionLost) return
        projectionLost = false
        Handler(Looper.getMainLooper()).post { stopMirrorVideo() }
    }

    /**
     * The user granted capture again while the app was held on the dash: tear the dash stream down and
     * restart the phone mirror with the new grant (ensureProjection already turned it into a projection).
     */
    private fun resumeMirrorAfterLoss() {
        Logger.d("sdl mirror: new capture grant — leaving the dash, mirroring the phone again")
        projectionLost = false
        stopDash()
        runCatching {
            val vsm = sdlManager?.videoStreamManager
            if (vsm != null && vsm.isStreaming) vsm.stopStreaming()
        }.onFailure { Logger.e("sdl: stopStreaming err", it) }
        videoStarted = false
        maybeStartVideo()
    }

    private fun stopDash() {
        projectionLost = false
        val feed = dashFeed ?: return
        dashFeed = null
        SdlDashFeed.current = null
        dashLock?.stop()
        dashLock = null
        DashHelper.stopWatchdog() // stop first, so it doesn't respawn the helper we're tearing down
        // The helper is detached and outlives us; QUIT over loopback releases it.
        Thread {
            feed.quit()
        }.start()
    }

    override fun onDestroy() {
        ScreenAwake.stop()
        PopupPilot.end()
        stopDash()
        ScreenMirrorDisplay.onFirstFrame = null
        if (SdlExperiments.checkButtons === retryAutoButtons) SdlExperiments.checkButtons = null
        DashPointer.stop()
        scope.cancel()
        LandscapeLock.restore(this)
        if (SdlExperiments.requestFuel === requestFuelAction) SdlExperiments.requestFuel = null
        if (SdlExperiments.requestButtons === requestButtonsAction) SdlExperiments.requestButtons = null
        if (fuelTimeout != null) finishFuel("SDL session ended during the fuel test.")
        // v4 hardening: no zombie rebuild/post-HMI callbacks may fire after the service is gone.
        retryHandler.removeCallbacksAndMessages(null)
        videoHandler.removeCallbacksAndMessages(null)

        stopWifiWatch()
        releaseWakeLock()
        releaseCapture() // never leave the "screen being cast" indicator up after the service is gone
        intentionalDispose() // same self-armed-rebuild scrub as the internal disposes
        SdlSessionState.state.value = MirrorState.Idle
        super.onDestroy()
        ProjectionHolder.gate.destroyed()
        ProjectionHolder.trace("service destroyed")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_APP_ID = "appId"
        const val EXTRA_TCP_HOST = "tcpHost"
        const val EXTRA_TCP_PORT = "tcpPort"
        const val EXTRA_MIRROR = "mirror"

        /** Set by [SdlReceiver] auto-start; such intents must not clobber an already-running session. */
        const val EXTRA_AUTO = "auto"

        /** User tapped Stop — tear the session down AND suppress auto-revival until the next Start. */
        const val ACTION_STOP = "app.pillion.sdltest45.sdl.STOP"

        private const val PREFS = "sdl_state"
        private const val KEY_USER_STOPPED = "user_stopped"

        /**
         * Persisted "user stopped" flag. While set, [SdlReceiver]/auto-start must NOT re-register — the
         * USB transport stays connected, so without this Stop would instantly bounce back to connecting.
         */
        fun setUserStopped(ctx: Context, stopped: Boolean) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_USER_STOPPED, stopped).apply()
        }

        fun isUserStopped(ctx: Context): Boolean =
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_USER_STOPPED, false)

        /**
         * v4 transport policy toggle — read from the MAIN settings store (AndroidSettingsStore),
         * so the Settings checkbox applies immediately without a Start round-trip. Default ON:
         * USB attach overrides a live/possible TCP session. OFF: a healthy TCP session ignores
         * the plug-in; a dead one still rebuilds on USB.
         */
        fun isUsbOverride(ctx: Context): Boolean =
            AndroidSettingsStore(ctx).usbOverride()

        const val APP_ID_GENERIC = "5c9d0a3e-8b27-4f6a-9c11-7e2d3a4b5c6d"

        /** Garmin Motorize's real fullAppID — passes the head unit's policy gate. */
        const val APP_ID_GARMIN = "7a5f3f25-8b82-4e0f-a173-80aefee79897"

        private const val APP_NAME = "Pillion"
        private const val DEFAULT_VIDEO_WIDTH = 640
        private const val DEFAULT_VIDEO_HEIGHT = 360
        private const val PROMOTION_WAIT_MS = 5_000L // capture ends at lock; SCREEN_OFF promotion follows
        private const val HELD_ON_DASH_MESSAGE =
            "The map stays on the bike dash. Tap Start mirroring to show the phone screen again."
        private const val CHANNEL_ID = "pillion-sdl"
        private const val MAX_SESSION_RETRY = 10
    }
}
