# Connection and handlebar guide

[Overview](../README.md) · [Engineering notes](ENGINEERING.md)

## Before the first ride

Park the bike. Pair the phone using the normal Yamaha procedure and confirm that the saved motorcycle network works in Android. Leave MyRide-Link paired for the baseline test. Its necessity has not been isolated. Avoid a second projection client competing for the dashboard. Bluetooth pairing and the video connection are separate steps. Bluetooth alone does not establish this SDL video stream.

In Pillion, choose the Motorize-compatible profile. Under **Settings** check the bike IP and TCP port. Use the actual bike address if it differs from the defaults. An empty address arms USB only. Leave **USB overrides Wi-Fi** off for the wireless test and disconnect any bike USB cable. Use a literal address for predictable behavior. The optional `auto` discovery mode should only be used on a network you control.

## First-time setup on Samsung

1. Open Android Settings → Accessibility → Installed apps → **Pillion Yamaha Lab · Handlebar**. Enable the service if you want pointer clicks and review the Samsung prompt. Return to Pillion and verify **Handlebar service connected**.
2. On Samsung One UI 9, the tester saw a permission prompt once, exactly when switching Handlebar on, and understood it as screen sharing. Android also uses wording about viewing and controlling the screen for accessibility. The exact Samsung wording was not recorded. Check which permission the dialog requests. Enabling Handlebar does not grant permanent screen capture. The tester saw no separate screen-sharing permission prompt when starting mirroring. The choice between one app and the entire screen is described separately below. Follow any additional prompts your device displays.
3. For automatic rotation, enable **Fixed landscape during mirroring** in Pillion Settings. Use **Allow Appear on top** and **Also allow rotation lock** to grant the corresponding permissions. Return to Pillion after each step.
4. Start mirroring with the phone upright. On the tested Samsung, the phone rotated to landscape automatically after mirroring started. Wait for the first image before checking orientation. Stop mirroring and verify that the previous rotation settings return.

## Stationary checklist

1. **Bluetooth first.** Turn on the Yamaha and connect Bluetooth. MyRide-Link starts automatically on the tested phone. Let it reach its main screen before opening Wi-Fi settings.
2. **Wi-Fi next.** Open Wi-Fi settings in Android. Wait for the saved motorcycle network. In the field setup its name matched the Bluetooth name. Select it, wait for the result, and select again if the first attempt fails. Check that the phone remains connected to the motorcycle. Local Wi-Fi may have no internet access.
3. **Now open Pillion.** Verify **Enable handlebar input**, **Mouse pointer** and **Handlebar service connected**. If the warning appears, choose Accessibility and return after enabling the service. **Mirror anyway** allows viewing without pointer taps.
4. **Choose the capture scope on the phone.** Tap **Start mirroring** and follow the Android sharing prompt when shown. **Entire screen** includes subsequent visible menus and other apps, including private content. **A single app** limits what is shown. For example, the Flitsmeister report menu opens in a separate task and did not appear on the Yamaha. Do not click a control you cannot see.
5. **Start the Yamaha display.** Long-press the handlebar navigation control and select **Accept** on the Yamaha screen. This confirmation is on the bike. Wait for the first image and the seven automatic preset results.
6. While parked, keep the desired app in the foreground. Test a harmless control and verify the phone response. Do not submit a real traffic report as a test.
7. Stop in Pillion. Wait for the Android sharing indicator to disappear and allow two more seconds. If the session is still closing, do not repeatedly restart capture.

## Controls

| Native SDL input | Pointer mode | D-pad mode |
| --- | --- | --- |
| PRESET_0 | Back | Back |
| PRESET_1 | Short tap or held press | OK |
| PRESET_2 | Left | Left |
| PRESET_3 | Right | Right |
| PRESET_4 | Up | Up |
| PRESET_5 | Down | Down |
| PRESET_6 | Recenter | Recent apps, Tab inside Pillion |

The white pointer appears only on the dashboard. Use the arrow tip. Holding a direction accelerates it. A five-second cutoff prevents runaway movement after a missed release. The pointer hides after inactivity and returns at its previous position. A yellow ring means the gesture was sent. It does not prove that the destination app handled it. D-pad behavior depends on focus support in each app.

## Permissions and privacy

- **Screen capture** is requested separately when starting a new session. Full-screen mode shares whatever is visible. Hide sensitive notifications before mirroring.
- **Accessibility** is optional for viewing. Pointer taps use window bounds, focus, layers and Android gesture dispatch. D-pad mode can send global actions. The service can retrieve window content under Android's permission model. The lab implementation uses window metadata and package labels and does not search app text or select Wi-Fi networks. Disable the service in Android when it is no longer needed.
- **Nearby devices / Bluetooth** supports the existing transport code. Notifications show the ongoing service. These permissions do not authorize a screen capture.
- **Fixed landscape** is optional. Appear on top allows a small transparent overlay to request rotation. Modify system settings permits the rotation lock. Pillion restores the saved settings on normal teardown. An app can still enforce portrait. Check rotation manually after an abnormal shutdown.
- **Diagnostics** include button times, coordinates, state and coarse app labels. Copy SDL log only after checking for private information. Debug builds include LeakCanary. Never attach raw heap dumps to an issue.

## Troubleshooting

| Symptom | Next check |
| --- | --- |
| Connecting or dashboard connection error | Verify Wi-Fi first, then the IP and port. Long-press the navigation control and select **Accept** on the Yamaha. Stop competing sessions. |
| Pointer moves but does not click | Confirm the correct Handlebar service is connected. Check for a locked phone, overlapping windows or a geometry rejection. |
| Controls inactive | Wait for the first frame and full navigation activation. Inspect PRESET_0 through PRESET_6 and try **Retry preset subscriptions** once. |
| Flitsmeister shows a menu only on the phone | The report chooser opened in a separate Android task. Use Entire screen for this workflow. |
| White screen or frozen system | Stop testing if this occurs. A prior Samsung watchdog restart involved screen capture. The app timeout cannot recover a blocked Android system or detect a white frame that is still being delivered. |

Prefer Entire screen. Do not switch rapidly between capture modes. The one-app mode remains experimental.
