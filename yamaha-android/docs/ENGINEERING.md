# Engineering handoff

[Setup and controls](RIDER.md) · [Suggested upstream report](UPSTREAM.md)

## What is reproducible

The device work used a Samsung Galaxy S24 Ultra (SM-S928B), Android 17 / One UI 9 and a Yamaha Motorize-compatible SDL dashboard. The specific motorcycle year and CCU firmware were not verified. All observations below concern private builds. The lab package has a separate Android ID, so settings and accessibility enablement must be established again.

| Evidence | What it establishes | What remains open |
| --- | --- | --- |
| Test 4.4, full display | Android delivered two tap pairs to Motorize and three to Flitsmeister. Reprojected coordinates matched within one dashboard pixel. | Android delivery cannot identify every control hit. |
| Test 4.6, full display | Flitsmeister opened and closed its reporting panel. Seven subscriptions succeeded. | No Motorize taps in that session. |
| Test 4.7, one task | MainActivity and ReportBottomSheetActivity were in distinct tasks. Android launched the latter as singleInstance. | A single shared task can omit this panel. Do not silently widen capture. |
| Test 4.8, manual network selection | Initial TCP attempt lost Wi-Fi. On the next start the dashboard registered after about 0.67 s. The first frame arrived about 6.1 s after start. Seven preset results were SUCCESS. | The one recorded tap had a Pillion window label. It cannot verify delivery to either navigation app. |
| Test 4.8, Wi-Fi automation | MyRide-Link established a Bluetooth GATT connection. The initial test lacked the saved opt-in. The repeat test had it enabled and detected stable Bluetooth twice. | Neither run of the enabled test reached the network selection step. No retry was consumed. |

### Samsung setup and orientation

On One UI 9 the tester reported a single prompt at the moment of enabling the Handlebar accessibility switch, interpreted as screen sharing. The tester explicitly reported no separate screen-sharing permission prompt at mirror start, apart from choosing the capture scope. A Samsung-specific change is possible but unconfirmed. The dialog was not captured, so its exact purpose is unconfirmed. In MainActivity, opening accessibility settings and requesting MediaProjection are separate paths. The two recorded consent grants do not establish how many dialogs the user saw. The tester confirmed automatic landscape after mirroring started. In the successful session the capture changed from 1440 × 3120 to 3120 × 1440 after the first frame.

### Timing observed on the repeat test

In the second enabled run, Android brought Wi-Fi Settings to the foreground. About 2.8 seconds later MyRide-Link opened its splash screen, then its main activity. Pillion had not recognized the Settings page. The rider opened Pillion before the selector timeout, which also ended the idle-only check. The diagnostic message therefore does not prove that Samsung prevented opening Settings. The logs do not establish why recognition failed during the short visible interval.

The working manual sequence waits for MyRide-Link to open, joins Wi-Fi and retries if needed, then opens Pillion. The phone approves the capture scope. The rider long-presses the navigation control and selects **Accept** on the Yamaha. The later session reached the first frame and all seven preset subscriptions succeeded. This does not establish that the selector joined Wi-Fi. The lab export excludes it.

## Review map

Use the [Android SDL directory](../androidApp/src/main/kotlin/app/pillion/android/sdl) and [shared core](../composeApp/src/commonMain/kotlin/app/pillion/core). The proposed integration order keeps test-specific packaging separate from behavior.

1. **Network and video.** `MainActivity.kt` requests user consent. `SdlService.kt` starts the foreground service and the SDK transport. An explicit host uses TCP. `startWifiWatch` reacts to networks already joined by Android. It does not choose an SSID. Separate transport registration, navigation activation and the first decoded frame in diagnostics. Keep the existing USB override policy. The legacy `requiresUsb` flag selects the SDL controller even for Wi-Fi.
2. **Subscriptions.** `shouldSubscribePresets` in `PresetAction.kt` requires a first frame, HMI_FULL, Broadcasting, no previous request and either input or diagnostics. Session rebuilds clear the latch. `SdlExperiments.kt` exposes individual results and a manual retry. Check failures per preset rather than relying on a global connected indicator.
3. **Input.** `DashPointer.kt` consumes BUTTONDOWN/UP for movement. A short directional PRESS can be a fallback. OK arms on down and uses the PRESS duration to distinguish tap and long press. `BikeInputBridge.kt` and `HandlebarService.kt` provide local keys and Android global actions. The pointer is a dashboard overlay. No system mouse or keyboard is injected.
4. **Capture and lifetime.** `ProjectionHolder.kt` and `CaptureGate.kt` serialize grants. `ScreenMirrorDisplay.kt` reuses a virtual display across surface rebinds. Explicit stop detaches the service, releases the virtual display and waits for Android's stop callback. The gate uses an identity token and allows a two-second settling period. Do not replace the callback with a delay. A late stop must not end a newer session.
5. **Optional rotation and setup.** `LandscapeLock.kt` handles the overlay and setting restoration. `AndroidDashSetup.kt` starts observing ADB setup only when needed. `MainActivity.onDestroy` closes it. Keep the ADB helper out of the normal Wi-Fi path.

## Pointer geometry and safety

`PointerGeometry.kt` stores the hotspot in normalized coordinates. Scale the captured region uniformly to fit the dashboard, center it, then map each axis over the visible pixels excluding black bars. The pointer tip and phone tap use the same normalized point. For 3120 × 1440 on 640 × 360 the picture is about 640 × 295.38 with 32.31 pixels of padding at each horizontal edge (top and bottom). A recorded dashboard point (319, 298) mapped to phone (1559, 1302). Log values are truncated, so do not invert the rounded numbers as exact inputs.

`HandlebarService.tap` checks the live capture, service connection, session, screen and keyguard. A focused application window must contain the point and a higher window covering it blocks the gesture. Geometry must match the screen or the app bounds within tolerance. The last window label may be stale. Android does not expose a reliable selected package through this capture path. Stop if the phone UI and the dashboard differ.

## Regression checklist

- Run `:composeApp:testAndroidHostTest` and `:androidApp:assembleDebug`. Review `CaptureGateTest` and the geometry and preset tests. Host tests do not exercise Android window dispatch, the physical head unit or real permission dialogs.
- With accessibility off, verify viewing can continue and the missing-click warning appears. Enable only the lab service and repeat. Expect one tap per short OK. Check Back, center, all four directions, long press and lost-release timeout.
- Verify subscription after HMI and first frame in either order. Stop and reconnect. Ensure no second subscription wave for the same session.
- While parked, confirm full-screen menu transitions. Verify portrait-to-landscape resizing and taps near each edge. Check a covered point is rejected. Do not intentionally reproduce a system freeze.
- Disconnect Wi-Fi during setup, reconnect manually and record registration and first-frame timings separately. Check the phone lock stops input. Keep the dedicated dash disabled.
- In debug, finish the activity and stop the service. Inspect new LeakCanary reports only. Repeat after recreating the activity. The prior 4.8 test showed two watched service destructions, two callback removals and no stored leak analysis. One activity was still present, so the activity leak needs a separate teardown test.

## Known failures and diagnostic boundaries

A predecessor produced a Samsung system watchdog restart after switching capture modes. The observed lock cycle involved ActivityManagerService and the process observer RemoteCallbackList during MediaProjection foreground-service handling and process start. Causation and a platform fix remain unconfirmed. On Android 14+ a 15-second missing-first-frame check attempts to stop a pending stream. It cannot detect white frames or recover a stalled system. Keep full display as the baseline.

The private control log is `no_backup/handlebar-4.2.log` for historical reasons. Only `sdl controls:` messages are persisted. The in-memory log holds up to 600 lines. The archive is trimmed to the last 400 lines once it exceeds 192 KiB. Distinguish `tap=sent`, `tap=completed` and an observed application response. Redact network details, coordinates and user identifiers before sharing any excerpts.

## Before distribution

The source retains the predecessor's Motorize-compatible SDL registration name and ID in `Profiles.kt` and `SdlService.kt`. These are separate from the Android application ID. Review identity provisioning with maintainers before distribution. Upstream code already flags this choice. Do not represent this build as an official client. Review accessibility disclosures, optional ADB components, diagnostics and the [license](../LICENSE.md) before any release.

Local provenance notes identify PR #19 (b6e2aae), Diagnostics 4, a local change associated with #31, the Bluetooth adaptation from #23 (2def2a0), and dedicated-display changes associated with #27 (2f8e458), #30 (c75260c) and #36 (8efbfe8). These are historical references, not a verified merge graph. The Android snapshot was imported as a standalone subproject on top of upstream commit 3f31464. The earlier local test versions have no individual commits here. For upstream work start from the maintainers' preferred base, keep iOS intact and port the changes in reviewable commits.
