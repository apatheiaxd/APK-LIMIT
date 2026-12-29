# Development status — v0.4.0-preview

## Implemented in this increment

### Accounting domain

`UsageAccounting` is a pure transition function used by `AppLimitStore.applyUsageTick()` and the monitoring service. It:

- caps actual usage to the remaining individual five-hour cycle;
- computes progressive weighted contribution using the current streak;
- accepts only the remaining shared weekly budget;
- marks a completed cycle as waiting for a confirmed leave-and-reopen transition;
- does not add usage while the cycle is waiting for reopen;
- reports weekly exhaustion without allowing the weekly total to exceed the configured limit.

Persisted duration fields are clamped to non-negative values during deserialization.

### Floating island

- The overlay is touchable.
- Tap toggles compact/expanded details.
- Long-press opens the dashboard.
- Expanded details include the cycle remainder, current multiplier, and weekly remainder.
- Top placement accounts for system bars and display cutout insets on Android 11+.

### Dashboard

- Added a horizontally scrollable quick-navigation rail for overview, analytics, monitoring, settings, app selection, and cycle status.
- Added a weekly contribution breakdown by selected app, with progress bars against the shared weekly limit.
- Updated the preview version label.

## Verification performed

A standalone Java harness compiled the pure accounting classes and passed five scenarios:

1. actual cycle time and weighted weekly contribution remain separate;
2. the individual cycle caps at five hours and transitions to waiting-for-reopen;
3. a waiting cycle accumulates no usage;
4. weekly contribution is capped at the remaining allowance;
5. negative elapsed input does not mutate state.

The harness used a minimal `org.json` compile stub only to compile the `AppUsageState` model; it did not test Android persistence or runtime behavior.

## Remaining work before a release claim

- Full Android Gradle build and unit-test task.
- Device validation on Redmi Note 14 / HyperOS, including screen-off, PiP, split-screen, notification shade, and OEM process restrictions.
- More robust foreground attribution and explicit diagnostics for missed/delayed UsageEvents.
- Overlay drag/docking, animation, accessibility labels, and more device-specific cutout validation.
- Full dashboard information architecture and analytics/session history.
- Persistence migration strategy and recovery tests before adopting Room or a ledger.
- Review and license-check any external GitHub implementation before code adoption.
- Push to canonical GitHub repository and verify CI after GitHub connector access is available.

## Important limitation

The foreground source remains Android UsageStats events. It is an approximation and cannot guarantee perfect attribution in every multi-window, PiP, OEM, or restricted-background state. The app is not tamper-proof.

## Additional audit correction

The regression run exposed an incorrect pre-existing expectation in `ProgressiveCalculatorTest.negativeStreakIsTreatedAsZero`: a negative streak is clamped to zero, so five minutes must weigh five minutes at 1.0x, not 7.5 minutes. The test expectation was corrected. The overlay inset helper was also corrected to query `currentWindowMetrics` from the service's `WindowManager` instance rather than calling the Activity-only `getWindowManager()` method.

A lightweight local runner executed all 16 pure Java test methods successfully. This is not a substitute for the project's official Gradle/JUnit task or Android compilation.
