# Pillion Test 4.9 · Yamaha diagnostics

[Download the diagnostic APK](https://github.com/sledgemhammer/pillion_fork/releases/tag/yamaha-v4.9) · [Dutch guide](PILLION-TEST.md) · [Earlier field report](../yamaha-android/docs/UPSTREAM.md)

This independent Android project retains the experimental tools and LeakCanary. This is a debuggable build. Use a test device, review logs before sharing and never publish heap dumps. SDL Wi-Fi mirroring and the pointer do not require ADB. Automatic Wi-Fi connection was removed after inconsistent Samsung results.

Open this directory in Android Studio with SDK 37 and run androidApp. The package app.pillion.sdltest45 updates earlier compatible test builds. Stop other SDL sessions first.

While parked, connect Yamaha Bluetooth, let MyRide-Link start, join the saved Yamaha Wi-Fi manually and retry if needed. Enable the Handlebar accessibility service for real taps, start mirroring and choose Entire screen if prompted. Long-press the Yamaha navigation button and select Accept. The first frame and full navigation activation trigger automatic preset subscriptions.

PRESET_0 goes back, 1 taps or holds, 2/3 move left/right, 4/5 move up/down and 6 recenters the pointer. Single-app sharing can omit follow-up screens, including Flitsmeister report options. Full-screen sharing exposes notifications and other apps. Keep the phone unlocked. See [safety notes](SAFETY.md) and [license](LICENSE.md).
