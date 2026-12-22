# Pillion Test · Motorize Yamaha Android fork

This is an independent Android fork of **[Pillion by the original Pillion authors](https://github.com/alexandrevega/pillion)**. Visit the original project for official releases, supported platforms and general setup. This fork documents experiments with Yamaha Wi-Fi mirroring and handlebar controls on a Samsung Galaxy S24 Ultra. 

I only focus on motorize and took another approach on app projection with handlebar gesture. At this moment i can display a app on the yamaha screen and another on the phone. Its not a goal to lock the phone as i have my phone on my steer. My goals is flitsmeister on my phone and navigation on the yamaha dash and being able to click with handlebar on buttons in the app.
At this moment :
- Wifi connection is very stable if you connect the right order  (i still use myride link), I dont want to use the usb as it creates wear on the connectors.
- i can mirror the whole phone screen and use handlebar joystick as a mouse
- i can use one app mirror where the app is autmatic moved mostly outside the screen and being mirrored. Next i can op within another app to display on the phone
Like TomTom on the dash and flitsmeister on my phone. It can be any app on you phone.
To do : when mirroring one app have the handlebar joystick working inside the mirrored app.

Note : in order to prevent myride link to open motorize you need to remove one permission in motorize (you will still be able to use it and dont loose installed maps) -  "nearby discovery"/"Appraten in de buurt" needs to be disabled. this way you can you both. i have no intention to create/to be able to turn screen of for my goal, its tricky due to strickt android 17 powersaving and i dont like adb to be on all the time.


## Pillion Test 4.9.9 · Android Studio project

**[Open the 4.9.9 source](https://github.com/sledgemhammer/pillion_fork/tree/android/yamaha-sdl-pointer/yamaha-4.9.9)** · [Nederlandse handleiding en testresultaten](https://github.com/sledgemhammer/pillion_fork/blob/android/yamaha-sdl-pointer/yamaha-4.9.9/PILLION-TEST.md)

Check out the `android/yamaha-sdl-pointer` branch, open **yamaha-4.9.9** in Android Studio and build the `androidApp` debug variant. The test app uses `app.pillion.sdltest45` (version code 24). Use the same signing key as your previous installation to update it in place.

### What changed in 4.9.9

Pressing OK on the handlebar can briefly hide the shared window. Pillion now remembers the pointer position, blocks input during the interruption and checks the original window again before sending a click. If the window stays hidden for 1.2 seconds, Pillion cancels the pending action.

On a Galaxy S24 Ultra, Flitsmeister accepted a test click and the pointer moved again. Calculator returned to the foreground while Flitsmeister stayed parked at 2352 × 1323. The test used simulated joystick and visibility events. **Live verification of 4.9.9 on the Yamaha is still pending.**

## Earlier APK · Pillion Test 4.9

**[Download the Android APK](https://github.com/sledgemhammer/pillion_fork/releases/download/yamaha-v4.9/Pillion-Test-4.9.apk)** · [Release notes](https://github.com/sledgemhammer/pillion_fork/releases/tag/yamaha-v4.9) · [Android Studio project](https://github.com/sledgemhammer/pillion_fork/tree/yamaha-v4.9/yamaha-4.9) · [Nederlandse handleiding](https://github.com/sledgemhammer/pillion_fork/blob/yamaha-v4.9/yamaha-4.9/PILLION-TEST.md)

4.9 is a diagnostic prerelease with LeakCanary. Review logs before sharing and keep heap dumps private. For development, open the **yamaha-4.9** folder on the [Yamaha branch](https://github.com/sledgemhammer/pillion_fork/tree/android/yamaha-sdl-pointer/yamaha-4.9) in Android Studio. The root project on main contains the upstream code.

## Earlier field notes through 4.9

Field notes updated 19 December 2026. Observations come from the 4.x test series. These Samsung window checks used 4.8 on Android 17 / One UI 9.

| Feature | Field result |
| --- | --- |
| SDL Wi-Fi mirroring | Full-screen sharing worked without ADB. Join the saved Yamaha network manually. Automatic Wi-Fi connection was unreliable and was removed in 4.9. |
| Handlebar controls | Automatic PRESET_0 through PRESET_6 subscriptions, pointer movement and taps worked in full-screen tests with Motorize and Flitsmeister. Taps require the Handlebar accessibility service. |
| Landscape | Automatic landscape during mirroring worked on the test phone. |
| Single-app sharing | Some follow-up screens, including Flitsmeister report options, did not appear on the Yamaha. A previous build also froze during a sharing test. Full-screen sharing is the best-tested option. |
| Phone locked | Ordinary screen sharing stops on lock. Independent screen-off navigation with working pointer controls remains unresolved without ADB. |

### Earlier experiment · TomTom in a floating window

The goal is to keep navigation on the Yamaha while another app has focus on the phone. On the Samsung, sliding the TomTom pop-up almost entirely off the right edge kept its drawing surface active and TomTom selected for sharing. Minimizing it to an icon stopped the activity and removed its drawing surface.

**No Yamaha was connected for that check.** Next, verify whether the Yamaha continues to show the entire moving map and whether handlebar clicks reach TomTom without affecting the foreground app.

## Connecting while parked

1. Connect Yamaha Bluetooth and let MyRide-Link start.
2. Join the saved Yamaha Wi-Fi network. Retry if the first connection fails.
3. For single-app parking in 4.9.9, enable the Pillion Test Handlebar accessibility service in the same Android profile as the app. Turn on popup parking, handlebar input and the mouse pointer.
4. Start mirroring, choose **One app** and confirm the selected app. For full-screen mirroring, turn off popup parking and choose **Entire screen**. Notifications and other apps may then appear on the dash.
5. Long-press the Yamaha navigation control and select Accept on the bike.
6. Once the pop-up is parked, use the built-in app launcher to switch apps. On the S24 Ultra, pressing Home on the phone can minimize the shared window and turn the dash black.

For implementation details, see the [earlier engineering notes](https://github.com/sledgemhammer/pillion_fork/blob/android/yamaha-sdl-pointer/yamaha-android/docs/ENGINEERING.md) and [field report](https://github.com/sledgemhammer/pillion_fork/blob/android/yamaha-sdl-pointer/yamaha-android/docs/UPSTREAM.md).

## Credits and safety

Required Notice: Copyright 2026 the Pillion authors

[PolyForm Noncommercial 1.0.0](LICENSE.md) · [Third-party notices](THIRD-PARTY-NOTICES.md) · [Safety guidance](SAFETY.md)

This independent project is unaffiliated with Yamaha and Garmin. Set up and test only while parked.
