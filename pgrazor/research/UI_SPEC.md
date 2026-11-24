# UI Specification — Tier B product (Phase U)

Date: 2026-11-24. Scope: the IN rows of `pgrazor/research/TIER_DECISION.md` §4 for the three Tier B reference apps (Pg_Razor, PG Delta, Rasiel), productised as the PGRazor Tier B surface (stock signed APK + Zygisk). LATER and OUT rows get no screen. Evidence: `REFERENCE_INDEX.md` (OCR corpus, `[ocr]` ≈90% fidelity, `REFERENCE_INDEX.md:91`), `TIER_DECISION.md`, `ARCHITECTURE.md`, `DETECTION_SPEC.md`, `JOURNAL.md`. Screenshot paths are relative to `pgrazor/research/`.

The product is Tier B. The tier table also contains Tier A (Hush) and Tier C (PG_Sharp) IN rows; those are **not** this product's scope. Rows that cannot name a `SpooferState` field were demoted in `TIER_DECISION.md` §7 and journaled.

## 1. Scope gate — IN rows and dispositions

| # | IN row (source) | Source ref | Home in this spec |
|---|---|---|---|
| 1 | Joystick movement + speed dial | Pg_Razor `TIER_DECISION.md:24`; Rasiel `:27`; PG Delta `:23`; `REFERENCE_INDEX.md:34,62` | Overlay joystick (S0), Speed control (S8) |
| 2 | Double-tap + coordinate teleport | Pg_Razor `TIER_DECISION.md:24`; Rasiel `:27`; PG Delta `:23`; `REFERENCE_INDEX.md:34,38,63` | Map (S2), Teleport (S3) |
| 3 | World map / spoofed position | Pg_Razor `TIER_DECISION.md:24`; `REFERENCE_INDEX.md:36` | Map (S2) |
| 4 | Radar + favorites/hotspots | Pg_Razor `:24`; Rasiel `:27`; PG Delta `:23`; `REFERENCE_INDEX.md:37,64,65` | Radar (S4) |
| 5 | Cooldown timer + history | Pg_Razor `:24`; Rasiel `:27`; PG Delta `:23`; `REFERENCE_INDEX.md:37,69` | HUD (S0), Cooldown (S5) |
| 6 | Autowalk / routes | Rasiel `:27`; PG Delta `:23`; `REFERENCE_INDEX.md:66` | Automation (S6) + Route detail |
| 7 | Auto spin | Rasiel `:27`; PG Delta `:23`; `REFERENCE_INDEX.md:71` | Automation (S6) |
| 8 | Auto catch | PG Delta `:23`; `REFERENCE_INDEX.md:26` | Automation (S6) |
| 9 | Auto transfer + bag limits | Rasiel `:27`; `REFERENCE_INDEX.md:71` | Automation (S6) |
| 10 | Feeds | Rasiel `:27`; `REFERENCE_INDEX.md:67` | Feeds (S7) |

Demoted, not specced, in `TIER_DECISION.md` §7:

| Row | Was | Now | Why |
|---|---|---|---|
| PPD mod menu | Pg_Razor IN (`TIER_DECISION.md:24`) | OUT | Repack/mod-menu surface; a stock Tier B product cannot host it and it owns no spoof state (`REFERENCE_INDEX.md:40`). |
| Deploy | Pg_Razor IN (`:24`) | OUT | A gym-game action, not a spoofer verb; no state field, no screen (`REFERENCE_INDEX.md:38`). |
| Field research minigames | Rasiel IN (`:27`) | OUT | Automation arms race outside the spoofer core; no `SpooferState` field (`REFERENCE_INDEX.md:70`). |
| Storage IV badges | PG Delta IN (`:23`) | LATER | Requires injecting the game's storage UI; not the stock Tier B surface (`REFERENCE_INDEX.md:26,50`). |
| Shundo | Rasiel IN (`:27`) | LATER | Experimental scanner chain; same information already available via Radar filters (`REFERENCE_INDEX.md:68`). |
| Telemetry, tier-model support | LATER rows | LATER | No screen; privacy review first. |

No screen below exists for a LATER/OUT row.

## 2. Navigation model

**Shape.** One foreground activity (`ControlActivity`, Compose) plus a `WindowManager` overlay service. The overlay is the product; the activity is the expanded workspace. This mirrors Rasiel's shortcut bar (persistent, always reachable: `rasiel/WhatsApp Image 2026-11-23 at 7.54.42 PM (2).jpeg`) and PG Delta's grouped hub (`pg_delta/WhatsApp Image 2026-11-23 at 7.56.06 PM.jpeg`), not a single long settings page.

**Top-level destinations (5):** Map, Teleport, Radar, Automation, Settings. Feeds and Cooldown are depth-2 detail screens. Routes is a detail of Automation.

**Depth cap: 2.** Overlay bubble → Quick Menu (depth 1) → destination/detail (depth 2). No third level; a deeper flow opens the foreground activity at that destination instead.

**Entry points.**
- Bubble tap → Quick Menu overlay.
- Quick Menu row → compact overlay destination when the screen is control-only (Teleport, Radar, Cooldown, Feeds, Automation).
- “Expand” affordance (top-right) → `ControlActivity` at the same destination for text entry, long lists, route editing, settings.
- Long-press HUD cooldown chip → Cooldown detail directly (one gesture, one screen).
- Notification action → open `ControlActivity` on Automation (foreground only; no background activity start from the overlay).

**Back behaviour.**
- Detail → parent section (depth 2 → 1).
- Section → Quick Menu (1 → 0).
- Quick Menu → dismiss overlay, game regains focus; never exits the app.
- `ControlActivity` back follows the same stack; at root it moves the task to background, not `finish()` (the overlay must survive).

**Overlay vs foreground.**
- Overlay owns: bubble, joystick, HUD, Quick Menu, Teleport, Radar list, Cooldown, Automation toggles, Feeds.
- Foreground owns: coordinate text entry, route editor, settings, export/import, integrity detail, anything needing the IME.
- The activity never draws the joystick; the overlay never draws a keyboard.

**Single-bubble gestures (one model, one handle).**
| Gesture | Action | Bound |
|---|---|---|
| Tap (≤250 ms, ≤6 dp movement) | Toggle Quick Menu | 56 dp handle |
| Long-press (600 ms) | Panic: stop route, release joystick, pause automation; spoof stays on | 56 dp handle |
| Drag | Reposition bubble; snap to nearest edge; persist `overlay.bubbleX/Y` | 56 dp handle |
| Double-tap (≤300 ms) | Collapse/expand HUD (not teleport) | 56 dp handle |
| Radial | **Not used** | — |

Departure: Rasiel exposes a reorderable shortcut bar (`rasiel/…7.54.42 PM (2).jpeg`, “Shortcut bar / Drag to reorder”); a radial or reorderable bar adds a second drag grammar on top of the game's camera pan. We keep one draggable handle and a fixed row set.

**Gesture that must never collide with the game.** The game owns single-finger map pan, pinch, catch swipe, and its own tap/double-tap on the map. Therefore: (a) bubble gestures are confined to the 56 dp handle; (b) overlay map interaction is opt-in via the HUD “map” toggle, otherwise touches pass through; (c) no two-finger overlay gesture, no edge-swipe gesture, no long-press on the game surface. The game's own map tap/double-tap contract is documented in Pg_Razor (`Pg_razor/WhatsApp Image 2026-11-23 at 7.58.12 PM.jpeg`: “Game map tap: Walk / double tap teleport”).

## 3. Overlay translucency, occlusion, placement

**Alpha model.**
| Surface | Idle | Engaged | Encounter auto-dim |
|---|---:|---:|---:|
| Panel scrim | 0.72 | 0.80 | 0.25 |
| Panel card | 0.94 | 0.96 | 0.40 |
| Joystick base | 0.55 | 0.75 | 0.30 |
| HUD chip | 0.85 | 0.90 | 0.55 |
| Bubble | 0.65 | 0.85 | 0.35 |

Auto-dim triggers on `encounterActive` (game encounter state observed by `ScanLoop`) within 150 ms; restores on exit within 250 ms. The cooldown chip never drops below 0.55 alpha and never hides: it is the one readout that must survive every state.

**Occlusion.** No panel may cover the catch-ring centre (central 60% circle) while `encounterActive`. Quick Menu max height 70% portrait; Radar/Feeds max 60%; Settings is foreground-only. Panels anchor away from the catch ring: left or right edge based on `overlay.bubbleX`.

**Placement.**
- Portrait: bubble default right edge, 32% from top; joystick bottom-left, 24 dp above navigation bar; HUD top-left under status bar.
- Landscape: bubble left edge, 50% height; joystick bottom-left; HUD top-left; panels become a 42%-width right sheet.
- Safe area: respect cutout/status/nav insets; never place a control within 16 dp of a system gesture edge.
- Thumb zone: primary actions in the lower 40% portrait; destructive (panic) long-press only, never a tap target.

## 4. Screen inventory

Every screen names fields of `SpooferState` (§C). No field exists only for decoration; if a screen observes nothing, it is cut.

### S0 — Overlay HUD (always on, not a destination)

- **Purpose:** prove spoof is on, show the cooldown that throttles teleport, expose the two highest-frequency toggles.
- **Entries:** service start; returns from any screen.
- **Exits:** none; bubble opens Quick Menu.
- **Controls (max 6):** state dot, cooldown chip, speed readout, catch toggle, spin toggle, panic (long-press on state dot).
- **States:** `active=false` → grey dot + “Spoof off”; `cooldownUntilMs>now` → lock icon + `mm:ss`; `integrity.degraded` → amber banner one line; `scan.scanning` → subtle pulse.
- **Empty/loading/error:** “Location waiting” until first fix; “Cooldown unknown” when no history; “Integrity degraded — see Settings” on `IntegrityGuard` refuse.
- **Observes:** `active`, `mode`, `position`, `speedKmh`, `cooldownUntilMs`, `automation.autoCatch`, `automation.autoSpin`, `integrity.degraded`.
- **Mutates:** `automation.autoCatch`, `automation.autoSpin`, `active` (panic does not toggle spoof; it stops motion only).

### S1 — Quick Menu

- **Purpose:** one screen that reaches every IN feature.
- **Entries:** bubble tap; HUD state dot tap.
- **Exits:** row → destination; back/outside tap → dismiss.
- **Controls (max 8, no scroll):** Map, Teleport, Radar, Automation, Feeds, Cooldown, Settings, Expand. Two columns × four rows, icon + label + status chip.
- **States:** row disabled when `integrity.posture=REFUSE` (Automation, Teleport); status chips show `route.playing`, `scan.scanning`, `cooldown` remaining.
- **Empty/loading/error:** if state not loaded, rows render disabled with “starting…”, never a spinner over the game.
- **Observes:** `active`, `cooldownUntilMs`, `route.playing`, `scan.scanning`, `integrity.posture`.
- **Mutates:** none (navigation only).

### S2 — Map

- **Purpose:** spatial home: current spoofed position, radar pin field, teleport target.
- **Entries:** Quick Menu → Map; Radar row tap; notification “open map”.
- **Exits:** back → Quick Menu; “Teleport here” → S3 prefilled.
- **Controls (max 6):** map canvas, blue dot, red pin, favourites toggle, radar filter chip, locate/centre.
- **States:** `position=null` → “Waiting for a fix”; `scan.results` empty → “No spawns within 200 m”; offline tiles → grey grid + “map offline”; cooldown active → red pin disabled with countdown.
- **Observes:** `position`, `bearing`, `scan.results`, `scan.filters`, `route.points`, `cooldownUntilMs`, `overlay.alpha`.
- **Mutates:** `position`/`bearing` via walk or teleport request; `scan.filters`; `route` selection.

### S3 — Teleport

- **Purpose:** the only screen that commits a teleport.
- **Entries:** Quick Menu → Teleport; Map → “Teleport here”; long-press map pin.
- **Exits:** back → Quick Menu; Confirm → Map with new position.
- **Controls (max 7):** latitude field, longitude field, paste, recent-5 list, distance/cooldown estimate, Confirm, Cancel.
- **States:** invalid coords → inline error, Confirm disabled; `cooldownUntilMs>now` → “Locked 04:12” + estimate; gate refuse → reason (“distance 1.2 km needs 2:30”); success → brief “Teleported 1.2 km”.
- **Observes:** `position`, `cooldownUntilMs`, `cooldownHistory`, `settings.units`.
- **Mutates:** `position` (only through `CooldownGate.tryAcquire(Teleport)`), `cooldownUntilMs`, `cooldownHistory`.

### S4 — Radar

- **Purpose:** scan results and filters; favourites/hotspots are saved filters, not a second scanner.
- **Entries:** Quick Menu → Radar; HUD radar pulse; Map filter chip.
- **Exits:** row → Map at pin; back → Quick Menu.
- **Controls (max 9):** search field, distance chip, IV chip, shiny chip, favourites chip, refresh, 5 result rows (virtualised).
- **States:** scanning → skeleton rows ≤2 s; empty → “No spawns in 200 m”; throttled → “Scan throttled, next in 00:30”; stale → “Last scan 4 min ago”.
- **Observes:** `scan.scanning`, `scan.results`, `scan.filters`, `scan.lastScanAt`, `scan.radiusM`, `position`.
- **Mutates:** `scan.filters`, `scan.radiusM`, `scan.scanning` (refresh).

### S5 — Cooldown

- **Purpose:** the authoritative readout of the gate, plus recall history.
- **Entries:** Quick Menu → Cooldown; long-press HUD chip.
- **Exits:** back → Quick Menu.
- **Controls (max 6):** remaining timer, “add action”, last-5 history rows, clear history, estimate label.
- **States:** no history → “No actions recorded”; active → countdown + bar; expired → “Ready”; unknown → “Estimate only — server decides”.
- **Observes:** `cooldownUntilMs`, `cooldownHistory`, `position`.
- **Mutates:** `cooldownHistory` (add/clear manual action); never shortens `cooldownUntilMs`.

### S6 — Automation

- **Purpose:** the only place automation is armed; route playback and catch/spin/transfer live here.
- **Entries:** Quick Menu → Automation; notification action.
- **Exits:** Route detail → depth 2; back → Quick Menu.
- **Controls (max 8):** auto catch, auto spin, auto transfer, bag-limit summary, route play/pause, route list (3 rows), route detail, integrity note.
- **States:** `integrity.posture=REFUSE` → all toggles disabled with reason; no route → “No route loaded”; route invalid → row error; dry-run only → “Preview only” chip.
- **Observes:** `automation.autoCatch`, `automation.autoSpin`, `automation.autoTransfer`, `automation.bagLimits`, `route.routeId`, `route.playing`, `route.index`, `integrity.posture`.
- **Mutates:** the four automation fields; `route.playing` via `RoutePlayer`.

### S6-D — Route detail

- **Purpose:** load, inspect, and play a route.
- **Entries:** Automation → route row.
- **Exits:** back → Automation.
- **Controls (max 6):** route name, point count, length, loop toggle, play/pause, delete.
- **States:** empty → “Import a route first” (import is foreground-only); invalid → “Route needs 2+ points”; playing → progress `12/40`.
- **Observes:** `route.routeId`, `route.points`, `route.index`, `route.playing`, `route.loop`, `position`.
- **Mutates:** `route.playing`, `route.loop`, `route.index` (player-owned).

### S7 — Feeds

- **Purpose:** read-only event feed (sightings, catches, transfers). No control verbs.
- **Entries:** Quick Menu → Feeds.
- **Exits:** row → Map when it has a location; back → Quick Menu.
- **Controls (max 7):** filter chips (all/sighting/catch/transfer), 6 rows, clear.
- **States:** empty → “No events yet”; offline → “Feed paused”; license-gated source → “Source unavailable”.
- **Observes:** `feeds.items`, `feeds.filter`, `feeds.lastUpdatedAt`.
- **Mutates:** `feeds.filter`, `feeds.items` (clear is local-only).

### S8 — Settings (foreground only)

- **Purpose:** everything that changes physics, overlay, or integrity posture.
- **Entries:** Quick Menu → Settings (expands activity); HUD integrity banner.
- **Exits:** back → Quick Menu destination in activity.
- **Controls (max 8):** provider name (read-only, from callback), speed cap, jitter %, overlay alpha, units, integrity posture + last check, export, import.
- **States:** provider unavailable → “Using original provider”; integrity `REFUSE` → red row; export empty → disabled; import invalid → inline error.
- **Observes:** `providerName`, `settings.speedCapKmh`, `settings.jitterPct`, `overlay.alpha`, `settings.units`, `integrity.verdict`, `integrity.posture`, `integrity.lastCheckedAt`.
- **Mutates:** `settings.*`, `overlay.alpha`; integrity posture is read-only (guard-owned).

## 5. One-tap actions and the cooldown HUD

Always visible, in this order: state dot → cooldown chip → speed → catch toggle → spin toggle. That is five tap targets plus the bubble; the sixth HUD slot is the integrity banner, which is not a control.

One-tap set:
1. **Catch toggle** — arms/disarms `automation.autoCatch`; one tap, no confirm; state persists.
2. **Spin toggle** — same for `autoSpin`.
3. **Cooldown chip** — opens Cooldown detail.
4. **State dot** — opens Quick Menu; long-press = panic stop.
5. **Speed readout** — opens Settings (foreground) at speed cap.
6. **Bubble** — Quick Menu.

Teleport-throttled state: the chip shows a lock glyph, `mm:ss`, and the gate's reason on tap; Teleport Confirm is disabled and the Map red pin is inert. The HUD never hides the countdown, including during encounter auto-dim (alpha floor 0.55). This is the screen that prevents the cooldown-history kill look (`DETECTION_SPEC.md:29`).

## 6. Density budget and time targets

| Screen | Max controls visible without scrolling | Max list rows | Notes |
|---|---:|---:|---|
| HUD | 6 | 0 | always on |
| Quick Menu | 8 | 0 | 2×4 grid |
| Map | 6 | 0 | canvas not a list |
| Teleport | 7 | 5 | recent history |
| Radar | 9 | 5 | chips + rows |
| Cooldown | 6 | 5 | timer + history |
| Automation | 8 | 3 | route rows |
| Route detail | 6 | 0 | one route |
| Feeds | 7 | 6 | read-only |
| Settings | 8 | 0 | foreground only |

Targets (cold overlay open, 10 trials, median; **UNVERIFIED — no device**):
- **Time-to-teleport ≤ 3.0 s**: bubble tap → Teleport → paste coords → Confirm. Current reference flows take four screens or a keyboard (PG_Sharp `PG_Sharp/WhatsApp Image 2026-11-23 at 7.50.53 PM (1).jpeg`: “Teleport / Coordinates / Distance / Cooldown / CANCEL / OK”), so 3.0 s is already tight; if it misses, prefill from clipboard on open before adding controls.
- **Time-to-toggle-catch ≤ 1.5 s**: bubble tap → catch toggle. One tap from the HUD is the fallback and is the design baseline.
- **Density floor:** never more than 9 visible controls on a 720×1600 overlay; Hush's restraint is 3 controls total (`pgrazor/input/HushPogo.apk!/classes.dex`, `HushJoystick` strings: “Joystick”, “Floating joystick”, “Location spoofing”), so 9 is the absolute ceiling, not the target.

## 7. Reference borrowings and departures

| Pattern | Borrowed from | Citation | Departure / why |
|---|---|---|---|
| Persistent shortcut surface with destinations | Rasiel | `rasiel/WhatsApp Image 2026-11-23 at 7.54.42 PM (2).jpeg` (“Shortcut bar / Layout / Icons only / Drag to reorder / Teleport / Map / Speed / Route / Favorites / Joystick”) | Fixed 8-row grid, no reorder; reorder adds a second drag grammar over the game. |
| Session header + explicit spoof state | Rasiel | `rasiel/WhatsApp Image 2026-11-23 at 7.54.41 PM (1).jpeg` (“SESSION / LOCATION / GPS Spoof / Your position is set by the mod / Tap to Walk / Double tap to teleport”) | State is a dot + one line, not a header block; the overlay has no room. |
| Grouped feature hub | PG Delta | `pg_delta/WhatsApp Image 2026-11-23 at 7.56.06 PM.jpeg` (“Map / Speed / Spoof Location / Autowalk (POI) / Nearby Radar / Auto Catch / Auto Spin / Teleport / Settings”) | Five top-level destinations, not nine; Mapping/Speed/Teleport merge into Map/Teleport/Settings. |
| Movement group with safety block | PG Delta | `pg_delta/WhatsApp Image 2026-11-23 at 7.56.07 PM (2).jpeg` (“MOVEMENT / Walk Speed / Teleport / Spoof Location / Hardware GPS (unspoofed) / Tap to Walk / Floating Joystick / Auto Walk / SAFETY & COOLDOWN / Cooldown Timer”) | Safety becomes the always-on HUD chip, not a settings section. |
| Compact settings grouping | PG_Sharp | `PG_Sharp/WhatsApp Image 2026-11-23 at 7.50.53 PM (2).jpeg` (“Location & movement / Spoofing Location / Speed 9.3 / Joystick / Cooldown Timer / Encounters & catching”) | Settings stays foreground-only; the overlay never shows this density. |
| Cooldown history as a first-class page | Pg_Razor | `Pg_razor/WhatsApp Image 2026-11-23 at 7.58.15 PM.jpeg` (“Cooldown history / Estimated from recorded actions and current location / Teleporting and walking do not reset it / Use Add action…”) | Same page, but the gate is authoritative and the timer is always in the HUD. |
| Quick-menu row order | Pg_Razor | `Pg_razor/WhatsApp Image 2026-11-23 at 7.58.04 PM (1).jpeg` (Map, Teleport, Feeds, Favorites, Hotspots, Teleport, Switch account, Events, Automation, Research, Hide overlay, Settings) | Our order is Map, Teleport, Radar, Automation, Feeds, Cooldown, Settings, Expand; favourites/hotspots are Radar filters, not rows. |
| Restraint / minimum chrome | Hush | No screenshot corpus (`REFERENCE_INDEX.md:92`); `pgrazor/input/HushPogo.apk!/classes.dex`, `HushJoystick` strings (“Joystick”, “Floating joystick”, “Location spoofing”) | Hush has 3 controls and no panels. We keep the HUD at 5 controls but cannot copy a layout we cannot see; density floor is bounded by the HUD, not a Hush screen. |

## 8. Exit check

| IN row | Screen(s) | State fields named | Specced? |
|---|---|---|---|
| Joystick + speed | S0, S8 | `joystick.*`, `speedKmh`, `settings.speedCapKmh` | Yes |
| Double-tap / coordinate teleport | S2, S3 | `position`, `cooldownUntilMs`, `cooldownHistory` | Yes |
| World map | S2 | `position`, `bearing`, `scan.results` | Yes |
| Radar / favourites / hotspots | S4, S2 | `scan.*` | Yes |
| Cooldown timer/history | S0, S5 | `cooldownUntilMs`, `cooldownHistory` | Yes |
| Autowalk / routes | S6, S6-D | `route.*` | Yes |
| Auto spin | S0, S6 | `automation.autoSpin` | Yes |
| Auto catch | S0, S6 | `automation.autoCatch` | Yes |
| Auto transfer / bag limits | S6 | `automation.autoTransfer`, `automation.bagLimits` | Yes |
| Feeds | S7 | `feeds.*` | Yes |

LATER/OUT rows with screens: none. Screens with no state: none.

**Open UI risks:** no device, so alpha, occlusion, gesture collision, density and both time targets are design values, not measurements (`UNVERIFIED`). Hush has no screenshot corpus, so its restraint is cited from APK strings, not a layout.
