# Pillion Test 4.9.9

Open this folder in Android Studio and build the androidApp debug variant. The test application ID is `app.pillion.sdltest45`. Use the same signing key as your previous test installation for an in-place update.

See [the Dutch instructions and test notes](PILLION-TEST.md) and [safety guidance](SAFETY.md). Use only while stationary. Enable the Handlebar accessibility service only if you want to use its controls. In single-app parking mode, confirm the selected app and use the built-in launcher instead of Home.

This build retains the pointer during short visibility changes triggered by OK. Input stays blocked while the shared window is hidden. The original window must pass the identity and size checks before a click. A 1.2 second timeout cancels a pending action. The phone test used simulated button and visibility events. Testing on the motorcycle is still needed.
