# GitHub reference review — v0.4.0-preview

This review is architectural research only. No third-party source files have been copied into APK-LIMIT in this increment.

| Repository | Useful idea | License / conditions observed | Decision |
|---|---|---|---|
| https://github.com/ProNoob2450/Android-Island | Reducer-driven overlay states, cutout-aware placement, separation of event queue and overlay UI | MIT | Use as an architecture reference; do not import its notification/media/call permissions because APK-LIMIT has a narrower purpose. |
| https://github.com/YazanAesmael/JetOverlay | Dragging, docking, dismiss targets, lifecycle handling, safe positioning, accessibility | Apache-2.0 | Strong candidate for a later overlay refactor. It is Compose-first and requires Compose integration; do not add the dependency until the build and migration cost are evaluated. |
| https://github.com/aload0/Reef | Screen-time analytics, focus history, per-app usage insights | MIT with mandatory prominent attribution and separate branding restrictions | Borrow product ideas only for now. If code is ever reused, add visible attribution and preserve its license requirements. |
| https://github.com/ParashuramJoshi23/digital-wellbeing-guardian | UsageStatsManager session tracking and Room-backed local records | License was not confirmed in the repository view reviewed | Do not copy code until the exact license is verified. The Room/session-ledger architecture remains a useful design reference. |

## Why no code was copied yet

The current app is Java/View-based and has a deliberately narrow permission profile. Importing a Compose overlay SDK or a wellbeing app's broader permission model without a compatibility, security, and license review would increase risk. The current increment instead extracts accounting logic into a testable pure Java component and improves the existing overlay without adding permissions or network access.


# Review update: v0.9.0

Code was adapted to Java from these MIT projects. Their notices ship in the APK.

| Repository | What was adapted |
|---|---|
| https://github.com/abh80/smart-edge | Window size animation with overshoot, outside-touch collapse, hiding in landscape |
| https://github.com/ProNoob2450/Android-Island | State reducer and cutout-aware placement |
| https://github.com/magrinj/expo-screen-time | Per-activity foreground tracking, snooze idea |
| https://github.com/EtashTyagi/SelfLock | Daily limit, block schedule, PIN hashing |

GPL-3.0 projects found in the search (SmartIsland, HyperIsland, livebridge, Curbox, Nudge) were not used as a source, because this project is MIT.
