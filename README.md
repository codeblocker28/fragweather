# FragWeather

Weather-aware fragrance recommendations for Android. FragWeather reads your
local weather (temperature, RealFeel, humidity, wind) and scores every
fragrance in your wardrobe — sprays and attars/oils alike — against today's
conditions, so the bottle you reach for actually fits the day.

## Download

**[⬇ FragWeather v1.1.0](https://github.com/codeblocker28/fragweather/releases/latest)**
— `FragWeather-v1.1.0.apk` (33,441,005 bytes), signed release build
(apksigner-verified, v2/v3).

SHA-256: `d19d94d7a7ff5d41e8a50aaecbc660950baae0bcb880af31024b02d5a4cb636d`

> **Upgrading from a debug build?** Debug and release APKs are signed with
> different keys, so Android treats them as different apps and will refuse
> the install as an update — **uninstall the debug APK first**, then
> install v1.1.0. Note uninstalling removes the debug build's app data,
> including any wardrobe saved only in that build.

## Screenshots

| Home — Weather-Ranked Best Match | Search — 140,228 Fragrances, 100% Offline |
| --- | --- |
| ![Home — Weather-Ranked Best Match](docs/screenshots/home.png)<br><sub>Your wardrobe ranked for tonight's air — Best Match hero, mood & occasion filters, ratings at a glance, and the floating live-weather pill.</sub> | ![Search — 140,228 Fragrances, 100% Offline](docs/screenshots/search.png)<br><sub>Instant on-device search by name, house, or note across the full offline catalogue, plus "Best for Tonight" picks with today's suitability %.</sub> |

| Fragrance Detail — Suitability &amp; Weather Breakdown | Notes, Accords &amp; Add to Wardrobe |
| --- | --- |
| ![Fragrance Detail — Suitability & Weather Breakdown](docs/screenshots/detail_suitability.png)<br><sub>Why a bottle fits today — suitability ring, plain-English 40/35/25 breakdown bars, occasion fit, and community longevity/sillage stats.</sub> | ![Notes, Accords & Add to Wardrobe](docs/screenshots/detail_notes_wardrobe.png)<br><sub>Save as Spray or Attar/Oil in real EDT/EDP concentrations, jump into Layering Lab, and explore main accords plus the Top/Middle/Base note pyramid.</sub> |

| Wardrobe — Your Collection, Ranked Tonight | Offline Layering Lab — Pick Base + Topper |
| --- | --- |
| ![Wardrobe — Your Collection, Ranked Tonight](docs/screenshots/wardrobe_list.png)<br><sub>Every bottle you own (sprays, attars & customs) ranked by tonight's suitability rings, with one tap into the Layering Lab.</sub> | ![Offline Layering Lab — Pick Base + Topper](docs/screenshots/layering_lab.png)<br><sub>Choose a base (applied first) and a topper, swap them anytime — compatibility, Today's Air Fit, and application order calculated 100% offline.</sub> |

| Layering Lab Result — Compatibility &amp; Blended Accords | About FragWeather |
| --- | --- |
| ![Layering Lab Result — Compatibility & Blended Accords](docs/screenshots/lab_result.png)<br><sub>Strong Synergy verdict with exact spray order and dosage, opening-to-drydown profile preview, and blended accord bars for the pair.</sub> | ![About FragWeather](docs/screenshots/about.png)<br><sub>About & credits — weather-aware ranking explained, developer contact cards, version, offline catalogue size, and Open-Meteo attribution.</sub> |


## Features

- **40/35/25 suitability engine** — each fragrance gets a daily suitability
  score: 40% seasonal community votes, 35% RealFeel-vs-main-accord physics,
  25% humidity/wind projection. The Home screen ranks your wardrobe by that
  score every day, with a "Best Match" hero card for the top bottle.
- **Personal wardrobe (sprays & attars)** — save catalogue fragrances with
  one tap, or add bottles/attars that aren't in any catalogue through the
  custom scent sheet (name, brand, accord chips, primary season). Custom
  scents score through the same engine and rank alongside catalogue bottles.
  Everything persists locally in a Room database with explicit,
  non-destructive migrations.
- **100% Offline Layering Lab** — blend a base bottle (applied first) with a
  topper straight from your wardrobe or the 140k offline catalogue, entirely
  on-device with zero network: a Base + Topper compatibility engine with a
  compatibility ring and verdict, weather-adjusted Today's Air Fit for the
  current RealFeel/humidity, exact spray/attar-oil application order and
  dosage, an expected scent-profile preview (opening → drydown → tips), and
  blended accord bars — all computed from each bottle's real notes and
  accords. Try Malayan under Hawas Ice and see it score a Strong Synergy.
- **Community calibration & wear feedback** — 233 curated bottles with bounded
  climate modifiers and 253 proven pairings ship offline (SHA-256-verified);
  thumbs up/down on the Best Match and Lab results tune rankings to your skin.
- **140k offline catalogue search** — 140,228 fragrances ship inside the app
  as a read-only SQLite database with an FTS4 (Porter) index, so search is
  instant and fully offline. Includes an All Fragrances browser with live
  per-fragrance suitability badges.
- **Live weather, no API key** — current conditions from
  [Open-Meteo](https://open-meteo.com) (free, no key), device location via
  FusedLocationProviderClient with a labelled fallback, cached 2 hours in
  DataStore for instant launches.
- **Mood filters** — pill bar (Hot & Humid, Fresh, Woody, Attars, Evening)
  re-ranks the wardrobe shelf by accord family, format, and score fit.

## Tech stack

- Kotlin 2.0.21 + Jetpack Compose (Material 3), single-activity MVVM
- Room 2.6.1 (wardrobe, schema v3, exported schemas) + raw SQLite FTS4 catalogue
- DataStore Preferences (2-hour weather cache), Play Services Location 21.3.0
- AGP 8.7.3 · Gradle 8.9 · JDK 17 · minSdk 26 · targetSdk/compileSdk 35
- Release builds: R8 minification + resource shrinking, signed via
  env-driven config (`ANDROID_KEYSTORE_FILE`/`ANDROID_KEYSTORE_PASSWORD`/
  `ANDROID_KEY_ALIAS`) — GitHub Actions signs tagged releases from CI
  secrets; local builds without those vars are unsigned. Keep keystores
  outside the repo.

## Privacy

- **Your location stays on your device.** Coordinates are used only to query
  Open-Meteo directly from the app over HTTPS, and are cached locally.
  Location permission is requested only when you tap the location pin or
  the weather refresh button — never automatically on launch (a labelled
  fallback is used otherwise).
- **Zero analytics, zero tracking, no ads, no accounts.** No third-party
  SDKs beyond AndroidX, Room, DataStore, and Play Services Location.
- **No backup extraction:** `allowBackup=false` with data-extraction rules
  excluding everything — your wardrobe never leaves the phone via backup.
- The catalogue database is opened strictly read-only; user data lives in a
  separate local Room database.

See `docs/SECURITY.md` for our security policy and APK verification steps,
and `docs/DATABASE_SCHEMA.md` for both database schemas.

## Build

Prerequisites: JDK 17 and the Android SDK (platform 35).

```powershell
# 1. Point the build at your SDK (never commit this file)
#    local.properties:
#    sdk.dir=/path/to/Android/Sdk

# 2. Make sure the catalogue database asset exists (see below)

# 3. Build
.\gradlew.bat assembleDebug

# 4. (Optional) install on a connected device
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Release: `.\gradlew.bat assembleRelease` (add your own signing config —
keystore/passwords belong in env/CI secrets, never in the repo).

### Catalogue database (required asset)

`app/src/main/assets/perfumes.db` is **114,696,192 bytes (109.4 MiB)** —
over GitHub's 100 MB limit even after external-content FTS4 optimization —
so it is deliberately **not tracked in git** (see `.gitignore`). To publish
or clone, either:

- Download `FragWeather-v1.0.0.apk` from the
  [v1.0.0 GitHub Release](https://github.com/codeblocker28/fragweather/releases/tag/v1.0.0),
  extract `assets/perfumes.db` from it, and place the file at
  `app/src/main/assets/perfumes.db`, or
- Regenerate it from the source CSV (not redistributed here):
  `python3 scripts/build_perfumes_db.py`, then copy
  `scripts/perfumes.db` to `app/src/main/assets/perfumes.db`
  (the script verifies row counts — 140,228 in both tables — and FTS matches).

## Project docs

- `AGENTS.md` — binding rules for anyone/agent working in this repo
- `docs/PRD.md` · `docs/ARCHITECTURE.md` · `docs/DATABASE_SCHEMA.md` · `docs/SECURITY.md`

## Credits

made by SOMEONE YOU MAY KNOW — [@codeblocker28](https://github.com/codeblocker28) ·
codeblocker28@gmail.com

Weather data: [Open-Meteo](https://open-meteo.com) (CC BY 4.0).
Fragrance catalogue data derived from Fragrantica community data.

## License

GNU GPLv3 — see [LICENSE](LICENSE).
