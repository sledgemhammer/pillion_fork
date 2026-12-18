# Android field report — Yamaha SDL over Wi-Fi and handlebar pointer

Would you be interested in separate Android contributions for automatic SDL preset subscriptions and pointer-based navigation? I tested a local Pillion derivative on a Samsung Galaxy S24 Ultra running Android 17 with a Yamaha Motorize-compatible dashboard.

## Reproduction while parked

1. Connect Bluetooth and let MyRide-Link start automatically. Then manually select the saved bike Wi-Fi network and verify the connection. In this setup the first selection often fails and the second works.
2. Open Pillion and use the SDL profile with the bike's TCP endpoint. Keep the dedicated dash helper disabled. Approve full-screen MediaProjection on the phone. Long-press the navigation control and choose **Accept** on the Yamaha display.
3. After the first frame and HMI_FULL, subscribe to PRESET_0 through PRESET_6. Use directions to move a pointer, OK for a tap or long press, Back to return and preset 6 to recenter.
4. Test a harmless menu and return. Check touch delivery and the visible response separately.

## Results and limitations

All seven subscriptions succeeded in the latest stationary test. With fixed landscape enabled, the Samsung rotated automatically after mirroring started. Earlier full-screen tests confirmed Android touch delivery to Motorize and Flitsmeister. The pointer helped where D-pad focus was hard to see. The accessibility service checks window bounds and sends gestures on the unlocked phone. No ADB connection is needed for this path.

Flitsmeister opens its reporting panel in a separate task, so one-task capture can leave that panel visible only on the phone. One earlier Samsung test ended in a system watchdog restart following a capture transition. We cannot attribute that restart to a specific action. Full-screen sharing is the preferred baseline.

The experimental automatic Wi-Fi selector is excluded. In the enabled trial, Pillion detected stable Bluetooth and opened Wi-Fi Settings. MyRide-Link took focus about 2.8 seconds later. The selector did not reach a network click. Network association stays under user control.

## Questions for maintainers

- Which branch should receive the Android changes, and how should SDL identity be configured?
- Would you prefer a first PR limited to preset timing, diagnostics and host tests, followed by a separate opt-in accessibility pointer?
- Which head units and Android versions would be most useful for independent verification?

I can provide a source walkthrough and sanitized test steps. I will keep device identifiers, raw logs, heap dumps, vendor binaries and unrelated platform changes out of the contribution.
