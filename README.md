# Feign

Privacy-first Android app that mocks your device's location for testing, using the official
Android Mock Location API (no root required). Built from scratch with Google's current Android
stack: Kotlin, Jetpack Compose + Material 3 Expressive, MVVM/UDF, Hilt, Room, DataStore, Glance,
WorkManager, Coroutines.

## Highlights

- **Zero network by design** — no `INTERNET` permission, no telemetry, no analytics. There is no
  embedded map: an **Open in maps** button opens the current coordinates in the user's preferred
  maps app via a `geo:` intent.
- **Mocks GPS + Network** providers via `LocationManager` (AOSP path, primary), plus a gated,
  experimental fused/GMS path (`FusedLocationProviderClient.setMockMode`) compiled into the
  **same single APK** — off by default, no second APK / no flavor / no XAPK.
- **Fixed position** with persisted last input, and **trip simulation** (A→B over a duration).
- **Joystick** in a compact d-pad shape: hold-to-move, 1 m+ step control, and an optional floating
  overlay over other apps that only appears while mocking (requires *Display over other apps*).
- **Two Quick Settings tiles**: *Mock location* (tap = start/stop, hold = favourites menu) and
  *Mock trip* (tap = trip dialog).
- **Homescreen widget** (Glance): responsive — compact = start/stop; resized large = button +
  favourites rail.
- **Favourites** (built into Home): quick add-current, rename, tap-to-start, and **scheduled
  auto-backup** to a user-chosen SAF folder (WorkManager), fully offline, with "backup now" and
  last-backup time.
- **`geo:` intent support** modeled on FakeTraveler's robust handling (cold-start + `onNewIntent`,
  strict parse, graceful fallback).
- Clean, terse UI in a Material 3 Expressive style (expressive shapes + typography, dynamic color).

## Requirements

- Android Studio (current stable, recommends SDK 36)
- JDK 17+ (Android Studio's bundled JDK works)
- Android SDK Platform 36

## Build

```bash
./gradlew assembleDebug     # debug APK
./gradlew test              # unit tests (incl. the geo: URI parser)
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Versioning & releases

The app version has a **single source of truth** — `gradle/libs.versions.toml`:

```toml
[versions]
appVersionCode = "2"
appVersionName = "0.1.0"
```

`app/build.gradle.kts` applies both values (`versionCode` / `versionName`), the
running app shows them under **Settings → About** (via `BuildConfig`), and
`AndroidManifest.xml` documents the arrangement (the legacy
`android:versionName` / `android:versionCode` manifest attributes are no-ops —
AGP owns them).

**To release:** bump `appVersionCode` (always) and `appVersionName` (per
release), commit, and push to `main`. GitHub Actions then:

1. detects the change (diffs the version catalog against the previous commit),
2. builds the release APKs — unsigned (the F-Droid reproducible artifact) and,
   when the `SIGNING_*` repo secrets are set, signed,
3. cuts a GitHub release tagged `v<appVersionName>+<appVersionCode>` with both APKs.

Pushing a `v*` tag manually releases that tag as-is. Every push to `main` also
uploads a versioned debug artifact (`feign-debug-<name>+<code>`).

## Usage

1. **Developer options → Select mock location app → Feign** (required for the mock API).
2. Enter a latitude/longitude (or receive a `geo:` link / tap a favourite) → **Start**.
3. Verify in any maps app via **Open in maps**; stop from the button or the notification.
4. Optional: add the two Quick Settings tiles, add the widget, enable the joystick overlay.

> Feign is a development/testing tool. Mocking affects system-wide location and must be enabled
> from Developer options; verify usage is permitted in your context.

## Project layout

```
app/src/main/java/purpl/feign/
├─ core/
│  ├─ engine/                  # single engine: state, ticker, trip interpolation
│  ├─ location/                # AOSP GPS/Network providers + gated fused/GMS
│  ├─ service/                 # foreground service: live notification + joystick overlay
│  └─ system/                  # deep links (mock-app, overlay, open-in-maps)
├─ data/
│  ├─ bookmarks/               # Room entity/dao + repository + JSON import/export
│  ├─ settings/                # DataStore preferences
│  └─ backup/                  # BackupManager + WorkManager scheduled backup (SAF)
├─ geouri/                     # geo: URI parser (unit-tested)
├─ overlay/                    # d-pad joystick overlay (SYSTEM_ALERT_WINDOW)
├─ qstile/                     # two Quick Settings TileServices
├─ ui/                         # MainActivity, nav, theme, screens, QS dialogs
└─ widget/                     # Glance widget + receiver
```

## License

This is an independent implementation. The reference apps (FakeTraveler, Android-Mock-Location)
were used only for behavioral inspiration; no code or assets were copied.


