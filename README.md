<img src="assets/icon.svg" width="64" height="64" alt="">

# E-Ink Launcher

## Purpose

A minimal Android home-screen launcher designed for e-ink devices: high contrast, no motion, text-first.

## Scope

v1 is owner-first: built for the owner's own device and daily use first.

## Out of scope for v1

- app icons
- widgets
- notification badges
- wallpaper
- store listings
- analytics
- tablet layouts
- multiple home pages

## Build

Requirements: JDK 17 and the Android SDK (via `ANDROID_HOME` or `sdk.dir` in `local.properties`).

```
./gradlew assembleDebug lintDebug testDebugUnitTest
```

## License

Apache-2.0, see [LICENSE](LICENSE).
