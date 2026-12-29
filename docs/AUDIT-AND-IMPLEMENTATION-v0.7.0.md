# Audit and implementation — v0.7.0

## Implemented
- Added `ui/TourGuide.java`: eight-step first-run step-by-step guide dialog, skip/finish controls, completion persistence, and manual re-open support.
- Added the Panduan quick-navigation item in `MainActivity`.
- Updated the dashboard version label and CI artifact names.
- Removed `getAllStates`, both `addWeeklyUsage` overloads, and `getLastResetMs` after confirming there were no callers in app or test source.
- Updated README and build-script messaging; Android Studio is optional.

## Deliberately not changed
- No external showcase library was imported. A small native implementation avoids new dependency, license, and compatibility risks.
- `AppMonitorService` was not split in this increment: doing so without Android integration tests would create avoidable lifecycle risk.
- The existing `apply()` persistence model remains; it is local-first but not a guarantee against sudden power loss.

## Verification limits
- No Android Gradle build or physical device test was available in this environment.
- Validate first-run display, manual reopen, rotation/recreation, dialog accessibility, and Android 14+ behavior through GitHub Actions and device testing.
