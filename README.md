# Pillion Test · Motorize Yamaha Android fork

This is an independent Android fork of **[Pillion by the original Pillion authors](https://github.com/alexandrevega/pillion)**. Visit the original project for official releases, supported platforms and general setup. This fork documents experiments with Yamaha Wi-Fi mirroring and handlebar controls on a Samsung Galaxy S24 Ultra.

## Get Pillion Test 4.9

**[Download the Android APK](https://github.com/sledgemhammer/pillion_fork/releases/download/yamaha-v4.9/Pillion-Test-4.9.apk)** · [Release notes](https://github.com/sledgemhammer/pillion_fork/releases/tag/yamaha-v4.9) · [Android Studio project](https://github.com/sledgemhammer/pillion_fork/tree/yamaha-v4.9/yamaha-4.9) · [Nederlandse handleiding](https://github.com/sledgemhammer/pillion_fork/blob/yamaha-v4.9/yamaha-4.9/PILLION-TEST.md)

4.9 is a diagnostic prerelease with LeakCanary. Review logs before sharing and keep heap dumps private. For development, open the **yamaha-4.9** folder on the [Yamaha branch](https://github.com/sledgemhammer/pillion_fork/tree/android/yamaha-sdl-pointer/yamaha-4.9) in Android Studio. The root project on main contains the upstream code.

## What works and what still needs testing

Field notes updated 19 December 2026. Observations come from the 4.x test series. The latest Samsung window checks used 4.8 on Android 17 / One UI 9.

| Feature | Field result |
| --- | --- |
| SDL Wi-Fi mirroring | Full-screen sharing worked without ADB. Join the saved Yamaha network manually. Automatic Wi-Fi connection was unreliable and was removed in 4.9. |
| Handlebar controls | Automatic PRESET_0 through PRESET_6 subscriptions, pointer movement and taps worked in full-screen tests with Motorize and Flitsmeister. Taps require the Handlebar accessibility service. |
| Landscape | Automatic landscape during mirroring worked on the test phone. |
| Single-app sharing | Some follow-up screens, including Flitsmeister report options, did not appear on the Yamaha. A previous build also froze during a sharing test. Full-screen sharing is the best-tested option. |
| Phone locked | Ordinary screen sharing stops on lock. Independent screen-off navigation with working pointer controls remains unresolved without ADB. |

### Current experiment · TomTom in a floating window

The goal is to keep navigation on the Yamaha while another app has focus on the phone. On the Samsung, sliding the TomTom pop-up almost entirely off the right edge kept its drawing surface active and TomTom selected for sharing. Minimizing it to an icon stopped the activity and removed its drawing surface.

**No Yamaha was connected for that check.** Next, verify whether the Yamaha continues to show the entire moving map and whether handlebar clicks reach TomTom without affecting the foreground app.

## Connecting while parked

1. Connect Yamaha Bluetooth and let MyRide-Link start.
2. Join the saved Yamaha Wi-Fi network. Retry if the first connection fails.
3. Open Pillion Test. Enable its Handlebar accessibility service if you want to send taps to other apps. These are real touches on the unlocked phone.
4. Start mirroring and choose Entire screen if prompted. Notifications and other apps may be visible on the dash.
5. Long-press the Yamaha navigation control and select Accept on the bike.

For implementation details, see the [earlier engineering notes](https://github.com/sledgemhammer/pillion_fork/blob/android/yamaha-sdl-pointer/yamaha-android/docs/ENGINEERING.md) and [field report](https://github.com/sledgemhammer/pillion_fork/blob/android/yamaha-sdl-pointer/yamaha-android/docs/UPSTREAM.md).

## Credits and safety

Required Notice: Copyright 2026 the Pillion authors

[PolyForm Noncommercial 1.0.0](LICENSE.md) · [Third-party notices](THIRD-PARTY-NOTICES.md) · [Safety guidance](SAFETY.md)

This independent project is unaffiliated with Yamaha and Garmin. Set up and test only while parked.
