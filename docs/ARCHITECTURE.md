# ARCHITECTURE — FragWeather

## 1. Package structure (`com.fragweather.app`)

```
MainActivity.kt                  Single-activity host; edge-to-edge, theme root
data/
  Perfume.kt                     Catalogue model (mirrors perfumes.db columns),
                                 WeightedTerm, pipe-weight parser, WardrobeFormat
  PerfumeRepository.kt           Read-only catalogue over assets/perfumes.db
  WeatherRepository.kt           Open-Meteo client + DataStore 2 h cache + Weather model
  WardrobeDatabase.kt            Room DB (v3): WardrobeItem entity, DAO,
                                 MIGRATION_1_2 / MIGRATION_2_3
location/
  LocationProvider.kt            FusedLocationProviderClient bridge + Dhaka fallback
scoring/
  ScoringEngine.kt               Pure-Kotlin 40/35/25 engine (Android-free)
ui/
  FragWeatherApp.kt              Root: tab state, detail state, permission launcher,
                                 floating glass bottom nav, snackbar host
  FragWeatherViewModel.kt        AndroidViewModel; owns all StateFlows & jobs
  HomeScreen.kt                  Weather strip, ranked wardrobe, custom-scent sheet
  SearchScreen.kt                Instant FTS4 search (top-40)
  AllFragrancesScreen.kt         Paginated full-catalogue browsing + search
  DetailScreen.kt                Ring, breakdown, accords, notes, add-to-wardrobe
  Common.kt                      OpaqueCard, GlassSurface, ScoreRing, chips, rows
  theme/Theme.kt                 Material You (dynamic API 31+) + teal fallback schemes
```

Dependency direction: `ui → ViewModel → {repositories, Room DAO, ScoringEngine}`;
`scoring → data models only`; repositories never depend on UI. No navigation
library — simple state hoisting (`Tab` enum + selected-perfume state +
`BackHandler`) in `FragWeatherApp`.

## 2. MVVM + ViewModel state flow

`FragWeatherViewModel` (`AndroidViewModel`, `viewModelScope`) exposes
`StateFlow`s collected in Compose via `collectAsStateWithLifecycle()`:

| Flow | Source / trigger |
|---|---|
| `wardrobe` | Room `observeAll()` (`WhileSubscribed(5000)`) — canonical user rows |
| `rankedWardrobe` | Recomputed: wardrobe collect + every weather load → `scoreWardrobe` per row, sorted desc (tie: `addedAt` desc) |
| `catalogueReady`, `catalogueCount` | Asset copy + `COUNT(*)` on init (IO) |
| `weather`, `weatherLoading`, `locationFallback` | `loadWeather()` after coordinates resolve |
| `todayPicks` | Top-800-by-votes catalogue candidates scored, top 12 kept |
| `query` / `searchResults` / `searching` | Search tab; 180 ms debounce job, FTS `search(limit=40)` |
| `allQuery` / `allItems` / `allLoading` / `allEndReached` | All tab; 200 ms debounce reset + `page(50)` appends from `loadMoreAllFragrances()` |
| `message` | One-shot snackbar text (add/remove confirmations), consumed after show |

Init sequence: start catalogue copy/count/search-seed/today-picks (IO)
**and** a permanent collector that re-ranks the wardrobe on every Room
emission. `startWithPermission(granted)` resolves coordinates then weather;
calling it again after a permission grant simply reloads both. All blocking
work runs on `Dispatchers.IO`; score math runs on the calling dispatcher
(pure CPU, ≤800 catalogue rows for picks, ≤wardrobe size for ranking).

## 3. Split persistence layer

### 3.1 Catalogue — shipped SQLite asset (read-only)

`scripts/build_perfumes_db.py` builds `scripts/perfumes.db`
(`perfumes` + FTS4 `perfumes_fts`, 140,228 rows each); the identical file
(SHA-256 verified) ships as `app/src/main/assets/perfumes.db`.
`PerfumeRepository` on first use: copies asset → temp file → rename into
`getDatabasePath("perfumes_catalogue.db")`, deletes stale
`-journal/-wal/-shm`, opens `SQLiteDatabase.OPEN_READONLY`, and serializes
all queries through one synchronized lock. Queries are parameterized
(`rawQuery` + bind args): `search`, `topByVotes`, `topCandidates`,
`byId`, `byIds` (IN-list for wardrobe ranking), `page(offset, limit, query)`,
`count`. FTS4 has no `bm25()`, so ordering is `vote_count DESC` everywhere —
which also makes pagination order stable. Room is deliberately **not** used
here: `createFromAsset` hash validation fights writable user tables.

### 3.2 Wardrobe — Room database `fragweather.db` (v3, WAL)

`FragWeatherDatabase` (`exportSchema = true`, schemas in
`app/schemas/com.fragweather.app.data.FragWeatherDatabase/`) with a single
entity (`WardrobeItem`/`wardrobe_items`) and `WardrobeDao`
(`observeAll`, `observeByPerfumeId`, `observeCount`, `insert(REPLACE)`,
`delete`, `deleteByPerfumeId`). Builder registers
`MIGRATIONS = [MIGRATION_1_2, MIGRATION_2_3]` via `addMigrations(...)` —
**never** `fallbackToDestructiveMigration()`. Ranking joins catalogue rows
in memory: the ViewModel batch-loads `byIds(wardrobe perfumeIds)` and
scores each row (catalogue path or synthetic custom path) in Kotlin.

## 4. Weather: Open-Meteo + DataStore 2-hour cache

`WeatherRepository.getWeather(lat, lon, forceRefresh)` (all on IO):

1. Read DataStore `weather_cache` via `store.data.first()`
   (`import kotlinx.coroutines.flow.first` — required).
2. Cache is *fresh* iff age < `CACHE_TTL_MILLIS` (2 h) **and** cached vs
   requested coordinates differ by < 0.25° lat/lon. Fresh + not forced →
   return with `fromCache = true` (UI shows “Cached · <2h”; relaunch is instant).
3. Else GET (plain `HttpURLConnection`, 10 s connect/read timeouts, no
   third-party HTTP client) the Open-Meteo `current` fields, parse with
   `org.json`, write all fields + `fetchedAt` to DataStore, return live.
4. On any failure: stale cache (`fromCache = true`) if present, else
   `Weather.estimate(...)` (30 °C / RealFeel 33 °C / 75% / 12 km/h,
   `estimated = true`, labelled in UI). The UI never blanks offline.

DataStore keys: `temperature_2m`, `apparent_temperature`,
`relative_humidity_2m`, `wind_speed_10m`, `is_day`, `weather_code`,
`latitude`, `longitude`, `fetched_at` (Preferences DataStore).

## 5. Location: FusedLocationProviderClient fallback flow

`LocationProvider.currentCoordinates()`:

1. No coarse/fine permission → return `FALLBACK` immediately (no prompt;
   the prompt is launched only from Home’s location button via
   `RequestMultiplePermissions` in `FragWeatherApp`, then
   `startWithPermission(true)` re-runs this flow).
2. `lastLocation` bridged from Play Services `Task` with
   `suspendCancellableCoroutine`, time-boxed 3 s (`withTimeoutOrNull`).
3. Miss → `getCurrentLocation(PRIORITY_BALANCED_POWER_ACCURACY, null)`,
   time-boxed 6 s. Success → `Coordinates(..., isFallback = false)`.
4. Any failure/timeout/cancel → `FALLBACK` = Dhaka (23.8103, 90.4125),
   `isFallback = true`. UI labels fallback coordinates; scores still compute.

## 6. Scoring engine placement

`ScoringEngine` is a pure `object` over `Perfume`/`WardrobeItem`/`Weather`
data classes + `java.time.LocalDate`. It owns season determination, the
40/35/25 formula, accord ideal-temperature mapping, projection adjustments,
recommended-note chips, and synthetic custom scoring (`scoreWardrobe`,
`encodeCustomAccords`). The UI only renders `ScoreBreakdown`; the ring also
publishes a semantics content description (“Daily suitability N percent”)
so scores are assertable from UI dumps.

## 7. Build system

Single-module (`:app`). Versions pinned in root `build.gradle.kts`
(AGP 8.7.3, Kotlin/Compose/KSP 2.0.21, KSP 2.0.21-1.0.28); module
dependencies via Compose BOM 2024.10.01. Room codegen via KSP with
`room.schemaLocation = $projectDir/schemas`. Wrapper: Gradle 8.9.
Release: R8 minify + resource shrinking on. Signing is env-driven
(`ANDROID_KEYSTORE_FILE`/`ANDROID_KEYSTORE_PASSWORD`/`ANDROID_KEY_ALIAS`;
unset = unsigned local build) — CI (`.github/workflows/release.yml`)
injects the keystore from GitHub Secrets on version tags, restores the
gitignored catalogue DB from the v1.0.0 release asset, and publishes the
signed APK. v1.0.0 shipped signed (see SECURITY.md §3.6).
