# Build status — APK Limit v0.2.1

This package contains the Android source project, launcher assets, tests, documentation, and a GitHub Actions build workflow.

## Important: no APK binary is included

The current execution environment does not have Android SDK Platform 36, Android Build Tools 36.0.0, or Gradle installed, and it cannot resolve the required Android/Gradle download hosts. Therefore an Android APK could not be compiled or device-tested here. Do not treat this source archive as an installable APK.

## Build on a computer

1. Install JDK 17, Android Studio (with Android SDK Platform 36 and Build Tools 36.0.0), and Gradle 8.13.
2. Open this folder in Android Studio and allow Gradle Sync.
3. Run `gradle --no-daemon testDebugUnitTest assembleDebug` for a debug test build.
4. Find the debug APK at `app/build/outputs/apk/debug/app-debug.apk`.
5. For a release APK, create and keep your own signing key. Configure `APK_LIMIT_KEYSTORE_PATH`, `APK_LIMIT_KEYSTORE_PASSWORD`, `APK_LIMIT_KEY_ALIAS`, and `APK_LIMIT_KEY_PASSWORD`, then run `gradle --no-daemon assembleRelease`.

A release signed with a different key cannot update an already-installed copy of the same application ID. Keep one signing key for future updates.

## Redmi Note 14 / HyperOS

The project uses Android's Usage Access, a user-approved application overlay, and an explicitly started foreground service. It does not use Accessibility Service and does not request Internet access. On HyperOS, manually grant Usage Access and Display over other apps, allow notifications, enable Background autostart if available, and set battery use to No restrictions / allow background activity. Menu names vary by HyperOS version and region.

## Play Protect

This project does not attempt to bypass or conceal itself from Play Protect. A source rebuild, target SDK update, or signature does not guarantee that Play Protect will permit sideloading. The exact warning shown on the phone is required to identify whether the issue is a harmful-app classification, scan recommendation, compatibility warning, or another block. If Play Protect continues to flag a build, use Google's review/appeal process rather than disabling protection.
