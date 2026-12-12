#!/usr/bin/env python3
"""Normalize scripts/fragrantica_raw.csv into scripts/perfumes.db.

Output schema is Room-compatible (column names/types match the Kotlin
Perfume model in Perfume.kt). perfumes_fts is an EXTERNAL-CONTENT FTS4
virtual table (content="perfumes", tokenize=porter) whose rowid mirrors
perfumes.id (INTEGER PRIMARY KEY = rowid alias), so search joins as:
perfumes.id = perfumes_fts.rowid. External content stores only the index,
not a second copy of the text — this is what keeps the asset small.
"""
import csv
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "scripts" / "fragrantica_raw.csv"
DST = ROOT / "scripts" / "perfumes.db"
# Keep a short excerpt only: full descriptions made the shipped asset 189 MB.
DESC_MAX = 220

SCHEMA = """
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
CREATE VIRTUAL TABLE perfumes_fts USING fts4(
    content="perfumes", name, brand, accords, notes_flat, tokenize=porter
);
"""

INSERT = """
INSERT OR REPLACE INTO perfumes (
    id, slug, name, brand, year, collection, gender, url,
    rating_avg, vote_count, longevity_avg, sillage_avg, price_value_avg,
    have, want, winter, spring, summer, autumn, day, night, people,
    accords, notes_top, notes_middle, notes_base, notes_flat,
    perfumers, description
) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
"""

FTS_POPULATE = """
INSERT INTO perfumes_fts(docid, name, brand, accords, notes_flat)
SELECT id, name, brand, accords, notes_flat FROM perfumes;
"""


def to_int(v, default=0):
    try:
        return int(float(str(v).strip()))
    except (ValueError, TypeError):
        return default


def to_year(v):
    try:
        y = int(float(str(v).strip()))
        return y if 1800 <= y <= 2100 else None
    except (ValueError, TypeError):
        return None


def to_float(v, default=0.0):
    try:
        return float(str(v).strip())
    except (ValueError, TypeError):
        return default


def clean(v):
    return (v or "").strip()


def main() -> int:
    if not SRC.exists():
        print(f"missing {SRC}", file=sys.stderr)
        return 1
    if DST.exists():
        DST.unlink()

    con = sqlite3.connect(DST)
    con.execute("PRAGMA page_size=4096")
    con.execute("PRAGMA journal_mode=OFF")
    con.execute("PRAGMA synchronous=OFF")
    con.executescript(SCHEMA)
    # user_version doubles as the on-device catalogue version marker:
    # v1 = standalone FTS4, v2 = external-content FTS4 (porter). Bump on schema rebuilds.
    con.execute("PRAGMA user_version=2")

    rows = skipped = dupes = 0
    seen: set[int] = set()

    with SRC.open(newline="", encoding="utf-8", errors="replace") as f:
        reader = csv.DictReader(f)
        batch = []
        for row in reader:
            pid = to_int(row.get("id"), default=-1)
            name, brand = clean(row.get("name")), clean(row.get("brand"))
            if pid <= 0 or not name:
                skipped += 1
                continue
            if pid in seen:
                dupes += 1
            seen.add(pid)

            accords = clean(row.get("accords"))
            notes_top = clean(row.get("notes_top"))
            notes_mid = clean(row.get("notes_middle"))
            notes_base = clean(row.get("notes_base"))
            notes_flat = clean(row.get("notes_flat"))
            desc = clean(row.get("description"))[:DESC_MAX]

            batch.append((
                pid, clean(row.get("slug")), name, brand, to_year(row.get("year")),
                clean(row.get("collection")), clean(row.get("gender")).lower(),
                clean(row.get("url")),
                to_float(row.get("rating_avg")), to_int(row.get("vote_count")),
                to_float(row.get("longevity_avg")), to_float(row.get("sillage_avg")),
                to_float(row.get("price_value_avg")),
                to_int(row.get("have")), to_int(row.get("want")),
                to_int(row.get("winter")), to_int(row.get("spring")),
                to_int(row.get("summer")), to_int(row.get("autumn")),
                to_int(row.get("day")), to_int(row.get("night")),
                to_int(row.get("people")),
                accords, notes_top, notes_mid, notes_base, notes_flat,
                clean(row.get("perfumers")), desc,
            ))
            if len(batch) >= 5000:
                con.executemany(INSERT, batch)
                rows += len(batch)
                batch = []
        if batch:
            con.executemany(INSERT, batch)
            rows += len(batch)
    con.commit()
    # External-content FTS4: populate the index from the content table in one pass.
    con.execute(FTS_POPULATE)
    con.commit()
    con.execute("INSERT INTO perfumes_fts(perfumes_fts) VALUES('optimize')")
    con.commit()
    con.execute("VACUUM")
    con.commit()

    # --- verify with sqlite3 ---
    p_count = con.execute("SELECT COUNT(*) FROM perfumes").fetchone()[0]
    f_count = con.execute("SELECT COUNT(*) FROM perfumes_fts").fetchone()[0]
    null_year = con.execute("SELECT COUNT(*) FROM perfumes WHERE year IS NULL").fetchone()[0]
    sample = con.execute(
        "SELECT p.id,p.name,p.brand,p.rating_avg,p.vote_count FROM perfumes_fts f "
        "JOIN perfumes p ON p.id=f.rowid WHERE perfumes_fts MATCH '\"sauvage\"' "
        "ORDER BY p.vote_count DESC LIMIT 3"
    ).fetchall()
    top = con.execute(
        "SELECT name,brand,vote_count FROM perfumes ORDER BY vote_count DESC LIMIT 3"
    ).fetchall()
    # App-style queries: single token = prefix term (asserted top hit below).
    # Multi-token: the app intersects per-token prefix result sets in Kotlin,
    # because compound AND returns 0 rows under porter on Android SQLite
    # (desktop handles it — asserted here as a DB sanity check only).
    app_style = con.execute(
        "SELECT p.id,p.name,p.brand FROM perfumes_fts f "
        "JOIN perfumes p ON p.id=f.rowid WHERE perfumes_fts MATCH 'sauvage*' "
        "ORDER BY p.vote_count DESC LIMIT 1"
    ).fetchone()
    app_style_and = con.execute(
        "SELECT COUNT(*) FROM perfumes_fts WHERE perfumes_fts MATCH 'dior AND sauvage'"
    ).fetchone()[0]
    # Porter stemming sanity: 'perfume' should match 'perfumes' via the stem.
    stemmed = con.execute(
        "SELECT COUNT(*) FROM perfumes_fts WHERE perfumes_fts MATCH '\"perfume\"'"
    ).fetchone()[0]
    print(f"written_rows={rows} perfumes_count={p_count} fts_count={f_count}")
    print(f"skipped_invalid={skipped} duplicate_ids_seen={dupes} null_year={null_year}")
    print(f"db_bytes={DST.stat().st_size}")
    print("top_by_votes:", top)
    print("fts_sauvage_sample:", sample)
    print("fts_app_style_prefix_top:", app_style)
    print("fts_app_style_and_matches:", app_style_and)
    print("fts_porter_stem_matches:", stemmed)
    con.close()
    assert p_count == f_count > 0, "perfumes/FTS rowcount mismatch"
    assert sample, "FTS4 MATCH returned no rows"
    assert app_style and app_style[0] == 31861, f"app-style FTS query top hit wrong: {app_style}"
    assert app_style_and > 0, "app-style multi-token AND query returned no rows"
    assert stemmed > 0, "porter stemming returned no rows"
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
