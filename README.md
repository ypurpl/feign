# Feign

Privacy-first Android app that mocks your device's location for testing, using the **official
Android Mock Location API** (no root). Built from scratch following Google's current Android
development docs: Kotlin, Jetpack Compose, Material 3, MVVM/UDF, Hilt, Room, DataStore, Coroutines.

> Design intent: `INTENT.md` (gitignored working doc) defines all goals, features and decision
> log. This README is the practical build/setup guide.

## Highlights

- **Zero network by design** — no `INTERNET` permission, no telemetry. No embedded map: an
  **"Open in maps"** button opens the current coordinates in the user's preferred maps app via a
  `geo:` intent.
- **Mocks GPS + Network** providers via `LocationManager` (AOSP path), plus a **gated, experimental
  fused/GMS path** (`FusedLocationProviderClient.setMockMode`) in the **same single APK** — no
  second APK / no flavor / no XAPK.
- **Fixed position**, **trip simulation** (A→B over a duration), **joystick** (in-app dock + an
  optional floating **overlay over other apps** that's only visible while mocking).
- **Two Quick Settings tiles**: *Mock location* (tap = start/stop, **hold = favourites menu**) and
  *Mock trip* (tap = trip dialog). Both are the same APK's TileServices.
- **Homescreen widget** (Jetpack Glance): responsive — compact = big start/stop; resized large =
  big button + favourites rail.
- **Bookmarks**: CRUD + JSON export/import + **scheduled auto-backup** (WorkManager) to a
  user-chosen SAF folder, fully offline.
- **`geo:` intent support** modeled on FakeTraveler's well-implemented handling (cold-start +
  `onNewIntent`, robust parse, graceful fallback).

## Requirements

- Android Studio (Meerkat 2024.3.1 or later recommended for SDK 36)
- JDK 17+ (use Android Studio's bundled JDK — the system JDK here is 26 and may be too new for
  the pinned Gradle/AGP)
- Android SDK Platform 36 (Studio installs automatically from `compileSdk`)

## Build

Open the project in Android Studio and sync, or from a shell with a compatible JDK:

```bash
# first run may need: export JAVA_HOME=<jdk17+ path>
./gradlew assembleDebug
./gradlew test          # runs unit tests (incl. GeoUri parser)
```

> The Gradle wrapper (8.14.x) is committed with the project, so `./gradlew` works without a local
> Gradle install.

## First-run usage

1. Enable **Developer options** → **Select mock location app** → choose **Feign**.
2. Open the app, enter a latitude/longitude (or receive a `geo:` link / use a favourite), tap
   **Set & start**.
3. Verify in any maps app ("Open in maps").
4. Optional: add the QS tiles, add the widget, and enable the joystick overlay (requires
   *Display over other apps*; it stays off until that permission is granted).

## Project layout

```
app/src/main/java/purpl/feign/
├─ core/
│  ├─ engine/MockEngine.kt            # single engine: state, ticker, trip interpolation
│  ├─ location/MockProviders.kt       # AOSP GPS/Network test providers
│  ├─ location/GmsFusedMock.kt        # gated fused/GMS mock (single-APK, off by default)
│  ├─ service/MockForegroundService.kt# FGS: keeps alive + joystick overlay
│  └─ system/SystemSettingsLinks.kt   # deep links (mock-app, overlay, open-in-maps)
├─ data/
│  ├─ bookmarks/                      # Room entity/dao/db + repository + JSON io
│  ├─ settings/SettingsRepository.kt # DataStore preferences
│  └─ backup/                         # WorkManager scheduler + BackupWorker (SAF)
├─ geouri/GeoUri.kt                   # geo: URI parser (tested)
├─ overlay/JoystickOverlay.kt         # floating joystick (SYSTEM_ALERT_WINDOW)
├─ qstile/                            # two Quick Settings TileServices
├─ ui/                                # MainActivity, AppRoot/nav, theme, 4 screens,
│                                     # and the two QS dialog activities
└─ widget/                            # Glance widget + receiver + action receiver
```

## Known verification notes

This scaffold was authored without a local Android SDK/build, so:
- **Glance** (widget) APIs (`SizeMode`, state via Preferences, `actionRunCallback`, click modifier)
  are the most likely to need a small fix against the pinned `androidx.glance` version.
- Pin modern stable versions in `gradle/libs.versions.toml` (they may need a bump; current set is a
  coherent snapshot).
- `foregroundServiceType="specialUse"` is used so no location runtime permission is required
  (mocking is developer-gated). Verify on a device/Play review.
- The joystick overlay must be tested on Android 15/16 for system-bar overlay restrictions.

## License / note

Original reference apps (FakeTraveler, Android-Mock-Location) were used **only** for behavioral
inspiration. No code or assets were copied. This is an independent implementation.
