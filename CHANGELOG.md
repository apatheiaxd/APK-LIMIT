## [0.9.0] - 2026-12-30

### Added
- Daily limit per app, block hours, settings PIN, and a five-minute emergency pass (twice a day).
- New dynamic island: countdown to the nearest lock, progress ring, expandable panel, one-time warnings, gestures, and position settings with a live preview.
- Monitoring resumes after a reboot or app update when it was switched on.
- Licence notices for adapted MIT code, readable from the dashboard footer.

### Changed
- The countdown shows real time until the nearest lock, taking the rising multiplier into account.
- The lock screen shows the reason, a live countdown, and when the app opens again.
- Overlay code moved out of AppMonitorService into the island and lock packages.

### Fixed
- Moving between screens inside one app could mark it as closed, which stopped counting and locking.
- Starting the service without the required access crashed the app because startForeground was never called.
- Restarting the service command could lose the current foreground app.
- WeeklyResetScheduleTest failed on every machine outside UTC.

## [0.8.0] - Reliability patch

- Account the final measured foreground interval before service teardown, without counting screen-off time.
- Reconcile stale active-session checkpoints at startup when foreground identity, app selection, or weekly budget state does not permit resumption.
- Register the runtime screen receiver as non-exported on Android 13+.
- Keep first-run Tour Guide incomplete when dismissed with Back/outside tap; only explicit Skip or Done completes it.
- Validate weekly reset day/hour/minute and isolate local-calendar scheduling in a pure Java helper.
- Add weekly reset schedule regression tests.
- Update build workflow artifact names and active documentation for v0.8.0.

# Changelog

## 0.3.0 — Aurora Edition
- Apply a dark Aurora gradient palette to the dashboard and cards.
- Make the floating status pill tappable to return to the dashboard.
- Offset the status pill below the display cutout safe inset on Android 11+.
- Enforce a hard ceiling on weekly weighted usage and per-app contribution accounting.
- Expand unit coverage for progressive multiplier boundaries, continuation, invalid durations, and weekly budget caps.
- Bump versionCode to 4 and versionName to 0.3.0.

## 0.2.1
- Target Android 16 / API 36 and retain Android 8.0+ runtime compatibility.
- Handle Android 15/16 edge-to-edge insets in the main screen.
- Persist cycle-completion timestamps and require a confirmed leave-and-reopen event before starting the next 5-hour cycle, including across service restarts.
- Mark completed cycles as left after device reboot or screen-off transition.
- Add unit tests for progressive accounting.

## 0.2.0
- Replaced Accessibility Service tracking with UsageStatsManager events.
- Replaced Accessibility overlay windows with user-authorized application overlays.
- Added visible foreground-service notification.
- Added Xiaomi HyperOS setup guidance.

## 0.4.0-preview — accounting and interaction foundation

- Extracted per-tick usage transitions into the pure `UsageAccounting` domain component.
- Centralized cycle capping, progressive weighted contribution, and weekly budget acceptance in one transition.
- Added regression tests for cycle completion, waiting-for-reopen, weekly budget exhaustion, and negative elapsed input.
- Expanded the floating island: tap to expand/collapse live usage details; long-press to open the dashboard.
- Improved top positioning by considering both system-bar and display-cutout insets.
- Added horizontal quick-navigation chips to jump between dashboard sections.
- Added a weekly contribution breakdown by selected app with per-app progress bars.
- Sanitized persisted duration fields against negative/corrupt values.

This is an incremental development preview, not a completed release. Full service, OEM, persistence, and device validation remain outstanding.

## 0.5.0-audit-complete — transition accounting and session history

- Account the final measured interval against the previous foreground app before app switches and pauses.
- Add bounded local completed-session history (up to 100 records).
- Add a recent-session dashboard section showing actual duration and weighted contribution.
- Recover an already-completed five-hour cycle by persisting its completion timestamp.
- Add regression tests for exhausted weekly budget, exact cycle boundaries, legacy completed state, and negative persisted durations.
- Update GitHub Actions artifact names and app version to 0.5.0.

## 0.6.0-reliability — monitoring recovery and accounting durability

- Account the final measured foreground interval before screen-off pauses the active app.
- Persist in-progress session checkpoints locally during monitoring.
- Reconcile a checkpoint after service restart: resume only when the same foreground package is detected; otherwise close the durable portion without inventing unobserved time.
- Close the active session when the foreground package changes, including when the app was removed from the selected set.
- Persist per-app accounting state and global weekly usage in one SharedPreferences editor transaction per tick.
- Update app version to 0.6.0 and CI artifact names.


## [0.7.0] - 2026-12-29

### Added
- First-run onboarding tour with eight steps and a reusable Panduan entry.

### Changed
- Updated dashboard version label and CI artifact names.
- Clarified that Android Studio is optional for local builds.

### Removed
- Removed unused AppLimitStore APIs with no source or test callers.


## v0.8.1-integration
- Added bounded UsageEvents overlap deduplication with same-timestamp event preservation.
- Final service-destroy accounting now requires Android to confirm the same foreground package.
- Added unit tests for event deduplication, ordering, reset, and bounded memory.
- Aligned GitHub Actions Gradle version with the Android Gradle Plugin and added clean + lintDebug.
