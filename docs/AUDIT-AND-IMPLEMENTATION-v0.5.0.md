# Second audit — v0.4.0 preview → v0.5.0

## Findings addressed

| Finding | Severity | Change |
|---|---|---|
| Last polling interval could be attributed to neither app during a foreground transition | High | Account old active package before switching |
| Last interval could be lost when foreground event stream became empty | High | Tick before pausing |
| No completed session history despite analytics requirement | Medium | Bounded local session history and dashboard list |
| Legacy state already at five-hour boundary could enter waiting state without completion timestamp | Medium | Persist cycle completion timestamp in zero-count transition |
| CI artifact labels lagged source version | Low | Updated artifact names |

## Findings not fully closed

| Area | Status | Why it remains open |
|---|---|---|
| Foreground detection | Partial | UsageEvents is inherently approximate across OEM and multi-window states |
| Overlay interaction | Partial | Tap/long-press implemented; drag/dock/animation remain |
| Dashboard architecture | Partial | Quick navigation is still within a single ScrollView |
| Persistence | Partial | JSON SharedPreferences is bounded and local, but not transactional Room storage |
| Device resilience | Unverified | Requires actual HyperOS testing |
| External references | Reviewed only | No copy/import until license and compatibility checks justify it |

## Review notes

- `UsageAccounting` intentionally tracks actual cycle time separately from weighted weekly contribution. When weekly budget is exhausted during a tick, the accepted contribution is capped at the remaining budget and the service locks at the next enforcement point. The elapsed actual interval is still recorded for the cycle up to the tick boundary; no later tick is accepted once weekly lock is active.
- Session records represent completed observed foreground sessions, not a perfect OS-level usage ledger. A force-stop or abrupt process death can omit the not-yet-closed session record.
- The new transition tick reduces undercount at app boundaries, but cannot remove delay or ambiguity in Android UsageEvents delivery.

## Final audit verdict

v0.5.0 closes several concrete correctness and observability gaps, but it does not implement every visual and architectural ambition in the original roadmap. It is an improved development checkpoint, not a claim of perfect completion or production readiness.
