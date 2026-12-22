# EV3 Remote Dev

Android controller for LEGO Mindstorms EV3 over Bluetooth. It supports a paired gamepad, drive profiles and a raw command console. The Android project is now checked in as source; `EV3 Remote Dev.zip` is retained as the original archive.

## Use

1. Pair the EV3 and gamepad in Android Bluetooth settings.
2. Open the app and select the paired EV3.
3. Check motor ports and sensitivity in Settings. Test with the robot's wheels clear of the ground.

The raw console sends direct commands to the EV3. Use it only when you understand the command bytes and can stop the motors safely.

## Build

Open the repository in Android Studio or run `./gradlew assembleDebug` with JDK 17 and Android SDK 35. The APK is at `app/build/outputs/apk/debug/`; GitHub Actions also publishes it as a workflow artifact. The minimum Android SDK is 24.

## Source

Kotlin app code is under `app/src/main/`. The project uses Jetpack Compose and Gradle's version catalog. See [LICENSE](LICENSE) for license terms.
