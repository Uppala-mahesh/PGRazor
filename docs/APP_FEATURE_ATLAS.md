> Describes pgrazor-src (frame 23). Clean upstream base is pgrazor-main (frame 23, 145 files).

# App feature atlas â€” PokÃ©mon GO clients, 0.435.2 era

Four clients, one game. This atlas records **what each app actually offers**, how the
feature appears to work, and what it costs the user in risk or attention. It is built from
the shipped UI and binaries, not from marketing pages.

- **PGS Delta** â€” 177.1 MB, 49 screenshots, `libpgspayload.so` (10.0 MB) + 35 `com.pgs.*`
  Java classes.
- **PGSharp** â€” 201.5 MB, 16 screenshots, single 37.1 MB `libmain.so`, no mod Java classes.
- **Rasiel** â€” 190.8 MB, 62 screenshots, no custom `.so`, bootstrapper/DEX-injection design.
- **PGRazor** â€” 175.0 MB, 34 screenshots, `classes4.dex` (1.1 MB) + 2.9 MB
  `libpgrazor-core.so` + ART hook library. Our own v0.3.2.

All four repackage `com.nianticlabs.pokemongo`, version 0.435.2, versionCode 2026110702,
with different signers. The stock game's own systems are documented in
[`GAME_SYSTEMS.md`](GAME_SYSTEMS.md); this document assumes that vocabulary.

**Evidence tags.** `S` screenshot, `D` dex/Java, `N` native strings, `A` assets/i18n,
`?` opaque (observed but mechanism not provable from the artifact), `-` absent.

**Automation levels.** `manual` (user acts), `assist` (app prepares or automates one step),
`auto` (app runs the loop while the game is foreground), `background` (runs with the game
minimised/screen off, or across app restarts).

**Caveat.** This is static analysis. No app was executed, no account was used, no endpoint
was contacted. A feature listed here is a feature the shipped artifact advertises or
implements; it is not a claim that it works on today's server.

**Method.** 185 screenshots (720Ã—1600 JPEG) were OCR'd and read per app. Each APK's DEX,
native payload, and string table were extracted; Delta's payload and the game's own i18n
table were read for mechanism and vocabulary. Counts below come from this document's
tables, not from marketing. A table row may bundle a family of sub-toggles; the row count
is therefore a lower bound on the number of switches, and an upper bound on the number of
concepts a user must learn.

---

## PGS Delta

Delta is the most complete product in the set and the most explicit about its machinery.
The UI is a six-tab settings console (Move / IV / Catch / Items / Battle / System), a star
quick-menu of 41 shortcuts, and a live HUD pill showing coordinates, speed, and cooldown
over the game, with a floating joystick and a mascot. The power comes from a native payload
that hooks game methods and a Java layer that draws the console and manages accounts.

### Identity and build

| Fact | Value | Evidence |
|---|---|---|
| Artifact | `pgs-delta-1.0.0.apk`, 177.1 MB | A |
| Native payload | `lib/arm64-v8a/libpgspayload.so`, 10.0 MB | A |
| Java layer | 35 `com.pgs.*` classes: 3 `com.pgs.sig`, 13 `com.pgs.gauth`/security, 19 `com.pgs.mapui` | D |
| Hook model | il2cpp method hooks; native strings name `EncounterState.SetupEncounter`, `NianticLocationManager.onStart`, `ItemBag`, `QuestService`, `BuddyStatsService`, `RaidMega`, `MapExploreState`; four hook slots | N |
| Licence | Shift free; Evolve S$10/month (1 device); Prime S$20/month (3 devices); 7-day trial, once per phone+account | S |
| Free tier | Teleport, cooldown, throw assist; the automation surface is paid | S |

### Defaults and safety posture

The captured build is conservative on irreversible actions and permissive on assistance. This
is the bar PGRazor has to meet or beat.

| Area | Ships armed | Ships off |
|---|---|---|
| Movement | Spoofing, hardware-GPS mode, tap-to-walk, floating joystick | Autowalk, route playback, idle circle |
| Throwing | Catch Assist at Excellent +3, throw assist, curveball, guaranteed hit, quick catch | Target freeze, catch preview, AR+ bonus |
| Auto catch | â€” | Master toggle off; selection "Optimal (Catch Rate)", target 50%, "Ultra for shiny/rare" on, Safari Balls limited to "Mighty hundos (+ shiny)" |
| Transfer | 13 keep classes on; pace 100 ms; footer "Favourites, eggs and gym defenders are always safe" | Bulk dialog defaults to Apply to Selected, Include Protected **Off** |
| Items | â€” | Auto Discard master off and all 14 item steppers off; presets Raid Prep / Catch Prep / Clear All |
| Eggs / gifts / buddy | Auto open and send gifts on (max 20/day); buddy feed/play/photo/gift/slot on | Gift Assistant master off, auto incubator off, auto interact buddy off; Fast Gifting reads "Unavailable" (paid) |
| Battles | Rocket smart charge and smart shield on, two of its controls | Auto Battle, Auto GBL Tank (cap 25), Auto Gym Attack (limits "1 or fewer / 3 battles / 1 min"), Power Spot Farm off |
| Quests | â€” | All 12 controls off, including claim, branch, breakthrough, GO Pass, stamp rally, rate route |
| Accounts | One Google account; switching signs out the live one, incoming account spawns at the current location, each keeps its own cooldown (warning shown in amber) | â€” |
| Telemetry | Webhook catch + scenario toggles on | Catch URL and Summary URL unset, device label unset, queue 0 |
| Shell | Dark theme, mascot animation Full | Hide overlay, larger text, hide trainer name off |

Two readings matter. First, Delta's defaults admit that throwing help is not the dangerous
part; transfer, discard, and account switching are, and those are off or guarded. Second, a
webhook that is "on" with no destination is a dead control: the UI reports intent, not
capability. PGRazor should not copy that.

### Movement and map

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| HUD pill | Persistent top-of-screen readout: coordinates, speed, cooldown state ("Ready"), and a star that opens the 41-entry shortcut menu; the same star is the only way to summon the menu | S | manual |
| Speed spoof | Walk 5.0, Jog 16.2, Run 33.5 km/h, plus custom; writes a synthetic speed into the location pipeline | S N | auto |
| Teleport | Latitude/longitude fields with validation, PASTE / CLEAR / LAST LOC, favourite; commits a position jump | S N | assist |
| Cooldown timer | Estimates wait from distance and last catch/spin; can block teleport or lock throws until it expires | S N | assist |
| Hotspots | 15+ curated locations with distance, local time, UTC offset; one-tap travel | S | assist |
| Autowalk | Master toggle; walks a route or wanders, optionally using free/bought incense, Lucky Egg, Star Piece | S | auto |
| Route builder | Build a path from map points; choose POI types (PokÃ©Stops, Power Stops, Gyms), dwell time, max POI distance | S | auto |
| GPX playback | Follow a GPX track at the configured speed | S | auto |
| Idle walking circle | Small loop around the current point to trigger distance/spawns while stationary | S | auto |
| Tap to walk | Tap the game map to walk; double-tap to teleport (configurable) | S | assist |
| Floating joystick | On-screen stick for manual movement, draggable | S | manual |
| Hardware GPS mode | Leaves the real GPS unsuppressed and only offsets the game position; for users who want the phone's location to remain truthful to other apps | S N | assist |
| Spawn booster | Pins a temporary spawn cluster 80 m away | S | assist |
| Map boxes | Loot boxes placed on the map; Delta reads them but does not automate opening | S | manual |

### Discovery and feeds

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Nearby Radar | Scans around the player; distance, list/grid view, refresh; filter by species, IV, level, shiny, hundo, Ditto, legendary, background, XXS/XXL, VGC meta | S | auto |
| Shiny scanner | Flags shiny candidates from the radar and highlights them | S | assist |
| Spawn alerts | Push/in-app alert when a filtered spawn appears; thresholds for distance and IV | S | assist |
| Auto shiny hunt | Travels to shiny candidates, encounters, checks, flees non-shiny; modes any / hundo+ / nundoâˆ’ | S | auto |
| Flee non-shiny | After the encounter opens, runs if it is not shiny | S | auto |
| More spawn alerts | Additional alert slots for rare species | S | assist |

### Catching

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Catch assist | Throw assist, curveball, guaranteed hit, target freeze; native strings show throw physics being forced | S N | assist |
| Quick catch | Skips the catch summary animation via GUI offsets (`ENC_SUMMARY_GUI_OFF`), leaving the encounter | S N | auto |
| Catch preview | Shows species/IV/shiny before committing the throw | S | assist |
| Auto encounter | Opens nearby spawns automatically | S | auto |
| Auto catch master | Runs encounter â†’ ball â†’ berry â†’ throw â†’ summary for filtered species; per-species allowlist | S | auto |
| Ball strategy | Chooses the cheapest ball that reaches a target catch rate, or "optimal"; can use Safari Balls | S | auto |
| Bag stock display | Live ball/berry counts so the strategy can adapt | S | assist |
| Virtual GO Plus | Emulates the physical auto-catcher at a configurable cadence; the build gates it behind Evolve or Prime ("needs Evolve or Prime - Settings â€º Licence") | S | background |
| Auto berry | Seven scenario rules (wild, high CP, flee risk, buddy, raid, etc.) with per-category berry choice (Pinap, Golden Razz, Razz, Silver Pinap) | S | auto |
| AR+ bonus | Enables the AR+ catch bonus without AR | S | assist |
| Excellent ring | Aims for the Excellent circle | S | assist |

### Collection and transfer

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Auto transfer | Transfers new catches under a 13-class keep set (hundo, shiny, legendary always; nundo, IV 90%+, lucky, shadow/purified, background, XXS/XXL, level 30+, top PvP IVs, costume, Dynamax/Gigantamax selectable); favourites, eggs, and gym defenders are always safe | S | auto |
| Keep rules | Hundo, shiny, legendary/mythic, nundo, lucky, shadow/purified, background, XXS/XXL, level 30+, top PvP IVs, costume, Dynamax/Gigantamax, keep best of species, keep hatched, never-transfer species | S | auto |
| Transfer pace | 100 ms fast mode, or slower to look human | S | auto |
| Full-inventory cleanup | Runs the same rules over the whole storage, not just new catches | S | auto |
| Rename/tag kept | Renames or tags protected PokÃ©mon so the user can find them later | S | auto |
| Extended multi-transfer | Multi-select transfer with the rule engine applied per row | S | assist |
| Bulk actions | Evolve, purify, favourite, unfavourite, Mega X/Y, remove Frustration in bulk | S | auto |
| Evolve before transfer | Evolves eligible catches before sending them away, to bank candy/XP | S | auto |
| IV display | Shows IVs in encounter, stats, and storage; card layout editor (drag order, name/IV/CP/level/hundo colour/pills) | S | assist |
| Storage badges | IV/shiny/hundo badges on the storage grid | S | assist |
| Legacy moves | Flags legacy movesets before transfer | S | assist |
| Showcase points | Shows showcase scores during catch/transfer decisions | S | assist |

### Items, eggs, buddies, friends

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Auto discard | Per-item keep limits with 14 steppers and Raid Prep / Catch Prep presets; hands the keep table to a native `ItemBag` hook; **master off by default** | S N | auto |
| Auto incubator | Uses paid incubators for 10 km+ eggs, shortest-first; telemetry on hatches | S | auto |
| Auto spin | Spins PokÃ©Stops and gym discs within 80 m | S | auto |
| Auto buddy interact | Feed, play, snapshot, open gifts, battle with buddy in slot 3 | S | auto |
| Buddy swap by tag | Swaps the buddy when the in-game "buddy" tag reaches a heart threshold; feed priority and hunger/EP/history telemetry | S | auto |
| Remove buddy | Clears the buddy slot (used for Zorua farming) | S | assist |
| Auto gifts | Open and send gifts, skip animations, respect max sends/day, gift in raid lobbies, auto-accept invites | S | auto |
| Add friends | Add by friend code; auto-add co-raiders; friendship progress | S | assist |
| Mass friend removal | Remove inactive or below-level friends, keep lucky friends | S | auto |

### Battles

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Auto battle | Fast/charged attacks, charge assist, shields, swaps, continue, dodge | S N | auto |
| GBL tank | Plays GO Battle League sets to a chosen match cap; can intentionally lose | S | auto |
| Auto raid | Tier/boss filters, max raids, minimum players, lobby wait, travel mode, stop-after-shiny, free vs premium pass, never remote, Razz/Golden Razz, Excellent curve always-hit | S | auto |
| Auto gym attack | Finds gyms, battles, deploys in an open slot, picks attacker, weak-gym filter, max defenders, give-up count, cooldown wait | S | auto |
| Auto gym feed | Feeds defenders Golden/Nanab then Razz, motivation threshold, view defenders; control file `pgs_gymfeed.txt` | S N | auto |
| Team GO Rocket | Auto grunt, rematch instead of catching, heal below a threshold, restock medicine, smart charge hold/fire, smart shield | S | auto |
| Post-battle heal | Heals/revives after battles, configurable item priority | S | auto |
| Quick heal all | One-shot heal/revive from the shortcut menu, without opening the item bag | S | manual |
| PvP meta sheet | Pre-battle top threats, team ranks, recommended moves, HOLE/WATCH/SOLID labels | S | assist |
| Mega for raids | Mega-evolves the right counter before a raid | S | auto |
| Power Spot farm | Finds Power Spots, starts Max Battles, leaves weak lobbies, hops hotspots, collects MP, claims walking MP, loots, heals | S | auto |
| Max Battle chain | Chains Max Battles until particles run out; stations the lowest-CP attacker | S | auto |

### Research, routes, accounts, system

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Auto claim research | Claims completed field/special/timed tasks; auto-picks branches; claims breakthroughs and GO Pass rewards | S | auto |
| Task filter/delete | Deletes unwanted tasks to reroll; stacks shiny/hundo reward encounters | S | auto |
| Stamp rally | Runs a route (nearby or GPX) to complete the rally at 38 m resolution | S | auto |
| Rate route | Gives a 5-star rating after completion | S | auto |
| Multi-account | Enrol Google/PTC accounts, switch in-process, incoming account spawns at the current location, per-account cooldown, friend codes, auto-accept own accounts | S N | auto |
| Settings backup/restore | Plain-text export/import; accounts, favourites, and routes excluded; automations stay off after load | S | assist |
| Activity log | Per-action log of catches, spins, transfers, battles | S | assist |
| Webhooks | Discord catch cards and scenario summaries, queued offline, test card, device label; helper script drains the queue over adb | S N | background |
| Diagnostics | Encrypted `.pgsdiag` report, redacted/rounded; desktop supervisor recovers location errors (max 2 attempts) | S N | assist |
| Overlay themes | Dark, Light, Midnight Teal; mascot animation Full/Calm/Off; larger text 25% | S | manual |
| Custom shortcuts | Choose which entries appear; can hide, not disable | S | manual |
| Game tweaks | Skip XP/medal/Willow/hatch/evolve/purify/Rocket screens, faster menus, picker starts at max, force biomes, FPS cap 30, 3D quality, screen off/black, performance mode, resolution cap 75â€“85% | S N | manual |
| Hide identity | Hide trainer name; pseudonym mask | S | manual |
| Screen-off mode | Keeps the automation alive with the display off | S N | background |
| Triple-tap restore | Restores the overlay after hiding it | S | manual |

### Read on Delta

Delta's advantage is **coverage with telemetry**: almost every action has a rule editor, a
status chip, and a log line. Its weakness is the same surface: 159-ish capabilities across
five tabs, dense per-item keep tables, and destructive actions (transfer, discard, account
switch) that sit one tap from configuration. Cooldown is presented as a number even though
it is an estimate. The native hook layer is powerful but brittle: each game update can
move a method and silently disable a feature.

---

## PGSharp

PGSharp is the oldest and most conservative of the three mods in this set. The UI is a
floating launcher over the map with five tabs (Map / PokÃ©mon / Feeds / Raid / Quest) and a
separate settings tree. It exposes fewer knobs than Delta and explains less.

### Identity and build

| Fact | Value | Evidence |
|---|---|---|
| Artifact | `pgs1.277.2_0.435.2_rhGEK(arm64).apk`, 201.5 MB | A |
| Mod payload | single `lib/arm64-v8a/libmain.so`, 37.1 MB | A |
| Java layer | no mod classes; stock dex only | D |
| Menu strings | not present as plaintext (only the download URL `pgsharp.com/download64` and the game's own strings) | N |
| Mechanism | native-only monolith; the menu is drawn and the hooks are applied inside `libmain.so`; exact method list is opaque | ? |
| Licence | free-trial limit notice visible in the feed; activation/account manager in settings | S |

The native-only design means the entire mod is one binary. It leaves almost no Java
surface for a scanner to read, but it also means PGSharp cannot be inspected the way Delta
can, and a game update invalidates the whole binary at once.

### Map, movement, and points

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Floating launcher | A draggable PGSharp button over the game; opens the five-tab sheet | S | manual |
| Map tab | Current area, teleport field, saved points, spawn/raid overlays | S | manual |
| Teleport | Coordinates + distance + cooldown + local time shown before commit | S | assist |
| Favourites / Hot Places / Routes | Three saved-point categories, each with distance and cooldown; one-tap travel | S | assist |
| Speed spoofing | Speed setting in Location & movement | S | auto |
| Joystick | Tap or double-tap behaviour configured; manual stick | S | manual |
| Cooldown timer | Readout on the launcher and in the teleport dialog | S | assist |
| GPX route generator | Generates a route from the current area with a POI count (1â€“564), one-way / out-and-back / loop | S | assist |
| Quick Load Map | Reloads the map without restarting the app | S | assist |
| Spawn Booster | Pins extra spawns near the player | S | assist |

### Feeds and hunting

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| PokÃ©mon feed | Rows show species, IV 15/15/15, CP, level, weight/height, fast/charged moves, distance, cooldown, location name | S | manual |
| Feed filters | Tabs Default / 100IV / PvP; per-species and IV thresholds | S | assist |
| Raid feed | Nearby raid eggs/bosses with distance and timer; tap to teleport | S | manual |
| Quest feed | Nearby field-research tasks and rewards | S | manual |
| Nearby Radar | Scans the area for spawns | S | auto |
| Quick Sniper I/II | Two sniper modes: teleport to a feed row, encounter, catch, return | S | auto |
| Block Non-Shiny | Suppresses encounter/throw for non-shiny PokÃ©mon | S | auto |
| Block Non-Hundo | Same for non-100% IV | S | auto |
| Map PokÃ©mon name generator | Renames map labels by species/gender for readability | S | manual |

### Catching and throwing

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Encounter IV | Shows IVs on the encounter screen | S | assist |
| Enhanced Throw | Selects Nice / Great / Excellent, curveball, AR+; applies the corresponding throw | S | auto |
| Auto Feed | Feeds Razz / Nanab / Pinap automatically | S | auto |
| Virtual Go Plus | Auto-catches and auto-spins while the game runs | S | background |
| Quick Spin | Spins stops without opening the stop UI | S | auto |
| Skip Cutscenes | Skips egg/raid/evolution cutscenes | S | manual |
| Auto Incubator | Uses incubators longest-egg-first | S | auto |
| Transfer on Catch | Transfers new catches unless they match the keep selection | S | auto |
| Auto Discard Items | Per-item discard automation; shown **disabled** in the build's UI | S | auto |
| Catch inventory display | Live ball/berry counts | S | assist |

### Battles, quests, buddies

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Raid battle assistant | Auto-attacks, uses charged moves, dodges | S | auto |
| Gym battle assistant | Auto-attacks gym defenders | S | auto |
| Dynamax battle assist | Auto-attacks Max Battles | S | auto |
| Auto heal/revive | Heals after battles | S | auto |
| PvP rank helper | Shows GL/UL/ML rank and max level for a species | S | assist |
| X Battle | Raid + gym battle automation entry point | S | auto |
| Gift Assistant | Opens/sends gifts | S | auto |
| Buddy Assistant | Feeds/plays with buddy | S | auto |
| Quest Assistant | Auto-snapshots research progress; helps complete tasks | S | auto |
| Auto-discard disabled | Shipped off, presumably to avoid accidental loss | S | manual |

### Interface, accounts, system

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Appearance | Theme/overlay appearance | S | manual |
| Custom shortcuts | Choose which launcher entries appear | S | manual |
| Context panel | Secondary panel for the current context (encounter/map) | S | manual |
| Hide PGSharp touch | Three-finger tap or two-finger hold hides the launcher | S | manual |
| Hide trainer name | Removes the name from the overlay/profile | S | manual |
| Accounts manager | Saved accounts, switch, shared settings across accounts | S | assist |
| Export account data | Beta export of account data | S | assist |
| Activation | Licence/activation screen | S | manual |
| About & System | Version, diagnostics, legal | S | manual |

### Read on PGSharp

PGSharp is the "known quantity" build: fewer visible features, a long-standing UI, and a
native-only implementation that resists inspection. The feed is the centre of the product;
automation exists to serve sniping and walking. Its weakness is feedback: a running
auto-catch or sniper shows little state beyond the launcher, and the keep rules for
transfer are a single selection rather than a reviewable table.

---

## Rasiel

Rasiel is the operator's build: a dense dashboard rather than a settings sheet. The top
level is a session (Hunt / Stamp / Accounts / Logs) with live counters (caught, stops, XP,
dust, session time), a separate Shortcut layouts button, and almost every screen a table of
values with a toggle. Its settings are numbered Iâ€“XV, from location to graphics.

### Identity and build

| Fact | Value | Evidence |
|---|---|---|
| Artifact | `Rasiel (1).apk`, 190.8 MB | A |
| Mod payload | no custom `.so`; stock native libraries | A |
| Java layer | bootstrapper plus injected code; prior analysis found a downloaded, signed `menu.dex` | D ? |
| Mechanism | the APK ships a loader; the menu is fetched and loaded at runtime, which keeps the static APK clean and makes the running code invisible to a file scan | ? |
| Licence | not visible in the captured screens; the grunt screen labels data "local only" | S |

This is the opposite of PGSharp: almost nothing is in the APK, and everything is in a
downloaded module. It is the hardest of the four to audit statically.

### Defaults and safety posture

| Area | Observed on | Observed off |
|---|---|---|
| Location | GPS spoof, joystick, 9.3 km/h walk | Tap-to-walk |
| Catch | Auto catch, screen-free catch, auto spin, 1.2 s catch speed, ordered ball picker (Great, PokÃ©, Ultra) | Tappable encounter overlay |
| Transfer | Auto transfer; keep Shiny, 100% IV, Legendary, Shadow; "Always keep: none" | Keep 90%+, Background, XXL, XXS, level 30+, Mighty |
| Battles | Auto grunt in later captures; heal before battle, heal below 50% HP, catch the shadow | Purify + transfer shadows; battle blocks are OFF in early captures and ON later |
| Tasks | Auto incubate (Infinite + Normal; Super unavailable), shortest first | Several claim/gift toggles differ between captures |
| Bag | â€” | Auto clean unchecked; every item limit off; rule text "Blank = off. Number = keep that many (0 = keep none)." |
| Display | Show IV names, hide name ("Rasiel"), low graphics | Retro 8-bit icons, better transfer, hide stops/gyms/PokÃ©mon/Power Spots |
| Risk copy | â€” | No ban-risk or account-warning text was found anywhere in the 62 screens |

Rasiel's defaults are the most automation-forward of the four: auto catch, auto spin, auto
transfer, and auto incubate are on in the captured session. The counterweight is a visible
daily-limit panel and a grunt panel that reports outcomes. What is missing is any warning
that the account is at risk, and any explanation of why an automation stopped.

### Session, map, routes

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Session dashboard | Tabs Hunt / Stamp / Accounts / Logs; header counters for session time, caught, stops, XP, dust; trainer level/XP; battery; shortcut layouts opened by a separate button | S | manual |
| Map | OpenStreetMap view with favourites/hotspots, wake time, distance, cooldown; teleport by pasted coordinates; save centre | S | manual |
| Hotspots | Saved places with wake time and distance; one-tap travel | S | assist |
| Route editor | Name, one coordinate per line, import `.gpx`, POI loop count, speed presets (Walk 9.3 / Jog 13 / Bike 30 / Drive 60 km/h), auto-walk, start, save | S | auto |
| Route playback | Walks the saved line at the chosen speed; loops POIs | S | auto |
| Spawn booster | Pins extra spawns near the player | S | assist |
| Cooldown timer | Always-visible estimate; per-account | S | assist |

### Feeds

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Five feed types | PokÃ©mon / Raids / Quests / Rocket / Kecleon | S | manual |
| Feed search | Free-text search across the active feed | S | assist |
| Saved filters | Two quick filter slots ("mini 1/2") plus full filter editor; Mini 1 shipped with a 100% IV preset | S | assist |
| Filter fields | Species, minimum level, gender, size, costume, maximum distance, raw IV min/max | S | assist |
| Feed rows | IV, %, CP, level, gender, distance, despawn timer, coordinates | S | manual |
| Tap to teleport | Tapping a row travels to it | S | assist |
| Multi-source feeds | Aggregates several sources; marks unavailable ones | S | assist |

### Hunt

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Shundo Hunt | Target species/all, shiny + 100% IV, exclude list, don't-repeat-species, pace Fast 30 s, region lock 200 km, restart on stall, catch cooldown, AFK/PiP | S | auto |
| Catch toggles | Catch speed 1.2 s; ordered ball picker (Great, PokÃ©, Ultra); Wild Ball on Mighties; Ultra Ball+ on Galarian birds; IV/shiny display, skip cutscenes, catch preview, block non-shiny, shiny/hundo scanner, auto berry, auto spin stops/gyms, auto collect particles | S | auto |
| Screen-free catch | Catches from the map without opening the encounter screen | S ? | auto |
| Auto transfer | Transfers new catches; keep Shiny, 100% IV, Legendary, Shadow and an always-keep species list; 90%+, Background, XXL, XXS, level 30+, and Mighty are separate toggles, off by default | S | auto |
| Auto battle | Raids and gyms; Max Battle orbs and timed dodge | S | auto |
| Gym deploy | Deploys the lowest-CP defender, up to 20 gyms | S | auto |
| Gym feed | Feeds 10 berries per gym per 30 minutes | S | auto |
| Auto grunt | Battles Team GO Rocket grunts; heals before battle below 50% HP; catches the shadow; purify + transfer shadows is a separate toggle, off by default | S | auto |
| Buddy | Auto feed/play/snapshot/open gift, berry choice, remove buddy | S | auto |
| Tasks | Auto incubate shortest-first, auto claim research, research filter, auto open/send gifts, sticker, pin/unpin postcards | S | auto |
| Bag limits | Per-item keep limits; rule text "Blank = off. Number = keep that many (0 = keep none)."; auto-clean is a separate checkbox | S | auto |
| Daily limits | Auto panel shows spins 0/2,400, catches 0/4,800, encounters 13/4,800, and "next reset in 24h"; presented as limits, not warnings | S | assist |
| Grunt screen | Local-only grunt panel: type, heal, team, purify+transfer, catch, today 0/900, won/shadows/lost/fled/skipped/shiny, local vs teleport | S | assist |
| Research browser | Task categories and reward tables (Catching/Throwing/Battling/Exploring/Training/Buddy & Friendship/Team GO Rocket/Sponsored, Dynamax Trails) with tick-to-keep filtering; counters for held, to remove, removed, ticked; "Tasks available" total | S | assist |

### Stamp rally and throwing

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Stamp rally | Load active rally, import GPX, paste stops, pause auto spin/catch, catch rewards on the encounter screen, no cooldown | S | auto |
| Enhanced throw | Grade selector from Off to Excellent; curveball, spin bonus, AR+ bonus | S | auto |
| Target control | "PokÃ©mon don't attack", "no dodging" | S | auto |
| Auto catch | Generic auto-catch loop | S | background |

### Inventory and display

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| IV names | Renames PokÃ©mon with IV summary | S | auto |
| Retro 8-bit icons | Optional icon set for inventory rows | S | manual |
| Better transfer | Bulk transfer UI with keep rules | S | assist |
| Hide name | Hide trainer name / show "Rasiel" | S | manual |
| Hide overlay | Hide the mod UI | S | manual |
| Low graphics | Reduces game quality | S | manual |
| Hide world objects | Hide stops/gyms/PokÃ©mon/Power Spots | S | manual |

### Accounts and shortcuts

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Account manager | Saved accounts, groups, add account, export session | S | assist |
| Shortcut bar | Icons-only, drag reorder, horizontal/vertical/off; entries Teleport, Map, Speed, Route, Favorites, Joystick, Low graphics, Tap to Walk, Grunts | S | manual |
| Team/quest management | Team and quest state shown alongside the account | S | assist |

### Read on Rasiel

Rasiel wins on **operational density**: counters, filters, and tables that an experienced
operator can read at a glance. It loses on **explainability**: there is no per-feature
history, no "why did it stop", and the downloaded menu means the user cannot know what
code is running. The 4,800/2,400 daily counters are presented as limits even though the
game does not publish them; they are community caps promoted to UI truth. The 62-screen
visual audit found no ban-risk or account-warning text anywhere â€” the grunt panel's
"local only" describes where its data lives, not whether the account is safe.

---

## PGRazor

PGRazor is the newest and the smallest surface. It is deliberately a **cockpit**: a quick
menu over the game, a small set of automation entries, and an explicit diagnostics path.
The captured APK is v0.3.2; the registry/signal/diagnostics foundation described at the
end was added after these screenshots and is present in the repository, not yet in a
captured build.

### Identity and build

| Fact | Value | Evidence |
|---|---|---|
| Artifact | `PGRazor (2).apk`, 175.0 MB, v0.3.2 | A |
| Java layer | `classes4.dex`, 1.1 MB of `dev.pgrazor.*` code | D |
| Native layer | `assets/pgrazor/arm64-v8a/libpgrazor-core.so` (2.9 MB) + `libpgrazor-art.so` (0.49 MB) | A |
| Mechanism | Java control plane + native core + ART hook; features are wired through `Control` boundaries | D |
| UI | Dark quick menu with a teal accent; UI scale; 20 FPS cap option; half-resolution option | S |

### Quick menu and map

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Quick menu | Entries: Map, speed, Autowalk, In-game Routes, Feeds, Favorites, Hotspots, Teleport, Switch account, Events, Automation, Research, Hide overlay, Settings | S | manual |
| Cooldown clock | Always-visible EST clock; opens the history | S | assist |
| Entry chooser | Choose which entries appear; Settings is always visible | S | manual |
| World map | OSM map with blue dot/red pin, saved places, hotspots, route, search, stop/gym/raid layers, copy location, walk here, teleport, zoom | S | manual |
| Favourites | Saved coordinates with distance; teleport or walk | S | assist |
| Hotspots | Curated list with UTC offsets | S | assist |
| Teleport dialog | Coordinates, favourite toggle, validation, commit | S | assist |
| Location & map settings | Spoofing toggle, coordinates, speed, world map, joystick, idle walking circle, game-map tap walk/double-tap teleport, spawn booster 80 m, cooldown overlay/history, local time | S | manual |
| Autowalk | POI stop/gym nearest-first, GPX import, loop, stop count 1â€“512, saved routes | S | auto |
| In-game Routes | Walks the real Route line | S | auto |
| Spawn booster | Pins extra spawns at 80 m | S | assist |

### Accounts, cooldown, feeds

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Accounts | Per-account location, rename/switch/add/delete, restart game on switch, saved sign-in | S | assist |
| Cooldown history | Estimated from recorded actions (wild throws, encounter berries, spins, gym attacks; quest catches excluded), manual add, per-row delete, map links | S | assist |
| Feeds | LivePokeMap + PoGoCoordinates (Discord sign-in); rows with IV/level/distance/despawn | S | manual |
| Feed filters | Min/max IV, level, always-show perfect/nundo/rare/size, species allowlist, presets | S | assist |

### Catching and collection

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Quick catch | Skips the summary animation | S | auto |
| Throw controls | Throw rating off, throw variety Excellent & Great, always curveball, always hit, AR+ bonus, catch chance display | S | auto |
| Auto ball | Cheapest ball that reaches a 75% target; never Master | S | auto |
| Berries | Priority list; Pinap species list | S | auto |
| Transfer on catch | Below 90% IV; keeps legendary/mythic/UB, shiny, event, costume, background, XXS/XXL, nundo, custom list | S | auto |
| Keep-all overlay | Shows what is protected before transfer | S | assist |
| PvP keep | Top 50 Great/Ultra/Master with CP cap and evolve-before-transfer | S | auto |
| Batch review | Transfer decisions are reviewable, not silent | S | assist |

### Go Plus, battles, buddies

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| VGP overlay | Virtual Go Plus with nearby PokÃ©mon/stops and push notifications | S | background |
| VGP rules | Stop-on-cooldown, 75% ball target, standard ball/berry, shiny or IVâ‰¥90 â†’ Ultra + Golden Razz, high-level threshold 30, Excellent, variety, curveball, 1.5 s catch speed | S | auto |
| Auto spin | Spins stops and gym discs within 80 m | S | auto |
| Smart battling | Counters, team fill, swap | S | auto |
| Smart healing | Heal after/below HP, smart item choice, revive | S | auto |
| Rocket assist | Auto quick/charged/shield | S | auto |
| Gym slotter | Deploys into open gym slots | S | auto |
| Gym berry feeder | Feeds defenders; Nanab reserve then Razz, optional Pinap, one batch | S | assist |
| Auto raid | Tier/boss/max 5/min players/lobby wait/travel teleport/stop-after-shiny/free pass/premium/never remote/Razz/Golden Razz/Excellent curve always-hit | S | auto |
| Dynamax | Quick/charged/max attack/dodge | S | auto |
| Gym battle loop | Repeats gym battles | S | auto |
| Buddy Emotion Engine | Snapshots/petting/EP overlay; feed priority + per-berry reserve 50; opens buddy gifts | S | assist |
| Auto incubate | Shortest-first, unlimited incubator only | S | auto |
| Open gifts | Auto-opens gifts | S | auto |

### Automation hub

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Shundo Sniper | Experimental: teleports to a 100% IV candidate, checks shiny, holds until cooldown, pauses VGP+; sources PGRazor feed / LivePokeMap / PoGoCoordinates | S | auto |
| Auto-Raid | Raid loop with the auto-raid rules above | S | auto |
| Daily Incense Session | Walks at 10.5 km/h for up to 15 min on a heading; Galarian birds are manual | S | auto |
| Remote Gym Feeding | One batch of remote berries | S | assist |
| Send & Open Gifts | Single pass, full-bag option | S | auto |
| Mass Evolve | Tag preview, one pass, skips favourites/buddy/deployed/eggs/shadow/purified/branch/special, checks candy+item, removes tag after each; Lucky Egg manual | S | auto |

### Research, events, display

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Research | Auto-claim field research, auto-delete selected tasks (gym bonus never), auto-catch research encounters using VGP+ settings, search tasks/rewards | S | auto |
| Events | Event list (Halloween 2026, GO Wild November 2026) | S | manual |
| Display | Dark theme, UI scale, skip cutscenes | S | manual |
| Performance | Battery mode, 20 FPS cap, low graphics, half resolution | S | manual |
| Settings hub | Summarises state per domain, version, cooldown, speed | S | manual |
| Version identity | Settings shows runtime version vs preview version | S | assist |

### Foundation added after the captured build

| Feature | What it does / how | Ev | Auto |
|---|---|---|---|
| Feature registry | 159 PGRazor capabilities generated from `docs/INGAME_FEATURE_MATRIX.md` into `FeatureRegistry.java`; drift-tested | D | n/a |
| Status board | `FeatureStatus` holds last outcome/phase per feature, bounded, thread-safe, no coordinates/account/token/file data | D | n/a |
| Signal translator | `FeatureSignals` is the only writer; maps three Control boundaries, drops unknown kinds/phases, collapses repeats for 30 s, failure-isolated | D | n/a |
| Diagnostics screen | Read-only list of capability, last outcome, reason; empty state; redacted text export; always visible in the quick menu | D | n/a |
| Diagnostics entry | Quick-menu row with a PULSE glyph; cannot be hidden (bit 0) | D | n/a |
| Reported counter | Monotonic count of accepted signals, so the screen refreshes even when the visible set is unchanged | D | n/a |

### Read on PGRazor

PGRazor's surface is the smallest and the easiest to explain. Its differentiators are
honesty about estimation (`EST`), a reviewable transfer policy, and a diagnostics path that
cannot be hidden. Its gaps versus the field are large and concrete: no auto-discard, no
auto-incubator for paid incubators, no buddy swapping, no GBL, no multi-account
concurrency, no screen-off mode, no webhooks, and signal coverage limited to three
boundaries. The captured build also cannot prove its diagnostics screen renders on a real
phone.

---

<!-- Comparison appended below -->

## Cross-app comparison

The four products solve the same problem with different trust models. Delta ships the most
and explains the most; PGSharp ships a mature subset behind an opaque native menu; Rasiel
ships operational depth on top of downloaded code; PGRazor ships the least and can prove
the most about what it does. The counts below are rows in this document, not equal-weight
features: one row can bundle a dozen toggles, and PGRazor's total includes six foundation
rows that no competitor has.

### Scale

| | PGS Delta | PGSharp | Rasiel | PGRazor |
|---|---:|---:|---:|---:|
| Feature rows | 79 | 48 | 42 | 55 |
| Auto | 42 | 19 | 17 | 25 |
| Assist | 25 | 12 | 14 | 14 |
| Manual | 9 | 16 | 10 | 9 |
| Background | 3 | 1 | 1 | 1 |
| Domains covered | 7 | 5 | 6 | 7 |
| Artifact | 177.1 MB | 201.5 MB | 190.8 MB | 175.0 MB |
| Mod surface | 10.0 MB native + 35 Java classes | 37.1 MB native, no Java | Bootstrapper + downloaded `menu.dex` | 2.9 MB native + 1.1 MB Java |
| Licence | Free tier + two paid tiers | Trial + activation | Not observed | Not observed |

Delta leads on automation count by a wide margin, but a third of its rows are battle
orchestration most users will never touch. PGSharp's lower count understates its maturity:
its rows are broader and its manual tooling (feed filters, sniping, route generation) is
deeper than the row count suggests.

### Capability matrix

`â—` present and evidenced Â· `â—` partial or constrained Â· `â—‹` absent Â· `?` opaque

| Capability | Delta | Sharp | Rasiel | PGRazor | Note |
|---|:--:|:--:|:--:|:--:|---|
| Teleport | â— | â— | â— | â— | All four; only PGRazor labels cooldown `EST` |
| Floating joystick | â— | â— | â— | â— | Manual movement is table stakes |
| Tap-to-walk / double-tap | â— | â— | â— | â— | Razor exposes both behaviours |
| GPX / route playback | â— | â— | â— | â— | Sharp generates routes; others import |
| Cooldown enforcement | â— | â— | â— | â— | Delta can block teleport and lock throws; Razor only warns |
| Nearby radar / feeds | â— | â— | â— | â— | Razor depends on two third-party feeds |
| Shiny / hundo hunting | â— | â— | â— | â— | Razor's sniper is marked experimental |
| Auto catch | â— | â— | â— | â— | All four |
| Auto spin | â— | â— | â— | â— | All four |
| Guaranteed-hit throws | â— | â— | â— | â— | All four |
| Transfer rules | â— | â— | â— | â— | Sharp only "transfer on catch" keep list |
| Auto discard | â— | â— | â— | â—‹ | Sharp shows it disabled; Razor has none |
| Incubator automation | â— | â— | â— | â— | Razor: unlimited incubator only, no paid |
| Buddy automation | â— | â— | â— | â— | Razor feeds/interacts, does not swap |
| Gift automation | â— | â— | â— | â— | Razor: one pass, no stickers/postcards |
| Auto raid | â— | â— | â— | â— | Sharp's is an assistant, not a driver |
| Gym attack / feed | â— | â— | â— | â— | All but Sharp are full loops |
| Team GO Rocket | â— | ? | â— | â— | Sharp likely has assist; strings are opaque |
| GBL automation | â— | â—‹ | â—‹ | â—‹ | Only Delta tanks sets |
| Max / Dynamax | â— | â— | â— | â— | Razor fights, does not farm particles |
| Research automation | â— | â— | â— | â— | Razor claims/deletes/catches, no stamp rally |
| Stamp rally | â— | â—‹ | â— | â—‹ | Delta and Rasiel only |
| Multi-account | â— | â— | â— | â— | Delta switches live; Razor restarts the game |
| Webhooks | â— | ? | â—‹ | â—‹ | Delta has Discord catch/scenario cards |
| Diagnostics export | â— | ? | â— | â— | Delta encrypts; Razor is new and unrendered |
| Screen-off operation | â— | â—‹ | â—‹ | â—‹ | Delta only |
| Hide overlay | â— | â— | â— | â— | All four |

The matrix exposes the shape of the market. Movement, catching, spinning, and throwing are
commodities. Transfer safety, battle orchestration, and account handling are where products
differentiate. Diagnostics and failure explanation are where almost nobody competes, which
is precisely where PGRazor can win without matching Delta row for row.

### Mechanism and trust

| | Delta | PGSharp | Rasiel | PGRazor |
|---|---|---|---|---|
| Where logic lives | Native payload + Java console | Single native library | Downloaded DEX at runtime | Java controller + small native core |
| Hook visibility | Named hooks in native strings | Opaque | Opaque until payload arrives | Own code, registry, signal map |
| Update fragility | High: hooks bind to game methods | High: monolithic native | High: remote payload must match build | Medium: Java surface, versioned native |
| Auditability at rest | Medium: 35 readable Java classes | Low: 37 MB stripped native | Low: code not in the APK | High: source and tests in repo |
| Failure mode | Crash, silent hook miss, log | Silent miss | Payload fails to load | Signal drop, visible diagnostics |
| Account risk | Explicit switch warning; live sign-out | Accounts manager, shared settings | Session import/export | Serialized switch with restart |
| Default posture | Conservative on destructive actions | Trial-gated | Operational, caps exposed | Conservative, reviewable transfer |

The trust difference is not marketing. Delta can tell you it is on cooldown because it
computes one; Rasiel can tell you a session caught 300 because it counts; PGSharp mostly
cannot tell you why anything stopped because its menu does not surface state. PGRazor's
diagnostics board is the only mechanism in the set designed to answer "why did it stop?"
from the product itself.

### What to copy

These are defensible decisions, independent of feature count:

1. **The HUD line.** Coordinates, speed, and a single cooldown word at the top of the game.
It answers "where am I and can I act?" without opening anything.
2. **Visibility-only hiding.** Delta's shortcut text is exact: "This hides shortcuts, it does
not turn features off." PGRazor's overlay hide should say the same, and mean it.
3. **Per-domain on-counts.** Delta's tab headers (`Move 5`, `Catch 5`, `System 7`) and the
global `27 on` chip tell a user how armed the app is before they enter a tab.
4. **The 13 keep classes.** Delta's transfer defaults are the closest thing to a safety
standard in the field: hundo, shiny, legendary, nundo, IV 90%+, lucky, shadow/purified,
background, XXS/XXL, level 30+, top PvP IVs, costume, Dynamax/Gigantamax.
5. **The safety footer.** "Favourites, eggs and gym defenders are always safe" states the
invariant where the destructive action happens, not in a manual.
6. **Bulk actions that start protected.** `Apply to Selected` plus `Include Protected Off`
makes the dangerous version an explicit opt-in.
7. **An activity log and an export.** Users who cannot see history cannot trust automation.

### What to refuse

These are popular and wrong for PGRazor's thesis:

1. **A cooldown number without provenance.** Delta presents a precise timer; the game does
not publish one. PGRazor's `EST` label and action-history basis are more honest.
2. **A webhook toggle with no destination.** Delta ships catch and summary toggles on while
both URLs are unset. Intent without capability is a lie in the UI.
3. **A 41-entry star menu as primary navigation.** It is a shortcut list, not an
information architecture; it hides features rather than organising them.
4. **A mascot and a theme picker in the system tab.** Decoration above diagnostics is a
priority error.
5. **Fleeing non-shiny spawns, PvP tanking, and mass friend removal.** These optimise a
number at the expense of another player's experience or the account's social graph.
6. **Downloaded code.** Rasiel's runtime payload is the single largest auditability risk in
the set; PGRazor should never adopt it.
7. **Silent defaults.** Any automation that can transfer, discard, or spend must start off
and say so on the row, not in a changelog.

### What to fix in PGRazor

The gaps worth closing, in order of user cost:

1. **Auto discard with keep limits.** The only table-stakes feature PGRazor lacks entirely.
Ship it off by default, with presets, a protected list, and a preview of what would go.
2. **Paid incubator policy.** "Unlimited only" is defensible, but the UI should say why,
and offer a per-egg confirmation for paid incubators rather than silently omitting them.
3. **Buddy swap.** Delta's tag-threshold swap is the correct model; PGRazor already has the
tag and the feed logic.
4. **A serialized account queue.** Restart-on-switch is honest but slow; a visible queue with
one active account is the safe middle ground. Never concurrent sessions.
5. **Signal coverage beyond three boundaries.** Movement start/stop, teleport commit, transfer
batch, incubator hatch, raid join, and research claim are the next six.
6. **A rendered diagnostics screen.** The board has never been seen on a phone. This is the
cheapest credibility win available and it is currently blocked only by test hardware.
7. **Failure copy at the point of failure.** Each automation row needs a one-line "last
stopped because" string sourced from the same status board.

### Verdict

Delta is the product to study, not the product to become. Its coverage is real, its telemetry
is the best in the set, and its defaults are more careful than its density suggests. But its
trust model is "believe the timer", its navigation is a settings tree with 41 shortcuts, and
its paid tiers gate the automation that defines it.

PGSharp is the mature incumbent: broad, feed-centric, and opaque. Rasiel is the operator's
tool: fast, dense, and built on code it downloads at runtime. PGRazor is the only one whose
control plane can be read end to end, and the only one that treats "why did it stop?" as a
first-class surface. That is a narrow advantage, but it is the right one. The next release
should close the three table-stakes gaps (discard, incubators, buddy swap), widen signals to
the six boundaries above, and resist every feature that would make the cockpit denser without
making it more legible.
