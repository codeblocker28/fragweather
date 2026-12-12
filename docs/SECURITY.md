# SECURITY — FragWeather

Audit baseline: Dec 2026, app `versionCode 1` / Room schema v3. Status tags:
**[Done]** verified in code at audit · **[Gap]** known, fix before release ·
**[Rule]** standing policy for future changes.

## 1. Assets & trust boundaries

| Asset | Where it lives | Trust concern |
|---|---|---|
| Catalogue DB (140k rows, public Fragrantica data) | APK asset → app-private copy | Tampering → wrong scores/search; mostly integrity, low confidentiality |
| Wardrobe (`fragweather.db`) | App-private storage | The only real user data: owned scents, custom entries. Loss/tamper = trust break |
| Weather DataStore | App-private storage | Coordinates + timestamps; location privacy |
| Device coordinates | Memory → Open-Meteo (HTTPS) | Sent off-device on every refresh; never logged/analytics |
| `local.properties` | Dev machine only | SDK path; must never be committed (becomes a leak vector if signing files are ever added) |

Actors: device owner (trusted), other apps on device (untrusted, sandboxed
out by Android UID isolation), network observer (sees only TLS metadata +
DNS for `api.open-meteo.com`), supply chain (CSV input, Maven/Google deps).

## 2. Threat model

1. **FTS/SQL injection via search text** — user types `"` , `OR`, `NEAR(`,
   `*`, `; DROP…`. Impact if unsanitized: crash (malformed MATCH) or data
   corruption. Mitigated by design (see §3.3); keep it that way.
2. **User-data destruction via migration** — a careless Room upgrade wipes
   the wardrobe. Highest *product* risk; mitigated by the migration ban.
3. **Asset tampering / stale catalogue** — modified or mismatched
   `perfumes.db` copy ships wrong behaviour silently. Build-time hash/count
   verification mitigates; runtime checksum is a gap (§3.4).
4. **Location leakage** — coordinates exfiltrated via logs, analytics, or
   cleartext HTTP. Mitigated: HTTPS only, no analytics SDKs, no logging of
   queries/coords.
5. **Backup extraction** — `allowBackup` was `true` (included the Room
   DB + DataStore in Auto Backup / `adb backup`-class flows on some OEMs).
   **[Done]** — now `false` + extraction rules exclude everything (§3.5).
6. **Component hijacking** — exported components accepting attacker intents.
   Only the launcher activity is exported (§3.5).
7. **Malicious build input** — untrusted CSV rows flow into SQL at build
   time. Python builder uses parameterized inserts + strict type coercion;
   treat any future CSV the same way (never interpolate into DDL/SQL text).
8. **Secrets in repo** — future signing keys/API keys committed by mistake.
   **[Rule]** zero secrets in source; `.gitignore` + pre-commit check.

## 3. Hardening checklist

### 3.1 Secrets & configuration — **[Done] / [Rule]**
- [x] Zero hardcoded API keys/tokens/passwords in `app/src/main/java`,
  Gradle files, or manifest (grep-audited at doc time; Open-Meteo needs no
  key — the only header sent is a static `User-Agent: FragWeather/1.0`).
- [x] `local.properties` contains only `sdk.dir=…`; write it with a file
  tool (never shell-escaped), never commit it, delete any
  `local.properties.txt` twin.
- [x] `.gitignore` added before `git init`: `local.properties`, keystores,
  `*.pass`, build outputs, screenshots, the 138 MB source CSV, and both
  ~110 MB catalogue DBs (external-content FTS4; over GitHub's 100 MB limit —
  publish via Git LFS or regenerate, see README) are never swept into
  history. Repo published: github.com/codeblocker28/fragweather.

### 3.2 Network
- [x] HTTPS only; no `usesCleartextTraffic` (defaults to false at targetSdk 35).
- [x] Permissions are minimal: `INTERNET`, `ACCESS_COARSE_LOCATION`,
  `ACCESS_FINE_LOCATION` — no background location, storage, contacts, etc.

### 3.3 SQLite / FTS4 query sanitization — **[Done], keep**
- [x] Single choke point: `PerfumeRepository.ftsTokens` splits the query on
  any non-letter/digit run → alphanumeric tokens only (user-typed `OR`,
  `NEAR`, `*`, quotes, parens can never become MATCH syntax). Single token
  runs as an unquoted prefix term (`token*`); multi-token queries intersect
  per-token prefix result sets in Kotlin — compound `AND` MATCH returns
  zero rows under `tokenize=porter` on Android SQLite (verified on-device
  in every shape; desktop SQLite differs), so it is never emitted.
- [x] Every query uses bound arguments (`rawQuery(sql, args)`); user text is
  never concatenated into SQL. `IN (…)` lists for `byIds` bind one `?` per id.
- [x] Catalogue connection is `OPEN_READONLY`; writes are impossible through
  the app even if a bug passes a mutation-shaped string.
- [Rule] New queries must reuse `ftsTokens` + bound args. Add a fuzz
  pass (empty, `"`, `OR`, `*(`, 10k-char input) before touching search.

### 3.4 Catalogue integrity — **[Done at build] / [Gap at runtime]**
- [x] Build script asserts `perfumes == perfumes_fts` counts, a sample
  `MATCH`, and the app-style single-token prefix top hit + stemmed `AND`
  sanity on desktop; `scripts/perfumes.db` and `assets/perfumes.db`
  SHA-256 matched after the external-content rebuild
  (`b31c0f29…01d9`, 114,696,192 bytes — see DATABASE_SCHEMA.md).
- [x] Copy-on-first-launch is atomic (temp file + rename) and clears stale
  `-journal/-wal/-shm` sidecars. **[Done] version-aware re-copy:** the DB
  `PRAGMA user_version` (2 = external-content FTS4) is checked against
  `EXPECTED_USER_VERSION` in `PerfumeRepository`; a mismatch (schema
  rebuild shipped via update) forces a re-copy of the new asset while the
  separate Room wardrobe file is never touched.
- [ ] **[Gap]** Runtime does not verify a checksum of the copied DB. Before
  release, consider storing the asset SHA-256 and verifying after copy
  (fail-closed to a re-copy), and/or sign the catalogue in the build pipeline.

### 3.5 Android platform surface
- [x] Exported components: exactly one — `.MainActivity`
  (`android:exported="true"`, `MAIN`/`LAUNCHER` only, required). No other
  activities/services/receivers/providers exist in the manifest.
- [x] **[Done] `android:allowBackup="false"`** — Auto Backup is disabled
  entirely (`android:fullBackupContent="false"` for API ≤30 and
  `res/xml/data_extraction_rules.xml` excluding `root` for both
  cloud-backup and device-transfer on API 31+). Room DB, DataStore and
  prefs never leave the device via backup flows.
- [x] No WebView, no deep links, no file providers, no `requestLegacyExternalStorage`.

### 3.6 Release build & signing — **[Done]**
- [x] `isMinifyEnabled = true` + `isShrinkResources = true`; targeted
  keep rules in `app/proguard-rules.pro` (Room data package + generated
  `RoomDatabase` impls + entity/DAO members, `Weather`/`WeightedTerm`
  models, SQLite/DataStore internals, GMS Location; standard Retrofit
  block present but inert — the app uses HttpURLConnection + org.json;
  `-assumenosideeffects` strips `Log.v/d/i` in release — the app has zero
  Log call sites today).
- [x] Verified: `./gradlew assembleDebug assembleRelease` —
  BUILD SUCCESSFUL, `minifyReleaseWithR8`, `shrinkReleaseRes` and
  `lintVitalRelease` all pass; release APK 32 MB vs debug 61 MB.
  On-device smoke tests (launch/search/detail/wardrobe) ran on the debug
  variant of the same code.
- [x] **[Done] Signing:** env-driven `signingConfigs.release` in
  `app/build.gradle.kts` (`ANDROID_KEYSTORE_FILE` /
  `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS`; unset ⇒ unsigned
  local build). Keystore + password live **outside** the repo
  (`~/.android/keystores/`, `*.jks`/`*.pass` gitignored,
  `local.properties` key-free); CI injects them as GitHub Secrets.
  v1.0.0 shipped signed (SHA-256
  `59ab4f26…ebab6`, apksigner-verified v2/v3) and is published at
  github.com/codeblocker28/fragweather/releases.
- [x] **[Done] CI release workflow** (`.github/workflows/release.yml`):
  tag pushes (excluding v1.0.0) restore `perfumes.db` from the v1.0.0
  release asset, decode the keystore secret, build signed, delete the
  keystore (`if: always()`), and publish via `softprops/action-gh-release`
  with the asset SHA-256 in the notes.
- [x] Dependencies are version-pinned (root Gradle + BOM 2024.10.01);
  [Rule] bump deliberately with a full rebuild + device pass, never
  floating `+` versions.

### 3.7 Privacy & logging — **[Done]**
- [x] Coordinates go only to Open-Meteo over HTTPS and into the local
  DataStore cache; fallback coordinates are labelled in UI, not presented
  as a GPS fix. No analytics/crash SDKs, no ad IDs.
- [x] No logging of search queries, coordinates, or wardrobe contents;
  user-facing messages (snackbars) stay on-device.
- [Rule] Release builds must not add verbose logging of the above.

## 4. Incident / change safety

- Wardrobe loss prevention outranks convenience: if a change cannot be
  proven migration-safe on-device, do not ship it (AGENTS.md rule 3).
- Suspected catalogue corruption: delete `perfumes_catalogue.db` copy
  (app data → clear storage for catalogue only is impossible selectively;
  simplest supported recovery is reinstall/`-r` update, which re-copies —
  note this also preserves Room data since `-r` keeps app data).
- Suspected key/secret exposure: rotate at the provider, purge from git
  history, then audit build outputs — never just delete the latest commit.
