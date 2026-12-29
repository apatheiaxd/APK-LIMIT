# Audit and implementation report — v0.3.0

## Scope

Based on the supplied APK-LIMIT source archive. The implementation retains the v0.4 functional rules: per-app five-hour actual-use cycle, foreground-only accounting, progressive weighted contribution, 15-minute streak reset, shared weekly allowance, and configurable weekly reset.

## Findings and actions

| Area | Finding | Action in v0.3.0 |
|---|---|---|
| Weekly accounting | The previous store added the full weighted tick even when less allowance remained, allowing weekly totals and app contribution to exceed the configured cap. | Clamp accepted contribution to the remaining allowance. |
| Floating status pill | The view was explicitly `FLAG_NOT_TOUCHABLE`, so it could not act like an interactive island. | Remove the not-touchable flag and make the pill open the dashboard on tap. |
| Display cutout | The pill used a fixed top offset. | Add display-cutout safe inset to its top offset on Android 11+. |
| Dashboard presentation | Cards and background used flat dark fills. | Introduce Aurora-inspired indigo/violet gradient background and cards. |
| Accounting tests | Only three basic progressive calculator tests existed; weekly budget logic had no pure regression tests. | Expand calculator tests and add `WeeklyBudget` tests. |
| Reproducible build | No Gradle wrapper was included. | Kept GitHub Actions as the build entry point using Gradle 8.13; wrapper was not added because distribution downloads are unavailable in this execution environment. |

## Preserved architecture and privacy

- `UsageStatsManager` / `UsageEvents` remains the foreground metadata source.
- No AccessibilityService was added.
- No Internet permission or analytics/data upload was added.
- Usage state remains local in SharedPreferences JSON.
- User-started foreground service and overlay permission model remain unchanged.

## Known limitations not silently solved

- UsageEvents are an approximate foreground oracle; PiP, multi-window, system dialogs, and OEM event delays can affect attribution.
- HyperOS can restrict or stop background work. Device-level testing is still mandatory.
- The service remains monolithic and persistence remains SharedPreferences JSON; a Room migration and session ledger are deferred to avoid a risky schema migration without a device-tested migration path.
- The overlay safe inset change is source-level only until tested on the Redmi Note 14.
- The app is not tamper-proof and cannot guarantee Play Protect approval.

## Verification

The Java accounting helpers are covered by unit tests in `app/src/test`. A full Android build and instrumentation/device test were not available in this environment because Gradle and Android SDK are absent and outbound DNS to Gradle distribution hosts failed. GitHub Actions must be run against the canonical repository to produce APK artifacts.
