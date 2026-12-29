# APK Limit v0.2.1 — Test Plan

Test on a Redmi Note 14 with the exact variant, Android version, and HyperOS build recorded in the test log.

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
