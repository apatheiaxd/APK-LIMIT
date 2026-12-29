# APK-LIMIT v0.5.0 — audit and implementation status

## Scope of this increment

This increment continues from the v0.4.0 preview. The focus is to close concrete correctness and observability gaps found during the second audit, without claiming that Android platform behavior has been validated on a device.

## Changes implemented

### 1. Foreground transition accounting
- Before switching from one foreground package to another, the service now accounts for the final measured interval against the previously active package.
- Before pausing after foreground detection becomes empty, the service accounts for the final measured interval.
- This avoids dropping the last polling interval from the previous app when UsageEvents report a transition.

### 2. Session history
- Completed foreground sessions are persisted locally in SharedPreferences as a bounded history (maximum 100 records).
- Each record stores package name, start/end wall-clock timestamps, actual foreground duration, and accepted weighted contribution.
- Dashboard includes the newest 12 completed sessions.
- History is local-only and does not require network or account access.
- Abrupt process termination can lose the not-yet-closed session record; per-app accounting state is still persisted by the current tick path.

### 3. Cycle boundary recovery
- The service now persists a completion timestamp when it encounters a legacy or corrupted state already at the five-hour boundary, even if the current accounting tick contributes zero milliseconds.
- The pure accounting transition explicitly handles a cycle already at its limit.

### 4. Tests and versioning
- Added regression cases for already-completed cycles, exhausted weekly budget, exact cycle boundary clamping, and negative persisted durations.
- Version updated to `0.5.0-audit-complete`, versionCode 6.
- GitHub Actions artifact names updated to v0.5.0.

## Verification completed in this environment

- Pure Java accounting classes compiled with a standalone Java harness.
- Eight direct accounting smoke assertions passed.
- All project XML files parsed successfully.
- Source archive structure was inspected.
- The Android Gradle build, Android-specific Java compilation, Android runtime behavior, and Redmi Note 14/HyperOS device behavior were not run in this environment.

## Known limitations / remaining design work

- Foreground attribution still relies on UsageStatsManager/UsageEvents and is approximate under PiP, split-screen, OEM event delays, notification shade, and aggressive process management.
- Service and overlay remain in a large `AppMonitorService`; a full modular service/controller/overlay refactor remains.
- Overlay supports tap expansion and long-press dashboard navigation, but not drag, docking, snap, or rich animation.
- Dashboard has quick navigation, weekly per-app contribution bars, and recent session history, but it is still a single ScrollView rather than a full multi-screen navigation architecture.
- SharedPreferences JSON remains the persistence backend. A Room migration is deferred until schema and recovery behavior are designed and tested.
- App selection safety is based on a fixed denylist plus the active home launcher; it cannot guarantee that every OEM-critical app is excluded.
- Usage Access and overlay permissions remain user-granted; the app is not tamper-proof.
- External GitHub projects were reviewed as references, not copied. No dependency or source was imported without a verified license and compatibility review.

## Release gate

Do not call this production-ready until:
1. the full Gradle test/build workflow succeeds;
2. foreground transitions, screen-off/on, app switching, cycle reopen, weekly exhaustion/reset, and reboot recovery are tested on device;
3. session history and reset persistence are checked across process death;
4. overlay position and interaction are checked on Redmi Note 14 / HyperOS and at least one cutout-free device;
5. all user-facing lock behavior is confirmed not to trap the user away from critical system functions.
