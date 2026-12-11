<img src="assets/icon.svg" width="64" height="64" alt="">

# E-Ink Launcher

## Purpose

A minimal Android home-screen launcher designed for e-ink devices: high contrast, no motion, text-first.

## Scope

v1 is owner-first: built for the owner's own device and daily use first.

v1 includes:

- a home screen with a large clock, a status line (date, battery percent and notification count), paged favorites (up to 24) with notification badges, a configurable top-right button and an optional footer note
- an all-apps list with search and an A-Z letter index
- configurable actions on double tap and on left-to-right and right-to-left swipes; long-press on home opens settings
- paging by swipe and by page dots on the right edge instead of scrolling
- light and dark themes, four text sizes, three bundled typefaces and an optional e-ink refresh flash

## Out of scope for v1

- app icons
- widgets
- wallpaper
- store listings
- analytics
- tablet layouts

## Privacy

- No network access: the app has no internet permission and sends nothing anywhere. No analytics or crash reporting.
- Notification access is optional and off until you turn it on. It is used only to know which apps have notifications and how many. The app never reads a notification's title, text or contents, and keeps the count only in memory.
- The accessibility service is optional and off until you turn it on. It is used only for Recent apps, Lock screen and the notifications panel, when you ask for them. It reads no screen content and receives no accessibility events.
- Settings, favorites, hidden apps, renamed apps and the footer note are stored only on this phone.

The same statement is in the app under Settings > About & licences > Privacy.

## Build

Requirements: JDK 17 and the Android SDK (via `ANDROID_HOME` or `sdk.dir` in `local.properties`).

```
./gradlew assembleDebug lintDebug testDebugUnitTest
```

## License

Apache-2.0, see [LICENSE](LICENSE).
