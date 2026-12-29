# APK-LIMIT v0.6.0 — development status

This is a source-only reliability increment after the v0.5.0 second audit.

## Implemented
- Final measured interval is accounted before screen-off pause.
- In-progress session checkpoint is persisted locally during active monitoring.
- Checkpoint is reconciled after service restart against the observed foreground package.
- Session close is idempotent using a stable package/session-start key, preventing duplicate history entries if a crash occurs between history persistence and checkpoint removal.
- Previous session closes even if its package was deselected during use.
- App state and global weekly usage are committed together through one SharedPreferences editor.
- Version and GitHub Actions artifact names updated.

## Not implemented yet
- Room migration and normalized session ledger.
- Full service/controller/overlay modularization.
- Multi-screen dashboard and full analytics.
- Overlay drag/dock/snap.
- Full event deduplication and stronger multi-window/PiP foreground attribution.
- Device validation on HyperOS.

## Verification status
Source changes and XML structure are statically inspected. This source archive has not been built with Gradle in this environment and has not been installed or exercised on a physical device. GitHub push and repository actions are left to the project owner.
