# Changelog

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
