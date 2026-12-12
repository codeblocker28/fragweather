# PRD — FragWeather

## 1. Product summary

FragWeather answers one question every morning: **“Given today’s actual
weather where I am, which of my fragrances should I wear?”** It combines a
140,228-fragrance offline catalogue (Fragrantica-derived) with live,
keyless Open-Meteo weather and a deterministic suitability score, and ranks
the user’s own sprays and attars/oils by that score.

## 2. Target user & primary workflow

**Target user:** fragrance enthusiast who owns a mixed collection of
alcohol sprays and alcohol-free attars/oils (many bought locally / not in
Western databases), checks weather daily, and wants a defensible
“best match today” instead of guessing.

**Primary workflow (Home, in order):**

1. Open app → compact live weather strip shows temperature, RealFeel
   (apparent temperature), humidity, wind, condition, cache/fallback state.
2. Immediately below, **My Wardrobe — Best Match Today** ranks every owned
   bottle for today. Top bottle carries the `★ #1 Best Match` badge so the
   answer is visible without scrolling or thinking.
3. Tap a bottle → detail (catalogue bottles) to see *why* it scored.
4. Maintain the wardrobe: add catalogue fragrances from Search/All/detail,
   or hand-add unlisted bottles/attars via **+ Add Custom**.
5. Repeat daily; wardrobe and weather cache persist across launches
   (weather refreshes at most every 2 hours unless forced).

## 3. Weather requirements (Open-Meteo, no API key)

Endpoint:

```
https://api.open-meteo.com/v1/forecast?latitude={lat}&longitude={lon}
  &current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,is_day,weather_code
```

| Open-Meteo field | App meaning | Used for |
|---|---|---|
| `temperature_2m` | Air temperature °C | Weather strip headline |
| `apparent_temperature` | **RealFeel** °C | Accord-physics score, note chips, strip |
| `relative_humidity_2m` | Humidity % | Projection score, strip |
| `wind_speed_10m` | Wind km/h | Projection score, strip |
| `is_day` | Day/night | Strip icon |
| `weather_code` | WMO code | Condition label (Clear, Fog, Rain…) |

Rules: coordinates from `FusedLocationProviderClient` (last-known → fresh
fix, time-boxed); permission denied/timeout → **Dhaka fallback
(23.8103, 90.4125)**, labelled in UI, never a blank screen; permission is
requested only from the explicit “Use my location” button (never on launch).
Responses are cached in DataStore for **2 hours** (and only reused within
~0.25° of the cached coordinates); offline expiry serves stale cache, and
with no cache at all a clearly labelled estimate (30 °C / RealFeel 33 °C /
75% / 12 km/h) keeps scoring functional.

## 4. Suitability scoring — 40 / 35 / 25

Every fragrance (catalogue, wardrobe, custom, All-tab rows) gets a 0–100
**daily suitability %**:

```
total = round( 0.40·seasonal + 0.35·accordPhysics + 0.25·projection )  clamped 0–100
```

All components are 0–100 deterministic scores in `ScoringEngine` (pure Kotlin).

### 4.1 Seasonal community votes — 40%

From the catalogue’s `winter/spring/summer/autumn` vote counts for the
current season (Dec–Feb Winter, Mar–May Spring, Jun–Aug Summer, Sep–Nov Autumn):

```
share    = seasonVotes / totalSeasonVotes
absolute = min(100, share · 200)          // 50% share ⇒ 100
relative = seasonVotes / bestSeasonVotes · 100
seasonal = round(0.7·absolute + 0.3·relative)
```

No votes/no voters ⇒ neutral 50. *Custom bottles* synthesize votes from the
user’s primary season: 100 votes for the chosen season, 10 for each other
(⇒ 100 in-season, ≈14 off-season); All-Season = 25/25/25/25 (⇒ 65).

### 4.2 RealFeel → main-accord physics — 35%

Each accord family has an ideal RealFeel; the top-3 accords (by catalogue
weight, or user-picked order for customs) are weight-averaged:

| Ideal RealFeel | Accord families |
|---|---|
| 28 °C | citrus, aquatic, fresh, green, marine, ozonic, herbal |
| 26 °C | fruity, tropical, melon, coconut |
| 22 °C | floral, white floral, yellow floral, violet |
| 18 °C | sweet, honey, vanilla, gourmand, caramel |
| 17 °C | woody, aromatic, lavender, spicy family |
| 16 °C | powdery, musky/musk, iris, aldehyde, clean |
| 12 °C | amber, animalic, leather, tobacco, oud, patchouli, earthy, smoky, incense |

`accordPhysics = clamp(100 − 4·|apparentTemp − idealTemp|)` (−4/°C drift).

### 4.3 Humidity / wind projection — 25%

Starts at 60, adjusted ± by fit between top accord families and conditions:
humidity ≥75% boosts fresh (+18) and penalizes heavy (−14); ≤35% reverses
smaller; wind ≥25 km/h boosts heavy sillage (+16), penalizes delicate
florals (−16); calm ≤6 km/h reverses. Mid-range conditions add explanatory
notes with no penalty. Clamped 0–100.

**Worked example (verified on device):** Sauvage (Dior) on a winter day,
RealFeel 28 °C, 53% humidity, 2 km/h → seasonal 47 · physics 82 ·
projection 52 → **61%** (0.4·47 + 0.35·82 + 0.25·52 = 60.5 → 61).

Also derived from conditions: **“Wear today’s notes” chips** (e.g.
≥30 °C RealFeel → Citrus/Bergamot/Aquatic/Green/Mint; humid adds Aquatic,
dry adds Powdery, windy adds Woody).

## 5. Ranked wardrobe (Home priority)

- **Source of truth:** Room `wardrobe_items`; every row is scored on each
  weather load and each wardrobe change, sorted by suitability DESC
  (tie-break: most recently added first).
- **#1 row** shows `★ #1 Best Match`; every row shows suitability ring,
  Spray vs Attar/Oil tag, concentration, brand, delete action, and the
  three component scores. Catalogue rows tap through to Detail; custom
  rows are display/rank only.
- **Empty state:** explanatory card with quick actions — *Search catalogue*
  and *Add custom scent* — plus the persistent `+ Add Custom` header button.

## 6. Custom spray / attar entry

For bottles/attars absent from the Fragrantica CSV. Modal sheet fields:

- **Name\*** (required, enables Save), **Brand** (optional)
- **Type toggle:** Spray vs Attar/Oil → concentration defaults `EDP` / `Pure Oil`
- **Main accords:** multi-select chips, max 3 (Citrus, Woody, Vanilla,
  Amber, Oud, Musky, Fresh Spicy, Sweet, Floral, Fruity, Patchouli,
  Leather); guidance text for picking 2–3; encoded as descending pipe
  weights `100/80/60` in catalogue format.
- **Primary season:** single-select Summer / Winter / Spring / Fall /
  All-Season (default All-Season).

Saved with `perfumeId = 0` into `wardrobe_items` (Room v3) and ranked by
the identical engine via synthetic season votes + declared accords — no
special-case scoring path.

## 7. Screens

| Screen | Purpose | Key requirements |
|---|---|---|
| **Home** | Weather + ranked wardrobe + recommendations | Weather strip → ranked wardrobe → note chips → top catalogue picks |
| **Search** | Instant find | FTS4 prefix search as-you-type (180 ms debounce), top-40 by votes, `% today` badge per row |
| **All Fragrances** | Browse everything | Own FTS search at top; lazy paginated list, 50/page, stable `vote_count DESC` order; scroll auto-loads next page; every row shows live suitability % and one-tap **+ Wardrobe** (defaults Spray/EDP; flips to “In wardrobe”) |
| **Detail** | Explain one fragrance | Animated suitability ring + 40/35/25 breakdown bars with plain-language notes, main-accord weights, Top/Middle/Base notes, community season bars, Add-to-wardrobe with Spray/Attar + concentration choice |

## 8. Non-goals

No accounts, cloud sync, backend, analytics, or API keys. No live
Fragrantica scraping at runtime — the catalogue is a frozen, shipped
asset rebuilt only via `scripts/build_perfumes_db.py`. Offline-first:
everything except one weather GET works with no network.

## 9. Acceptance criteria

- [ ] Home shows weather strip, then ranked wardrobe with #1 badge — no overlap.
- [ ] Every catalogue/custom/wardrobe row shows the same 40/35/25 % for the same weather.
- [ ] Custom scent saved from the sheet appears ranked on Home and survives relaunch + DB migration.
- [ ] All Fragrances pages through the full 140,228 catalogue without jank or re-sorting; search resets paging.
- [ ] Permission denied / offline still renders full UI (fallback coords, cached or labelled-estimate weather).
