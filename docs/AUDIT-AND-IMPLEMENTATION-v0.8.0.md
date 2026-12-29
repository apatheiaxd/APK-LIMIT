# APK-LIMIT v0.8.0 — Reliability implementation

## Implemented
1. `AppMonitorService.onDestroy()` now ticks the final interval only if the display remains interactive, then closes the session. Screen-off intervals are not counted.
2. Startup checkpoint reconciliation now closes a checkpoint if the foreground package cannot be confirmed, the package is no longer selected, or the weekly budget is already exhausted.
3. Runtime screen receiver uses `Context.RECEIVER_NOT_EXPORTED` on API 33+.
4. Tour Guide Back/outside cancellation no longer sets the completed preference. Explicit Skip and Done still complete it.
5. Weekly reset schedule fields are validated instead of silently clamped. Calculation is delegated to `WeeklyResetSchedule`, which uses the device's local calendar/timezone.
6. Added `WeeklyResetScheduleTest` for invalid fields, same-day future/past, and exact-boundary behavior.

## Remaining work
- Full process-death, reboot, screen-off, timezone, and alarm-delay integration tests on Android.
- Add Gradle Wrapper (requires a verified wrapper distribution/JAR); current CI continues using Gradle setup action.
- Split `AppMonitorService` into monitor, accounting coordinator, session manager, and overlay controller.
- Migrate session history/state from JSON SharedPreferences to Room with a tested migration path.
- Add UsageEvents overlap/deduplication tests and validate PiP/multiwindow behavior.
- Run GitHub Actions and install the debug APK on Redmi Note 14 / HyperOS.

## Limitations
No claim is made that an Android APK was built or device-tested for this version.
