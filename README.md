# Pillion Test 4.9.9 · Yamaha Android fork

**[Android Studio project](yamaha-4.9.9/)** · [Nederlandse handleiding en testresultaten](yamaha-4.9.9/PILLION-TEST.md) · [Original Pillion project](https://github.com/alexandrevega/pillion)

I use a Yamaha Tracer 9 GT+ (2024) with a Samsung Galaxy S24 Ultra running Android 17 and One UI 9. My goal is to keep navigation on the Yamaha dash while using a different app on my handlebar-mounted phone. For example, I can put TomTom on the dash and keep Flitsmeister open on the phone.

This independent fork focuses on Yamaha’s Motorize setup. I use Wi-Fi to avoid wear on the USB connectors. My phone stays awake during mirroring, so screen-off navigation is outside the scope of this project. Normal use requires no ADB connection.

## What works on my setup

- **Entire screen** — The dash mirrors the phone, and the handlebar joystick works as a mouse. Notifications and other apps may appear on the dash.
- **One app** — Pillion moves the selected app into a Samsung pop-up and parks it at the screen edge. Flitsmeister filled the Yamaha display while the phone stayed upright. You can open another app from Pillion’s launcher. In phone tests, Flitsmeister and Google Maps reached 2352 × 1323, while TomTom GO used a smaller window.
- **Handlebar clicks in one-app mode** — Still experimental. Version 4.9.9 addresses a problem where pressing OK briefly hid the shared window and disabled the pointer. Pillion now remembers the pointer position, pauses input and checks the original window before clicking. It cancels the click if the window stays hidden for 1.2 seconds.

In a phone test with simulated joystick and visibility events, Flitsmeister accepted a click and the pointer moved again. Calculator returned to the foreground while Flitsmeister stayed parked at 2352 × 1323. **I still need to verify this fix with the physical joystick on the Yamaha.**

## Build 4.9.9

1. Download or clone the `main` branch.
2. Open **`yamaha-4.9.9/`** in Android Studio. The project at the repository root contains the original Pillion source.
3. Build the `androidApp` debug variant. On Windows, run `.\gradlew.bat :androidApp:assembleDebug` from that folder.

The test app uses `app.pillion.sdltest45` (version code 24). Use the same signing key to update an existing installation. This is a debug build with LeakCanary. Keep heap dumps private and review logs before sharing them.

## Connect and test while parked

On my bike, Wi-Fi has been stable when I connect in this order.

1. Connect the phone to the Yamaha over Bluetooth and let MyRide-Link start.
2. Manually join the saved Yamaha Wi-Fi network. Retry if the first connection fails.
3. Enable the Pillion Test Handlebar accessibility service in the same Android profile as Pillion. For joystick control, turn on **Enable handlebar input** and **Mouse pointer**.
4. For **One app**, start with the selected app full-screen and the phone upright. Enable Samsung pop-up parking in Pillion, start mirroring and choose the app in Android’s sharing dialog. Confirm the app name when Pillion asks. For **Entire screen**, disable pop-up parking first.
5. Long-press the Yamaha navigation control and select **Accept** on the bike.
6. Once the pop-up is parked, use **Pillion’s app launcher** to open another app. Pressing **Home on the phone** can minimize the shared window and turn the dash black.

### If MyRide-Link opens Motorize automatically

On my Samsung, I disabled **Nearby devices** (**Apparaten in de buurt**) under **Settings → Apps → Motorize → Permissions**. That stopped MyRide-Link from launching Motorize automatically. I could still open Motorize manually, and my downloaded maps remained installed. Revoking this permission may affect device discovery.

## Earlier releases and technical notes

The [4.9 APK](https://github.com/sledgemhammer/pillion_fork/releases/download/yamaha-v4.9/Pillion-Test-4.9.apk) belongs to the [earlier 4.9 prerelease](https://github.com/sledgemhammer/pillion_fork/releases/tag/yamaha-v4.9). For 4.9.9, use the build instructions above.

For implementation details, see the [earlier engineering notes](https://github.com/sledgemhammer/pillion_fork/blob/android/yamaha-sdl-pointer/yamaha-android/docs/ENGINEERING.md) and [field report](https://github.com/sledgemhammer/pillion_fork/blob/android/yamaha-sdl-pointer/yamaha-android/docs/UPSTREAM.md).

## Credits and safety

Required Notice: Copyright 2026 the Pillion authors

[PolyForm Noncommercial 1.0.0](LICENSE.md) · [Third-party notices](THIRD-PARTY-NOTICES.md) · [Safety guidance](SAFETY.md)

This independent project is unaffiliated with Yamaha and Garmin. Set up and test only while parked.
