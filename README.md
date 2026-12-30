# APK Limit v0.9.0 (Redmi Note 14 / HyperOS)

APK Limit is a local-first Android app-usage limiter. This revision removes the Accessibility Service dependency from v0.1.0 and uses the narrower Android Usage Access event API plus an explicitly granted app-overlay window. No network permission, analytics SDK, account, or data upload is included.

## New in v0.9.0

- **Daily limit per app**: locks one app until local midnight. It counts all real use.
- **Block hours**: closes every selected app during a daily window, including windows past midnight.
- **Settings PIN** (optional): asked before a limit is loosened, monitoring is stopped, or the emergency pass is used. Stored as a salted PBKDF2 hash. A forgotten PIN cannot be recovered.
- **Emergency pass**: opens a locked app for 5 minutes, at most twice a day.
- **Dynamic island**: a pill with a countdown to the nearest lock, a progress ring, an expandable panel, warnings at 5 and 1 minutes, swipe to hide, and an adjustable position. Hidden in landscape except for warnings.
- **Reliable foreground detection**: moving between screens inside one app no longer stops the counting.
- **Resume after reboot or update** when monitoring was switched on.

Parts were adapted from MIT-licensed projects; see [THIRD_PARTY_NOTICES](app/src/main/assets/THIRD_PARTY_NOTICES.md).

## What changed from v0.1.0

- Removed `AccessibilityService` and `TYPE_ACCESSIBILITY_OVERLAY`.
- Foreground package tracking now uses `UsageStatsManager` events.
- The monitor is a user-started foreground service with an ongoing notification.
- The Dynamic-Island-style status pill and weekly lock screen use `TYPE_APPLICATION_OVERLAY`, which requires the user to grant "Display over other apps".
- Added screen-off/on handling to avoid counting phone-lock time as app use.
- The service is not exported and declares the Android 14+ `specialUse` foreground-service subtype transparently.
- Excluded system Settings, System UI, phone/dialer, permission controller, package installer, and the current Home launcher from the app-selection list to reduce accidental self-lockout.
- Added receiver handling for device time/date/time-zone changes so the next weekly reset is recalculated in the device's local time zone.
- The application ID remains `com.apklimit` for release builds.
- Added an Aurora-inspired indigo/violet gradient treatment to the main interface.
- Made the floating status pill expandable/collapsible on tap, dashboard-launchable on long-press, and positioned it below system bars/display cutouts on Android 11+.
- Capped accepted weekly weighted contributions at the configured allowance to prevent the stored weekly total and per-app contribution from exceeding the hard limit.
- Extracted per-tick cycle and weekly accounting into `UsageAccounting`, added regression tests, dashboard quick navigation, and a weekly contribution breakdown by app.

## Accounting behavior

- Each selected app has its own cycle of 5 hours of actual foreground use.
- Time is counted only while the screen is interactive and the selected app is the foreground app.
- After 5 actual hours, that app's cycle counter resets and waits for the user to leave and open that app again before its next cycle starts.
- Every app contributes progressive weighted usage to one shared weekly allowance.
- The multiplier starts at 1.0x and increases by 0.5x at every five-minute streak boundary. It is applied interval-by-interval, not retroactively.
- A 15-minute gap without using a given app resets that app's progressive streak to 1.0x.
- When the shared weekly allowance is reached, every selected app is blocked while it is in the foreground.
- The weekly reset day/time is configurable. Reset clears weekly contributions and unlocks weekly-locked apps, but preserves each app's individual 5-hour cycle state.
- A weekly allowance change after usage has begun takes effect on the next weekly reset; when weekly usage is zero, it takes effect immediately.

## Android permissions and why they are needed

APK Limit does not request Accessibility permission.

1. **Usage Access** (`PACKAGE_USAGE_STATS`): user grants this manually in Android's Usage Access settings. APK Limit reads app foreground/background event metadata only. It does not read the screen, view hierarchy, messages, or keystrokes.
2. **Display over other apps** (`SYSTEM_ALERT_WINDOW`): user grants this manually so the status pill and lock overlay can appear above selected apps.
3. **Notifications**: the user is asked for notification permission on Android 13+. It is used to show the persistent monitoring-service notification. If denied, Android may show the active foreground service only in its system Active Apps/Task Manager surface.
4. **Foreground service**: started only by the user from APK Limit. Its persistent notification states that local app monitoring is active.

The app has no `INTERNET` permission. Usage data stays in the app's private local storage. The project targets API 36 (Android 16) so the binary does not declare an obsolete Android target for current Android releases; it remains installable on Android 8.0+ devices that meet the runtime API requirements.

## Redmi Note 14 / HyperOS setup

The app uses standard Android APIs and does not depend on a specific 4G/5G variant. On Redmi Note 14, menu names can vary by HyperOS release and region.

1. Install and open APK Limit.
2. Open **Usage Access** from the Monitor Service card and allow APK Limit.
3. Open **Display over other apps** and allow APK Limit.
4. Allow notifications so the monitoring state is visible.
5. Return to APK Limit and tap **Mulai monitoring**.
6. In HyperOS, enable **Background autostart** for APK Limit if this option is present. Xiaomi's support path on supported versions is Settings > Apps > Permissions > Background autostart.
7. In the app's battery settings, use **No restrictions** / allow background activity if HyperOS offers it. Do not enable Ultra Battery Saver while relying on continuous monitoring.
8. Test with one non-critical app before adding more applications.

Xiaomi support documentation explains Background autostart controls and notes battery saver modes can restrict background activity. Menu labels may differ on Redmi Note 14 variants.

## Limitations (important)

This is a personal-use prototype, not a tamper-proof kiosk or parental-control product.

- Usage Access events can be delayed, incomplete for some app/window transitions, or affected by OEM process management.
- HyperOS may stop the foreground service unless background autostart/battery settings permit it.
- Overlay windows cannot cover every protected system screen and can be disabled by the user.
- The owner can still revoke Usage Access, revoke overlay access, force-stop/uninstall the app, reboot into Safe Mode, or otherwise bypass the limit.
- No normal third-party app can guarantee a lock that the device owner cannot bypass.
- If a selected app is visible in split-screen or picture-in-picture, accounting may not exactly equal human attention time. Test these cases before relying on the weekly numbers.
- After a finished 5-hour cycle, weekly counting for that app pauses until it is left and reopened. Set a daily limit to close that gap.
- Apps that forbid overlays on their own screens can hide the island and the lock.

## Build requirements

- JDK 17
- Android SDK Platform 36 (compileSdk 36 / targetSdk 36)
- Android Build Tools 36.0.0
- Android Gradle Plugin 8.13.2
- Gradle 8.13

Open this project in Android Studio and let Gradle sync. For a debug test build:

```bash
gradle --no-daemon assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Debug builds use application ID `com.apklimit.debug` so they can be installed alongside a release build. Android 15/16 edge-to-edge system bar insets are handled explicitly in the main screen.

## Signed release APK

A signed release build is preferable for repeat installs/updates. Create and securely keep your own signing key; do not upload it to a public repository or share it in chat.

Example key generation (run once on your own computer):

```bash
keytool -genkeypair -v -keystore apk-limit-release.jks -alias apk-limit \
  -keyalg RSA -keysize 4096 -validity 10000
```

Then set these environment variables before building:

- `APK_LIMIT_KEYSTORE_PATH` — path to `apk-limit-release.jks`
- `APK_LIMIT_KEYSTORE_PASSWORD`
- `APK_LIMIT_KEY_ALIAS` — e.g. `apk-limit`
- `APK_LIMIT_KEY_PASSWORD`

Build with:

```bash
gradle --no-daemon assembleRelease
```

The output is `app/build/outputs/apk/release/app-release.apk` when signing variables are provided. Without signing variables, Gradle creates an unsigned release APK that Android cannot install until it is signed.

Keep the same keystore for every future APK Limit update. If you lose it, Android will not accept a later APK as an update to the installed release.

## Play Protect

Rebuilding, changing the target SDK, or signing an APK does not guarantee that Play Protect will approve it. Play Protect independently scans sideloaded apps and can recommend a scan, block installation, disable, or remove an app it considers potentially harmful. This build targets API 36; Google Play's current requirement for new apps and updates is API 36 or higher, effective August 31, 2026. Do not turn off Play Protect or disguise the app to bypass that review. If a warning remains, use the Play Protect scan/review flow and inspect the exact warning text. This revision removes Accessibility access and avoids internet access, but still needs Usage Access and overlay permissions for its declared function.

## License

MIT. See [LICENSE](LICENSE).

## Update note from v0.1.0

The previous prototype used Accessibility Service. Version 0.3.0 no longer uses that service and changes the monitoring permissions. If a previously installed v0.1.0 release/debug package has a different signing certificate, Android will not accept this as an in-place update. Uninstalling the older package may erase its private settings; export/migration of prior app data is not implemented.

## Local build toolchain

The project is configured for JDK 17, Gradle 8.13, Android SDK Platform 36,
and Android Build Tools 36.0.0. In Android Studio, select the installed JDK 17
as the Gradle JDK and use the locally installed Gradle 8.13 distribution.

From the project root, run:

```bash
gradle --no-daemon testDebugUnitTest assembleDebug
```

GitHub Actions uses its own hosted runner and provisions the same JDK and
Gradle versions independently; it does not use the developer laptop's local
installation.


## Version history

See [CHANGELOG](CHANGELOG.md). Earlier audits and status notes are in `docs/`.

## v0.8.0 — onboarding and maintenance

- Added a dependency-free, first-run Tour Guide with eight short steps.
- Added a Panduan entry to dashboard quick navigation; users can reopen the guide.
- Removed unused store APIs that had no callers in application or test source.
- Updated dashboard version label and GitHub Actions artifact names.
- Android Studio is optional; GitHub Actions remains the recommended build path.

The tour explains the dashboard and permissions. Android Settings screens are intentionally not controlled by the tour.


## Current development status

v0.9.0 builds locally and passes its unit tests and lint. It has not been run on a device or emulator yet; see [BUILD-STATUS](BUILD-STATUS.md).
