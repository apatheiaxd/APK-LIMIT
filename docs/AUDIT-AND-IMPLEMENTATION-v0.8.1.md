# Audit and implementation — v0.8.1

## Changes
1. Added `ForegroundEventDeduplicator` to prevent the intentional 1-second overlapping UsageEvents queries from processing identical events repeatedly. The key includes timestamp, event type, and package; different events sharing a timestamp remain distinct. The recent-key cache is bounded.
2. Reset the event deduplicator when wall-clock time moves backwards because UsageEvents timestamps use wall-clock time.
3. Changed `onDestroy()` final accounting: it now calls `tickUsage()` only when the display is interactive and a fresh UsageEvents query still confirms the active package as foreground. This avoids attributing a final interval to a stale package.
4. Added unit tests covering duplicates, same-timestamp distinct events, out-of-order events, reset, and bounded cache behavior.
5. CI now uses Gradle 8.13.2 and runs clean, unit tests, lintDebug, debug APK assembly, and release APK assembly.

## Limitations
- The deduplicator is in-memory. After service process restart, the initial UsageEvents replay reconstructs the current foreground state; it does not persist a durable event cursor.
- A bounded cache can eventually evict old keys; the 1-second query overlap makes repeated ancient events unlikely, but this requires device validation.
- UsageEvents foreground attribution remains approximate for PiP, multi-window, OEM event delays, and unusual lifecycle transitions.
- The Gradle Wrapper is not included because the wrapper JAR could not be retrieved in the offline environment.
- Android build, GitHub Actions, and device tests remain unverified.
