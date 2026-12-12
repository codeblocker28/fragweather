# DATABASE_SCHEMA — FragWeather

Two SQLite databases. **Never merge them** (see AGENTS.md split-database rule).

---

## A. `perfumes.db` — shipped catalogue (read-only)

| Property | Value |
|---|---|
| Source | `scripts/fragrantica_raw.csv` → `scripts/build_perfumes_db.py` |
| Build output | `scripts/perfumes.db`, copied to `app/src/main/assets/perfumes.db` |
| Runtime copy | `getDatabasePath("perfumes_catalogue.db")`, opened `OPEN_READONLY` |
| `PRAGMA page_size` / `user_version` | 4096 / 2 (2 = external-content FTS4; app re-copies asset on mismatch) |
| Rows | `perfumes` = 140,228 · `perfumes_fts` = 140,228 (verified equal) |
| Size | 114,696,192 bytes (≈110 MB; was 134,852,608 standalone-FTS ⇒ −20,156,416 B / −15%) |
| Integrity | SHA-256 `b31c0f29c3400208e7bd75ed1b52ad00f78af8ac4a7b7753d23ebc55e37301d9` — `scripts/` and `assets/` copies identical |

### A.1 `perfumes` (exact DDL from the built DB)

```sql
CREATE TABLE perfumes (
    id INTEGER PRIMARY KEY NOT NULL,
    slug TEXT NOT NULL DEFAULT '',
    name TEXT NOT NULL DEFAULT '',
    brand TEXT NOT NULL DEFAULT '',
    year INTEGER,
    collection TEXT NOT NULL DEFAULT '',
    gender TEXT NOT NULL DEFAULT '',
    url TEXT NOT NULL DEFAULT '',
    rating_avg REAL NOT NULL DEFAULT 0,
    vote_count INTEGER NOT NULL DEFAULT 0,
    longevity_avg REAL NOT NULL DEFAULT 0,
    sillage_avg REAL NOT NULL DEFAULT 0,
    price_value_avg REAL NOT NULL DEFAULT 0,
    have INTEGER NOT NULL DEFAULT 0,
    want INTEGER NOT NULL DEFAULT 0,
    winter INTEGER NOT NULL DEFAULT 0,
    spring INTEGER NOT NULL DEFAULT 0,
    summer INTEGER NOT NULL DEFAULT 0,
    autumn INTEGER NOT NULL DEFAULT 0,
    day INTEGER NOT NULL DEFAULT 0,
    night INTEGER NOT NULL DEFAULT 0,
    people INTEGER NOT NULL DEFAULT 0,
    accords TEXT NOT NULL DEFAULT '',
    notes_top TEXT NOT NULL DEFAULT '',
    notes_middle TEXT NOT NULL DEFAULT '',
    notes_base TEXT NOT NULL DEFAULT '',
    notes_flat TEXT NOT NULL DEFAULT '',
    perfumers TEXT NOT NULL DEFAULT '',
    description TEXT NOT NULL DEFAULT ''
);
CREATE INDEX index_perfumes_brand ON perfumes(brand);
CREATE INDEX index_perfumes_vote_count ON perfumes(vote_count);
```

Kotlin mirror: `data/Perfume.kt:Perfume` fields map snake_case columns to
camelCase (`vote_count → voteCount`, `accords → accordsRaw`, etc.).
`year` is the only nullable column (≈25,278 rows NULL at audit).

### A.2 `perfumes_fts` (external-content FTS4, Porter)

```sql
CREATE VIRTUAL TABLE perfumes_fts USING fts4(
    content="perfumes", name, brand, accords, notes_flat, tokenize=porter
);
-- populated after the CSV load, then optimized + vacuumed by the script:
INSERT INTO perfumes_fts(docid, name, brand, accords, notes_flat)
SELECT id, name, brand, accords, notes_flat FROM perfumes;
INSERT INTO perfumes_fts(perfumes_fts) VALUES('optimize');  -- then VACUUM
```

- External content: the index lives in shadow segment tables only; the text
  is read from `perfumes` (no second copy — this is the −20 MB saving).
  Shadow tables are engine-managed — never query/edit them directly.
- `perfumes.id` is an `INTEGER PRIMARY KEY` (rowid alias); FTS `docid = id`,
  so search joins `perfumes.id = perfumes_fts.rowid`. Porter stemming means
  `perfume` matches `perfumes`, `vanillas` matches `vanilla`, etc.
- Canonical search shapes (all values bound, never concatenated). Single
  token — prefix term:

```sql
SELECT p.* FROM perfumes_fts f JOIN perfumes p ON p.id = f.rowid
WHERE perfumes_fts MATCH ?            -- 'token*'
ORDER BY p.vote_count DESC LIMIT ? OFFSET ?;
```

- Multi-token: the app runs one single-token prefix query per token and
  intersects the id sets in Kotlin (`PerfumeRepository.queryTokenIntersection`).
  **Do not emit compound `AND` MATCH**: under Porter on Android SQLite it
  returns zero rows in every shape tested on-device (quoted/unquoted
  prefix, plain stemmed terms, both orders — desktop SQLite 3.53 accepts
  all of them, so host-only tests will not catch a regression here).

### A.3 Normalization rules (build script)

- Parse ints/floats defensively: blank/invalid → `0` / `0.0`; `year` kept
  only if 1800–2100 else NULL; `gender` lower-cased; text trimmed.
- Skip rows with non-positive `id` or blank `name` (0 skipped at audit);
  duplicate ids overwrite (`INSERT OR REPLACE`, 0 duplicates at audit).
- `description` truncated to a 220-char excerpt (full prose ⇒ 189 MB asset).
- Stored pipe-weight format for accords/notes: `"citrus:100|woody:64|…"`
  (parsed by `Perfume.parseWeighted`, sorted score-desc).
- CSV columns **not** stored: `rating_b1..b5`, `longevity_b1..b5`,
  `sillage_b1..b5`, `price_value_b1..b5`, `perceived_female*`,
  `perceived_male*`, `magnitude`, `compound_magnitude`, `recent_magnitude`,
  `last_comment_at`, `scraped_at`, `had`.
- Rebuild: `python3 scripts/build_perfumes_db.py` → copy to assets →
  re-verify counts + a sample `MATCH` (script asserts both).

---

## B. `fragweather.db` — Room wardrobe (writable, WAL)

File on device: `databases/fragweather.db` (+ `-wal`/`-shm`; Room WAL mode —
pull all three files together for offline inspection). `room_master_table`
holds the identity hash (row id 42). Exported schemas:
`app/schemas/com.fragweather.app.data.FragWeatherDatabase/{2,3}.json`.
(Note: v1 was never a shipped build — the first released schema was v2, so
no `1.json` exists; `MIGRATION_1_2` is retained for completeness.)

### B.1 `wardrobe_items` — current v3 (from exported `3.json`, hash `3a6cbe20343f76d5939cd64f693554c0`)

```sql
CREATE TABLE IF NOT EXISTS `wardrobe_items` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `perfumeId` INTEGER NOT NULL,
  `name` TEXT NOT NULL,
  `brand` TEXT NOT NULL,
  `format` TEXT NOT NULL,
  `concentration` TEXT NOT NULL,
  `sizeMl` REAL,
  `customAccords` TEXT NOT NULL,
  `primarySeason` TEXT NOT NULL,
  `addedAt` INTEGER NOT NULL
);
-- indices: none · foreign keys: none · PK: id (autoGenerate)
```

| Column | Type | Null | Default / meaning |
|---|---|---|---|
| `id` | INTEGER PK AUTOINCREMENT | NOT NULL | Row id |
| `perfumeId` | INTEGER | NOT NULL | Catalogue `perfumes.id`; **0 = custom scent** |
| `name` | TEXT | NOT NULL | Display name (user- or catalogue-supplied) |
| `brand` | TEXT | NOT NULL | May be `''` |
| `format` | TEXT | NOT NULL | `SPRAY` or `ATTAR` (`WardrobeFormat.name`) |
| `concentration` | TEXT | NOT NULL | e.g. `EDP`, `EDT`, `Parfum`, `Pure Oil` |
| `sizeMl` | REAL | nullable | Bottle size if known |
| `customAccords` | TEXT | NOT NULL DEFAULT `''` | Pipe weights, e.g. `citrus:100\|oud:80`; `''` for catalogue rows |
| `primarySeason` | TEXT | NOT NULL DEFAULT `'ALL_SEASON'` | `ALL_SEASON\|SUMMER\|WINTER\|SPRING\|FALL` (custom rows) |
| `addedAt` | INTEGER | NOT NULL | Epoch millis; ranking tie-break (newest first) |

DAO (`WardrobeDao`): `observeAll` (`ORDER BY addedAt DESC`),
`observeByPerfumeId`, `observeCount`, `insert` (REPLACE), `delete`,
`deleteByPerfumeId`. No secondary indexes exist at v3.

### B.2 Migration history (all non-destructive)

| Step | Change | SQL |
|---|---|---|
| v1 (historical) | `id, perfumeId, name, brand, format, addedAt` | — (origin only) |
| v1 → v2 | `MIGRATION_1_2` | `ADD COLUMN concentration TEXT NOT NULL DEFAULT 'EDP'`; `ADD COLUMN sizeMl REAL` |
| v2 → v3 | `MIGRATION_2_3` | `ADD COLUMN customAccords TEXT NOT NULL DEFAULT ''`; `ADD COLUMN primarySeason TEXT NOT NULL DEFAULT 'ALL_SEASON'` |

v2 identity hash (observed on-device pre-upgrade):
`6db3702796251ce3e5feaa0fa9077019`. Registered in
`FragWeatherDatabase.MIGRATIONS`, applied via `.addMigrations(...)`.
**`fallbackToDestructiveMigration()` is banned** — see AGENTS.md.

### B.3 Adding a v4 (checklist)

1. Add field(s) with defaults to `WardrobeItem`; bump `@Database version`.
2. Write `MIGRATION_3_4` with `ALTER TABLE … ADD/DROP/RENAME` only (no
   `DROP TABLE` of user data; table-recreate only via copy-to-new-table
   preserving every column).
3. Register it in `MIGRATIONS`; build so KSP exports `4.json`; commit it.
4. On-device: install over existing data, pull db+wal, assert row count
   and values unchanged (see AGENTS.md verification step 4).

---

## C. Non-SQL stores (for completeness)

- **DataStore Preferences** `weather_cache` — keys in ARCHITECTURE.md §4. Not a table; no schema/migration concerns beyond key renames.
- **Assets are not user data:** deleting/re-copying `perfumes_catalogue.db`
  only re-copies the shipped asset; it can never affect `wardrobe_items`.
