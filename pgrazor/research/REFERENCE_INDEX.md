# Reference Index — Tier A/B/C comparison (input for Phases 4–7)

Evidence base (2026-11-23): `pgrazor\research\` OCR of 186 screenshots (winocr, `C:\Windows\Temp\opencode\phase3\ocr.json`), `pgrazor\research\HushPogo.apk` (`HushJoystick.java`), `pgrazor\input\` APK inventory (see REVERSE_ENGINEERING.md), distill dump `C:\Windows\Temp\opencode\phase3\distill.out`.

Tier: **A** mock-provider/joystick spoof, stock untouched · **B** root+Zygisk into stock, integrity untouched · **C** modified/repacked client (PGSharp model).

## 1. Original_app — `pgrazor\research\Original_app\` (24)

| # | Feature | Source | Tier | Note |
|---|---------|--------|------|------|
| 1.1 | Joystick spoof + Double Tap Teleport (stock capability) | Original_app (vanilla control) | A | stock spoof exists in stock client |
| 1.2 | Cooldown timers (`120mins` on Original_app maps) | `Original_app\` `[ocr]` | A | stock UI |
| 1.3 | Radar strings (`RadarScanning GENERAL Distance View Refresh WILD FILTERS...Reset filters`) | `Original_app\` `[ocr]` | B | stock |
| 1.4 | Trainer page (40 m range circle, weight/height/collision, $50 appraisal, HP bars, bag full prompt) | `Original_app\` `[ocr]` | A | control |
| 1.5 | Stops/gyms (Power Spot, RSVP, Routes UI) | `Original_app\` `[ocr]` | B | control |

## 2. PG Delta — `pgrazor\research\pg_delta\` (49)

| # | Feature | Source | Tier | Note |
|---|---------|--------|------|------|
| 2.1 | Joystick spoof, Double Tap Teleport | `[ocr]` | B | `Spoofing`, `Speed Spoof`, `Teleport` |
| 2.2 | Autowalk/POI (`Auto Walk`, Catchspeed, Eng) | `[ocr]` | B | feature settings block |
| 2.3 | Radar | `[ocr]` | B | |
| 2.4 | Cooldown timer (burst 30, 120 s cycle) | `[ocr]` | B | |
| 2.5 | Auto Spin | `[ocr]` | C | `Auto Spin Everything in Range` |
| 2.6 | Auto Catch + Catch Assist (species filter, ball selection, storage `IV Badges`) | `[ocr]` | C | |
| 2.7 | Transfer rules + favorites + Smith scale | `[ocr]` | C | |
| 2.8 | GPS false coords deploy | `[ocr]` | C | |

## 3. PGRazor — `pgrazor\research\Pg_razor\` (35)

| # | Feature | Source | Tier | Note |
|---|---------|--------|------|------|
| 3.1 | Joystick spoof + Double Tap Teleport | `[ocr]` | B | `Location spoofing on` |
| 3.2 | World map (Blue dot, Red pin, pan) | `[ocr]` | B | |
| 3.3 | Cooldown history (estimate model) | `[ocr]` | B | |
| 3.4 | Lat/long dials (9.3 km/h dials) | `[ocr]` | B | |
| 3.5 | Gyms RSVP/overlay | `[ocr]` | B | |
| 3.6 | Auto Raid | `[ocr]` | C | |
| 3.7 | PPD mod menu (fake location) | `[ocr]` | C | |
| 3.8 | Teleport menu | `[ocr]` | B | |
| 3.9 | QB page: Spins,Items transfer,roads,IVGpu, switch account | `[ocr]` | B | |

## 4. PG_Sharp — `pgrazor\research\PG_Sharp\` (16)

| # | Feature | Source | Tier | Note |
|---|---------|--------|------|------|
| 4.1 | Joystick, double-tap teleport | `[ocr]` | A | |
| 4.2 | Cooldown timer | `[ocr]` | A | |
| 4.3 | IV HUD, live IV badges, shiny circles, spawn alerts | `[ocr]` | C | `Encounters`, `Badge Transfer`, `Circled Shiny/Hundo` |
| 4.4 | Teleport by coordinates | `[ocr]` | C | |
| 4.5 | Character tuning (Evo Prime apps) | `[ocr]` | C | |
| 4.6 | GPX routes (auto-gen, routes, import .gpx, walk + distance) | `[ocr]` | C | |
| 4.7 | Feeds limited (Trial/Free License) | `[ocr]` | C | |
| 4.8 | Auto battle enhancers (auto shield/charge/swap) | `[ocr]` | C | |
| 4.9 | Auto incubator + skill items | `[ocr]` | C | |

## 5. Rasiel — `pgrazor\research\rasiel\` (62)

| # | Feature | Source | Tier | Note |
|---|---------|--------|------|------|
| 5.1 | Joystick drag to walk (speed HUD, cooldown 30/150) | `[ocr]` | B | |
| 5.2 | Double-tap teleport | `[ocr]` | B | |
| 5.3 | Radar (Nearby Radar, Distance, Refresh, wild filters) | `[ocr]` | B | |
| 5.4 | Favorites / hotspots radar | `[ocr]` | B | `Favorites Save centre`, `POIs` |
| 5.5 | Auto walk POI loops (10 km loops, routes 20, car 60 km/h) | `[ocr]` | C | |
| 5.6 | Feeds (saved seeks, live IVs, rarity) | `[ocr]` | B | |
| 5.7 | Shundo (Ring of Speed, 200 XP hunts) | `[ocr]` | C | |
| 5.8 | Cooldown timer (30/150) | `[ocr]` | B | |
| 5.9 | Field Research (minigames: route work, power up 15x, curveball, big rewards) | `[ocr]` | C | |
| 5.10 | Auto Spin/Transfer/Bag limits (`Auto Clean Bag limit) x (keep items at...`) | `[ocr]` | C | |

## 6. Hush — `HushPogo.apk` (`HushJoystick.java`)

| # | Feature | Source | Tier | Note |
|---|---------|--------|------|------|
| 6.1 | Joystick + floating joystick | `HushJoystick.java` | A | |
| 6.2 | Location spoofing | `HushJoystick.java` | A | |
| 6.3 | IV auto-transfer | `HushJoystick.java` | C | `Auto-transferred %s (IV: %.1f%)`, never transfer shiny |

## 7. Feature coverage per tier (counts of sourced rows)

| Tier | Distinct features | Apps |
|------|------------------|------|
| A | Joystick spoof, joystick walk-to-direction, spin, teleport (sticky) | Original_app(stock), Pg_Sharp, Rasiel |
| B | Radar, cooldown UI, map spoof, double-tap teleport, joystick + speed dials, location spoof toggle | Original_app, PG Delta, PGRazor, Rasiel, Hush |
| C | Auto-walk/routes, IV HUD/badges, transfer/stop-gym automation, IV transfer (Hush), fake-location mod menus, drops, GPX import | PG Delta, PGRazor, PG_Sharp, Rasiel |

## 8. Notes (Phase 3 → Phase 4)

- OCR noise: quotes from screenshots are `[ocr]` (WinOCR, fidelity ~90); check decisive claims in real UI text.
- Hush has no screenshot folder in `pgrazor\research` (only `pgrazor\input` deconstruction used) — Hush GPU-realism claims: `UNVERIFIED`.
- `PG_Sharp` feed limit "Trial/Free License" in screenshots — screenshots are recent; the APK likely gates features — `UNVERIFIED`.
- Feature matrix DEX-side notes: `libil2cpp.so` heavy feature strings: Spoof, Joystick, Radar, Cooldown, IV transfers, Auto battle, Heal/ Shield, Incubator — see `REVERSE_ENGINEERING.md`.
