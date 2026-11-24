# Tier Decision — Rooted Spoofer, 2026-11-23

Decision-grade tier ranking of the reference apps. Sources: `pgrazor\research\REFERENCE_INDEX.md`, `pgrazor\research\JOURNAL.md` (Phase 3/4), `pgrazor\research\DETECTION_SPEC.md` (ranked kill looks), `pgrazor\research\ARCHITECTURE.md`. Tiers (Phase 0): A = joystick-spoof only, stock untouched; B = root+Zygisk into stock, integrity untouched; C = modified/repacked client (PGSharp model).

## 1. Tier verdict (summary)

- **PG_Sharp = Tier C (highest)**: joystick + double-tap teleport + speed spoof + world map + storage IV HUD/Shiny/Hondo badges + spawn alerts + character tuning (Evo Prime) + GPX routes + feeds (trial license) + auto battle enhancers + incubator + bag auto-clean. Non-stock features present.
- **Pg_Razor = Tier B**: joystick + double-tap teleport + radar + cooldown history + deploy + PPD mod menu.
- **PG Delta = Tier B**: joystick + double-tap teleport + radar + autowalk + cooldown timer (burst 30, 120 s cycle) + auto spin + auto catch + storage IV badges.
- **Rasiel = Tier B**: joystick + double-tap teleport + radar (Distance/Refresh) + favorites radar + auto walk (routes 20, car 60 km/h) + feeds + Shundo + field research + auto spin/transfer + bag limits.
- **Hush = Tier A**: joystick + floating joystick + GPS spoof toggle + IV auto-transfer.

Confidence: PG_Sharp 8/10, Pg_Razor 8/10, PG Delta 7/10, Rasiel 7/10, Hush 7/10.

## 2. Kill-shot per tier

- **Tier A (Hush)**: client IV-conditional auto-transfer bursts (`HushJoystick.java`: `Auto-transferred %s (IV: %.1f%)`, "Transfers catches below your IV limit", "Never transfer shiny ..."). Stock-compatible.
- **Tier B (Rasiel/PG_Sharp cooldown timers, joystick, double-tap)**: teleport + double-tap sequences, cooldown-history recall chains (Rasiel 30/150).
- **Tier B (Pg_Razor, PG Delta)**: joystick, double-tap teleport, radar, cooldown history (Pg_Razor `CooldownState.java`).
- **Tier C (PG_Sharp)**: + GPX import/export + storage HUD + character tuning + auto battle enhancers + feeds.

## 3. Rebuttal (counter-arguments)

- "Server behavioral detection is the long-term detector" → spoof-side mistakes matter most: cooldown chains (teleport while game-side cooldown active), double-tap sequences (3 in 800 ms), teleport-during-carry-out. Every spoof client is detectable by this; differences are ease of mistake.
- "Mock flag raises ban" → app-constructed `Location` is not a mock (`isMock=false` on 13+); no Java `setMock` callers (Phase 2). Third-party detection is behavioral; UNVERIFIED statically.
- "Repacked is lower tier" → tier by features; B by integrity posture, not packaging per se.
- "Cosmetic fraud = ban magnet" → ad fraud is cosmetic; anti-bait for the spoof engine is mechanical (cooldown gate, speed caps).

## 4. Per-app scope table

| App | Tier | IN (verdict, notes) | LATER | OUT |
|-----|------|---------------------|-------|-----|
| PG_Sharp | C | joystick+double-tap, speed spoof, world map, storage IV HUD, Shiny/Hondo badges, spawn alerts, character tuning, GPX routes, auto battle enhancers, incubator, bag auto-clean | anti-battle arms-race support, telemetry | Android-version attestation ceilings (45+); repack mitigation |
| Pg_Razor | B | joystick, double-tap, radar, cooldown history | telemetry (opt-in), tier-model support, storage IV badges | deploy, PPD menu, retention features (playtime spoof, login banners) |
| PG Delta | B | joystick, double-tap, radar, autowalk, cooldown timer (burst 30/120 s), auto spin, auto catch | transfer guardrails (account space), storage IV badges | storage-config sync; server-side improvements |
| Rasiel | B | joystick, double-tap, radar, favorites radar, auto walk (routes 20, car 60 km/h), feeds, auto spin/transfer, bag limits | battery/thermal; live-watch; Shundo | field research minigames |
| Hush | A | joystick, floating joystick, GPS spoof toggle, IV auto-transfer | safety-net (IV audit parity) | native crash hygiene |

## 5. Evidence matrix (≥2 sources per row, per the plan rule)

| Feature | App | Sources |
|---------|-----|---------|
| Joystick spoof | PG_Sharp, Rasiel, Hush, Pg_Razor, PG Delta | screenshots + `HushJoystick.java` strings + joystick engine (PGRazor `GameLocationDelivery`) |
| Double-tap teleport | PG_Sharp, Rasiel | screenshots + HushJoystick strings |
| Speed spoof (9.3 km/h) | PG_Sharp, Rasiel | screenshots (dials) + engine spec (SMS) |
| Radar | Pg_Razor, Rasiel | screenshots + game strings (`RadarScanning GENERAL`) |
| Cooldown history | Pg_Razor | screenshots + `CooldownState.java` |
| Storage IV HUD | PG_Sharp | screenshots (`Encounters`, `IV HUD`) |
| Character tuning | PG_Sharp | screenshots |
| GPX import | PG_Sharp | screenshots (`Import .gpx`) |
| Feeds (license) | PG_Sharp | screenshots |
| Field research | Rasiel | screenshots |
| Auto battle enhancers | PG_Sharp | screenshots |
| Bag auto-clean | PG_Sharp, Rasiel | screenshots |

## 6. Open data-driven risks — Phase V validation status (2026-11-24)

The five open risks from Phase 0 are now numbered experiments in
`VALIDATION.md`; no runtime claim is confirmed and no IN/LATER row moves without
a measured result.

| Risk | Experiment | Status | What a fail changes here |
|---|---|---|---|
| Server-side detection / cooldown clamp | E4, E13, E14 | **BLOCKED** — staged account + device + implementation | §1 verdict confidence, §2 kill-look order |
| Play Integrity `deviceRecognitionVerdict` / `appIntegrity` | E1, E5, E7, E12 | **BLOCKED** — rooted Pixel/Android 13-15 + Play-licensed probe | §1/§2; Tier B Detection capped at 2 if integrity is not restored |
| Quago runtime gating | E6, E12 | **BLOCKED** — rooted device + PCAP | §1/§2 |
| Sensor cross-check vs injected motion | E3 | **BLOCKED** — sensor device + 30 min/arm | §2 kill-look ranking |
| Runtime attestation / OS ceilings | E5, `VALIDATION.md` §3 | **CONFIRMED** documentation; runtime **BLOCKED** | §1 confidence and maintenance cadence |

No row moved between IN/LATER/OUT in Phase V because no experiment has run; the
product scope in §7 therefore stands unchanged. `E0.4` confirms only that
PGRazor's own `Location` object is not marked mock; the game-side read is E2.

## 7. Product scope for Phase U (Tier B, 2026-11-24)

Phase U specs the Tier B product, not a reference app. Scope is the union of the three Tier B IN rows after deduplication. Rows that could not name a `SpooferState` field or a stock-Tier-B surface were moved, not silently kept:

| Feature | Was | Now | Reason | Home |
|---|---|---|---|---|
| Joystick + speed | IN (3 apps) | IN | core spoof verb | `UI_SPEC.md` S0/S8 |
| Double-tap + coordinate teleport | IN (3 apps) | IN | core spoof verb | S2/S3 |
| World map | IN (Pg_Razor) | IN | spatial home | S2 |
| Radar + favourites/hotspots | IN (3 apps) | IN | read-only scan surface | S4 |
| Cooldown timer/history | IN (3 apps) | IN | single-gate readout | S0/S5 |
| Autowalk / routes | IN (Rasiel, PG Delta) | IN | `RoutePlayer` owns state | S6/S6-D |
| Auto spin | IN (Rasiel, PG Delta) | IN | `automation.autoSpin` | S0/S6 |
| Auto catch | IN (PG Delta) | IN | `automation.autoCatch` | S0/S6 |
| Auto transfer + bag limits | IN (Rasiel, PG Delta) | IN | `automation.autoTransfer/bagLimits` | S6 |
| Feeds | IN (Rasiel) | IN | read-only `feeds.*` | S7 |
| Storage IV badges | IN (PG Delta) | LATER | needs game storage UI injection; not stock Tier B | — |
| Shundo | IN (Rasiel) | LATER | experimental scanner chain; Radar filters already cover the info | — |
| Field research minigames | IN (Rasiel) | OUT | automation arms race outside spoofer core | — |
| Deploy | IN (Pg_Razor) | OUT | game gym action, no spoofer state | — |
| PPD mod menu | IN (Pg_Razor) | OUT | repack/mod-menu surface, unavailable to stock Tier B | — |

The IN set is now exactly the ten rows in `UI_SPEC.md` §1. No LATER row has a screen. Tier C rows (character tuning, GPX import, auto battle, incubator, bag auto-clean) remain out of this product; `RoutePlayer` covers route playback only, not GPX authoring.
