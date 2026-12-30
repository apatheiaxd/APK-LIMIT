# APK Limit v0.3.0 — Test Plan

Test on a Redmi Note 14 with the exact variant, Android version, and HyperOS build recorded in the test log.

## Automated regression coverage

- [ ] Progressive calculator: exact 5-minute boundary and cross-boundary segments.
- [ ] Progressive calculator: partial segments, continuation across ticks, and non-positive durations.
- [ ] Weekly budget: hard cap, exhausted budget, negative inputs, and non-negative remaining balance.
- [ ] GitHub Actions `testDebugUnitTest assembleDebug assembleRelease` completes successfully.

## Build and install

- [ ] `testDebugUnitTest` passes.
- [ ] Debug APK installs as `com.apklimit.debug`.
- [ ] Signed release APK installs as `com.apklimit`.
- [ ] Reinstall/update using the same release signing key preserves app data.
- [ ] Play Protect scan result and exact warning text (if any) are recorded; do not disable Play Protect to mask a finding.

## Permissions and transparency

- [ ] Usage Access setting opens and returns to the app.
- [ ] Display over other apps setting opens and returns to the app.
- [ ] Notification permission prompt is shown on Android 13+.
- [ ] Persistent foreground notification says monitoring is active.
- [ ] Manifest contains no Accessibility Service, no Internet permission, no notification listener, and no SMS/contacts/call-log permissions.
- [ ] Revoking Usage Access stops monitoring safely.
- [ ] Revoking overlay permission stops monitoring safely and does not crash.

## Foreground monitoring

- [ ] Tapping the floating status pill opens the APK Limit dashboard.
- [ ] Opening a selected third-party app starts its individual cycle.
- [ ] Switching to an unselected app pauses counting.
- [ ] Switching between two selected apps attributes time to the correct app.
- [ ] Locking the phone pauses accounting; screen-off time is not counted.
- [ ] Unlocking and returning to an app resumes accounting.
- [ ] Opening Settings, Home, Phone, System UI, and the default launcher does not trigger their own lock overlay.
- [ ] Multi-window and picture-in-picture are tested and documented as known edge cases.

## Cycle and progressive accounting

- [ ] Progressive weighted usage for 20 uninterrupted minutes equals 35 weighted minutes.
- [ ] Multiplier increases by 0.5x at each five-minute streak boundary.
- [ ] A 15-minute inactivity gap resets that app's multiplier to 1x.
- [ ] App switching under 15 minutes preserves that app's streak.
- [ ] At 5 hours actual use, the app enters `WAITING_FOR_REOPEN`.
- [ ] Continuing to leave the same app open does not count more time after cycle completion.
- [ ] Leaving the app and reopening it starts a new cycle.
- [ ] Stopping/restarting APK Limit while the completed-cycle app remains foreground does not incorrectly start a new cycle.
- [ ] A reboot marks a completed cycle as having left the old foreground session.

## Weekly allowance and reset

- [ ] Contributions from multiple selected apps accumulate into one weekly allowance.
- [ ] Reaching the allowance locks every selected app.
- [ ] Weekly lock does not erase individual unfinished cycles.
- [ ] Weekly reset clears only weekly contributions and restores selected apps.
- [ ] Changing allowance after usage starts takes effect at next reset.
- [ ] Changing allowance while weekly usage is zero takes effect immediately.
- [ ] Reset survives device reboot and recalculates after clock/time-zone changes.

## HyperOS resilience

- [ ] Background autostart setting is reviewed if available.
- [ ] Battery policy is set to allow background activity for test duration.
- [ ] Screen-off and battery saver behavior is tested.
- [ ] Service state remains visible in the app and system active-apps surface.
- [ ] Battery drain is measured during a one-hour test.


## v0.4.0-preview accounting regression coverage

- `UsageAccountingTest.actualCycleAndWeightedWeeklyContributionAreSeparate`: actual cycle and weighted budget values are distinct.
- `UsageAccountingTest.cycleStopsAtFiveHoursAndWaitsForReopen`: individual cycle cap is exact and transitions to waiting.
- `UsageAccountingTest.waitingCycleDoesNotAccumulateTime`: waiting state is inert until the service confirms leave-and-reopen.
- `UsageAccountingTest.weeklyBudgetCapsContributionWithoutOvercounting`: shared weekly total never exceeds its configured cap.
- `UsageAccountingTest.zeroOrNegativeElapsedDoesNotMutateState`: invalid elapsed input is ignored.

Manual device cases still required: expand/collapse island while the monitored app is foreground, long-press dashboard launch, cutout/status-bar placement, and verify analytics totals against the weekly allowance card.

## v0.6.0 reliability regression cases

| ID | Scenario | Expected result |
|---|---|---|
| REL-01 | Turn screen off while a selected app is active | The final measured interval is accounted before the active session is paused. |
| REL-02 | Force-stop the monitor while a selected app remains foreground, then restart it | The saved session checkpoint is resumed only if the same foreground package is observed. |
| REL-03 | Restart monitor while a different app is foreground | The last durable checkpoint is closed once; downtime is not added to usage. |
| REL-04 | Kill process between writing session history and clearing checkpoint | Recovery does not create a duplicate history record for the same package/session start. |
| REL-05 | Remove an app from selection while it is the active foreground package | The active session is closed and its measured contribution remains in history. |
| REL-06 | Repeated app-switch events within overlapping UsageEvents query windows | Accounting remains monotonic and does not double-count the same elapsed interval. |
| REL-07 | Reboot after a session checkpoint exists | The checkpoint is reconciled without inventing usage during downtime. |
| REL-08 | Exhaust weekly allowance during an active session | The lock is enforced and the accepted weighted contribution never exceeds the weekly limit. |

Device tests are required for REL-01 through REL-07. Static/source checks cannot establish OEM event timing behavior.


## v0.8.0 reliability regression cases

- REL-09: Destroy the service while display is interactive; verify the final measured interval is accounted once.
- REL-10: Destroy the service while display is off; verify no screen-off interval is added.
- REL-11: Restart with checkpoint for same foreground selected app and budget available; verify checkpoint resumes.
- REL-12: Restart with checkpoint for unselected/different app or exhausted weekly budget; verify checkpoint is closed once and not resumed.
- REL-13: Cancel first-run Tour Guide using Back/outside tap; verify it appears again next launch.
- REL-14: Explicit Skip and Done should persist completion.
- REL-15: Invalid weekly reset day/hour/minute must be rejected.
- REL-16: Verify weekly reset boundary after timezone and manual clock changes on device.

## v0.8.1 event and lifecycle regression cases

- EVT-01: identical `(timestamp, package, eventType)` records from overlapping query windows are ignored.
- EVT-02: different packages or event types sharing a timestamp are retained.
- EVT-03: older out-of-order records are ignored while the current watermark is active.
- EVT-04: dedupe state can be reset after a wall-clock rollback.
- EVT-05: recent event memory remains bounded.
- LIFE-01: service destruction only accounts a final interval when display is interactive and a fresh UsageEvents query confirms the same foreground package.
- LIFE-02: if foreground cannot be confirmed, the service closes the last durable session checkpoint without charging unobserved time.

Device validation still required: force-stop, process recreation, screen-off/on, reboot, PiP, split-screen, and OEM event delivery delays.


## v0.9.0 device cases

- ISL-01: The pill sits just below the status bar, centred on the camera; tap opens, tap or outside touch closes.
- ISL-02: Swipe up hides the pill until the next warning or the next time an app is opened.
- ISL-03: Landscape video hides the pill; the 5-minute and 1-minute warnings still appear.
- ISL-04: Position sliders move the preview and the real island.
- LCK-01: A 15-minute daily limit locks only that app, and it opens after local midnight.
- LCK-02: Block hours across midnight lock every selected app and end on time.
- LCK-03: The emergency pass opens the app for 5 minutes, then locks again; the third use on one day is refused.
- LCK-04: With a PIN set, removing an app, changing limits, stopping, and the emergency pass all ask for it. Five wrong tries pause input for 30 seconds.
- FGD-01: Open several screens inside one selected app for 2 minutes; the counted time matches a stopwatch.
- SVC-01: Reboot with monitoring on; it resumes without opening the app (Background autostart allowed).
