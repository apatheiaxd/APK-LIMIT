# APK-LIMIT v0.6.0 — reliability increment

## Changes made from the v0.5.0 audit

### Foreground/session accounting
- Screen-off now accounts the final measured interval before pausing the active package.
- Active session snapshots are persisted locally as monitoring ticks are applied.
- On service startup, a saved snapshot is reconciled against the foreground package observed by UsageEvents.
  - If the same package is observed, the session counters are resumed.
  - If no package or a different package is observed, only the last durable snapshot is closed into history. No downtime is fabricated.
- The previous session is now closed when switching foreground packages even if the previous package was removed from the selected set.

### Persistence consistency
- Per-app accounting state and the global weekly usage total are written using a single SharedPreferences editor transaction in `applyUsageTick`.
- This narrows the crash window where one value could persist without the other.

### Version and workflow
- Version is now `0.6.0-reliability`, versionCode 7.
- GitHub Actions artifact names now use v0.6.0.

## Important limitations that remain

- UsageEvents remains an approximate foreground signal; it is not a system-enforced ground truth for split-screen, PiP, OEM transitions, or unusual system overlays.
- The active session checkpoint is local SharedPreferences, not a transactional Room database. A sudden power loss can still lose the last asynchronous preference write.
- A recovered session is resumed only if the foreground package observed at service startup matches the checkpoint. If Android returns incomplete/stale events, the last durable portion is closed as a completed partial session instead of guessing continuity.
- Session history is still a bounded JSON array (100 entries), not a queryable ledger.
- `AppMonitorService` still owns several responsibilities. Full service/overlay/controller separation is not yet complete.
- Dashboard remains a single scroll surface. Full navigation, date filtering, detailed per-app analytics, and graphs remain outstanding.
- Overlay drag, docking, and snap behavior remain outstanding.
- No Android Gradle build or HyperOS device test is claimed by this source-only increment.

## Verification gates

1. Run Gradle unit tests and both APK assemble tasks in GitHub Actions.
2. On Redmi Note 14 / HyperOS, test screen-off while an app is active, app switching, service force-stop/restart, reboot, and Usage Access revocation.
3. Confirm recovered sessions do not double-count actual or weighted time.
4. Confirm history closes once and only once after service restart.
5. Confirm weekly reset and cycle wait/reopen behavior remain unchanged.
