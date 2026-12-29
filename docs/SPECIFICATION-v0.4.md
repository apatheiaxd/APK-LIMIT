# APK Limit — System Specification v0.4

## Platform target

- Package: `com.apklimit`
- Version: `0.3.0` (`versionCode=4`)
- `minSdk=26`, `targetSdk=36`, `compileSdk=36`
- Device test target: Redmi Note 14 family with Xiaomi HyperOS
- Local-first; no account, analytics, network permission, or data upload

## Core rules

1. The user selects launchable third-party apps to include in one shared weekly allowance.
2. Each selected app has an individual cycle of five hours of actual foreground usage.
3. Actual usage is counted only while that app is detected as foreground and the display is interactive.
4. When the app reaches five hours actual usage, the cycle enters `WAITING_FOR_REOPEN`. No further usage from that app is counted until it has left the foreground and subsequently returns.
5. The next cycle begins only on that confirmed return. The completion timestamp and wait state are persisted so restarting APK Limit does not silently start another cycle while the same app is still open. A device reboot counts as leaving the previous foreground session.
6. The progressive multiplier begins at 1.0x and increases by 0.5x for each completed five-minute segment in that app's streak. The multiplier is applied segment-by-segment.
7. A 15-minute gap without using an app resets that app's progressive streak to 1.0x.
8. Weighted contributions from all selected apps accumulate into one shared weekly allowance.
9. When weekly usage reaches the allowance, every selected app is blocked while foregrounded. The weekly lock does not erase any unfinished individual cycle.
10. The user-configured weekly reset day and time use the device's local time zone. A reset clears weekly contributions and unlocks weekly-blocked apps; it preserves per-app cycle progress.
11. If the allowance is changed after weekly use has started, the new value is pending until the next weekly reset. If weekly usage is zero, the change applies immediately.

## States

- `UNLOCKED`: the selected app may be used and counted.
- `WAITING_FOR_REOPEN`: its 5-hour actual-use cycle completed; waiting for a real foreground leave-and-return sequence.
- `WEEKLY_LOCK`: shared weekly allowance exhausted; all selected apps show a blocking overlay while foregrounded.
- Privacy/PIN lock is not implemented in this version and is not conflated with usage lock.

## Monitoring and enforcement architecture

- Foreground metadata: Android `UsageStatsManager` / `UsageEvents`.
- User grants Usage Access manually in Settings.
- Status pill and lock surface: `TYPE_APPLICATION_OVERLAY`; user grants Display over other apps manually.
- Monitor: user-started foreground service with a persistent notification and Android 14+ `specialUse` service subtype description.
- No `AccessibilityService`, no `BIND_ACCESSIBILITY_SERVICE`, no accessibility window-tree retrieval.
- No `INTERNET`, `QUERY_ALL_PACKAGES`, SMS, contacts, call-log, or notification-listener permissions.
- App selection filters known critical system packages and currently resolvable Home launchers to reduce accidental device lockout.

## v0.3.0 implementation notes

- The shared weekly budget accepts only the remaining weighted allowance; stored usage and per-app contributions cannot exceed the configured cap.
- The status pill is touchable and opens the dashboard. Its vertical offset accounts for the display-cutout safe inset on Android 11+; OEM-specific overlay placement still requires device validation.
- The dashboard uses an Aurora-inspired indigo/violet gradient palette.

## HyperOS considerations

- The user may need to enable Background autostart for APK Limit.
- The user may need to set the app battery policy to No restrictions / allow background activity.
- Usage Access and overlay grants must remain enabled.
- If HyperOS stops the foreground service, the app can undercount; the UI must show service status and test logs must document this.
- The precise settings menu names vary across Redmi Note 14 variants, region, and HyperOS release.

## Limitations

- UsageStats events are not a perfect real-time foreground oracle. Multi-window, picture-in-picture, system dialogs, or OEM event behavior may affect accounting.
- `TYPE_APPLICATION_OVERLAY` cannot cover every protected system surface and can be revoked by the user.
- The device owner can revoke special access, force-stop/uninstall the app, use Safe Mode, or otherwise bypass a regular app lock. This is not a kiosk/device-owner product.
- The build cannot be represented as Play Protect-approved. Play Protect independently scans sideloaded APKs; a code or permission redesign does not guarantee approval.

## v0.6.0 reliability additions

- The monitor accounts the last measured interval before pausing on screen-off.
- In-progress session counters are checkpointed locally and reconciled after service restart.
- Per-app state and global weekly usage are written together for each accounting tick.
- Session checkpoint recovery never fabricates usage during service downtime.
