# Pillion Yamaha Lab for Android

A field-test branch of [Pillion](https://github.com/alexandrevega/pillion) for Yamaha dashboards that use the Motorize-compatible SmartDeviceLink (SDL) profile. This source snapshot combines full-screen Wi-Fi mirroring, automatic handlebar subscriptions and a dashboard pointer that can tap the phone. It is an independent non-commercial experiment. It has no affiliation with Yamaha or Garmin.

**Set up and test while parked.** Read [Safety](SAFETY.md) before connecting. The pointer sends real touches to the unlocked phone. Full-screen sharing can expose messages, notifications and anything else you open.

[Connection and controls](docs/RIDER.md) · [Engineering handoff](docs/ENGINEERING.md) · [Field report for upstream](docs/UPSTREAM.md)

## First connection

See [first-time Samsung setup](docs/RIDER.md#first-time-setup-on-samsung) for the accessibility prompt, screen sharing and rotation permissions. With **Fixed landscape during mirroring** enabled, the test phone rotated automatically after mirroring started.

1. Connect the phone to the Yamaha over **Bluetooth**. On the tested setup MyRide-Link starts automatically. Let it finish opening.
2. Open Android Wi-Fi settings. Join the saved motorcycle network and verify the connection. If the first attempt fails, select the network again.
3. **Start Pillion** after Wi-Fi is connected. Use **Motorize-compatible (Wi-Fi / USB)**. The test setup used `192.168.0.1` on TCP port `12345` with **Dedicated dash display** off. For pointer clicks, enable **Pillion Yamaha Lab · Handlebar**. See [permissions](docs/RIDER.md#permissions-and-privacy).
4. Tap **Start mirroring**. In Android choose **Entire screen** for all visible menus, or **A single app** for limited sharing. A new task may be missing from the dashboard in single-app mode. Follow the prompts shown on your phone. The One UI 9 tester reported no separate permission pop-up after choosing the scope.
5. On the **Yamaha**, long-press the handlebar navigation control, then select **Accept** on the dashboard. Wait for the image and preset results. Keep the intended app in front and the phone unlocked.

No USB cable, ADB, Wi-Fi password entry in Pillion or automated Settings interaction is needed for this route. The separate experimental locked-screen helper still uses ADB. Manual network selection is intentional.

## Build from source

Open the folder containing `settings.gradle.kts` in Android Studio and run **androidApp** on a phone. The reference environment is Android Studio Rabbit 3 Patch 1, the bundled Java 25 runtime, SDK 37, target 36, AGP 9.5.3, Kotlin 2.3.20 and Gradle wrapper 9.9.4. The first sync needs the SDK and dependency downloads.

```powershell
.\gradlew.bat :androidApp:assembleDebug :composeApp:testAndroidHostTest
```

On Linux or macOS run `sh gradlew :androidApp:assembleDebug :composeApp:testAndroidHostTest`. The debug APK is written under `androidApp/build/outputs/apk/debug/`. The package ID is `app.pillion.yamahalab`. It installs alongside the original and the private test line. Use only one active projection session and enable the correct accessibility service.

## Scope and distribution

The two Gradle modules target Android only. Shared Kotlin code remains in `composeApp`. This snapshot omits iOS targets, the experimental Wi-Fi selector and the automatic upstream release check. Device observations are from predecessor builds. The repackaged app requires a separate field test.

Read [the engineering notes](docs/ENGINEERING.md#before-distribution) before publishing or merging, especially the SDL identity and accessibility review. No vendor APK, firmware, pairing credentials or raw field logs are included.

Required Notice: Copyright 2026 the Pillion authors

[PolyForm Noncommercial 1.0.0](LICENSE.md)
