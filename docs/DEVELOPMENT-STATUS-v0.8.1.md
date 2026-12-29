# Development status — v0.8.1

## Implemented
- Bounded de-duplication of overlapping UsageEvents query windows.
- Distinct events with the same timestamp are retained when package or event type differs.
- Older out-of-order events are ignored while the dedupe watermark is active.
- Dedupe state is reset when the wall clock moves backwards.
- Service destruction accounts the final interval only when the same package is still confirmed foreground and the display is interactive.
- CI workflow aligned to Gradle 8.13.2 and extended with clean and lintDebug.
- Added five pure-Java unit tests for event deduplication.

## Not completed
- Gradle Wrapper files are not present. The wrapper JAR could not be fetched in the offline environment; no placeholder JAR was fabricated.
- No Android SDK / Gradle build was run.
- No GitHub push or Actions execution was performed.
- No physical-device lifecycle, PiP, split-screen, reboot, or force-stop test was performed.
- AppMonitorService has not yet been fully decomposed.
- Room migration remains deferred pending a migration plan and backup/rollback tests.
