# AGENTS.md — FragWeather

Native Kotlin + Jetpack Compose Android app: weather-aware fragrance
suggestions and a personal wardrobe (sprays + attars/oils), ranked daily
against live weather. Read this before touching code. Project docs:
`docs/PRD.md`, `docs/ARCHITECTURE.md`, `docs/DATABASE_SCHEMA.md`,
`docs/SECURITY.md`. Do **not** create a project-level `user.md` —
Hermes stores user profile globally (`USER.md` in the Hermes profile),
never in this repo.

## Hard rules (non-negotiable)

1. **Built-in terminal/file tools only. No MCP tools** for this project.
2. **Split-database rule.** Two databases, never merged:
   - Catalogue: `app/src/main/assets/perfumes.db` — read-only, opened via
     `SQLiteDatabase.OPEN_READONLY` after copy-on-first-launch, FTS4 table
     `perfumes_fts`. Never write to it; never open it through Room.
   - Personal data: Room `fragweather.db` (currently **v3**, exported
     schemas in `app/schemas/`). All user rows live here.
3. **Never call `fallbackToDestructiveMigration()`** (or any destructive
   fallback/deletion of user tables). Schema changes = bump DB version +
   explicit non-destructive `Migration(n, n+1)` registered in
   `FragWeatherDatabase.MIGRATIONS`, plus the generated schema JSON
   committed. Existing user rows (e.g. a saved attar) must survive every
   upgrade byte-for-byte in meaning.
4. **UI rule — 90% opaque / 10% glass.** Content cards/wizard surfaces are
   opaque Material 3. Glassmorphism (`GlassSurface`, alpha 0.85) only on
   floating controls: floating weather pill, detail back button. Search
   fields are tonal pills, not glass. Scroll content clears the Scaffold
   bottom bar (weather pill + nav) via `paddingValues`.
4b. **Slate CTA rule.** Primary action buttons (Add Custom +, Save, hero
   View Notes, wardrobe Add) are solid scheme-primary pills via
   `jetCtaButtonColors()` in `ui/Common.kt` — slate-indigo `#3B5284` +
   white in Light, soft periwinkle `#9EB4E8` + midnight text in Dark.
   The suitability ring arc also uses scheme primary. Nothing else is
   accent-coloured; secondary text is muted slate on tonal surfaces.
4c. **Tonal 20.dp cards.** Catalogue/search rows are borderless tonal
   cards (20.dp radius, `surfaceVariant` ice-blue/periwinkle, 16.dp
   padding, 10.dp list spacing) on the mist canvas — no 1.dp outlines.
   Hairlines permitted only: floating-pill border and sheet drag handle.
5. **A container stacking card content must be `Column`, never `Box`.**
   `Box` overlaps siblings — this bug already shipped once in
   `OpaqueCard`. Verify suspected overlaps with `uiautomator dump` bounds.
6. **Never auto-prompt location permission on launch.** Render full UI with
   fallback coordinates (Dhaka 23.8103, 90.4125, labelled in UI); request
   permission only from the explicit location button.
7. **Scoring stays pure Kotlin** in `scoring/ScoringEngine.kt` (Android-free,
   so it can be reasoned about/asserted via semantics descriptions).

## Stack (pinned — don't drift without checking the Gradle cache)

- AGP 8.7.3 · Kotlin 2.0.21 · Compose plugin 2.0.21 · KSP 2.0.21-1.0.28
  (KSP must match Kotlin) · Gradle 8.9 wrapper · JDK 17
- Compose BOM 2024.10.01 · Material 3 · Room 2.6.1 · DataStore 1.1.1
  · Play Services Location 21.3.0 · coroutines 1.8.1
- `minSdk 26`, `targetSdk 35`, `compileSdk 35`, namespace
  `com.fragweather.app`. Root versions live in `build.gradle.kts`.

## Build / install / verify (exact commands)

```powershell
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -W -n com.fragweather.app/.MainActivity
adb exec-out screencap -p > screen.png
```

In git-bash, `./gradlew ...` works equivalently. Release has
`isMinifyEnabled` + `isShrinkResources` on with targeted ProGuard keeps
(see `docs/SECURITY.md`); the release APK is unsigned until a signing
config is added — do not claim signed-release readiness before that.

Rebuild catalogue DB after any CSV/script change:

```powershell
python3 scripts/build_perfumes_db.py   # writes scripts/perfumes.db, prints verified counts
Copy-Item scripts\perfumes.db app\src\main\assets\perfumes.db
Get-FileHash scripts\perfumes.db, app\src\main\assets\perfumes.db  # hashes must match
```

`build_perfumes_db.py` prints verified counts (perfumes == FTS == 140,228
at audit time) and asserts a sample FTS `MATCH`. Never hand-edit the asset DB.

## Environment

- `local.properties` (git-ignored, never commit/share) must contain:
  `sdk.dir=<your-android-sdk-path>` (Windows example:
  `%LOCALAPPDATA%\\Android\\Sdk`)
  Write it with a file tool, never shell `printf` (backslash mangling).
  If a stray `local.properties.txt` appears, delete it.
- No API keys anywhere: weather is keyless Open-Meteo over HTTPS. Any new
  credential = stop and ask; never hardcode, never log it.

## Data-layer invariants

- FTS4 queries: sanitize in `PerfumeRepository.buildFtsQuery` only —
  strip `"`, split on whitespace, wrap each token `"token"*`, join `AND`;
  all queries use bound args, never string-concatenated user input.
- Weather cache: DataStore `weather_cache`, TTL 2 h **and** coords within
  ~0.25°; on fetch failure serve stale cache, then labelled estimate.
  One-shot reads need `import kotlinx.coroutines.flow.first`.
- Location: single live-resolution budget — last-known (cached) then one fresh balanced fix, `withTimeoutOrNull(5_000)` → Dhaka fallback.
- Catalogue open: temp-file + rename copy, delete stale `-journal/-wal/-shm`,
  single synchronized read path on `Dispatchers.IO`.

## Verification before claiming done

1. `assembleDebug` green with zero errors (warnings triaged).
2. `adb install -r`, launch, PID alive, no `FATAL EXCEPTION` in logcat.
3. Screenshot + visual inspect; `uiautomator dump` bounds for any overlap
   doubt; drive at least one real flow (search → detail → wardrobe add,
   custom add, or All-tab add) and confirm it persists on Home.
4. After any Room version bump: prove migration preserves rows on-device
   (pull `fragweather.db` + `-wal` via `adb exec-out run-as … cat`, read
   with Python sqlite3 — note Room uses WAL, main file alone is 4 KB).
5. Report exactly what ran live vs. fallback paths (e.g. permission denied
   → Dhaka fallback is **not** a GPS fix).

## Current state at audit (Dec 2026)

- Catalogue: 140,228 perfumes + FTS rows, 110 MB asset (external-content
  FTS4, `user_version` 2), 61 MB debug APK / 32 MB release APK.
- Room `fragweather.db` v3 (`2.json`, `3.json` exported; v1 never shipped,
  so no `1.json`). Not yet a git repository; no `.gitignore` until added
  alongside these docs. Release R8 minify+shrink on (unsigned until a
  signing config is added); backup locked off. See SECURITY.md.

## Locked palette & type — Mist & Slate (dynamicColor = false)

- **Never use wallpaper dynamic colour.** `dynamicColor = false` is locked: `FragWeatherTheme` must never call `dynamicLight/DarkColorScheme`, on any API level. All colours come from `ui/theme/Theme.kt` only. The theme follows system Light/Dark automatically.
- **Light:** periwinkle-mist canvas `#EEF1F8`, white surfaces `#FFFFFF`, ice-blue tonal containers `#DCE3F5`, pill track `#E3E7F2`, slate-indigo primary `#3B5284`, obsidian ink `#14171F`, muted slate text `#5A6275`.
- **Dark:** midnight-slate canvas `#10131C`, indigo-charcoal cards `#191E2C`, periwinkle containers `#252D42`, primary `#9EB4E8`, mist ink `#EEF1F8`. Frosted glass (86% alpha + 1.dp light border) is ONLY for the floating weather pill above the bottom bar and the detail back button.
- **Home layout (5 layers):** (1) curved top header — flacon Canvas mark + title, 40.dp circular location/info buttons on `primaryContainer`; (2) mood pill bar (All, Hot & Humid, Fresh, Woody, Attars, Evening — filters the shelf by accord terms/format/score, `MoodFilter` in `HomeScreen.kt`); (3) time-aware greeting + tracked place/temp sub-line, then the pastel-gradient hero #1 card (lavender `#C8D4F0` → pearl `#EDE4F2` → `#DCE4F7`, frosted `✦ BEST MATCH · %` badge, slate pill CTA); (4) `Your Wardrobe` LazyRow of 148.dp square cards (format-gradient tile, circular % badge); (5) tonal catalogue-match rows. Bottom chrome is a floating weather pill + M3 `NavigationBar` (stadium indicator, labels) — inside Scaffold `bottomBar`, so scroll padding clears both.
- **Typography (`ui/theme/Type.kt`):** single sans-serif family everywhere — no serif. Hero temperature 56sp Light, −2sp tracking, `tnum`; fragrance names 20sp SemiBold −0.4sp; metadata micro-labels 11sp Medium, tracked +1.2sp, uppercase strings. Max weight Bold (700); prefer SemiBold.
- **Motion & haptics:** spring `0.82 / 380` for the ring fill (reduced-motion: critically damped 1.0 when animator scale is 0). `TextHandleMove` haptics on tab switch and mood chips; `LongPress` on wardrobe add/remove and custom-scent save — meaningful moments only.
- **Search & sheets:** iOS search pills (`IosSearchField`, tonal fill,
  clear-X when non-empty); rows are 20.dp tonal cards (rule 4c). Sheets use
  `imePadding()` + drag handle; `ModalBottomSheet` sets `scheme.surface`.
