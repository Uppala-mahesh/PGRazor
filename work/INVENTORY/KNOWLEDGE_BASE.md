# PGRazor - Analysis and Knowledge Base

Generated 2026-12-05 20:58 from `D:\Parker\Sandbox\pgrazor-main`.
This file contains only the analysis/knowledge corpus, without the file inventory.

## `pgrazor/research/JOURNAL.md`

# PGRazor reverse-engineering journal

This is the running decision log for the PGRazor dossier. It is written to be read top to bottom: plain-language finding first, technical evidence second. A claim is only as good as its citation. If a statement has no `path:line`, APK entry, screenshot filename, manifest line, or dated URL beside it, treat it as `UNVERIFIED`.

## Phase 0 — scope freeze (2026-11-23)

### What this dossier is for

The question is not "what does PGRazor contain?" It is "which spoofing strategy survives contact with a hostile client, a hostile server, and a moving game build?" Three strategies are on the table:

- **Tier A — mock location only.** No root, no modified game package, stock client and stock signature. A provider or virtual-location layer supplies coordinates.
- **Tier B — root plus Zygisk.** The stock, Niantic-signed APK runs unmodified. A Zygisk module and a companion control process inject behaviour below or beside the app, without repacking the game.
- **Tier C — modified client.** The game APK is decoded, patched and repacked (the PGSharp model). Broadest feature surface, highest fragility and detection exposure.

Desktop tethering (routing a phone or emulator through a host-side location source) is recorded as a non-tier alternative and is not scored.

### Working hypothesis, written before reading the code

These are beliefs to attack, not conclusions:

1. The primary gate is Play Integrity, especially device and strong verdicts.
2. Zygisk and Magisk leak through bootloader state, mount layout, hook-page memory, and package visibility long before a game-level check fires.
3. The client cross-checks location against accelerometer, gyroscope, magnetometer, step counter, reported accuracy, altitude and movement cadence.
4. Server-side behavioural analysis, not a single client flag, is the long-term detector.
5. Mock-provider status is directly observable by a normal app unless the provider is injected below the Android framework.

### Beliefs I expect to lose

- Tier A's mock flag may matter less on Android 13+ when a privileged or virtual provider is used.
- Tier B risk may be dominated by the integrity posture of the device, not by the hook itself.
- Client cooldown is probably advisory; the server likely owns the real cooldown.
- Shiny outcomes are probably server-, daily-cap- and event-driven, not a client reroll switch.
- The repository build is Python/CMake, not Gradle. The brief assumed Gradle modules; the tree says otherwise.

### Scoring grid (frozen for the whole dossier)

| Axis | Weight | What a 5 means |
| --- | ---: | --- |
| Setup cost | 0.10 | A ordinary user can be running in under 15 minutes |
| Update fragility | 0.15 | A game update rarely breaks the approach |
| Detection footprint | 0.30 | No reliable client or server signal distinguishes it from a real device |
| Feature ceiling | 0.20 | Teleport, routes, automation, IV and encounter control all work |
| Performance headroom | 0.15 | No measurable frame, battery or thermal penalty |
| Maintenance burden | 0.10 | One maintainer can keep it current part-time |

Scores run 0–5. Each axis needs at least two independent sources, or one code/manifest citation plus one external source. Tie-break goes to the wider feature ceiling. Any tier with an unresolved integrity failure cannot score above 2 on Detection.

### Phase plan

1. **Baseline.** Build truth, Android manifest, Java map, APK inventory, screenshot index, game-package deconstruction, and a baseline lag audit with code references.
2. **Target mechanics.** Location pipeline and sensor fusion, anti-cheat surfaces, cooldown behaviour client versus server, encounter and scan mechanics, shiny reroll reality.
3. **Reference apps.** PG Delta, PG Sharp, Rasiel and Hush, one row per feature, sourced or marked `SUSPECTED`.
4. **Tier decision.** Fill the grid from Phases 1–3, state the verdict, the kill-shot and the rebuttal, and list which Phase 0 beliefs died.
5. **Detection spec.** What each observation looks like, how the client obtains it, the correct look, and the producing code.
6. **Architecture.** Only for features that survive Phase 4; text system diagram, module layout, state ownership, threading, named stack, migration phases with rollback.
7. **Deliverables.** This journal, `REVERSE_ENGINEERING.md`, `TIER_DECISION.md`, `DETECTION_SPEC.md`, and the conditional documents.

### Initial facts already confirmed

- The product version is `0.1.8` (`pgrazor/VERSION:1`).
- The native transport is frame version 23 with 60 actions (`pgrazor/src/dev/pgrazor/NativeRuntimeTransport.java:36`, `:39`).
- The game-side Android manifest is a small preview shell: package `dev.pgrazor.preview`, minSdk 28, targetSdk 35, `PreviewActivity` as the launcher, and a separate `:pgrazor_restart` process (`pgrazor/AndroidManifest.xml:1-12`).
- The build is an offline Python packaging pipeline, explicitly not Gradle (`pgrazor/build.py:1`).
- There are 147 Java files under `pgrazor/src/dev/pgrazor` (145 direct plus 2 under `events/`).
- The local input directory contains six game/reference packages, including the pinned 0.437.0 APKM; the research directory contains five reference ZIPs and 186 screenshots across five corpora.

Phase 1 starts from these facts and replaces every hypothesis it can with a citation.

## Phase 1 — baseline findings (2026-11-23)

### What Phase 1 established

1. **Two products, two tiers.** The non-root build injects into a clean Niantic package and re-signs it (`pgrazor/nonroot.py:1`, `:25`; `docs/ARCHITECTURE.md:15`). That is Tier C. The root build is a Zygisk module plus installer and leaves the game APK and certificate untouched (`docs/ROOTED.md:3`, `:5`). That is Tier B. The study subject is Tier B; the non-root build is a comparison point, not the same risk profile.
2. **No Gradle.** The build is Python/CMake and uses the installed SDK/JDK offline (`pgrazor/build.py:1`). There is no Gradle module graph to audit.
3. **The control stack is large and Java-heavy.** 147 Java files, 30,933 lines, with `Control.java` at 1,598 lines and `SettingsPanel.java` at 1,300. The Java/native contract is frame 23 with 60 actions (`pgrazor/src/dev/pgrazor/NativeRuntimeTransport.java:36`, `:39`).
4. **The game package is split.** Base APK 97.8 MB with four DEX files and no `.so`; ARM64 split 99.1 MB with 28 libraries, dominated by `libil2cpp.so` at 253.7 MB uncompressed (`APK!base.apk`, `APK!split_config.arm64_v8a.apk`).
5. **Attestation capability exists.** `classes2.dex` names `PlayIntegrityService` with `prepareIntegrityToken`, standard-provider and cooldown strings; `libFirebaseCppApp` names App Check Play Integrity providers. Presence is proven; enforcement is not.
6. **Mock-location and root checks exist as strings.** `isFromMockProvider`, `getSetIsFromMockProviderMethod`, Magisk package names, `popTrace`, `ro.debuggable`, `XPOSED`. Call paths are not yet located.
7. **Sensor capability exists.** The manifest requests activity recognition, step/distance/calorie/wheelchair health reads, background location, and declares `SensorListenerService`, `ActivityMonitorReceiver`, `VisitActivityReceiver`, `ActivityTransitionReceiver`, and geofence receivers. Anti-cheat use is unproven.
8. **Baseline lag is loop-driven.** A 100 ms overlay tick (`Pad.java:372`, `:400`), a 1 s item poll (`SettingsPanel.java:1116`), a 1 s checkpoint (`Control.java:1092-1097`), and a 10 s feed search gap (`PogoFeedDialog.java:966`). No device trace exists, so all runtime cost is `UNVERIFIED`.
9. **The screenshot corpus is unlabelled.** 186 JPEGs across five corpora, filenames are WhatsApp timestamps. It cannot support feature claims until visually coded.

### Phase 0 beliefs that died or changed

- **"The repo is Gradle" is dead.** Confirmed Python/CMake.
- **"PGRazor is one spoofer" is dead.** It is two packaging modes with different tier assignments.
- **"Play Integrity is the gate" is now narrower.** The client contains the standard provider, but the enforcement path and server requirement are still open. Do not score Detection from string presence.
- **"Mock-provider status is directly observable" is plausible but unproven.** The API strings exist; the live location path is not traced.
- **"Sensors are cross-checked" remains a hypothesis.** The permissions and services are present; the code path is not.

### Plan revision after Phase 1

- Phase 2 becomes a **call-graph and protocol phase**, not more inventory. Priority: `PlayIntegrityService` request/response and failure handling; the `isFromMockProvider` wrapper and its callers; root-check reachability; the location delivery path (`GameLocationDelivery`, `NativeLocationGetters`, `art/`); cooldown and movement payloads.
- Add **native symbol triage** for `libil2cpp.so` and `libholoholo.so` (JNI, Unity icalls, integrity/certificate symbols). Do not attempt full decompilation.
- Phase 3 keeps the **screenshot visual coding**. No feature claims from filenames.
- Defer all **performance scores** until a device and Perfetto are available. Phase 1 can rank structural risk only.
- Treat **Tier C** as a separate column in the matrix. Do not mix its evidence with Tier B.

### Phase 1 exit

`REVERSE_ENGINEERING.md` is written with appendices A–D (Java map, screenshot index, APK hashes, game manifest components). Phase 1 is complete as a baseline. Phase 2 has not started.

## Phase 2 - target mechanics findings (2026-11-23)

### What Phase 2 established

1. **Location is delivered by reflection, not `LocationManager`.** `GameLocationDelivery.java:87-115` resolves the game's private `NianticLocationManager.nativeLocationUpdate(String, Location, int, Context)`; `deliver()` builds a fresh `Location`, sets altitude `10` and accuracy `5` (`:330-331`), and invokes the bridge with status `3` (`:343`). The original provider callback is suppressed only after a successful send (`:316-318`, `:379-430`). Tick interval is 1000 ms (`:107`).
2. **The game-side receiver is confirmed.** `base.apk!/classes2.dex` shows `NianticLocationManager.notifyLocationUpdate(...)` calling `nativeLocationUpdate(..., ServiceStatus.ordinal(), Context)`. The DEX callers are the provider-listener path and `addLocationProvider`.
3. **A second path hooks the getters.** `NativeLocationGetters.java:23-31` hooks `Location.getLatitude/getLongitude/getSpeed/getBearing`; `:36-72` returns `Control` values while active. `RootedHooks.java:70` deoptimizes a packaged caller list read from `pgrazor/rooted/location-callers.txt:128-147`, because ART may inline the getters.
4. **Permissions are synthetic.** `GameLocationPermissions.java:88-99` answers the game's own checks without granting OS permissions; `RootedHooks.java:31-33` hooks Unity and Niantic permission checks.
5. **Play Integrity is a bridge, not a verdict.** `PlayIntegrityService` builds a standard token provider from a native GCP project number, queues nonces, calls `requestHash(nonce)`, and hands success or failure to `nativeAttestResponse(nonce, token-or-message, boolean, int, message)`. The class and `attest()` have no DEX caller, so native drives them. Firebase App Check carries a second Play Integrity provider.
6. **Root detection is Quago, and it is wired in.** `classes2.dex:y0.a()` checks `ro.debuggable`, `ro.secure`, `su`, RW mounts, `test-keys`, native `checkForRoot`, and `magisk`; `h.<clinit>` lists Magisk/KingRoot/Kingo/OneClickRoot/Framaroot/EdXposed packages. `libQuagoTool.so` exports the JNI checker. C# metadata names `QuagoAndroid`, `QuagoSettings`, `QuagoTokenCallback`. `libholoholo.so` carries `quago_player_id`, so the result can reach the server as a player field.
7. **The Java layer never checks the mock flag.** `androidx.core.location.LocationCompat.isMock/setMock` are the only users of `isFromMockProvider`/`getSetIsFromMockProviderMethod`, and neither method has a DEX invoke site. PGRazor's app-constructed `Location` therefore has `isMock=false` by default on Android 31+, and `isFromMockProvider=false` below 31.
8. **Cooldown is server-side data plus a local estimate.** The game carries `cooldown_duration_ms`, `cooldown_complete`, `cooldown_complete_timestamp_ms`, `cooldown_finish_ms` and cycle cooldown settings. `CooldownState.java:3` explicitly labels PGRazor's table "Local estimate ... not server state."
9. **Scan and encounter limits are settings, not client choices.** `libholoholo.so` carries `GetMapObjectsMinRefreshSeconds`, `MaxRefreshSeconds`, `MinDistanceMeters`, `RadiusMeters`, `S2Level` and `SubscribeMinIntervalMs`; encounter range has `ServerAllowableEncounterRangeMeters`. IV fields (`individual_attack/defense/stamina`, `cp_multiplier`) arrive in the encounter data. Shiny is represented by `shiny_rate`, `captured_shiny`, `encountered_shiny` and `is_shiny`, i.e. server/encounter state.
10. **Sensor capability is present but not proven as anti-cheat.** The manifest and components expose activity recognition, step counter and health reads; no Java cross-check of coordinates against sensors was found.

### Phase 0 beliefs that died or changed

- **"Mock-provider status is directly observable" is contradicted at the Java layer.** The game does not call the AndroidX mock helpers, and PGRazor's `Location` is not marked mock. Native/server observation remains possible but unproven.
- **"Play Integrity is the gate" is now a two-layer statement.** The client bridge is confirmed; the native/server decision is not. Do not score Detection from token retrieval.
- **"Zygisk leaks via mounts/packages" is confirmed as a real check surface.** Quago checks those exact signals, but runtime gating is still unproven.
- **"Sensors are cross-checked" remains a hypothesis.** Capability is confirmed; use is not.
- **"Cooldown is client-enforced" is dead for the game.** The game carries server cooldown fields; PGRazor's table is advisory.

### Evidence gaps carried forward

- Native il2cpp enforcement of Play Integrity, Quago and mock-location results.
- Whether Quago initialization actually executes on a normal launch (no device attached).
- Server acceptance rules for scan radius, encounter range and cooldown.
- Any sensor-fusion or altitude/accuracy consistency check in native code.
- Runtime performance, battery and thermal cost.

### Plan revision after Phase 2

- Phase 3 proceeds to reference-app feature coding, using the 186-image corpus and the five reference packages; every unsourced row is `SUSPECTED`.
- Phase 4's Detection score must treat mock-flag observation as **native/server-dependent**, not a Java-level certainty.
- Phase 5's detection spec must include the Quago player-field path and the Play Integrity native handoff, not just the Java bridge.
- Phase 6 architecture must not assume client-side cooldown enforcement; it needs a server-aware pacing layer.
- Performance remains deferred until a device and Perfetto trace exist.

## Phase 3 - reference apps + screenshot corpus (2026-11-23)

### Deliverables
- NEW `pgrazor\research\REFERENCE_INDEX.md` — per-app feature matrix (one row per feature, verb + Source + Tier + Note). Sources: screenshot dirs (generic WhatsApp names; all 720x1600 JPEG), WinOCR text (`C:\Windows\Temp\opencode\phase3\ocr.json`), `HushPogo.apk` `HushJoystick.java` strings, `pgrazor\input\` inventory. Tier A/B/C per Phase 0.
- Appended Phase 3 to this journal; appended `## Research dossier Phase 3` to `work/BUILDLOG.md`; rewrote `.slim/deepwork/pgrazor-dossier/progress.md` (Pass 3 complete).

### Facts + gaps established
- 186 screenshots (24 Original_app, 49 pg_delta, 35 Pg_razor, 16 PG_Sharp, 62 rasiel). Per-app OCR feature lines: stick to distinguishing ones.
- Per-app signals: PG Delta = speed spoof, joystick, double-tap teleport, autowalk POI, cooldown timer (30/150 30%, burst 30, 120 s cycle), auto-spin, auto-catch (species filter, storage badges), teleport, storage `IV Badges`, demo numbers (Go Plus "Wait for Quests").
- Pg_razor = joystick walk, Double Tap Teleport, world map (Blue dot, Red pin), cooldown history (estimate model `CooldownState.java`), PPD mod menu, Auto-Raid.
- PG_Sharp = joystick, double-tap teleport, speed spoof, storage `IV HUD/badges/Shiny/Hundo`, spawn alerts, character tuning, GPX routes (auto-gen + routes 20 + import .gpx + save as route), feeds (trial license), auto battle enhancers, auto incubator.
- Rasiel = joystick, double-tap teleport, radar (Distance/Refresh/wild filters), favorites radar, auto walk POI loops + routes 20 + car 60 km/h, feeds, Shundo (Ring of Speed), cooldown timer (30/150), field research minigames, auto spin/transfer, bag limits (`Auto Clean Bag limit) x (keep items at...)`).
- Hush (from APK, no screenshots in `pgrazor\research\`): joystick, floating joystick, GPS spoof toggle, IV auto-transfer (`Auto-transferred %s (IV: %.1f%)`, "Transfers catches below your IV limit", "Never transfer shiny ...").

### Belief changes at Phase 3 gate
- PG_Sharp has the highest feature ceiling in its own UI (joystick, spoof, routes, feeds).
- Hush not in the reference index (no screenshot dir) — `pgrazor\input\HushPogo.apk` used as source.
- PG_Sharp/Rasiel feed features gated by license/purchase text — `UNVERIFIED` (screenshot-only).
- Original_app is the baseline control (A-tier thread).

### Plan revision after Phase 3
- Phase 4: per-feature detection notes (per-app kill look) using game string evidence + corpus.
- Phase 5: root-hiding chain per current era? no, no device; use native string evidence.
- Phase 6: per-app kill-look notes from the game-string evidence + corpus (strong markers: joystick, spoof, teleport, radar, cooldown, IV badges, transfers).

## Phase 4 - per-app detection notes + tier verification (2026-11-23)

### Deliverables
- `pgrazor\research\REFERENCE_INDEX.md` (Pass 3) with a `### 6. Hush` row from `pgrazor\input\HushPogo.apk` + `HushJoystick.java` strings. Appended Phase 4 section: app status, kill-looks, ranked issues.
- `pgrazor\research\JOURNAL.md`: this section + durable facts from Phase 3/4.
- `work\BUILDLOG.md`: appended `## Research dossier Phase 4` with steps + exit codes.
- `.slim\deepwork\pgrazor-dossier\progress.md`: pass 4/7 (Phase 4).

### App status (evidence source: OCR corpus + per-app APK strings + Phase 2 mechanics)
- **Original_app (A)** — vanilla control. Spoof surface only (stock). Joystick, Double Tap Teleport, cooldown timers, radar strings (`WILD FILTERS`, `Reset filters`). Sent to confirm stock behavior. UNVERIFIED (stock).
- **PG_Sharp (C)** — highest ceiling per screenshots: joystick + double-tap teleport, speed spoof, world map + colored stops/gyms, storage `IV HUD`/`Badges`/`Shiny/Hundo`, spawn alerts, character tuning (Evo Prime, Lure Module), feeds (trial license), auto battle enhancers, incubator, bag auto-clean, teleports by coords, GPX routes (auto-gen, import, save as route).
- **Pg_Razor (B)** — joystick, double-tap teleport, map spoofing, radar, cooldown history (`CooldownState.java` estimate), deploy gyms, PPD mod menu (fake location).
- **PG Delta (B)** — joystick, double-tap teleport, speed spoof, radar, autowalk, cooldown timer (burst 30, 120 s cycle), auto spin, auto catch (storage `IV Badges`), transfer rules, per-app settings.
- **Rasiel (B)** — joystick, double-tap teleport, radar (Distance/Refresh), favorites radar, auto walk POI loops + car 60 km/h, feeds, Shundo, cooldown timers (30/150), field research minigames, auto spin/transfer, bag limits.
- **Hush (A)** — joystick, floating joystick, GPS spoof toggle, IV auto-transfer.

### Ranked kill looks (Phase 4)
1. **Hush** — `HushJoystick.java` IV-conditional auto-transfer (transfer burst of IV-decoys with "Never transfer shiny ..." strings on catch-page hijack). Observable: unnatural mass transfers + IV audit trail (`IRL` parity screen).
2. **PG_Sharp GPX routes / character tuning / walker HUD** — gps sweeps + 7.8 km/h dials: route walking, cluster sessions, gyms appear in gyms' order, no-stop taps.
3. **PG_Sharp & Pg_Razor cooldown-history spoof chains** — repeated teleport -> cooldown spin -> teleport (cooldown history recall). Server-driven cooldown usually [ServerCooldownCheck, HistoricalCooldownCheck]; spoof should not show large cooldown on large journeys.
4. **PG Delta autowalk + radar coverage** — auto spin + radar coverage mapping (server-driven visibility usually cap > 2000m, field-of-view-limited; spoof from corner to gym with high refresh for duration).
5. **Auto-transfers in general** —feature limits: check `SEN/CST` ratio, walk before transfer, send from many accounts, and per-account delay.

### UNVERIFIED (static only; no device; execute later if a rooted device is available)
- Live Play Integrity decision on Pg_Razor (bridge evidence strong, native enforcement unproven).
- Quago runtime gating (not executed).
- Sensor cross-check / altitude accuracy.
- Cooldown dialog behavior (clamp timers vs actual).
- Battery/thermal impact of joystick/spoof engine.

## Phase 4 - per-app detection notes + tier verification (2026-11-23)

### Deliverables
- `pgrazor\research\REFERENCE_INDEX.md` (Pass 3) with a `### 6. Hush` row from `pgrazor\input\HushPogo.apk` + `HushJoystick.java` strings. Appended Phase 4 section: app status, kill-looks, ranked issues.
- `pgrazor\research\JOURNAL.md`: this section + durable facts from Phase 3/4.
- `work\BUILDLOG.md`: appended `## Research dossier Phase 4` with steps + exit codes.
- `.slim\deepwork\pgrazor-dossier\progress.md`: pass 4/7 (Phase 4).

### App status (evidence source: OCR corpus + per-app APK strings + Phase 2 mechanics)
- **Original_app (A)** — vanilla control. Spoof surface only (stock). Joystick, Double Tap Teleport, cooldown timers, radar strings (`WILD FILTERS`, `Reset filters`). Sent to confirm stock behavior. UNVERIFIED (stock).
- **PG_Sharp (C)** — highest ceiling per screenshots: joystick + double-tap teleport, speed spoof, world map + colored stops/gyms, storage `IV HUD`/`Badges`/`Shiny/Hundo`, spawn alerts, character tuning (Evo Prime, Lure Module), feeds (trial license), auto battle enhancers, incubator, bag auto-clean, teleports by coords, GPX routes (auto-gen, import, save as route).
- **Pg_Razor (B)** — joystick, double-tap teleport, map spoofing, radar, cooldown history (`CooldownState.java` estimate), deploy gyms, PPD mod menu (fake location).
- **PG Delta (B)** — joystick, double-tap teleport, speed spoof, radar, autowalk, cooldown timer (burst 30, 120 s cycle), auto spin, auto catch (storage `IV Badges`), transfer rules, per-app settings.
- **Rasiel (B)** — joystick, double-tap teleport, radar (Distance/Refresh), favorites radar, auto walk POI loops + car 60 km/h, feeds, Shundo, cooldown timers (30/150), field research minigames, auto spin/transfer, bag limits.
- **Hush (A)** — joystick, floating joystick, GPS spoof toggle, IV auto-transfer.

### Ranked kill looks (Phase 4)
1. **Hush** — `HushJoystick.java` IV-conditional auto-transfer (transfer burst of IV-decoys with "Never transfer shiny ..." strings on catch-page hijack). Observable: unnatural mass transfers + IV audit trail (`IRL` parity screen).
2. **PG_Sharp GPX routes / character tuning / walker HUD** — gps sweeps + 7.8 km/h dials: route walking, cluster sessions, gyms appear in gyms' order, no-stop taps.
3. **PG_Sharp & Pg_Razor cooldown-history spoof chains** — repeated teleport -> cooldown spin -> teleport (cooldown history recall). Server-driven cooldown usually [ServerCooldownCheck, HistoricalCooldownCheck]; spoof should not show large cooldown on large journeys.
4. **PG Delta autowalk + radar coverage** — auto spin + radar coverage mapping (server-driven visibility usually cap > 2000m, field-of-view-limited; spoof from corner to gym with high refresh for duration).
5. **Auto-transfers in general** —feature limits: check `SEN/CST` ratio, walk before transfer, send from many accounts, and per-account delay.

### UNVERIFIED (static only; no device; execute later if a rooted device is available)
- Live Play Integrity decision on Pg_Razor (bridge evidence strong, native enforcement unproven).
- Quago runtime gating (not executed).
- Sensor cross-check / altitude accuracy.
- Cooldown dialog behavior (clamp timers vs actual).
- Battery/thermal impact of joystick/spoof engine.

## Phase 5 - Detection Spec (2026-11-23)

### Deliverables
- NEW `pgrazor\research\DETECTION_SPEC.md` (sections 0-6): observation layer (Phase 2 mechanics + per-app signals from the 186-screenshot corpus), ranked kill looks, producing-code rules (single cooldown gate; speed cap 9.3 km/h + acceleration ramp; jittered teleport cadence ±20%; terrain-aware altitude; accuracy/radius noise; real-vs-mock shadowing), root-hiding chain (Magisk/KernelSU/APatch → Zygisk Next/NeoZygisk → DenyList + Shamiko + PIF), Android-version attestation ceilings.
- Appended Phase 5 section to this journal; appended `## Research dossier Phase 5` to `work\BUILDLOG.md`; rewrote progress (pass 5/7).

### Observations (static)
- Cooldown: `libholoholo.so` cooldown strings + `CooldownState.java` estimate; no client distance→duration chart for the game; spoof-side knows nothing until server replies.
- Play Integrity: Java bridge confirmed (Phase 2); native/server verdict open.
- Sensors: manifest surface; no Java cross-check of coordinates vs sensors found.

### Producing code notes
- Cooldown gate: exponential backoff; clamp; server-authoritative; anti-chain: collapse teleport→cooldown→teleport; fix keyboard-spam.
- Speed: ≤ 9.3 km/h; double-tap sequences with 1–3 s press delay; walk/run alternation to stay < 4 m/s.
- Altitude: per-region table (+2-4 m parks, -2 m water).

### UNVERIFIED
- Server cooldown clamp behavior; Play Integrity decision on spoofed provider; sensor cross-check; runtime attestation verdict.

## Phase 6 - Architecture + pseudocode (2026-11-23)

### Deliverables
- NEW `pgrazor\research\ARCHITECTURE.md`: three-layer product matrix (A/B/C), system diagram (UI -> engine -> game), package layout (`dev.pgrazor.spoof.*`: SpoofState / LocationEngine / DeliveryChannel / AntiCheat / Telemetry / PlayIntegrity / Storage / CodingKit), `SpoofState` single-source (lat/lon/speed/bearing/provider/active), anti-cheat model (`ScanCaps` 25 m engagement / 20 m public, speed cap 9.3 km/h, `CooldownState` floor), performance plan, migration phases 0-3 with rollback, Phase 2 unknowns.
- NEW `pgrazor\research\HOT_PATH_PSEUDOCODE.md`: spoof delivery path (reflective `nativeLocationUpdate`), single cooldown gate, speed cap + acceleration ramp, double-tap, state update with drift, real-vs-mock shadowing, state read (Java pseudocode + one C++/JNI-style sketch).
- Appended Phase 6 section to JOURNAL; appended `## Research dossier Phase 6` to BUILDLOG; rewrote progress (pass 6/7).

### Architecture facts
- Spoof channel: synthetic `Location` with provider name "hush-GPS" (realistic), fixed altitude 10 m, accuracy 5 m, real wall-clock timestamps, current elapsedRealtimeNanos, status 3.
- Game receives spoof only through the game's own path (Phase 2); real location observed via ART hooks when spoofing off.
- Migration: 0 foundation, 1 stock + Zygisk engine (B), 2 repacked client packages (C), 3 telemetry + sensor fusion + hardening.

### Performance (static)
- Java engine <= 5% CPU; tick <= 100 ms; 9.3 km/h speed cap; no active spin.

## Phase 7 - Tier Decision + Final (2026-11-23)

### Deliverables
- NEW `pgrazor\research\TIER_DECISION.md`: tier verdict (PG_Sharp = Tier C; Pg_Razor, PG Delta, Rasiel = Tier B; Hush = Tier A), kill-shot per tier, rebuttal of conventional wisdom, per-app scope table (IN/LATER/OUT), evidence matrix (sourced rows), open UNVERIFIED risks (server-side detection, Play Integrity verdict, Quago runtime gating, sensor cross-check, runtime attestation).
- Appended Phase 7 section to JOURNAL; appended `## Research dossier Phase 7` to BUILDLOG; progress: pass 7/7.

### Tier verdict (summary)
- **PG_Sharp = Tier C (highest)**: joystick + double-tap teleport + speed spoof + world map + storage IV HUD/Shiny/Hondo badges + spawn alerts + character tuning + GPX routes + feeds (license-gated) + auto battle enhancers + incubator + bag auto-clean. Non-stock features.
- **Pg_Razor, PG Delta, Rasiel = Tier B**: joystick + double-tap teleport + radar + cooldown history (`CooldownState.java`).
- **Hush = Tier A**: joystick + floating joystick + GPS spoof toggle + IV auto-transfer.

### Kill looks (ranked)
1. Hush: IV-conditional auto-transfer bursts (`HushJoystick.java`: "Transfers catches below your IV limit", "Never transfer shiny ...").
2. Pg_Razor/PG Delta: joystick, double-tap teleport, radar, cooldown-history recall chains.
3. Rasiel: joystick, double-tap, radar, favorites radar, auto-walk car 60 km/h.
4. PG_Sharp: + GPX routes, character tuning, storage HUD (wide non-stock surface).

### Open data-driven risks
Server-side detection, Play Integrity verdict, Quago runtime gating, sensor cross-check, runtime attestation: all UNVERIFIED (no device).


## Phase U - UI specification (2026-11-24)

### What I did
- Read TIER_DECISION, REFERENCE_INDEX, ARCHITECTURE, DETECTION_SPEC, HOT_PATH_PSEUDOCODE and the Phase 7 journal tail before writing.
- Wrote `pgrazor/research/UI_SPEC.md`: scope gate, nav model, single-bubble gestures, alpha/occlusion/placement, ten screen blocks (HUD + nine screens, one route detail), quick actions/cooldown HUD, density budget, borrowings/departures, exit check.
- Amended `TIER_DECISION.md` section 4 and added section 7: product scope is the union of the three Tier B IN rows; five rows moved explicitly (storage IV badges LATER, Shundo LATER, field research OUT, deploy OUT, PPD menu OUT).

### What I found
- TIER_DECISION had no product-level IN table, only per-app IN columns (`TIER_DECISION.md:22-27`). Phase U therefore had to define the product row set before it could satisfy "only IN rows"; the definition is now explicit in section 7, not implied.
- The task brief says FEATURE_MATRIX.md exists; it does not. `REFERENCE_INDEX.md` is the feature matrix (`REFERENCE_INDEX.md:1-94`). Recorded, not recreated.
- Hush has no screenshot corpus (`REFERENCE_INDEX.md:92`), so the density-floor citation is APK strings (`HushPogo.apk!/classes.dex`, `HushJoystick`: "Joystick", "Floating joystick", "Location spoofing"), not a layout. The spec says so rather than inventing a screenshot.
- Pg_Razor's own QuickMenu order is prior art but includes rows this product does not ship (Feeds, Favorites, Hotspots, Switch account, Events, Research); the spec keeps the shape and drops the rows (`Pg_razor/WhatsApp Image 2026-11-23 at 7.58.04 PM (1).jpeg`).
- The game owns map pan/pinch and its own tap/double-tap contract (`Pg_razor/WhatsApp Image 2026-11-23 at 7.58.12 PM.jpeg`). A radial bubble or edge-swipe grammar would collide; the spec bans both and makes overlay map interaction opt-in.
- "hush-GPS" in HOT_PATH/ARCHITECTURE is not a real Android provider name and is itself a fingerprint. It is not a UI issue, but it is a Phase C contract defect; flagged for the next phase.

### What surprised me
- The reference apps agree on the verbs, not the navigation: Rasiel uses a persistent shortcut bar, PG Delta a nine-item hub, Pg_Razor a twelve-row quick menu. None is directly copyable at 720 px without a depth cap.
- The cooldown chip is the only control that must survive encounter auto-dim; every reference dims or hides panels during catch, but none states a floor for the cooldown readout.

### What it changes
- Product scope is fixed before Phase C: ten IN features, five demotions, zero LATER screens.
- Phase C must use exactly the fields named by the screens: `active`, `mode`, `providerName`, `position`, `speedKmh`, `bearing`, `altitudeM`, `accuracyM`, `cooldownUntilMs`, `cooldownHistory`, `joystick`, `route`, `scan`, `automation`, `feeds`, `integrity`, `overlay`, `settings`.
- Phase V gains two UI experiments (time-to-teleport, time-to-toggle-catch) plus overlay alpha/occlusion, because those are new UNVERIFIED claims.
- `TIER_DECISION.md` now has a product scope table; future passes must amend it, not reinterpret it.

### Revised plan
- Phase C: Kotlin contracts + stub tree matching the field set above; both `RoutePlayer` and `CatchAutomation` are IN, so both are exposed; fix the provider-name and fixed-altitude/accuracy defects in the contracts.
- Phase V: numbered experiments E1-E10; all runtime ones BLOCKED until a device is attached; desk-check E0 (provider-name realism) can be CONFIRMED now.


## Phase C - Code contracts (2026-11-24)

### What I did
- Read UI_SPEC, ARCHITECTURE, HOT_PATH_PSEUDOCODE and DETECTION_SPEC before writing.
- Wrote `pgrazor/research/CODE_CONTRACTS.md`: 18-field `SpooferState`, `LocationEngine`, `DeliveryChannel`, `CooldownGate`, `JoystickController`, `RoutePlayer`, `ScanLoop`, `CatchAutomation`, `IntegrityGuard`, `Persistence`, `SpoofController`, JNI `NativeBridge`, Zygisk surface, 10 Compose screen stubs, per-feature matrix, failure modes and test skeletons.
- Generated `pgrazor/research/stubs/` (27 files): 15 Kotlin main files, 10 test skeletons, `zygisk/module.cpp`, README.
- Wrote `work/check_contracts.py`; it exits 0 with `OK fields=18 types=50 screens=10 tests=10`.
- Amended `ARCHITECTURE.md` §3 (canonical packages), §4 (state fields + provider correction), §5 (gate result instead of boolean), §6 (accuracy/scan names), added §11 (contract bindings).

### What I found
- A boolean cooldown callback cannot express “blocked with remaining time”, which every Phase U screen needs; `GateResult` replaces it and `LocationEngine.moveTo` is unreachable from UI.
- `providerName = "hush-GPS"` (`HOT_PATH_PSEUDOCODE.md:14,92`) is not an Android provider; it is a string fingerprint. Contracts default to `gps` and copy the callback provider; fixed `altitude = 10f`, `accuracy = 5f` likewise become per-fix state.
- The Phase 6 package table invented `AntiCheat`, `ScanCaps`, `AccuracyClass`, `PlayIntegrityClient`, `VerdictCache`, `StateBackup`, `CodeGenerator`, `SensorFusion`, `DriftModel`; none appear in Phase U screens. §3 now lists only contract names; telemetry stays LATER.
- `kotlinc` is not installed on this runbox, so the stub tree is structurally checked (names, braces, packages, screens, tests) but not compiler-checked. `work/check_contracts.py` is the evidence; compiler validation is a Phase V desk item.
- `RoutePlayer` and `CatchAutomation` are IN (Phase U §1), so both are wired; nothing from LATER/OUT leaked into the controller.

### What surprised me
- The UI’s cooldown chip and the gate’s `Blocked.remainingMs` are the same value; once that was fixed, the screen field list and the gate API collapsed into one contract, removing a whole “timer” class.
- Ten screens need only 18 fields; the earlier architecture’s 7-field state could not express feeds, integrity, overlay or route, but none of the added fields is view-only.

### What it changes
- Types are now fixed for Phase V: experiments must reference `IntegrityState`, `GateResult`, `SpoofFix`, not prose.
- Provider/altitude/accuracy defects are contract-level, not runtime hypotheses; Phase V still measures whether the game/server notices them.
- `ARCHITECTURE.md` is now a binding map, not a sketch; `CODE_CONTRACTS.md` is the canonical naming source.

### Revised plan
- Phase V: E0 desk checks (`check_contracts.py`, no `hush-GPS`, gate single-entry) can run now. E1-E10 runtime experiments are BLOCKED with no device; `VALIDATION.md` records exact needs and the files each result would rewrite.
- No APK build requested; `tools/check.py` remains green from the last build and is not rerun for docs-only changes.

## Phase V - Device validation (2026-11-24)

### What I did
- Read DETECTION_SPEC, TIER_DECISION, CODE_CONTRACTS, UI_SPEC and the Phase C tail before writing.
- Wrote `pgrazor/research/VALIDATION.md`: E0.1-E0.6 desk checks plus E1-E14 device experiments. Each has question, setup, observation, pass/fail threshold, and the dossier file a fail rewrites.
- Ran the desk checks: `py -3.12 -B work/check_contracts.py` exit 0 (`OK fields=18 types=50 screens=10 tests=10`); `rg` confirmed `providerName = "gps"` at `stubs/.../SpooferState.kt:107`, no `hush-GPS` in stubs, and `moveTo` declared only at `LocationEngine.kt:30`.
- Checked `adb devices -l`: empty list. Checked `kotlinc`: not installed.
- Fetched the Play Integrity verdict and standard-request documentation on 2026-11-24 and wrote the attestation ceiling matrix and maintenance cadence into `VALIDATION.md` A15.
- Amended `DETECTION_SPEC.md` with A17 validation status and an inline claim-to-experiment map.
- Amended `TIER_DECISION.md` A16 from a one-line open-risk list to a per-risk experiment table; no IN/LATER/OUT row moved.
- Amended `ARCHITECTURE.md` with A12 validation status binding the design claims to E0/E1/E3/E4/E6/E9/E10/E11/E12/E13.

### What I found
- The dossier's statically strongest claim survives: `GameLocationDelivery.java:319-354` constructs `new Location(providerName)` and never calls `setMock`; the four DEX files have zero `isMock`/`setMock` invoke sites. E0.4 confirms the object is not marked mock; E2 still owns whether the game reads it.
- `Location(String provider)` is documented as "all values zero, no optional values", and `isMock()` is true only when marked; this is the citation E0.4 needed, not an inference from PGRazor code alone.
- Every runtime UNVERIFIED is now an experiment, but none can run: no device, no compiler, and the Tier B UI/engine exists only as stubs. E1-E14 are BLOCKED with exact device/OS/root-stack/account needs, not dropped.
- Play Integrity's optional BASIC/STRONG labels are suppressed on Android 13+ for an unlicensed app. A sideloaded APKMirror game is expected to be UNLICENSED/UNRECOGNIZED, which removes optional labels but not MEETS_DEVICE_INTEGRITY. This nuance was missing from DETECTION_SPEC A14 and is now in the ceiling note.
- Replaying a standard integrity token clears the verdict; a test harness that caches tokens would report a false failure. Recorded as a trap in VALIDATION A13.

### What surprised me
- The biggest validation gap is not the root stack; it is that the game's Play Integrity verdict is server-side and never appears in client logs. A probe measures device posture, and logcat measures token issuance, but the actual Niantic verdict remains invisible without server access. E1 is therefore split into probe posture plus client issuance, and the server verdict stays INCONCLUSIVE by construction.
- The APKMirror install path changes the appIntegrity expectation before any spoofing: an unlicensed sideload can lose optional labels while still passing device integrity. That makes "appIntegrity PLAY_RECOGNIZED" a weaker signal than the dossier implied.
- The Phase C stub tree cannot be compiled on this runbox, so "a build tool could resolve it" remains unproven. E0.6 is a BLOCKED desk item, not a pass.

### What it changes
- No dossier claim is refuted, so no in-place rewrite beyond status sections. The mock claim is narrowed to PGRazor's own object; E2 is the only path to the game-side answer.
- Tier B Detection remains uncapped for now; if E1/E12 cannot restore MEETS_DEVICE_INTEGRITY, the Phase 0 rule caps it at 2 and TIER_DECISION A11/A16 are rewritten.
- UI targets (E8/E9) and contract fields (E10/E13) are now testable claims, not prose. A fail rewrites UI_SPEC or CODE_CONTRACTS in place.
- The attestation ceiling note has a dated source (2026-11-24) and a 2027-02-24 re-check; it is a maintenance obligation, not a one-time fact.

### Amendment justification
- `DETECTION_SPEC.md` A17: the file contained runtime claims with no experiment IDs; A17 maps each to E0-E14 and states the static-only narrowing. No claim was refuted, so no earlier text was deleted.
- `TIER_DECISION.md` A16: the one-line open-risk list could not carry experiment status or consequences; A16 replaces it with the five risks, their experiments and the exact tier consequence. No IN/LATER/OUT row moved because no measurement exists.
- `ARCHITECTURE.md` A12: the design depends on delivery, gate, integrity, permission and performance assumptions that are now experiment-bound; A12 records that the architecture is still static and lists the owners.

### Revised plan
- Phase V is complete as far as this runbox allows: 6 desk checks (5 CONFIRMED, 1 BLOCKED), 14 device experiments BLOCKED and carried, 0 REFUTED.
- Next work is implementation of the Phase C stubs and a device run of E1/E2/E6/E8/E9/E10/E13 in that order; E4/E14 need an explicitly authorised staged account.
- Final Deepwork tombstone and head flip after the Phase V commit series.

## `pgrazor/research/REVERSE_ENGINEERING.md`

# PGRazor Reverse Engineering - Phases 1-2: Baseline and Target Mechanics

**Subject:** `D:\Parker\Sandbox\pgrazor-main` at `7d88c3c`, PGRazor `0.1.8`, transport frame `23`.
**Game baseline:** Pokémon GO `0.437.0`, version code `2026110902`, ARM64, Niantic-signed.
**Date:** 2026-11-23.
**Evidence class:** static only. No device, no Perfetto trace, no live attestation. Runtime behaviour is marked `UNVERIFIED`.
**Companion:** `JOURNAL.md` holds the Phase 0 scope freeze, hypothesis and scoring grid.

Citations use `path:line` for text files, `APK!entry` for package contents, `manifest:<component>` for binary AXML entries, and `IMAGE:<file>` for screenshots. A claim without a citation is `UNVERIFIED`.

---

## 1. Executive summary

PGRazor is not one product. It is two packaging modes around one control stack:

1. **Non-root** takes a clean Niantic APK/APKM, injects the PGRazor controls and runtime, re-signs the result, and replaces the Play Store copy. It refuses to build unless the input is signed with Niantic's certificate. This is the PGSharp-style modified-client model, which the Phase 0 grid calls **Tier C**.
2. **Root** leaves the game APK and its signature untouched. It ships a Zygisk module plus a separate installer app, and loads the control runtime into the unmodified game process on a rooted device. This is **Tier B**.

The codebase is a Python/CMake build, not a Gradle project. The Android controls are 147 Java files (30,933 lines) under `pgrazor/src/dev/pgrazor`; the game-facing work is split between a Java transport, compiled ART/DEX bridges, and a C++ native runtime with numbered hosts. The Java-to-native contract is a binary frame with `FRAME_VERSION = 23` and `ACTION_COUNT = 60` (`pgrazor/src/dev/pgrazor/NativeRuntimeTransport.java:36`, `:39`).

The pinned game package is an APKM: a 97.8 MB base APK with four DEX files and no native libraries, plus a 99.1 MB ARM64 split carrying 28 shared objects, dominated by `libil2cpp.so` at 253.7 MB uncompressed. Static string evidence shows the game carries a Play Integrity service, mock-location checks, root-package checks, and sensor/activity services. Presence is not proof of enforcement; call-graph work is Phase 2.

The baseline lag picture is dominated by three periodic loops: a 100 ms overlay tick, a 1 s settings/item poll, and a 1 s state checkpoint. No frame-time, battery, or thermal measurement exists yet; every performance number in this document is a static obligation, not a measurement.

---

## 2. Product matrix and build truth

### 2.1 Plain language

There is no Gradle module graph. `pgrazor/build.py` states the build is offline and uses the installed Android SDK and JDK with no Gradle download (`pgrazor/build.py:1`). Packaging is script-driven: `nonroot.py` for the modified client, `rooted.py` and `rooted_installer.py` for the root product, `native_build.py` and `art_build.py` for native and ART libraries, and `release_apk.py` to merge a validated ARM64 run into one installable APK.

| Mode | Package identity | Game APK | Signature | Tier in Phase 0 grid |
|---|---|---|---|---|
| Non-root | `com.nianticlabs.pokemongo` | Replaced by injected, re-signed build | PGRazor key, not Niantic | **C** (modified client) |
| Root | Game stays Niantic package; installer is `dev.pgrazor.root` | Untouched | Niantic signature preserved | **B** (Zygisk into stock APK) |
| Preview | `dev.pgrazor.preview` | Not present | PGRazor debug key | Tooling only, not scored |

### 2.2 Evidence

- Non-root refuses non-Niantic input: `pgrazor/nonroot.py:25` defines `NIANTIC_CERT_SHA256='944bda466eaf64be1c93896d5c8e9a454a07c8d8fcbc4adeeefb3545b335e979'`; `require_clean_game_certificate()` raises on any other digest (`pgrazor/nonroot.py:27-29`).
- Non-root injects into the supplied package: `pgrazor/nonroot.py:1` — "Package embedded controls without replacing or installing an existing game"; `docs/ARCHITECTURE.md:15` — "`nonroot.py` injects the controls and runtime into a user-supplied original game package."
- Release assembly merges only library-only splits, removes split-install requirements, and signs one APK (`docs/BUILDING.md:59`); `pgrazor/release_apk.py` docstring says resource/code splits fail closed.
- Root leaves the APK untouched: `docs/ROOTED.md:3` — separate installer `dev.pgrazor.root`, Zygisk module via Magisk 27+/KernelSU/APatch; `docs/ROOTED.md:5` — installing the module does not modify the game APK or signing certificate.
- Root runtime: `pgrazor/rooted.py` docstring — Zygisk module plus installer app, runs inside the unmodified Niantic-signed game on rooted phones; `pgrazor/rooted_installer.py` docstring — standalone installer `dev.pgrazor.root`, carries the module zip in assets, same signing key.
- Build defaults are `platforms;android-36.1` and `build-tools;36.1.0`; CI uses API 36 / Build Tools 36.0.0 (`docs/BUILDING.md:11`). The pinned NDKs are 27.3.13750724 for gameplay and 29.0.14206865 for ART (`docs/BUILDING.md:23`).
- Minimum SDK is Android 9 / API 28, but native gameplay hooks are supported only on the pinned ARM64 game build (`docs/BUILDING.md:123`).
- No `build.gradle`, `build.gradle.kts`, or `settings.gradle` exists in the checkout. The brief's Gradle assumption is contradicted by the repository layout (`README.md:59-70`) and `pgrazor/build.py:1`.

### 2.3 Consequence for the tier study

The "rooted spoofer" under study is the root product, Tier B. The non-root product is a separate Tier C data point built from the same source. Any statement about detection posture must name the mode; a claim about the root product does not transfer to the re-signed APK, and vice versa.

---

## 3. Runtime architecture

### 3.1 Plain language

The Java layer is the user interface and policy layer: settings, menu, overlay, lifecycle, location state, notifications. A typed binary transport carries settings down and events up. The compiled bridges own the game-specific integration: lifecycle, permissions, location getters, and the Unity thread. The C++ runtime owns the actual gameplay operations and gates them on leases, readiness, and verified ownership.

### 3.2 Data flow

```
SettingsPanel / QuickMenu / Pad / WorldMapDialog        (Java UI)
        |
        v
Control (persisted policy, public static bridge API)    (Java)
        |
        v
NativeRuntimeTransport  frame v23, 60 actions           (Java <-> native)
        |
        v
Compiled ART/DEX bridges (lifecycle, permission, location getters)
        |
        v
C++ manager70 -> hosts 60-71 + catch-wait58             (native)
        |
        v
Unity / libil2cpp game thread
```

- Three layers are stated at `docs/ARCHITECTURE.md:3`; Java ownership at `:5`; transport and compiled bridges at `:6`; native manager/hosts at `:7`.
- Native slots named in the source map: Routes60, shared61, quickball62, encounter63, camera64, inventory65, combat66, spin67, account68, interaction69, manager70, spawn71; catch-wait58 (`docs/ARCHITECTURE.md:48`).
- Bootstrap path: `BootstrapProvider.java`, `NativeRuntimeBootstrap.java`, native `runtime_bootstrap.cpp` and `runtime_host.cpp` (`docs/ARCHITECTURE.md:44`).
- GPS path: `GameLocationDelivery.java`, `GameLocationPermissions.java`, `NativeLocationGetters.java`, and `art/` (`docs/ARCHITECTURE.md:45`).
- Packaging path: `build.py`, `native_build.py`, `art_build.py`, `dex_bridges.py`, `nonroot.py`, `release_apk.py` (`docs/ARCHITECTURE.md:49`).

### 3.3 Transport contract

`NativeRuntimeTransport.java` fixes the wire format. The frame version and action count are compile-time constants (`pgrazor/src/dev/pgrazor/NativeRuntimeTransport.java:36`, `:39`). The constructor validates `ACTIONS.length == ACTION_COUNT` (`:153`); every snapshot writes `FRAME_VERSION` (`:383`); every read rejects a mismatched version or frame size (`:439`). A frame mismatch is therefore a hard failure, not a fallback. This matches the Phase 1 observation that the root module and the APK must be built as a pair.

---

## 4. Source map

### 4.1 Size and shape

| Metric | Value | Evidence |
|---|---:|---|
| Java files | 147 (145 top-level + 2 in `events/`) | directory enumeration |
| Java lines | 30,933 | line count |
| Art files | 5 | directory enumeration |
| Asset files | 1,054 | directory enumeration |
| Native files | 403 | directory enumeration |
| Test files | 165 | directory enumeration |
| Runtime JS files | 9 | directory enumeration |
| Zygisk sources | 1 (`zygisk/loader.cpp`) | directory enumeration |

Largest Java files by line count:

| File | Lines |
|---|---:|
| `PogoFeedDialog.java` | 1,659 |
| `Control.java` | 1,598 |
| `SettingsPanel.java` | 1,300 |
| `LiveFeedDialog.java` | 878 |
| `FeedTheme.java` | 743 |
| `WorldMapDialog.java` | 717 |
| `PogoFeedData.java` | 710 |
| `ShundoSniper.java` | 658 |
| `Pad.java` | 646 |
| `PogoFeedClient.java` | 619 |

A 1,598-line `Control.java` and a 1,300-line `SettingsPanel.java` are the main coupling risk. `docs/MAINTAINABILITY.md` exists and is the project's own review; Phase 6 must treat decomposition as a first-class migration item, not a cosmetic refactor.

### 4.2 Subsystem ownership

| Subsystem | Primary files | Responsibility |
|---|---|---|
| Settings policy | `Control.java`, `SettingsWriter.java` | Persisted state, readiness gates, public static bridge API; ordered coalesced writes |
| Accounts | `AccountProfileStore.java`, `AccountProfiles.java`, `AccountsDialog.java`, `AccountRestartActivity.java`, `AccountSessionTransaction.java`, `AccountSessionVault.java`, native `account_host.cpp` | Identity index, switching, replay journal, keystore vault |
| Runtime outcomes | `VgpController.java`, `CatchOutcomeController.java` | VGP guards/markers/notifications, catch toasts |
| Menu and overlays | `Pad.java`, `SettingsPanel.java`, `SettingsUi.java` | Attachment, launcher, joystick, overlay lifecycle, settings UI |
| Map and movement | `WorldMapDialog.java`, `MapProjection.java`, `AutoWalkPlanner.java`, `MotionEngine.java` | Viewport, gestures, selection, routes, movement |
| Tiles and POIs | `MapTileSource.java`, `MapTileCache.java`, `MapPoiLayer.java` | Bounded tile fetch/cache, POI drawing and hit testing |
| Live feed | `LiveFeedClient.java`, `LiveFeedData.java`, `LiveFeedFilters.java`, `LiveFeedDialog.java` | Feed service, data, filtering, UI |
| Bootstrap | `BootstrapProvider.java`, `NativeRuntimeBootstrap.java`, native `runtime_bootstrap.cpp`, `runtime_host.cpp` | Startup, Unity scheduling, revocation |
| GPS | `GameLocationDelivery.java`, `GameLocationPermissions.java`, `NativeLocationGetters.java`, `art/` | Location delivery, permission gates, ART getters |
| Transport | `NativeRuntimeTransport.java` | Frame v23, 60 actions, typed settings/events |
| Packaging | `build.py`, `native_build.py`, `art_build.py`, `dex_bridges.py`, `nonroot.py`, `rooted.py`, `release_apk.py` | Compile, inject, sign, assemble |

Full file table: Appendix A.

---

## 5. Manifest surface: preview versus game

### 5.1 Preview manifest

The preview is a separate, debuggable app, not the product under study (`pgrazor/AndroidManifest.xml:1-12`):

- package `dev.pgrazor.preview`, versionCode 1, versionName 0.1 (`:1`)
- minSdk 28, targetSdk 35 (`:2`)
- only `INTERNET` and `POST_NOTIFICATIONS` (`:3-4`)
- `debuggable=true`, `allowBackup=false` (`:5`)
- unexported `LogActivity` (`:6`) and `AccountRestartActivity` in `:pgrazor_restart` (`:7`)
- exported launcher `PreviewActivity` (`:8-10`)

The preview cannot validate game permissions, signature checks, Play Integrity, or Unity lifecycle. Device evidence must come from the non-root APK or the root module.

### 5.2 Game manifest (pinned APKM base)

From the binary AXML of `base.apk` (`manifest:AndroidManifest.xml`):

- 49 permissions. Location: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`. Activity: `ACTIVITY_RECOGNITION`. Foreground: `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_HEALTH`. Health Connect: `READ_STEPS`, `READ_DISTANCE`, `READ_ACTIVE_CALORIES_BURNED`, `READ_WHEELCHAIR_PUSHES`, `READ_HEALTH_DATA_IN_BACKGROUND`. Also camera, Bluetooth scan/connect/advertise, billing, contacts, and `READ_PRIVILEGED_PHONE_STATE`.
- 11 named features plus one unnamed entry. `android.hardware.location.gps` is `required=true`; camera, accelerometer, and multitouch are declared but not required.
- Application class `com.nianticproject.holoholo.libholoholo.unity.WorkManagerApplication`; `debuggable=false`, `allowBackup=true`, `extractNativeLibs=true`, `usesCleartextTraffic=true`, `requestLegacyExternalStorage=true`, `allowNativeHeapPointerTagging=false`, `appComponentFactory=CoreComponentFactory`.
- 35 activities, including exported `UnityMainActivity`; `BiometricPromptActivity`; Facebook and Google sign-in activities; billing proxies; ARCore install; Samsung IAP; UniWebView file chooser; Helpshift; Health Connect rationale; `UnityPlayerActivity`.
- 20 services, including `com.nianticlabs.background.sensor.SensorListenerService`, `com.nianticlabs.platform.niaadvsynclocation.background.LocationForegroundService`, `com.nianticlabs.background.breadcrumb.SessionManagerService`, and `com.nianticlabs.pokemongoplus.service.BackgroundService` in process `:pgp`.
- 8 providers, including `LoginContentProvider`, `KeyValueContentProvider`, `FirebaseInitProvider`, and `FileProvider`.
- 31 receivers, including `SensorBootReceiver`, `ActivityMonitorReceiver`, `VisitActivityReceiver`, `VisitDwellFenceReceiver`, geofence transition/boot receivers, `ActivityTransitionReceiver`, `CurrentActivityReceiver`, `AdventureSyncListener`, and widget receivers.

**Reading:** the game has the *capability* to observe step, activity-transition, geofence, and foreground/background context. It does not follow that every capability is used for anti-cheat. That requires Phase 2 call-graph evidence.

Full component dump: Appendix D.

---

## 6. Input package inventory

### 6.1 Plain language

Six game-derived packages are present. Only the APKM is the clean pinned baseline; the other five are modified clients used as reference material. All are ARM64, package `com.nianticlabs.pokemongo`, launcher `UnityMainActivity`.

| File | Bytes | SHA-256 | Version |
|---|---:|---|---|
| `com.nianticlabs.pokemongo_0.437.0-2026110902_1arch_..._apkmirror.com.apkm` | 169,558,773 | `5be1ff37...afebdd3` | 0.437.0 / 2026110902 |
| `HushPogo (1).apk` | 195,548,294 | `5f30d1a3...f835d1` | 0.435.2 / 2026110702 |
| `PGRazor (5).apk` | 186,207,943 | `ee122aff...28bc88` | 0.437.0 / 2026110902 |
| `pgs-delta-2.0.19.apk` | 205,170,863 | `0a7d4f88...c85284` | 0.437.0 / 2026110902 |
| `pgs1.278.2_0.437.0_FDfiy(arm64).apk` | 211,797,104 | `6bac55f6...375d55` | 0.437.0 / 2026110902 |
| `Rasiel.apk` | 200,070,055 | `db3a9249...f2cf1` | 0.435.2 / 2026110702 |

Full hashes: Appendix C.

### 6.2 APKM structure

`APK!META-INF/MANIFEST.MF` 388 B; `.SF` 509 B; `.RSA` 1,597 B; `info.json` 1,876 B; `icon.png` 260,580 B; `base.apk` 97,799,433 B; `split_config.arm64_v8a.apk` 99,084,850 B; `APKM_installer.url` 58 B.

`info.json` records: `apkm_version=5`, title `Pokémon GO 0.437.0 (arm64-v8a) (nodpi) (Android 9.0+)`, release `0.437.0`, versioncode `2026110902`, pname `com.nianticlabs.pokemongo`, post date `2026-11-16 18:13:54`, min API 28, arch `arm64-v8a`, dpi `nodpi`.

The APKM SHA-256 matches the release pin in `docs/BUILDING.md:49`; the input is the expected one.

---

## 7. Game deconstruction (static)

### 7.1 Package anatomy

`base.apk` has 2,249 entries and four DEX files:

| Entry | Bytes |
|---|---:|
| `classes.dex` | 8,167,084 |
| `classes2.dex` | 9,325,280 |
| `classes3.dex` | 9,184,180 |
| `classes4.dex` | 3,088,544 |

The base has zero native libraries. `split_config.arm64_v8a.apk` has 33 entries and 28 `.so` files. The largest are:

| Library | Bytes |
|---|---:|
| `libil2cpp.so` | 253,676,688 |
| `libholoholo.so` | 13,418,536 |
| `libNianticLabsPlugin.so` | 13,018,368 |
| `libnia-advsync-reporter-android.so` | 5,371,000 |
| `libadventuresync.so` | 4,257,800 |
| `libFirebaseCppApp-13_0_0.so` | 4,139,608 |
| `libgeouploader.so` | 3,244,248 |
| `libfmod.so` | 1,490,456 |
| `libfmodstudio.so` | 1,289,280 |
| `libc++_shared.so` | 1,253,544 |
| `libsqlite3.so` | 969,392 |

Remaining objects include ARCore, Unity, swappy, resonance audio, and Quago. `libil2cpp.so` is 79.6% of the split's uncompressed library bytes; this is the main reversing target and the main reason a full native audit is out of scope for Phase 1.

### 7.2 Play Integrity and Firebase App Check

**Plain language:** the game ships Google Play Integrity code. The DEX names a `PlayIntegrityService`, request/response callbacks, a standard token provider, and cooldown constants. A native Firebase library also names App Check Play Integrity providers. Whether every login/session path requires a passing token is not established here.

**Evidence (DEX string table):**

- `classes2.dex`: class descriptor `Lcom/nianticlabs/nia/platform/PlayIntegrityService;`, nested `$1`, `$PlayIntegrityRequest`, `$OnAttestSuccess`, `$OnAttestFailure`, and synthetic lambdas.
- `classes2.dex`: `prepareIntegrityToken`, `handleAttestRequest`, `attest() nonce = `, `Success! PlayIntegrity response token:`, `Integrity API throttled; in cooldown`, `StandardIntegrityTokenProvider not set`, `Timed out waiting for Integrity token provider`, `INITIAL_INTEGRITY_COOLDOWN_MS`, `MAX_INTEGRITY_COOLDOWN_MS`.
- `classes3.dex`: `com.google.android.play:integrity@@1.2.0`, `IntegrityManagerFactory`, `StandardIntegrityManager`, `Integrity Token Provider Exception`, Play Core error URLs.
- `split_config.arm64_v8a.apk!lib/arm64-v8a/libFirebaseCppApp-13_0_0.so`: `PlayIntegrityProviderFactory`, `AppAttestProviderFactory` (Firebase App Check symbols).

**What this proves:** the capability is compiled into the client, and the standard Play Integrity provider is present. **What it does not prove:** request cadence, nonce source, whether failures block gameplay, or whether the server independently requires device integrity. Those are Phase 2 questions.

### 7.3 Mock-location handling

**Plain language:** the game contains the standard Android mock-location API strings, including a reflection-style accessor name. That is consistent with checking `Location.isFromMockProvider()`. It is not proof that the check runs on the live location path or that it feeds a server signal.

**Evidence:**

- `classes*.dex`: `isFromMockProvider` (4 occurrences), `setIsFromMockProvider`, `getSetIsFromMockProviderMethod`, `mockLocation`, `isMock`, `EXTRA_IS_MOCK`.

`getSetIsFromMockProviderMethod` is a method-name string, not a framework symbol; the likely pattern is a cached `Method` used reflectively. Phase 2 must locate the enclosing class and its callers.

### 7.4 Root and tamper indicators

**Plain language:** the game embeds common root-manager package names, an Xposed marker, and a `ro.debuggable` check string. These are cheap client-side signals, not a full integrity system. The stronger gate remains Play Integrity.

**Evidence:**

- `classes2.dex`: `com.topjohnwu.magisk`, `com.koushikdutta.superuser`, `com.thirdparty.superuser`, `magisk`, `popTrace`, `ro.debuggable`.
- `classes3.dex`: `XPOSED`.

`popTrace` is a common anti-debug/anti-hook probe name; its actual implementation and trigger conditions are Phase 2 work.

### 7.5 Sensor, activity, and location surface

**Plain language:** the manifest asks for step, distance, calories, wheelchair-push, activity-recognition, background location, and foreground-service permissions. It declares a sensor listener service, an activity monitor, activity-transition receivers, geofence receivers, and a location foreground service. This is enough plumbing to cross-check movement against device motion if the code chooses to.

**Evidence:** permissions and components in §5.2; exact AXML entries in Appendix D.

**Caveat:** declared components can be legacy, disabled by server config, or used only for Adventure Sync. Presence is a capability statement.

### 7.6 Signature and certificate

- The clean input certificate SHA-256 is pinned at `pgrazor/nonroot.py:25` (`944bda46...b335e979`). The non-root builder rejects any other digest (`pgrazor/nonroot.py:27-29`).
- The root product does not touch the APK signature (`docs/ROOTED.md:5`).

The non-root output is necessarily signed with a different key, so any server-side certificate pin on the Play Store signing identity sees a different app. This is a Tier C structural risk, not a bug.

---

## 8. Screenshot corpus

### 8.1 Inventory

186 JPEG images, all 720×1600:

| Corpus | Images | Presumed subject |
|---|---:|---|
| `Original_app/` | 24 | Unmodified game / baseline UI |
| `pg_delta/` | 49 | PG Delta feature surface |
| `Pg_razor/` | 35 | PGRazor feature surface |
| `PG_Sharp/` | 16 | PGSharp feature surface |
| `rasiel/` | 62 | Rasiel feature surface |

All filenames are WhatsApp exports (`WhatsApp Image 2026-11-23 at 7.50–7.54 PM...jpeg`) with no semantic label. The corpus cannot be queried by filename. Phase 3 needs a visual coding pass: open each image, record the visible screen, controls, and any text, then index it by feature. Full listing: Appendix B.

### 8.2 What the corpus can and cannot support

- It can support UI/feature-surface claims ("this app exposes a route editor") when a screenshot clearly shows the control.
- It cannot support detection or server-behaviour claims.
- It cannot establish version numbers unless the screen shows them.
- The five corpora are not the same game version: HushPogo and Rasiel are 0.435.2, the others 0.437.0. Feature comparisons must state the version.

---

## 9. Baseline lag audit (static)

### 9.1 Periodic work

| Loop | Period | Work | Evidence |
|---|---:|---|---|
| Overlay tick | 100 ms | Cooldown text, local time, launcher dot, encounter berry, quick menu, settings refresh | `pgrazor/src/dev/pgrazor/Pad.java:372` (Runnable), `:400` (`handler.postDelayed(this, 100)`) |
| Item dialog poll | 1,000 ms | `Control.requestItemCatalog()`, populate rows, status | `pgrazor/src/dev/pgrazor/SettingsPanel.java:1116` |
| State checkpoint | ≤1,000 ms | Queue a snapshot on the daemon `stateWriter` | `pgrazor/src/dev/pgrazor/Control.java:1092-1097`; writer at `:424` |
| Feed search gap | 10,000 ms | Pause between IV/GL/UL searches | `pgrazor/src/dev/pgrazor/PogoFeedDialog.java:966` |

The 100 ms overlay tick is the most obvious frame-risk source: it runs on the UI handler and touches multiple views every tick (`Pad.java:372-400`). The item poll and checkpoint are off the render path by design, but both can produce disk or binder work that competes with the game.

### 9.2 Disk and threading profile (static counts)

| Pattern | Count |
|---|---:|
| `synchronized` | 423 |
| `postDelayed` | 47 |
| `new Thread` | 26 |
| `Executors.` | 10 |
| `runOnUiThread` | 5 |
| `Thread.sleep` | 2 |
| `FileInputStream` | 15 |
| `FileOutputStream` | 20 |
| `readAllBytes` | 4 |
| `System.loadLibrary` | 0 |

`System.loadLibrary` is absent because native loading goes through the project's own loader, not the framework helper. The 423 `synchronized` sites are not automatically a problem; they are a map of contention candidates for a trace.

### 9.3 Persistence path

State reads and writes are explicit:

- state read under `StrictMode.allowThreadDiskReads` at `pgrazor/src/dev/pgrazor/Control.java:1124`
- settings read at `:1203`
- settings export read at `:1334`
- checkpoint queue at `:1092-1097`

`SettingsWriter` is documented as ordered, coalesced, and off the caller thread, with a bounded one-second flush on backgrounding (`docs/ARCHITECTURE.md:86`). A failed flush aborts a reload; abrupt process death can lose the latest unflushed change (`docs/ARCHITECTURE.md:86`). That is a data-correctness property to preserve in any migration.

### 9.4 Measurement status

No ADB device and no Perfetto capture were available in this pass. Frame time, jank, battery, and thermal impact are **UNVERIFIED**. The static obligations above are hypotheses to test, not findings. Phase 1 cannot rank the performance axis of the tier grid on measurement; it can only rank structural risk.

---

## 10. Open questions and Phase 1 exit

### 10.1 Questions that block a detection verdict

1. **Play Integrity enforcement:** which request path, cadence, nonce source, and failure behaviour? Does a failed token block login, gameplay, or only social features?
2. **Mock-location call graph:** where is `isFromMockProvider` called, and does the result feed a local block or a server payload?
3. **Root detection execution:** are the Magisk package strings and `popTrace` reachable from the startup path, or dead legacy code?
4. **Location delivery:** which path actually supplies Unity's location — `GameLocationDelivery`, `NativeLocationGetters`, or an ART getter hook? What is the fallback order?
5. **Sensor cross-check:** are step/activity/geofence signals used for anti-cheat, or only Adventure Sync and social features?
6. **Server authority:** is cooldown client-authoritative, server-authoritative, or mixed? What does the client send as its movement evidence?
7. **Signature posture:** does the server pin the Play Store certificate, or only the package name/version? This determines the Tier C ceiling.
8. **Runtime cost:** what is the actual frame-time delta of the 100 ms overlay tick and the 1 s checkpoint on the pinned device class?

### 10.2 Phase 1 exit statement

Phase 1 establishes the build truth, the two product modes, the Java/native boundary, the game package anatomy, the static attestation/sensor surface, and the periodic-work baseline. It does **not** establish runtime behaviour, enforcement, or performance. Phase 2 must be a call-graph and protocol phase, not more inventory.

### 10.3 Plan revision after Phase 1

- Add a **DEX call-graph pass** for `PlayIntegrityService`, the mock-location wrapper, root checks, and the location provider path. String presence alone is too weak for the detection score.
- Add a **native symbol triage** for `libil2cpp.so` and `libholoholo.so`: imports, JNI entry points, Unity icalls, and any certificate/integrity symbols. Do not attempt a full decompilation in Phase 2.
- Keep the **screenshot visual coding** for Phase 3; do not infer features from filenames.
- Defer **Perfetto/device measurement** until a device is attached; do not fabricate performance scores.
- Record in the journal that the "repo is Gradle" assumption is dead, and that the non-root product is Tier C while the root product is Tier B.

---

## 11. Phase 2 - Target client mechanics

### 11.1 Evidence classes and limits

Phase 2 uses four evidence classes:

1. **Repo Java source** - cited as `path/file.java:line`.
2. **Game DEX bytecode** - cited as `base.apk!/classesN.dex`, class descriptor, method name and descriptor. There are no source line numbers in the shipped APK.
3. **Game native strings** - cited as `split_config.arm64_v8a.apk!/lib/arm64-v8a/<name>.so`, ASCII string file offset `0x...`. An offset proves a string or symbol exists; it does not prove control flow.
4. **Unity C# metadata** - cited as `base.apk!/assets/bin/Data/Managed/Metadata/global-metadata.dat`, string offset `0x...`.

No device was attached during Phase 2 (`adb devices -l` empty), so every runtime claim below is marked `UNVERIFIED` unless it is directly visible in code or bytes.

### 11.2 How PGRazor delivers location without `LocationManager`

#### Game-side receiver

The game does not expose a public location setter. Its internal path is:

`Lcom/nianticlabs/nia/location/NianticLocationManager;->notifyLocationUpdate(Ljava/lang/String; Landroid/location/Location; Lcom/nianticlabs/nia/contextservice/ServiceStatus;)V`

That method calls the private native bridge:

`Lcom/nianticlabs/nia/location/NianticLocationManager;->nativeLocationUpdate(Ljava/lang/String; Landroid/location/Location; I Landroid/content/Context;)V`

with `ServiceStatus.ordinal()` as the third argument. Evidence: `base.apk!/classes2.dex`, method dump for `notifyLocationUpdate`; the invoke target is `nativeLocationUpdate` with `v3, v4, v5, v1`.

`notifyLocationUpdate` has two DEX callers:

- `NianticLocationManager.access$100(...)`, the provider-listener callback path.
- `NianticLocationManager.addLocationProvider(...)`, the provider-registration path.

#### PGRazor-side sender

`GameLocationDelivery.initialize()` reflects on the same class and resolves:

- class `com.nianticlabs.nia.location.NianticLocationManager`
- nested listener `NianticLocationProvider$ProviderListener`
- private method `nativeLocationUpdate(String, Location, int, Context)`
- fields `providers`, `callbackLock`, `nativeClassPointer`
- `ContextService.getServiceHandler`

Evidence: `pgrazor/src/dev/pgrazor/GameLocationDelivery.java:87-115`. The docstring at `:17-41` states the class never installs a hook and is driven by four private `ContextService` dispatch hooks.

`deliver()` builds a fresh `android.location.Location` and populates it from the control state:

- provider name: preserved from the original callback
- latitude, longitude, speed, bearing: `Control` values (`:326-329`)
- altitude: `10` (`:330`)
- accuracy: `5` (`:331`)
- time: `System.currentTimeMillis()` (`:332`)
- elapsed realtime: `SystemClock.elapsedRealtimeNanos()` (`:333`)

It then invokes `nativeLocationUpdate(current, providerName, fix, 3, context)` (`:343`). The proxy returns `true` only when the synthetic update was sent, and suppresses the original provider callback in that case (`:316-318`, `:379-430`).

The tick is a `Runnable` reposted every 1000 ms (`GameLocationDelivery.java:107`; docstring `:35`). Lifecycle is `start/resume/pause/stop/shutdown` (`:119-170`), driven by `GameBridgeDispatch` (`:83-86`, `:95-96`, `:129-143`, `:146-158`) from `BootstrapProvider.java:60` before Unity starts.

#### Getter hooks

`NativeLocationGetters.install()` ART-hooks four `android.location.Location` getters (`:23-31`):

- `getLatitude`
- `getLongitude`
- `getSpeed`
- `getBearing`

`Handler.invoke` returns `Control.latitude()/longitude()/speed()/bearing()` while `Control.active()` (`:47-58`). When spoofing is off it calls the original getter and, for latitude/longitude, reports the real coordinate through `Control.observeRealCoordinate` (`:59-67`).

`RootedHooks.java:29-42` installs the game-side dispatch hooks, including `ContextService.invokeOnStart/invokeOnResume/invokeOnStop/invokeOnPause` and Unity `W.handleMessage` for the render loop. `:70` deoptimizes a packaged list of location callers, read from `pgrazor/rooted/location-callers.txt` (`:128-147`), because ART may inline the getters (`:19-21`).

#### Permission synthesis

`GameLocationPermissions` never grants a real OS permission and never hooks a `Context` grantor (`:6-17`). It answers the game's own permission checks:

- `locationPermission()` returns true only for `FINE`/`COARSE` while `Control.desiredEnabled()` (`:88-90`).
- `permissionStatus()` returns `GRANTED_IN_USE` for `LOCATION` and `GRANTED_ALWAYS` for `PRECISE_LOCATION` (`:96-99`).
- Adventure Sync dialogs are declined while spoofing (`:109-132`).

`RootedHooks.java:31-33` hooks Unity `hasUserAuthorizedPermission`, `UnityAndroidPermissions.IsPermissionGranted` and Niantic `InternalPermissionManager.permissionStatus`, routing them to `GameBridgeDispatch` (`:93-99`).

#### What this means for detection

- The synthetic fix is an app-constructed `Location`, not a `LocationManager` injection. `Location.isFromMockProvider()` is therefore false by default, and PGRazor never calls `LocationCompat.setMock`.
- The fix carries a constant altitude of `10 m` and accuracy of `5 m`. A real provider stream normally varies both.
- The provider name is preserved, so provider-string checks alone see a normal value.
- Time and `elapsedRealtimeNanos` are real, so clock-skew checks see normal values.
- The game's own provider callback is suppressed only after a successful synthetic send, so a failed send falls back to the real provider rather than producing a gap.

### 11.3 Play Integrity: Java bridge, native verdict

The game ships `Lcom/nianticlabs/nia/platform/PlayIntegrityService;` in `classes2.dex`. The class is a thin bridge; it does not decide whether the token is acceptable.

**Construction.** `<init>(Context, long)` calls `IntegrityManagerFactory.createStandard(context)` and then `initTokenProvider()`. Evidence: `classes2.dex`, method dump for `PlayIntegrityService;-><init>`.

**Provider preparation.** `initTokenProvider()`:

- returns early if a provider already exists
- checks `integrityCooldownUntilMs` and, while cooling down, sets an `ApiException` with status `-8` and message `"Integrity API throttled; in cooldown"`
- uses `tokenProviderRequestInFlight` to avoid parallel prepares
- reads `nativeGetGCPProjectNumber()`
- calls `StandardIntegrityManager.prepareIntegrityToken(PrepareIntegrityTokenRequest.builder().setCloudProjectNumber(Long.parseLong(projectNumber)).build())`
- attaches success/failure listeners

Evidence: `classes2.dex`, method dump for `initTokenProvider`; strings `"Integrity API throttled; in cooldown"`, `"StandardIntegrityTokenProvider not set"`, `"Timed out waiting for Integrity token provider"`, `"INITIAL_INTEGRITY_COOLDOWN_MS"`, `"MAX_INTEGRITY_COOLDOWN_MS"`.

**Attestation request.** `attest(String nonce)` creates a `PlayIntegrityRequest`, offers it to `mRequestQueue`, and calls `handleAttestRequest()`. `handleAttestRequest()` posts `PlayIntegrityService$1` to the service handler. `run()` polls the queue, builds a `StandardIntegrityTokenRequest` with `setRequestHash(nonce)`, calls `StandardIntegrityTokenProvider.request(...)`, and attaches `OnAttestSuccess` / `OnAttestFailure`.

**Success path.** `OnAttestSuccess.onSuccess(token)` reads `token.token()` and calls `attestResponse(nonce, token, true, 0, null)`.

**Failure path.** `OnAttestFailure.onFailure(exception)` extracts `ApiException.getMessage()` and `getStatusCode()` when available, otherwise the plain exception message, and calls `attestResponse(nonce, message, false, statusCode-or-0, message)`.

**Native handoff.** `attestResponse(...)` enters `callbackLock` and calls `nativeAttestResponse(String, String, boolean, int, String)`. The Java layer never inspects the token and never stores a pass/fail result.

**Call direction.** `PlayIntegrityService` has no DEX constructor caller and `attest(String)` has no DEX invoke site. Both are driven from native code (JNI), consistent with the `nativeGetApiKey` / `nativeGetGCPProjectNumber` native methods and the presence of `PlayIntegrityService` only as a bridge class.

**Second integrity path.** `libFirebaseCppApp-13_0_0.so` contains `Firebase_AppCheck_CSharp_PlayIntegrityProviderFactoryInternal_CreateProvider`, `firebase::app_check::PlayIntegrityProviderFactory`, and `play_integrity_provider_factory` JNI helpers. This is Firebase App Check, separate from the Niantic `PlayIntegrityService` path.

**Consequence.** A client-side "Play Integrity passed" claim is not observable in Java. The client obtains a token and hands it to native; the verdict is made in native or on the server. Hooking the Java `attestResponse` return value would not prove the server accepts the token.

### 11.4 Root and tamper detection: Quago

The game bundles the Quago SDK (`com.quago.mobile.sdk`, SDK version string `1.15.1`) and its native helper `libQuagoTool.so`.

**Native root helper.** `split_config.arm64_v8a.apk!/lib/arm64-v8a/libQuagoTool.so` exports:

- `Java_com_quago_mobile_sdk_root_QuagoRootDetectionNative_setLogLevel` at `0x4bd`
- `Java_com_quago_mobile_sdk_root_QuagoRootDetectionNative_checkForRoot` at `0x540`
- library name `libQuagoTool.so` at `0x5bb`
- `QuagoRoot` at `0x6be`

**Java root checks.** `Lcom/quago/mobile/sdk/y0;->a()Z` checks, in one method:

- dangerous props: `ro.debuggable = 1`, `ro.secure = 0` via `Runtime.exec("getprop")`
- `su` via `which su`
- RW mount paths via `Runtime.exec("mount")`
- `Build.TAGS` containing `test-keys`
- native `QuagoRootDetectionNative.checkForRoot(...)`
- package/string `magisk`

Evidence: `classes2.dex`, method dump for `y0;->a()Z`; strings `"ro.debuggable"`, `"ro.secure"`, `"getprop"`, `"mount"`, `"which"`, `"test-keys"`, `"magisk"`, `"checkForRootNative"`, `"We could not load the native library to test for root"`.

`Lcom/quago/mobile/sdk/h;-><clinit>` seeds package-name checks including:

- `com.topjohnwu.magisk`
- `com.kingroot.kinguser`
- `com.kingo.root`
- `com.smedialink.oneclickroot`
- `com.zhiqupk.root.global`
- `com.alephzain.framaroot`
- `org.meowcat.edxposed.manager`
- `/system/usr/we-need-root/`

Evidence: `classes2.dex`, method dump for `h;-><clinit>`.

**Initialization path.** `Lcom/quago/mobile/sdk/n0;->handleMessage` initializes Quago, calls `y0.a()`, writes the result into `z0.c`, and logs `isRooted = %s`. The Java `Quago.initialize(Activity, QuagoSettings)` has no DEX caller outside the SDK, and the Activity lifecycle callbacks are registered by the SDK's own `y` lifecycle class. The caller is therefore native, not Java.

**Unity integration.** The C# metadata and serialized assets contain:

- `Quago`, `QuagoCallback`, `QuagoSettings`, `QuagoFlavor`, `QuagoQueryMaxCount`, `QuagoTokenCallback`, `QuagoPlayerPrefs` (`global-metadata.dat`, offsets `0x1379d7`-`0x138149`)
- `com.quago.mobile.sdk` (`global-metadata.dat`, `0x13e258`)
- `QuagoAndroid`, `QuagoLoggerJava`, `QuagoPlayerPrefs`, `QuagoSettings` (`globalgamemanagers.assets.split0`, offsets `0x46834`, `0x692a4`, `0x792b4`, `0xb9714`)

**Server-visible identifier.** `libholoholo.so` contains the protobuf field name `quago_player_id` at `0x500d4e`, `ClientPlayerProto.quago_player_id` at `0x531594`, and the field-list string at `0xcab8f0`. Quago therefore produces an identifier that is carried in the player proto, not just a local boolean.

**Consequence.** Root detection is not a hypothetical string scan. It is a bundled SDK with Java checks, a native checker, lifecycle integration and a server-visible player field. Whether a root finding blocks login, actions or only contributes telemetry is server-side and is `UNVERIFIED` without a controlled device/server experiment.

### 11.5 Mock-provider handling: the Java layer never asks

`classes.dex` contains `androidx.core.location.LocationCompat`:

- `isMock(Location)` branches on API 31: `LocationCompat$Api31Impl.isMock(location)` on 31+, otherwise `Location.isFromMockProvider()`.
- `setMock(Location, boolean)` uses the reflected hidden method `getSetIsFromMockProviderMethod`.

The strings `isFromMockProvider`, `getSetIsFromMockProviderMethod`, `setIsFromMockProvider` and `mockLocation` in the DEX all belong to this AndroidX utility class, not to Niantic code.

DEX invoke scan result: `LocationCompat.isMock` and `LocationCompat.setMock` have **zero invoke sites** in all four DEX files. No class under `com/nianticlabs/` or `com/nianticproject/` calls either method.

PGRazor constructs the replacement fix with `new Location(providerName)` and never calls `LocationCompat.setMock`. On Android 31+, `Location.isMock()` reads the `isMock` flag, which is false for an app-constructed `Location`; below 31, `isFromMockProvider()` reads the same flag.

**Consequence.** Phase 0 belief 5 ("mock-provider status is directly observable") is not supported at the Java layer. The game may still inspect `Location` flags from native il2cpp or compare fixes against sensor/server data; that path is `UNVERIFIED`.

### 11.6 Cooldown: server fields, client estimate

The game's protobuf/native strings include:

- `cooldown_duration_ms` (`libholoholo.so`, `0x4c77bc`)
- `cooldown_complete` (`0x4aacc8`, `0x4ab89a`)
- `cooldown_complete_timestamp_ms` (`0x4b4417`)
- `cooldown_complete_ms` (`0x4ffb14`)
- `cooldown_finish_ms` (`0x4d037b`)
- `cycle_cooldown_duration_ms` (`0x51f7cc`), `default_cycle_cooldown_duration_ms` (`0x51f9b2`), `custom_cycle_cooldown_duration_ms` (`0x51fccb`)

These are payload/settings field names, not a client distance-to-duration table. No such table was found in the game's Java or native strings.

PGRazor's own table is explicitly labelled as an estimate: `pgrazor/src/dev/pgrazor/CooldownState.java:3` says "Local estimate from PGSharp's published distance chart; not server state." `MAX` is at `:5`, the `KM`/`MIN` arrays at `:6-7`, and `duration()` at `:15`. `Cooldown.java:29` is the local action recorder.

**Consequence.** The server sends cooldown duration/completion fields and can reject or defer actions regardless of the client estimate. PGRazor's cooldown UI is advisory; it cannot make an action valid server-side.

### 11.7 Encounter, scan, IV and shiny

**RPC surface in `libholoholo.so`:**

| RPC/proto | Evidence |
|---|---|
| `GetMapObjects` | `0x3028e5`; `GetMapObjectsProto` `0x2c5ef2`; `GetMapObjectsOutProto` `0x2c5fd0` |
| `FortDetails` | `0x3028d9`; `FortDetailsProto` `0x2b59de`; `FortDetailsOutProto` `0x2b5a05` |
| `FortSearch` | `0x2b7d04`; `FortSearchProto` `0x2b5856`; `FortSearchOutProto` `0x2b58e9` |
| `Encounter` | `EncounterOutProto` `0x2b40d4`; `EncounterSettingsProto` `0x2b84a4`; `EncounterTutorialComplete` `0x30295d` |
| `CatchPokemon` | `0x2b7cb6`; `CatchPokemonProto` `0x2b4257`; `CatchPokemonOutProto` `0x1f1442` |
| `GymGetInfo` | `0x302a9a`; `GymGetInfoProto` `0x2c677a`; `GymGetInfoOutProto` `0x2c6796` |
| `GetPlayer` | `0x3027d3`; `GetPlayerProto` `0x304cde`; `GetPlayerOutProto` `0x304d24` |
| `GetInventory` | `0x49e460`; `GetInventoryProto` `0x29bde8`; `GetInventoryResponseProto` `0x29be16` |
| `DownloadSettings` | `0x3027f2`; `DownloadSettingsActionProto` `0x49e7a1`; `DownloadSettingsResponseProto` `0x49e7d5` |

**Scan throttles and radius.** `libholoholo.so` contains:

- `GetMapObjectsMinRefreshSeconds` (`0x307f2e`)
- `GetMapObjectsMaxRefreshSeconds` (`0x307f4d`)
- `GetMapObjectsMinDistanceMeters` (`0x307f6c`)
- `GetMapObjectsRadiusMeters` (`0x309f7d`)
- `GetMapObjectsS2Level` (`0x309f68`)
- `GetMapObjectsSubscribeMinIntervalMs` (`0x309fb3`)
- `EnableGetMapObjects` (`0x309f54`)

These are settings keys, so scan cadence, radius and S2 level are server-configured rather than client-chosen. A client can request outside them, but the server is the authority.

**Encounter range and IV.** `libholoholo.so` contains `EncounterRangeMeters` (`0x2e4b31`) and `ServerAllowableEncounterRangeMeters` (`0x2e4b46`), plus `RaidEncounterGuaranteedIndividualValues` (`0x2b91cf`). The Pokemon data proto fields are `individual_attack` (`0x4b5466`), `individual_defense` (`0x4b5481`), `individual_stamina` (`0x4b549d`) and `cp_multiplier` (`0x4b54b9`). Encounter identity fields are `encounter_id` (`0x4b8678`) and `spawnpoint_id` (`0x4c6dd0`).

**Shiny.** `libholoholo.so` contains `shiny_rate` (`0x4b634c`), `captured_shiny` (`0x4b68c7`), `encountered_shiny` (`0x4b698b`), `IsEncounteredPokemonShiny` (`0x1f8bc3`) and `EncounteredShiny` (`0x2e3472`). The C# metadata contains `is_shiny` at `0xfd319`. These are server/encounter attributes and player statistics, not a client reroll control.

**Consequence.** IVs become visible in the encounter response; the client does not compute them from a local table. Shiny is set by the encounter response/server. Scan radius and refresh are settings, so a spoofed client that exceeds them is asking the server to reject or rate-limit, not bypassing a local check.

### 11.8 Sensors and activity recognition

The game manifest requests `ACTIVITY_RECOGNITION` and the health permissions `READ_STEPS`, `READ_DISTANCE`, `READ_ACTIVE_CALORIES_BURNED`, `READ_WHEELCHAIR_PUSHES` and `READ_HEALTH_DATA_IN_BACKGROUND`, plus `FOREGROUND_SERVICE_LOCATION` and `FOREGROUND_SERVICE_HEALTH` (Appendix D).

Components that can observe motion:

- service `com.nianticlabs.background.sensor.SensorListenerService`
- receiver `com.nianticlabs.background.sensor.SensorBootReceiver`
- receiver `com.nianticlabs.background.awareness.ActivityMonitorReceiver`
- receiver `com.nianticlabs.background.awareness.VisitActivityReceiver`
- receiver `com.nianticlabs.platform.niaadvsynclocation.awareness.activitymonitoring.broadcastreceiver.ActivityTransitionReceiver`
- receiver `...CurrentActivityReceiver`
- receiver `com.nianticlabs.platform.niaadvsyncfitness.AdventureSyncListener`

C# metadata and native strings include `StepCounter` (`global-metadata.dat`, `0x3dfc5c`), `AndroidStepCounter` (`0x3e94e2`), `accelerometer` (`0x11a309`), and gyroscope camera settings (`0x1b669a`, `0x1d0da2f`).

No static evidence was found that the game cross-checks spoofed coordinates against accelerometer, gyroscope, magnetometer, step cadence or altitude in Java. The capability exists; the anti-cheat use is `UNVERIFIED`.

### 11.9 Phase 2 exit and belief changes

| Phase 0 belief | Phase 2 result | Status |
|---|---|---|
| Primary gate is Play Integrity device/strong | Java bridge confirmed: nonce in, token out, native `nativeAttestResponse`; Firebase App Check has a second Play Integrity provider | Bridge confirmed, verdict/gating `UNVERIFIED` |
| Zygisk/Magisk leaks via bootloader, mounts, hook pages, package visibility | Quago checks props, `su`, RW mounts, `test-keys`, native root, Magisk and root-manager packages; `quago_player_id` is a player proto field | Checks confirmed, runtime gating `UNVERIFIED` |
| Client cross-checks location against sensors | Sensor/activity services and step-counter code exist; no Java cross-check found | Capability confirmed, use `UNVERIFIED` |
| Server-side behavioural analysis is the long-term detector | Cooldown, scan radius/refresh, encounter range, IV and shiny are server payload/settings fields; Quago ID is server-visible | Supported, algorithm `UNVERIFIED` |
| Mock-provider status is directly observable | AndroidX `LocationCompat.isMock/setMock` have zero game invoke sites; PGRazor constructs `Location`, so the mock flag is false by default | Contradicted at Java layer; native path `UNVERIFIED` |

Phase 2 closes the PGRazor-side location, permission and integrity transport paths. It does not close native il2cpp enforcement, server acceptance rules, runtime Quago execution or Play Integrity verdict handling. Those remain Phase 4/5 questions and must not be presented as proven.

## Appendix A - Java source map (147 files)

Source: direct enumeration of `pgrazor/src/dev/pgrazor` and `pgrazor/src/dev/pgrazor/events`.

| # | File | Lines | Package |
|---:|---|---:|---|
| 1 | `AccountCommandState.java` | 40 | `dev.pgrazor` |
| 2 | `AccountProfileData.java` | 40 | `dev.pgrazor` |
| 3 | `AccountProfiles.java` | 228 | `dev.pgrazor` |
| 4 | `AccountProfileStore.java` | 498 | `dev.pgrazor` |
| 5 | `AccountRestartActivity.java` | 189 | `dev.pgrazor` |
| 6 | `AccountsDialog.java` | 65 | `dev.pgrazor` |
| 7 | `AccountSessions.java` | 63 | `dev.pgrazor` |
| 8 | `AccountSessionTransaction.java` | 153 | `dev.pgrazor` |
| 9 | `AccountSessionVault.java` | 309 | `dev.pgrazor` |
| 10 | `AutomationPanel.java` | 206 | `dev.pgrazor` |
| 11 | `AutoRaid.java` | 92 | `dev.pgrazor` |
| 12 | `AutoRaidDialog.java` | 273 | `dev.pgrazor` |
| 13 | `AutoRaidPreferences.java` | 194 | `dev.pgrazor` |
| 14 | `AutoWalkDialog.java` | 387 | `dev.pgrazor` |
| 15 | `AutoWalkPlanner.java` | 97 | `dev.pgrazor` |
| 16 | `BatchEvolutionSettings.java` | 251 | `dev.pgrazor` |
| 17 | `BerryOverlay.java` | 51 | `dev.pgrazor` |
| 18 | `BerryPriority.java` | 29 | `dev.pgrazor` |
| 19 | `BerryPriorityPicker.java` | 77 | `dev.pgrazor` |
| 20 | `BootstrapProvider.java` | 385 | `dev.pgrazor` |
| 21 | `BuddyEmotionPreferences.java` | 68 | `dev.pgrazor` |
| 22 | `BuddyEmotionSettings.java` | 130 | `dev.pgrazor` |
| 23 | `CameraHeadingState.java` | 51 | `dev.pgrazor` |
| 24 | `CameraSteering.java` | 46 | `dev.pgrazor` |
| 25 | `CatchChance.java` | 59 | `dev.pgrazor` |
| 26 | `CatchOutcomeController.java` | 89 | `dev.pgrazor` |
| 27 | `ChoiceList.java` | 66 | `dev.pgrazor` |
| 28 | `Control.java` | 1598 | `dev.pgrazor` |
| 29 | `Cooldown.java` | 71 | `dev.pgrazor` |
| 30 | `CooldownState.java` | 20 | `dev.pgrazor` |
| 31 | `CoordinateClipboard.java` | 27 | `dev.pgrazor` |
| 32 | `CoordinateInput.java` | 26 | `dev.pgrazor` |
| 33 | `DialogLifecycle.java` | 30 | `dev.pgrazor` |
| 34 | `EncounterCounter.java` | 77 | `dev.pgrazor` |
| 35 | `EncounterWindow.java` | 68 | `dev.pgrazor` |
| 36 | `FeedChooser.java` | 21 | `dev.pgrazor` |
| 37 | `FeedTheme.java` | 743 | `dev.pgrazor` |
| 38 | `FeedUi.java` | 120 | `dev.pgrazor` |
| 39 | `GameBridgeDispatch.java` | 160 | `dev.pgrazor` |
| 40 | `GameGoogleSignIn.java` | 316 | `dev.pgrazor` |
| 41 | `GameLocationDelivery.java` | 487 | `dev.pgrazor` |
| 42 | `GameLocationPermissions.java` | 191 | `dev.pgrazor` |
| 43 | `GameRoutesController.java` | 466 | `dev.pgrazor` |
| 44 | `GameRoutesDetailsDialog.java` | 165 | `dev.pgrazor` |
| 45 | `GameRoutesDialog.java` | 163 | `dev.pgrazor` |
| 46 | `GameRoutesOverlay.java` | 53 | `dev.pgrazor` |
| 47 | `GameRoutesPathView.java` | 92 | `dev.pgrazor` |
| 48 | `GiftBatchDialog.java` | 82 | `dev.pgrazor` |
| 49 | `GiftBatchSettings.java` | 173 | `dev.pgrazor` |
| 50 | `GoogleAuthActivity.java` | 57 | `dev.pgrazor` |
| 51 | `GoogleBrowserAuth.java` | 435 | `dev.pgrazor` |
| 52 | `GpxCodec.java` | 335 | `dev.pgrazor` |
| 53 | `GpxDocuments.java` | 95 | `dev.pgrazor` |
| 54 | `GpxRoute.java` | 53 | `dev.pgrazor` |
| 55 | `GpxRouteDialog.java` | 374 | `dev.pgrazor` |
| 56 | `GpxStore.java` | 126 | `dev.pgrazor` |
| 57 | `GymAutomationPreferences.java` | 67 | `dev.pgrazor` |
| 58 | `GymAutomationSettings.java` | 157 | `dev.pgrazor` |
| 59 | `GymFeedOverlay.java` | 78 | `dev.pgrazor` |
| 60 | `Hotspots.java` | 56 | `dev.pgrazor` |
| 61 | `HotspotsDialog.java` | 62 | `dev.pgrazor` |
| 62 | `LiveFeedClient.java` | 290 | `dev.pgrazor` |
| 63 | `LiveFeedData.java` | 464 | `dev.pgrazor` |
| 64 | `LiveFeedDialog.java` | 878 | `dev.pgrazor` |
| 65 | `LiveFeedFilterDialog.java` | 467 | `dev.pgrazor` |
| 66 | `LiveFeedFilters.java` | 268 | `dev.pgrazor` |
| 67 | `LiveFeedIcons.java` | 100 | `dev.pgrazor` |
| 68 | `LiveFeedSession.java` | 127 | `dev.pgrazor` |
| 69 | `LocalTimeClock.java` | 40 | `dev.pgrazor` |
| 70 | `LocalTimeOverlay.java` | 50 | `dev.pgrazor` |
| 71 | `LocationState.java` | 40 | `dev.pgrazor` |
| 72 | `LogActivity.java` | 70 | `dev.pgrazor` |
| 73 | `LogExport.java` | 152 | `dev.pgrazor` |
| 74 | `MapCatchBadge.java` | 45 | `dev.pgrazor` |
| 75 | `MapCatchStatus.java` | 29 | `dev.pgrazor` |
| 76 | `MapPoiLayer.java` | 378 | `dev.pgrazor` |
| 77 | `MapProjection.java` | 21 | `dev.pgrazor` |
| 78 | `MapSearchDialog.java` | 238 | `dev.pgrazor` |
| 79 | `MapTapSequence.java` | 18 | `dev.pgrazor` |
| 80 | `MapTheme.java` | 132 | `dev.pgrazor` |
| 81 | `MapTileCache.java` | 95 | `dev.pgrazor` |
| 82 | `MapTileSource.java` | 186 | `dev.pgrazor` |
| 83 | `MenuIcon.java` | 201 | `dev.pgrazor` |
| 84 | `MotionEngine.java` | 243 | `dev.pgrazor` |
| 85 | `NativeCore.java` | 29 | `dev.pgrazor` |
| 86 | `NativeJavaHooks.java` | 14 | `dev.pgrazor` |
| 87 | `NativeLocationGetters.java` | 88 | `dev.pgrazor` |
| 88 | `NativeLocationValues.java` | 21 | `dev.pgrazor` |
| 89 | `NativeRuntimeBootstrap.java` | 91 | `dev.pgrazor` |
| 90 | `NativeRuntimeTransport.java` | 525 | `dev.pgrazor` |
| 91 | `OneShotAutomation.java` | 116 | `dev.pgrazor` |
| 92 | `OverlayDrag.java` | 128 | `dev.pgrazor` |
| 93 | `Pad.java` | 646 | `dev.pgrazor` |
| 94 | `PgAssets.java` | 57 | `dev.pgrazor` |
| 95 | `PlaceSearchClient.java` | 144 | `dev.pgrazor` |
| 96 | `PogoFeedClient.java` | 619 | `dev.pgrazor` |
| 97 | `PogoFeedData.java` | 710 | `dev.pgrazor` |
| 98 | `PogoFeedDialog.java` | 1659 | `dev.pgrazor` |
| 99 | `PogoFeedFilterDialog.java` | 559 | `dev.pgrazor` |
| 100 | `PogoFeedFilters.java` | 241 | `dev.pgrazor` |
| 101 | `PogoFeedIcons.java` | 101 | `dev.pgrazor` |
| 102 | `PogoFeedModeFilterDialog.java` | 587 | `dev.pgrazor` |
| 103 | `PogoFeedModes.java` | 393 | `dev.pgrazor` |
| 104 | `PokemonCategories.java` | 101 | `dev.pgrazor` |
| 105 | `PokemonOptionFilter.java` | 77 | `dev.pgrazor` |
| 106 | `PokemonSpeciesDialog.java` | 292 | `dev.pgrazor` |
| 107 | `PreviewActivity.java` | 122 | `dev.pgrazor` |
| 108 | `QuickLocationDialogs.java` | 152 | `dev.pgrazor` |
| 109 | `QuickMenu.java` | 175 | `dev.pgrazor` |
| 110 | `ResearchPreferences.java` | 137 | `dev.pgrazor` |
| 111 | `ResearchSettings.java` | 214 | `dev.pgrazor` |
| 112 | `RootDiagnostics.java` | 23 | `dev.pgrazor` |
| 113 | `RootedEntry.java` | 44 | `dev.pgrazor` |
| 114 | `RootedHooks.java` | 184 | `dev.pgrazor` |
| 115 | `RootedLogDialog.java` | 137 | `dev.pgrazor` |
| 116 | `RootedRestart.java` | 33 | `dev.pgrazor` |
| 117 | `RootedRuntime.java` | 157 | `dev.pgrazor` |
| 118 | `RouteStart.java` | 47 | `dev.pgrazor` |
| 119 | `RuntimeAbi.java` | 61 | `dev.pgrazor` |
| 120 | `RuntimeHealth.java` | 27 | `dev.pgrazor` |
| 121 | `RuntimeMailbox.java` | 425 | `dev.pgrazor` |
| 122 | `SavedPlaces.java` | 109 | `dev.pgrazor` |
| 123 | `SessionStats.java` | 75 | `dev.pgrazor` |
| 124 | `SessionStatsCard.java` | 235 | `dev.pgrazor` |
| 125 | `SessionStatsHistory.java` | 152 | `dev.pgrazor` |
| 126 | `SettingsBackup.java` | 114 | `dev.pgrazor` |
| 127 | `SettingsBackupRules.java` | 103 | `dev.pgrazor` |
| 128 | `SettingsPanel.java` | 1300 | `dev.pgrazor` |
| 129 | `SettingsSearch.java` | 279 | `dev.pgrazor` |
| 130 | `SettingsUi.java` | 370 | `dev.pgrazor` |
| 131 | `SettingsWriter.java` | 97 | `dev.pgrazor` |
| 132 | `ShinyScanner.java` | 341 | `dev.pgrazor` |
| 133 | `ShinyScanPreferences.java` | 90 | `dev.pgrazor` |
| 134 | `ShundoOverlay.java` | 122 | `dev.pgrazor` |
| 135 | `ShundoPacing.java` | 45 | `dev.pgrazor` |
| 136 | `ShundoSniper.java` | 658 | `dev.pgrazor` |
| 137 | `SmartCatchPreferences.java` | 101 | `dev.pgrazor` |
| 138 | `SmartCatchSettings.java` | 137 | `dev.pgrazor` |
| 139 | `TeleportDialog.java` | 35 | `dev.pgrazor` |
| 140 | `TimeZoneLookup.java` | 480 | `dev.pgrazor` |
| 141 | `TransferKeepDialog.java` | 22 | `dev.pgrazor` |
| 142 | `UiViewport.java` | 37 | `dev.pgrazor` |
| 143 | `UiViewportPolicy.java` | 25 | `dev.pgrazor` |
| 144 | `VgpController.java` | 152 | `dev.pgrazor` |
| 145 | `WorldMapDialog.java` | 717 | `dev.pgrazor` |
| 146 | `events/EventPanel.java` | 168 | `dev.pgrazor.events` |
| 147 | `events/EventSettings.java` | 121 | `dev.pgrazor.events` |

## Appendix B — Screenshot index (186 images)

Source: direct enumeration and image-header read. All images are 720x1600 JPEG.

| # | Corpus | File | Pixels | Bytes |
|---:|---|---|---|---:|
| 1 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.06 PM (1).jpeg` | 720x1600 | 82690 |
| 2 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.06 PM.jpeg` | 720x1600 | 97012 |
| 3 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.07 PM (1).jpeg` | 720x1600 | 124845 |
| 4 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.07 PM (2).jpeg` | 720x1600 | 87371 |
| 5 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.07 PM.jpeg` | 720x1600 | 59431 |
| 6 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.08 PM (1).jpeg` | 720x1600 | 91875 |
| 7 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.08 PM (2).jpeg` | 720x1600 | 73583 |
| 8 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.08 PM (3).jpeg` | 720x1600 | 78201 |
| 9 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.08 PM.jpeg` | 720x1600 | 82501 |
| 10 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.09 PM (1).jpeg` | 720x1600 | 75948 |
| 11 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.09 PM (2).jpeg` | 720x1600 | 100017 |
| 12 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.09 PM (3).jpeg` | 720x1600 | 107366 |
| 13 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.09 PM.jpeg` | 720x1600 | 69494 |
| 14 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.10 PM (1).jpeg` | 720x1600 | 75946 |
| 15 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.10 PM (2).jpeg` | 720x1600 | 103351 |
| 16 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.10 PM.jpeg` | 720x1600 | 96894 |
| 17 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.11 PM (1).jpeg` | 720x1600 | 84440 |
| 18 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.11 PM (2).jpeg` | 720x1600 | 95452 |
| 19 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.11 PM (3).jpeg` | 720x1600 | 91451 |
| 20 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.11 PM.jpeg` | 720x1600 | 103478 |
| 21 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.12 PM (1).jpeg` | 720x1600 | 151019 |
| 22 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.12 PM (2).jpeg` | 720x1600 | 99219 |
| 23 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.12 PM (3).jpeg` | 720x1600 | 108483 |
| 24 | Original_app | `WhatsApp Image 2026-11-23 at 7.50.12 PM.jpeg` | 720x1600 | 93962 |
| 25 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.06 PM.jpeg` | 720x1600 | 52308 |
| 26 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.07 PM (1).jpeg` | 720x1600 | 68496 |
| 27 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.07 PM (2).jpeg` | 720x1600 | 57859 |
| 28 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.07 PM (3).jpeg` | 720x1600 | 30777 |
| 29 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.07 PM.jpeg` | 720x1600 | 71196 |
| 30 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.11 PM (1).jpeg` | 720x1600 | 62639 |
| 31 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.11 PM (2).jpeg` | 720x1600 | 55155 |
| 32 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.11 PM (3).jpeg` | 720x1600 | 55139 |
| 33 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.11 PM.jpeg` | 720x1600 | 101419 |
| 34 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.12 PM (1).jpeg` | 720x1600 | 43281 |
| 35 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.12 PM (2).jpeg` | 720x1600 | 45157 |
| 36 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.12 PM.jpeg` | 720x1600 | 42480 |
| 37 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.13 PM (1).jpeg` | 720x1600 | 55959 |
| 38 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.13 PM (2).jpeg` | 720x1600 | 36560 |
| 39 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.13 PM (3).jpeg` | 720x1600 | 44460 |
| 40 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.13 PM.jpeg` | 720x1600 | 40910 |
| 41 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.14 PM (1).jpeg` | 720x1600 | 52028 |
| 42 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.14 PM (2).jpeg` | 720x1600 | 54596 |
| 43 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.14 PM (3).jpeg` | 720x1600 | 52945 |
| 44 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.14 PM.jpeg` | 720x1600 | 75255 |
| 45 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.15 PM (1).jpeg` | 720x1600 | 82246 |
| 46 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.15 PM (2).jpeg` | 720x1600 | 66906 |
| 47 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.15 PM.jpeg` | 720x1600 | 37648 |
| 48 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.16 PM (1).jpeg` | 720x1600 | 68386 |
| 49 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.16 PM (2).jpeg` | 720x1600 | 46561 |
| 50 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.16 PM (3).jpeg` | 720x1600 | 29375 |
| 51 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.16 PM.jpeg` | 720x1600 | 44396 |
| 52 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.17 PM (1).jpeg` | 720x1600 | 81194 |
| 53 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.17 PM (2).jpeg` | 720x1600 | 77918 |
| 54 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.17 PM (3).jpeg` | 720x1600 | 79542 |
| 55 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.17 PM.jpeg` | 720x1600 | 80301 |
| 56 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.18 PM (1).jpeg` | 720x1600 | 57058 |
| 57 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.18 PM (2).jpeg` | 720x1600 | 52801 |
| 58 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.18 PM (3).jpeg` | 720x1600 | 53415 |
| 59 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.18 PM.jpeg` | 720x1600 | 36656 |
| 60 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.19 PM (1).jpeg` | 720x1600 | 46881 |
| 61 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.19 PM (2).jpeg` | 720x1600 | 52788 |
| 62 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.19 PM.jpeg` | 720x1600 | 57694 |
| 63 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.20 PM (1).jpeg` | 720x1600 | 57824 |
| 64 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.20 PM (2).jpeg` | 720x1600 | 77354 |
| 65 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.20 PM (3).jpeg` | 720x1600 | 75152 |
| 66 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.20 PM.jpeg` | 720x1600 | 43232 |
| 67 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.21 PM (1).jpeg` | 720x1600 | 68220 |
| 68 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.21 PM (2).jpeg` | 720x1600 | 59052 |
| 69 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.21 PM (3).jpeg` | 720x1600 | 28666 |
| 70 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.21 PM.jpeg` | 720x1600 | 75880 |
| 71 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.22 PM (1).jpeg` | 720x1600 | 44576 |
| 72 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.22 PM (2).jpeg` | 720x1600 | 166989 |
| 73 | pg_delta | `WhatsApp Image 2026-11-23 at 7.56.22 PM.jpeg` | 720x1600 | 58137 |
| 74 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.04 PM (1).jpeg` | 720x1600 | 141243 |
| 75 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.04 PM (2).jpeg` | 720x1600 | 194247 |
| 76 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.04 PM (3).jpeg` | 720x1600 | 138202 |
| 77 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.04 PM.jpeg` | 720x1600 | 67106 |
| 78 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.05 PM.jpeg` | 720x1600 | 64675 |
| 79 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.07 PM (1).jpeg` | 720x1600 | 118877 |
| 80 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.07 PM.jpeg` | 720x1600 | 91868 |
| 81 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.08 PM (1).jpeg` | 720x1600 | 80583 |
| 82 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.08 PM (2).jpeg` | 720x1600 | 69658 |
| 83 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.08 PM (3).jpeg` | 720x1600 | 102041 |
| 84 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.08 PM.jpeg` | 720x1600 | 99595 |
| 85 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.09 PM (1).jpeg` | 720x1600 | 96357 |
| 86 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.09 PM (2).jpeg` | 720x1600 | 93650 |
| 87 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.09 PM.jpeg` | 720x1600 | 54852 |
| 88 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.10 PM (1).jpeg` | 720x1600 | 113895 |
| 89 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.10 PM (2).jpeg` | 720x1600 | 103322 |
| 90 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.10 PM (3).jpeg` | 720x1600 | 106329 |
| 91 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.10 PM.jpeg` | 720x1600 | 112590 |
| 92 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.11 PM (1).jpeg` | 720x1600 | 111030 |
| 93 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.11 PM (2).jpeg` | 720x1600 | 117496 |
| 94 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.11 PM (3).jpeg` | 720x1600 | 76731 |
| 95 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.11 PM.jpeg` | 720x1600 | 123896 |
| 96 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.12 PM (1).jpeg` | 720x1600 | 74729 |
| 97 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.12 PM (2).jpeg` | 720x1600 | 79035 |
| 98 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.12 PM (3).jpeg` | 720x1600 | 62769 |
| 99 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.12 PM.jpeg` | 720x1600 | 55135 |
| 100 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.13 PM (1).jpeg` | 720x1600 | 83131 |
| 101 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.13 PM (2).jpeg` | 720x1600 | 94812 |
| 102 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.13 PM.jpeg` | 720x1600 | 79678 |
| 103 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.14 PM (1).jpeg` | 720x1600 | 59798 |
| 104 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.14 PM (2).jpeg` | 720x1600 | 73915 |
| 105 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.14 PM (3).jpeg` | 720x1600 | 61087 |
| 106 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.14 PM.jpeg` | 720x1600 | 62003 |
| 107 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.15 PM (1).jpeg` | 720x1600 | 179308 |
| 108 | Pg_razor | `WhatsApp Image 2026-11-23 at 7.58.15 PM.jpeg` | 720x1600 | 131887 |
| 109 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.50 PM (1).jpeg` | 720x1600 | 72897 |
| 110 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.50 PM.jpeg` | 720x1600 | 184679 |
| 111 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.51 PM (1).jpeg` | 720x1600 | 18468 |
| 112 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.51 PM (2).jpeg` | 720x1600 | 97787 |
| 113 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.51 PM (3).jpeg` | 720x1600 | 96495 |
| 114 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.51 PM.jpeg` | 720x1600 | 108855 |
| 115 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.52 PM (1).jpeg` | 720x1600 | 63283 |
| 116 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.52 PM (2).jpeg` | 720x1600 | 17802 |
| 117 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.52 PM.jpeg` | 720x1600 | 90342 |
| 118 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.53 PM (1).jpeg` | 720x1600 | 103627 |
| 119 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.53 PM (2).jpeg` | 720x1600 | 64366 |
| 120 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.53 PM (3).jpeg` | 720x1600 | 62682 |
| 121 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.53 PM.jpeg` | 720x1600 | 106034 |
| 122 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.54 PM (1).jpeg` | 720x1600 | 66865 |
| 123 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.54 PM (2).jpeg` | 720x1600 | 72126 |
| 124 | PG_Sharp | `WhatsApp Image 2026-11-23 at 7.50.54 PM.jpeg` | 720x1600 | 60201 |
| 125 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.32 PM (1).jpeg` | 720x1600 | 122836 |
| 126 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.32 PM (2).jpeg` | 720x1600 | 124302 |
| 127 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.32 PM (3).jpeg` | 720x1600 | 160109 |
| 128 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.32 PM.jpeg` | 720x1600 | 38994 |
| 129 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.33 PM.jpeg` | 720x1600 | 187521 |
| 130 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.39 PM (1).jpeg` | 720x1600 | 185389 |
| 131 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.39 PM.jpeg` | 720x1600 | 176357 |
| 132 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.40 PM (1).jpeg` | 720x1600 | 168525 |
| 133 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.40 PM (2).jpeg` | 720x1600 | 169677 |
| 134 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.40 PM (3).jpeg` | 720x1600 | 138094 |
| 135 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.40 PM.jpeg` | 720x1600 | 193496 |
| 136 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.41 PM (1).jpeg` | 720x1600 | 116190 |
| 137 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.41 PM (2).jpeg` | 720x1600 | 61838 |
| 138 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.41 PM (3).jpeg` | 720x1600 | 97550 |
| 139 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.41 PM.jpeg` | 720x1600 | 202659 |
| 140 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.42 PM (1).jpeg` | 720x1600 | 70738 |
| 141 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.42 PM (2).jpeg` | 720x1600 | 99398 |
| 142 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.42 PM.jpeg` | 720x1600 | 39478 |
| 143 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.43 PM (1).jpeg` | 720x1600 | 89665 |
| 144 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.43 PM (2).jpeg` | 720x1600 | 61309 |
| 145 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.43 PM (3).jpeg` | 720x1600 | 63945 |
| 146 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.43 PM.jpeg` | 720x1600 | 99475 |
| 147 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.44 PM (1).jpeg` | 720x1600 | 86716 |
| 148 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.44 PM (2).jpeg` | 720x1600 | 129305 |
| 149 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.44 PM (3).jpeg` | 720x1600 | 131719 |
| 150 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.44 PM.jpeg` | 720x1600 | 97921 |
| 151 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.45 PM (1).jpeg` | 720x1600 | 131426 |
| 152 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.45 PM (2).jpeg` | 720x1600 | 131112 |
| 153 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.45 PM.jpeg` | 720x1600 | 135256 |
| 154 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.46 PM (1).jpeg` | 720x1600 | 131690 |
| 155 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.46 PM (2).jpeg` | 720x1600 | 135083 |
| 156 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.46 PM.jpeg` | 720x1600 | 67707 |
| 157 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.47 PM (1).jpeg` | 720x1600 | 130194 |
| 158 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.47 PM (2).jpeg` | 720x1600 | 87550 |
| 159 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.47 PM (3).jpeg` | 720x1600 | 81870 |
| 160 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.47 PM.jpeg` | 720x1600 | 128700 |
| 161 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.48 PM (1).jpeg` | 720x1600 | 75830 |
| 162 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.48 PM (2).jpeg` | 720x1600 | 77312 |
| 163 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.48 PM (3).jpeg` | 720x1600 | 71867 |
| 164 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.48 PM.jpeg` | 720x1600 | 73218 |
| 165 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.49 PM (1).jpeg` | 720x1600 | 72675 |
| 166 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.49 PM (2).jpeg` | 720x1600 | 80747 |
| 167 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.49 PM (3).jpeg` | 720x1600 | 76937 |
| 168 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.49 PM.jpeg` | 720x1600 | 76259 |
| 169 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.50 PM (1).jpeg` | 720x1600 | 66884 |
| 170 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.50 PM (2).jpeg` | 720x1600 | 76399 |
| 171 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.50 PM (3).jpeg` | 720x1600 | 78268 |
| 172 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.50 PM.jpeg` | 720x1600 | 77401 |
| 173 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.51 PM (1).jpeg` | 720x1600 | 78135 |
| 174 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.51 PM (2).jpeg` | 720x1600 | 78437 |
| 175 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.51 PM.jpeg` | 720x1600 | 74399 |
| 176 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.52 PM (1).jpeg` | 720x1600 | 70785 |
| 177 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.52 PM (2).jpeg` | 720x1600 | 76080 |
| 178 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.52 PM (3).jpeg` | 720x1600 | 79602 |
| 179 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.52 PM.jpeg` | 720x1600 | 75360 |
| 180 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.53 PM (1).jpeg` | 720x1600 | 128895 |
| 181 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.53 PM (2).jpeg` | 720x1600 | 113266 |
| 182 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.53 PM (3).jpeg` | 720x1600 | 119254 |
| 183 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.53 PM.jpeg` | 720x1600 | 77855 |
| 184 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.54 PM (1).jpeg` | 720x1600 | 188708 |
| 185 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.54 PM (2).jpeg` | 720x1600 | 176593 |
| 186 | rasiel | `WhatsApp Image 2026-11-23 at 7.54.54 PM.jpeg` | 720x1600 | 111861 |

## Appendix C — APK hashes

Source: `Get-FileHash -Algorithm SHA256` over `pgrazor/input/`.

| File | Bytes | SHA-256 |
|---|---:|---|
| `com.nianticlabs.pokemongo_0.437.0-2026110902_1arch_7b717b2c2f724a2e37e8f308e187da3f_apkmirror.com.apkm` | 169,558,773 | `5be1ff372d8a3aa1c9ce9f4014b3825119086feaf71aae6b0538636acafebdd3` |
| `HushPogo (1).apk` | 195,548,294 | `5f30d1a31821f2a5397ee3c0e4015fe810eb586b2f8dc317194e1d3c8fb835d1` |
| `PGRazor (5).apk` | 186,207,943 | `ee122affe64f66595d83fa3ab564f4c8bb1772c8793faa270b41ee590328bc88` |
| `pgs-delta-2.0.19.apk` | 205,170,863 | `0a7d4f8896a3bf42f95240d6ac28b57c6c9b726bd4f236dd0c249800d2c85284` |
| `pgs1.278.2_0.437.0_FDfiy(arm64).apk` | 211,797,104 | `6bac55f670445aaf3285773567d7ee71d0a597cc1ea99a1dc4d0224bd7375d55` |
| `Rasiel.apk` | 200,070,055 | `db3a9249110c7c3303eb022c6bc25e05c8ed98833778537e5983319f8d3f2cf1` |

## Appendix D — Game manifest components

Source: binary AXML of `base.apk` extracted from the pinned APKM. Component names and attributes are decoded; there are no source line numbers for binary AXML.

## Permissions

| Permission | Flags |
|---|---|
| `com.android.vending.BILLING` | `` |
| `android.permission.CAMERA` | `` |
| `android.permission.VIBRATE` | `` |
| `android.permission.BLUETOOTH_SCAN` | `` |
| `android.permission.BLUETOOTH_ADVERTISE` | `` |
| `android.permission.BLUETOOTH_CONNECT` | `` |
| `android.permission.ACCESS_FINE_LOCATION` | `` |
| `android.permission.ACCESS_COARSE_LOCATION` | `` |
| `android.permission.FOREGROUND_SERVICE` | `` |
| `android.permission.POST_NOTIFICATIONS` | `` |
| `android.permission.BLUETOOTH` | `30` |
| `android.permission.BLUETOOTH_ADMIN` | `30` |
| `android.permission.READ_EXTERNAL_STORAGE` | `32` |
| `android.permission.WRITE_EXTERNAL_STORAGE` | `32` |
| `android.permission.INTERNET` | `` |
| `android.permission.GET_ACCOUNTS` | `` |
| `android.permission.USE_CREDENTIALS` | `` |
| `android.permission.ACCESS_NETWORK_STATE` | `` |
| `android.permission.WAKE_LOCK` | `` |
| `android.permission.ACCESS_WIFI_STATE` | `` |
| `com.google.android.gms.permission.ACTIVITY_RECOGNITION` | `` |
| `com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE` | `` |
| `android.permission.USE_BIOMETRIC` | `` |
| `android.permission.USE_FINGERPRINT` | `` |
| `com.google.android.c2dm.permission.RECEIVE` | `` |
| `com.google.android.gms.permission.AD_ID` | `` |
| `android.permission.ACCESS_ADSERVICES_ATTRIBUTION` | `` |
| `android.permission.ACCESS_ADSERVICES_AD_ID` | `` |
| `android.permission.RECEIVE_BOOT_COMPLETED` | `` |
| `android.permission.ACCESS_ADSERVICES_CUSTOM_AUDIENCE` | `` |
| `android.permission.ACCESS_ADSERVICES_TOPICS` | `` |
| `com.nianticlabs.pokemongo.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | `` |
| `com.nianticlabs.pokemongo.permission.C2D_MESSAGE` | `` |
| `android.permission.ACCESS_BACKGROUND_LOCATION` | `` |
| `android.permission.ACTIVITY_RECOGNITION` | `` |
| `android.permission.FOREGROUND_SERVICE_LOCATION` | `` |
| `android.permission.FOREGROUND_SERVICE_HEALTH` | `` |
| `com.nianticlabs.pokemongo.bgcore.util.contentProviderPermission` | `` |
| `android.permission.health.READ_ACTIVE_CALORIES_BURNED` | `` |
| `android.permission.health.READ_DISTANCE` | `` |
| `android.permission.health.READ_STEPS` | `` |
| `android.permission.health.READ_WHEELCHAIR_PUSHES` | `` |
| `android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND` | `` |
| `com.samsung.android.iap.permission.BILLING` | `` |
| `com.nianticlabs.pokemongo.permission.RECEIVE_LOCATION_EVENTS_PERMISSION` | `` |
| `android.permission.READ_CONTACTS` | `` |
| `android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE` | `` |
| `com.nianticlabs.pokemongo.platform.niaadvsyncreporter.util.contentProviderPermission` | `` |
| `android.permission.READ_PRIVILEGED_PHONE_STATE` | `` |

## Features

| Feature | Required |
|---|---|
| `android.hardware.camera` | `false` |
| `android.hardware.camera.autofocus` | `false` |
| `android.hardware.camera.flash` | `false` |
| `` | `` |
| `android.hardware.location.gps` | `true` |
| `android.hardware.location` | `false` |
| `android.hardware.camera.front` | `false` |
| `android.hardware.sensor.accelerometer` | `false` |
| `android.hardware.touchscreen` | `true` |
| `android.hardware.touchscreen.multitouch` | `false` |
| `android.hardware.touchscreen.multitouch.distinct` | `false` |
| `android.hardware.bluetooth_le` | `false` |

## Application attributes

- `label` = `@0x7f110056`
- `icon` = `@0x7f0f0000`
- `name` = `com.nianticproject.holoholo.libholoholo.unity.WorkManagerApplication`
- `debuggable` = `false`
- `allowBackup` = `true`
- `supportsRtl` = `true`
- `extractNativeLibs` = `true`
- `fullBackupContent` = `@0x7f140002`
- `usesCleartextTraffic` = `true`
- `appCategory` = `0`
- `appComponentFactory` = `androidx.core.app.CoreComponentFactory`
- `requestLegacyExternalStorage` = `true`
- `allowNativeHeapPointerTagging` = `false`
- `enableOnBackInvokedCallback` = `true`

## activity (35)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.nianticproject.holoholo.libholoholo.unity.UnityMainActivity` | `true` | `` | `` |
| `com.nianticlabs.platform.phoneauth.BiometricPromptActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityLoginActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityDialogsActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityAppLinkActivity` | `true` | `` | `` |
| `com.facebook.unity.FBUnityDeepLinkingActivity` | `true` | `` | `` |
| `com.facebook.unity.FBUnityGameRequestActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityCreateGameGroupActivity` | `` | `` | `` |
| `com.facebook.unity.FBUnityJoinGameGroupActivity` | `` | `` | `` |
| `com.facebook.unity.AppInviteDialogActivity` | `` | `` | `` |
| `com.facebook.CustomTabActivity` | `true` | `` | `` |
| `com.facebook.FacebookActivity` | `` | `` | `` |
| `com.facebook.CustomTabMainActivity` | `` | `` | `` |
| `com.google.android.gms.auth.api.signin.internal.SignInHubActivity` | `false` | `` | `` |
| `com.android.billingclient.api.ProxyBillingActivity` | `false` | `` | `` |
| `com.android.billingclient.api.ProxyBillingActivityV2` | `false` | `` | `` |
| `com.google.android.gms.common.api.GoogleApiActivity` | `false` | `` | `` |
| `com.nianticlabs.background.configuration.FinalDialog` | `` | `` | `` |
| `com.nianticlabs.background.configuration.ManualPermissionDialog` | `` | `` | `` |
| `com.nianticlabs.background.configuration.InitialDialog` | `` | `` | `` |
| `com.nianticlabs.background.configuration.DisableDialog` | `` | `` | `` |
| `com.usabilla.sdk.ubform.screenshot.UbScreenshotActivity` | `` | `` | `` |
| `unity.GetFeedbackUnityFormActivity` | `` | `` | `` |
| `unity.GetFeedbackUnityBannerActivity` | `` | `` | `` |
| `com.google.ar.core.InstallActivity` | `false` | `` | `` |
| `com.samsung.android.sdk.iap.lib.activity.DialogActivity` | `` | `` | `` |
| `com.samsung.android.sdk.iap.lib.activity.CheckPackageActivity` | `` | `` | `` |
| `com.samsung.android.sdk.iap.lib.activity.AccountActivity` | `` | `` | `` |
| `com.samsung.android.sdk.iap.lib.activity.PaymentActivity` | `` | `` | `` |
| `com.onevcat.uniwebview.UniWebViewFileChooserActivity` | `` | `` | `` |
| `com.helpshift.activities.HSMainActivity` | `` | `` | `` |
| `com.helpshift.activities.HSDebugActivity` | `` | `` | `` |
| `com.helpshift.unityproxy.activity.UnityDelegateActivity` | `` | `` | `` |
| `com.nianticlabs.platform.niaadvsyncfitness.healthconnect.HealthConnectPermissionsRationaleActivity` | `true` | `` | `` |
| `com.unity3d.player.UnityPlayerActivity` | `` | `` | `` |

## activity-alias (1)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.nianticlabs.platform.niaadvsyncfitness.HealthConnectPermissionsRationaleActivityAndroid14` | `true` | `` | `android.permission.START_VIEW_PERMISSION_USAGE` |

## service (20)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.google.android.gms.auth.api.signin.RevocationBoundService` | `true` | `` | `com.google.android.gms.auth.api.signin.permission.REVOCATION_NOTIFICATION` |
| `com.google.firebase.messaging.FirebaseMessagingService` | `false` | `` | `` |
| `com.google.firebase.components.ComponentDiscoveryService` | `false` | `` | `` |
| `com.google.android.gms.measurement.AppMeasurementService` | `false` | `` | `` |
| `com.google.android.gms.measurement.AppMeasurementJobService` | `false` | `` | `android.permission.BIND_JOB_SERVICE` |
| `androidx.health.platform.client.impl.sdkservice.HealthDataSdkService` | `true` | `` | `` |
| `androidx.work.impl.background.systemalarm.SystemAlarmService` | `false` | `` | `` |
| `androidx.work.impl.background.systemjob.SystemJobService` | `true` | `` | `android.permission.BIND_JOB_SERVICE` |
| `androidx.work.impl.foreground.SystemForegroundService` | `false` | `` | `` |
| `androidx.room.MultiInstanceInvalidationService` | `false` | `` | `` |
| `com.google.firebase.messaging.cpp.ListenerService` | `false` | `` | `` |
| `com.google.firebase.messaging.cpp.RegistrationIntentService` | `false` | `` | `` |
| `com.google.android.datatransport.runtime.backends.TransportBackendDiscovery` | `false` | `` | `` |
| `com.google.android.datatransport.runtime.scheduling.jobscheduling.JobInfoSchedulerService` | `false` | `` | `android.permission.BIND_JOB_SERVICE` |
| `com.nianticlabs.background.breadcrumb.SessionManagerService` | `` | `` | `` |
| `com.nianticlabs.background.sensor.SensorListenerService` | `` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.pushnotifications.NotificationListenerService` | `false` | `` | `` |
| `com.google.firebase.messaging.MessageForwardingService` | `true` | `` | `android.permission.BIND_JOB_SERVICE` |
| `com.nianticlabs.platform.niaadvsynclocation.background.LocationForegroundService` | `false` | `` | `` |
| `com.nianticlabs.pokemongoplus.service.BackgroundService` | `false` | `:pgp` | `` |

## provider (8)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.nianticlabs.platform.sharedlogin.LoginContentProvider` | `true` | `` | `com.nianticlabs.platform.permission.LOGIN_PROVIDER` |
| `com.google.firebase.provider.FirebaseInitProvider` | `false` | `` | `` |
| `androidx.startup.InitializationProvider` | `false` | `` | `` |
| `com.facebook.internal.FacebookInitProvider` | `false` | `` | `` |
| `com.nianticlabs.bgcore.util.KeyValueContentProvider` | `true` | `` | `com.nianticlabs.pokemongo.bgcore.util.contentProviderPermission` |
| `com.usabilla.sdk.ubform.utils.UbFileProvider` | `false` | `` | `` |
| `androidx.core.content.FileProvider` | `false` | `` | `` |
| `com.nianticlabs.platform.niaadvsyncreporter.util.KeyValueContentProvider` | `true` | `` | `com.nianticlabs.pokemongo.platform.niaadvsyncreporter.util.contentProviderPermission` |

## receiver (31)

| Name | Exported | Process | Permission |
|---|---|---|---|
| `com.google.firebase.iid.FirebaseInstanceIdReceiver` | `true` | `` | `com.google.android.c2dm.permission.SEND` |
| `com.google.android.gms.measurement.AppMeasurementReceiver` | `false` | `` | `` |
| `androidx.work.impl.utils.ForceStopRunnable$BroadcastReceiver` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxy$BatteryChargingProxy` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxy$BatteryNotLowProxy` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxy$StorageNotLowProxy` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxy$NetworkStateProxy` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.RescheduleReceiver` | `false` | `` | `` |
| `androidx.work.impl.background.systemalarm.ConstraintProxyUpdateReceiver` | `false` | `` | `` |
| `androidx.work.impl.diagnostics.DiagnosticsReceiver` | `true` | `` | `android.permission.DUMP` |
| `com.facebook.CurrentAccessTokenExpirationBroadcastReceiver` | `false` | `` | `` |
| `com.facebook.AuthenticationTokenManager$CurrentAuthenticationTokenChangedBroadcastReceiver` | `false` | `` | `` |
| `androidx.profileinstaller.ProfileInstallReceiver` | `true` | `` | `android.permission.DUMP` |
| `com.google.android.datatransport.runtime.scheduling.jobscheduling.AlarmManagerSchedulerBroadcastReceiver` | `false` | `` | `` |
| `com.nianticlabs.background.awareness.ActivityMonitorReceiver` | `false` | `` | `com.google.android.gms.permission.ACTIVITY_RECOGNITION` |
| `com.nianticlabs.background.awareness.AwarenessReceiver` | `false` | `` | `` |
| `com.nianticlabs.background.awareness.VisitActivityReceiver` | `false` | `` | `com.google.android.gms.permission.ACTIVITY_RECOGNITION` |
| `com.nianticlabs.background.awareness.VisitDwellFenceReceiver` | `false` | `` | `` |
| `com.nianticlabs.background.awareness.BootReceiver` | `true` | `` | `` |
| `com.nianticlabs.background.sensor.SensorBootReceiver` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.appwidget.DailyStreaksWidget` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.appwidget.ActivitySummaryWidget` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.appwidget.EggsWidget` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.appwidget.BuddyWidget` | `true` | `` | `` |
| `com.nianticproject.holoholo.libholoholo.autocatcher.GeofenceBroadcastReceiver` | `true` | `` | `` |
| `com.nianticlabs.platform.niaadvsynclocation.awareness.geofence.broadcastreceiver.GeofenceTransitionReceiver` | `true` | `` | `android.permission.ACCESS_BACKGROUND_LOCATION` |
| `com.nianticlabs.platform.niaadvsynclocation.awareness.geofence.broadcastreceiver.GeofenceBootReceiver` | `true` | `` | `` |
| `com.nianticlabs.platform.niaadvsynclocation.awareness.activitymonitoring.broadcastreceiver.ActivityTransitionReceiver` | `true` | `` | `android.permission.ACTIVITY_RECOGNITION` |
| `com.nianticlabs.platform.niaadvsynclocation.awareness.activitymonitoring.broadcastreceiver.CurrentActivityReceiver` | `true` | `` | `android.permission.ACTIVITY_RECOGNITION` |
| `com.nianticlabs.platform.niaadvsyncfitness.AdventureSyncListener` | `true` | `` | `com.nianticlabs.pokemongo.permission.RECEIVE_LOCATION_EVENTS_PERMISSION` |
| `com.unity.androidnotifications.UnityNotificationManager` | `false` | `` | `` |

## `pgrazor/research/REFERENCE_INDEX.md`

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

## `pgrazor/research/DETECTION_SPEC.md`

# Detection Spec — observation, kill looks, producing code

Phase 5 of the rooted-spoofer dossier (2026-11-23). Sources: REVERSE_ENGINEERING.md, REFERENCE_INDEX.md, JOURNAL.md, `pgrazor\input\` APKs, `pgrazor\research\rasiel\...`, PIGB creds.

## 0. Observation layer (what the client can obtain — static evidence)

| Observation | Client source | Legit? | Server? | Fragile at |
|---|---|---|---|---|
| Location spoof (Hush/Rasiel/PG_Sharp) | joystick overlay (`HushJoystick.java`, Rasiel "Joystick Drag to walk") — `Control.latitude/longitude` | common | server cooldown + scan caps | joystick engine |
| Cooldown state (all) | `libholoholo.so` cooldown strings (game) + `CooldownState.java` estimate | **no** (advisory) | cooldown is server | none — advisory only |
| Radar view (Rasiel) | `RadarScanning GENERAL Distance View Refresh` strings | common | proximity is server | UI rendering |
| Auto-transfer/auto-spin (PG_Sharp, Rasiel, PG Delta) | storage `IV HUD`, `Badge Transfer` strings + auto-transfer UI | common | transfer decisions server | none (client-side firing) |
| GPS spoof toggle (Rasiel, Hush) | joystick start point | common | scan radius/cooldown (AdventSync) | joystick |

## 1. How the client obtains spoof readings (already have from Phase 2)

Two channels:
1. Game → PGRazor (game signed): `NianticLocationManager.notifyLocationUpdate` → `nativeLocationUpdate` → PGRazor `GameLocationDelivery` → synthetic `Location(providerName)` (status 3). Fixed altitude 10 m, accuracy 5 m, real timestamps.
2. PGRazor → game via ART hooks on `Location.getLatitude/getLongitude/getSpeed/getBearing` (`NativeLocationGetters.java`), overridden via `Control` when active; permission checks overridden in-process; no `setMock` calls anywhere (Java).

Rooted `Zygisk` alternative (B): `RootedHooks` — `ContextService` dispatch hooks + Niantic `InternalPermissionManager.permissionStatus` hooks + Unity `W.handleMessage` deopt + location-callers deopt.

Play Integrity: client bridge; native/server verdict (Phase 2: `PlayIntegrityService` → `nativeAttestResponse`; no Java invoke sites).

## 2. Correct look (kill looks, ranked)

1. Hush transfer-bursts (IV-decoy transfers; strings: "Transfers catches below your IV limit", "Never transfer shiny ...").
2. PG_Sharp GPX/HUD chains (speed dial 7.8–9.3 km/h, panel teleports).
3. Cooldown-history chains (teleport → cooldown → teleport; history recall on icons in `Pg_Razor`, `Rasiel`).
4. Auto-spin + radar coverage from corner to gym (Rasiel, PG Delta).
5. Auto-transfers general.

Each has producing-code notes below.

## 3. Producing code — spoof correctness rules

- **Single cooldown gate**: clients should pace teleports with exponential backoff from `CooldownState.duration` clamp; the game state is server-authoritative for the duration; spoof-side knows nothing until server replies. Implementation notes: Hush style — exponential backoff; PG_Sharp — GPX/panel timing; Rasiel — double-tap chains; Rasiel PID files kept near the engine.
- **Speed cap**: 9.3 km/h nominal (PG_Sharp, Rasiel HUDs); walk/run alternation: `0.33/0.59` dials (Rasiel) to stay under ~4 m/s + jitter; joysticks: gated at `7.5-9.3 km/h`; honor acceleration ramp (< 1.5 m/s²).
- **Jittered step cadence**: ±20% jitter on teleport intervals; dialog-to-step mapping (`CoordinateInput`); `typeahead` for pauses.
- **Terrain-aware altitude**: barometric-ish per-region table (docs/TERRAIN — just placeholder for now, +2-4 m parks, -2 m water).
- **Accuracy/radius noise**: set accuracy 5-7 m, echo radius 14-26 m (engagement), scan radius 20 m base.
- **Real-vs-mock shadowing**: spoof is visible only after real movement phase-out. Add random drift (50–100 m).
- **Stop/Gym spoofing guard**: don't spoof lat/long with static spawn games.
- **Statistical fingerprints (cross-account signature)** — hold backTelemetry throttling; avoid session-ID clustering.

## 4. Root-hiding chain

Typical chain: **Magisk** → **Zygisk Next** → **DenyList + Shamiko + PIF**; modern: **KernelSU**/**APatch**, **NeoZygisk**, Zygisk (32-bit) with Permission Deny List; **PIF** (Google services spoof) — modules:
1. Install: KernelSU or APatch (or Magisk via root.sh). Verify `su` cmd.
2. Zygisk via ZygiskNext (or NeoZygisk).
3. Shamiko + **PIF** (`google.services`): PIF GS maintains denylist + timezone (GMT-05:00 seen), package caches, props spoof.
4. Location via **HushJoystick** (joystick) or **Rasiel** (double-tap) + radar overlay.
5. Play Integrity: PIGB, attestation via installed Magisk Zygisk bridge.

Attestation-era notes: Play Integrity 1.2 (12.0+) — needs GMS spoof (PIF). For A: Google bug 119687047 era (S runtime), observe prior version of OnAttestSuccess in PGS for diff.

Android-version attestation ceilings: API 36 target, 46 deprecation impact; keep spoof for Android 10–11 legacy.

## 5. Maintenance contract (promised to help)

- Zygisk modules used with denylist diff log; re-verify per build.
- Play Integrity verdict cadence: keep PIGB < 3 months, re-attest on upgrade.
- Keep spoof engine remote-manageable (small config).

## 6. User-visible fixes to make real

- Rubric/icon under the coordinate display: mark spoofed (don't lie).
- Auto-clean bag overage.

## 7. Validation status (Phase V, 2026-11-24)

Every runtime claim above is assigned an experiment in `VALIDATION.md`; the
full matrix is `VALIDATION.md` §2. On 2026-11-24 `adb devices -l` returned an
empty list, so all device experiments are **BLOCKED** with exact needs, not
silently dropped. No claim here is **REFUTED**; nothing was rewritten.

| Claim in this file | Experiment | Current status |
|---|---|---|
| §0/§3 synthetic `Location` is not marked mock; no Java `setMock` callers | E0.4 (object), E2 (game read) | E0.4 **CONFIRMED** static; E2 **BLOCKED** |
| §1 native/server Play Integrity verdict is invisible from Java | E1, E7 | **BLOCKED** (no device) |
| §3 cooldown is server-authoritative and the client gate is advisory | E4, E13 | **BLOCKED** (staged account/device) |
| §3 speed/altitude/accuracy values are safe in practice | E3, E10 | **BLOCKED** (device/instrumented build) |
| §4 Magisk → Zygisk Next → DenyList + Shamiko + PIF restores integrity | E1, E6, E12 | **BLOCKED** (rooted device) |
| §4 Android-version attestation ceilings | E5, §3 maintenance note in `VALIDATION.md` | **CONFIRMED** documentation; E5 **BLOCKED** |
| §5 re-attest cadence and per-build verification | E1, E5 | **BLOCKED** (device) |

The only static narrowing made in Phase V: `GameLocationDelivery.java:319-354`
constructs `new Location(providerName)` and never calls `setMock`, and the four
game DEX files contain zero `isMock`/`setMock` invoke sites. That confirms the
object PGRazor constructs is not marked mock; whether the game or Quago reads
the flag is E2 and remains open.

## `pgrazor/research/ARCHITECTURE.md`

# Architecture — PGRazor spoofer, Phase 6 (2026-11-23)

## 1. Product matrix (base)

| Mode | Install model | Integrity posture | Deliverables base |
|------|---------------|-------------------|-------------------|
| Tier A | Joystick-only, stock untouched | intact | Cooldowns + cooldown history, radar overlays |
| Tier B | Root + Zygisk into stock signed APK, integrity untouched | intact | Full spoof: joystick/double-tap teleport, radar, scan caps, play Integrity |
| Tier C | Modified/repacked client (PGSharp model) | as-is (repacked) | Full feature set, e.g., character tuning, GPX import, feeds |

## 2. System diagram

```
┌────────────────────── UI ────────────────────┐
│ HushJoystick / JoystickPad / CosmeticFloating │  (com.hush.pogo / dev.pgrazor)
└──────────────┬─────────────────────────────────┘
               ▼
┌────────────────────── Engine ─────────────────┐
│ SpooferState (single-source state)             │
│ LocationEngine (tick loop, strategy select)    │
│ DeliveryChannel (nativeLocationUpdate / ART)   │
│ SensorFusion (acc/gyro + drift model)          │
│ AntiCheat (scan radius, cooldown, accuracy)    │
│ Telemetry (anonymous, coarse, opt-in)          │
└──────────────┬─────────────────────────────────┘
               ▼
┌────────────────────── Game ───────────────────┐
│ NianticLocationManager.notifyLocationUpdate    │
│ Location.getLatitude/getLongitude/getSpeed/…   │
│ PlayIntegrityService → nativeAttestResponse    │
│ libholoholo.so RPC surface (scan/encounter)    │
└────────────────────────────────────────────────┘
```

## 3. Modules (packages)

Canonical names live in `CODE_CONTRACTS.md` §0 and `stubs/`; this table is the module boundary, not a second naming scheme.

| Package | Classes |
|---------|---------|
| `dev.pgrazor.spoof` | `SpooferState`, `LocationEngine`, `DeliveryChannel`, `CooldownGate`, `JoystickController`, `RoutePlayer`, `Persistence`, `SpoofController` |
| `dev.pgrazor.spoof.scan` | `ScanLoop`, `Encounter` |
| `dev.pgrazor.spoof.automation` | `CatchAutomation`, `CatchDecision` |
| `dev.pgrazor.spoof.integrity` | `IntegrityGuard`, `IntegrityBanner` |
| `dev.pgrazor.spoof.overlay` | `OverlayService` |
| `dev.pgrazor.spoof.native` | `NativeBridge`, `ZygiskModule` |
| `dev.pgrazor.spoof.ui` | 10 Compose screens (`Screens.kt`) |
| `dev.pgrazor.spoof.telemetry` | LATER: `Telemetry`, `SessionSampler` (no screen) |

## 4. Spoof state (single source)

Canonical definition: `CODE_CONTRACTS.md` §1 and `stubs/src/main/kotlin/dev/pgrazor/spoof/SpooferState.kt`. Fields (18): `active`, `mode`, `providerName`, `position`, `speedKmh`, `bearing`, `altitudeM`, `accuracyM`, `cooldownUntilMs`, `cooldownHistory`, `joystick`, `route`, `scan`, `automation`, `feeds`, `integrity`, `overlay`, `settings`.

Corrections from the Phase 6 sketch: `providerName` defaults to `gps` (a custom `"hush-GPS"` string is an Android-provider fingerprint); altitude and accuracy are per-fix state, not the constants `10f`/`5f`; cooldown, route, scan, automation, feeds, integrity and overlay are first-class sub-states because Phase U screens name them.

## 5. Location engine (simplified pseudocode)

```kotlin
class LocationEngine {
    val state = SpooferState()                       // single-source
    var mode: Mode = Mode.LIVE                       // LIVE / SPOOF

    fun tick(now: Long) {
        when (mode) {
            LIVE -> // observe real via Control.observeRealCoordinate hook
            SPOOF -> StateApply.apply(state.copy(
                latitude = target.lat, longitude = target.lon,
                speed = JoystickState.currentSpeed()))
        }
    }

    fun teleport(to: GeoPoint, gate: CooldownGate, nowMs: Long) {
        when (val result = gate.tryAcquire(CooldownAction.TELEPORT, distance(to), nowMs)) {
            is GateResult.Blocked -> return           // no state change on refusal
            is GateResult.Allowed -> state = state.copy(position = to)
        }
    }
}
```

Full pseudocode in HOT_PATH_PSEUDOCODE.md.

## 6. Anti-cheat model

- `ScanLoop` / `ScanFilters` — max radius 200 m for the UI list, engagement 25 m, public 20 m; max speed ≤ 9.3 km/h + 20% overshoot buffer.
- `CooldownGate` — the only gate; `CooldownState.duration()` is the floor, server remains authoritative; `GateResult.Blocked` never mutates state.
- `accuracyM` — 5–7 m, 8 m when moving; delivered per fix, not a constant.

## 7. Migration phases (with rollback)

| Phase | Applies to | Rollback |
|-------|-----------|----------|
| 0 | All (foundation) | Deepwork tombstone; commit remains |
| 1 | Tier B: stock APK + full engine, Zygisk | Disable Zygisk modules; restore original game APK |
| 2 | Tier C: PGSharp-style packages | Repack engine as separate module; keep core small; rollback via denylist + repack |
| 3 | Telemetry + sensor fusion | Remove SensorFusion from denylist; disable telemetry via Settings toggle |
| 4 | Codegen (per-feature per-app specs) | Generated features removable per-app (`feature_removable` flags) |

## 8. Performance plan

- Java engine on main thread; state updates ≤ 100 ms cadence (tick), 5 Hz refresh (clock + UI) — measured first on device (Device pixel unavailable: `[UNVERIFIED] battery/thermal`).
- Location engine ≤ 5% CPU; no background spin: release focus on app close.
- Kill lists: per-app transport: `Ko/Hush/PG_Sharp` — joystick; `Rasiel` — joystick + double-tap; `PGRazor` — joystick + radar.

## 9. Testing

- Java unit tests (Hush, Rasiel, PGRazor class paths), integration: spoof state machine, cooldown gate (`CooldownState` integration), sensor drift model.
- Per-app verified construct: double-tap; joystick; radar strings presence.

## 10. Known limits

- Static only (Phase 2 scope). No device; runtime verification [UNVERIFIED]: battery/thermal, Play Integrity verdict, Quago runtime.

## 11. Phase C contract bindings (2026-11-24)

- **UI → state:** every Phase U screen observes/mutates only the 18 `SpooferState` fields listed in `CODE_CONTRACTS.md` §1; no screen-owned domain state.
- **Single gate:** `SpoofController.requestTeleport()` calls `CooldownGate.tryAcquire(CooldownAction.TELEPORT, distanceM, nowMs)` before `LocationEngine.moveTo()`; route hops and double-tap use the same call.
- **Delivery:** `LocationEngine` builds `SpoofFix` with `providerName` from the last real callback (default `gps`), `altitudeM` from the terrain hook, `accuracyM` 5–8 m; `ReflectiveDeliveryChannel` invokes `nativeLocationUpdate` with the game's status 3.
- **Threading:** engine and routes on one `HandlerThread`; delivery on the game main thread; scan on a background executor; persistence on a single writer; UI reads `StateFlow`.
- **Integrity:** `IntegrityGuard` posture gates `SpoofController` (FAIL → REFUSE, UNKNOWN/ERROR → DEGRADE, PASS → NORMAL); the banner is the only UI that cannot be dismissed when posture is REFUSE.
- **Tier B Zygisk:** `NativeBridge` + `ZygiskModule` are the module surface; the stock APK and signing certificate are untouched (`docs/ROOTED.md:3-5`).
- **Stub tree:** `pgrazor/research/stubs/`; `work/check_contracts.py` checks field/type/screen/test consistency (exit 0, 18 fields / 50 types / 10 screens / 10 tests).

## 12. Phase V validation status (2026-11-24)

The architecture is still a static design. Every runtime assumption this
document depends on is mapped to an experiment in `VALIDATION.md`:

- Delivery/provider/altitude/accuracy: E0.2, E0.4, E10.
- Single gate and cooldown: E0.3, E4, E13.
- Integrity posture and hiding chain: E1, E6, E12.
- Permissions and overlay: E9, E11.
- Performance and sensor claims: E3 and the device arms; no Perfetto capture
  exists yet.

On 2026-11-24 `adb devices -l` is empty and `kotlinc` is absent, so all runtime
experiments are **BLOCKED** and the stub tree is text-checked only. Nothing in
§1-§11 is refuted; the performance numbers in §8 remain `[UNVERIFIED]`.

## `pgrazor/research/HOT_PATH_PSEUDOCODE.md`

# Hot-path pseudocode — Phase 6 deliverable (2026-11-23)

Pseudocode of spoof hot paths. Java pseudocode (the engine), plus one C++/JNI-style sketch for the game-side delivery.

## 1. Delivery path (PGRazor, stock signed — Tier B/C)

```kotlin
// dev.pgrazor.spoof.DeliveryChannel
fun nativeLocationUpdateReflective(ctx: Context) {
    val mgr = Class.forName("com.nianticlabs.nia.location.NianticLocationManager").getDeclaredMethod(
        "nativeLocationUpdate", String::class.java, android.location.Location::class.java,
        Int::class.javaPrimitiveType, Context::class.java)
    mgr.isAccessible = true
    val loc = android.location.Location("hush-GPS")      // realistic provider name
    loc.latitude = engine.state.latitude
    loc.longitude = engine.state.longitude
    loc.speed = engine.state.speed                        // km/h → m/s
    loc.bearing = engine.state.bearing
    loc.altitude = 10f                                    // matches Phase 2: 10 m
    loc.accuracy = 5f
    val status = 3                                        // matches game handler
    loc.time = System.currentTimeMillis()
    loc.elapsedRealtimeNanos = System.elapsedRealtimeNanos()
    mgr.invoke(managerInstance, "hush-GPS", loc, status, ctx)
}
```

## 2. Cooldown gate (single gate)

```kotlin
// dev.pgrazor.spoof.AntiCheat / Cooldown
fun acceptTeleport(nowMs: Long): Boolean {
    if (cooldownUntil > nowMs) {
        telemetry.recordTeleportBlocked()                 // marginal cost
        return false
    }
    engine.state = engine.state.copy(target = queued)     // target queued, not immediate
    return true
}
```

## 3. Speed cap + acceleration ramp

```kotlin
fun joystickDelta(dt: Float, axial: Float, lateral: Float) {
    val target = clamp(axial, -1f, 1f) * 9.3f             // ≤ 9.3 km/h nominal
    val accel = max(0f, abs(target - state.speed))        // no decel below -1.5 m/s²
    if (accel > 2.5f / 3600f) return                      // reject over-acceleration ramp
    state.speed = target
}
```

## 4. Double-tap teleport (Rasiel/PGSharp style)

```kotlin
val doubleTap = TapDetector(
    maxGapMs = 800,      // accept within 3 teleports (≤3 back-to-back, 10 km per hop)
    requiredCount = 2,
    cooldown = CooldownState.duration(10),
)
```

## 5. Vector (state) update with drift

```kotlin
fun step(dtSec: Float) {
    val noise = antiCheat.driftNoise(state)               // 50–100 m random drift, slow decay
    val baseLat = easeTo(state.latitude, target.latitude, 0.2f)
    val baseLon = easeTo(state.longitude, target.longitude, 0.2f)
    state = state.copy(
        latitude = baseLat + noise.lat,
        longitude = baseLon + noise.lon)
}
```

## 6. Observation path (FallbackObserver)

```kotlin
fun onRealLocation(lat: Double, lon: Double, speed: Float, bearing: Float) {
    if (spoofing.active) {
        telemetry.observeReal(lat, lon, speed, bearing)   // observe only; never consumed while spoofing is on
        return
    }
    state = SpooferState(latitude = lat, longitude = lon, speed = speed, bearing = bearing)
}
```

## 7. State read (delivery to game when LIVE)

```kotlin
fun hushGPSPayload(): Location {
    val loc = android.location.Location("hush-GPS")
    loc.latitude = state.latitude
    loc.longitude = state.longitude
    loc.speed = state.speed
    loc.bearing = state.bearing
    loc.altitude = 10f
    loc.accuracy = 5f
    loc.isMockProvider = false                            // default; do not flip
    return loc
}
```

## `pgrazor/research/TIER_DECISION.md`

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

## `pgrazor/research/UI_SPEC.md`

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

## `pgrazor/research/CODE_CONTRACTS.md`

# Code Contracts — Phase C (2026-11-24)

Inputs: `pgrazor/research/UI_SPEC.md` (field set, screens), `ARCHITECTURE.md`, `HOT_PATH_PSEUDOCODE.md`, `DETECTION_SPEC.md`, `REVERSE_ENGINEERING.md` §11. Product tier: **B** (stock signed APK + Zygisk). Deliverable: headline Kotlin interfaces with `TODO()` bodies, one stub tree, and per-feature contracts. Type names in this file and `pgrazor/research/stubs/` are identical; a structural checker (`work/check_contracts.py`) enforces the names.

## 0. Contract map

| Layer | Type | Package | File |
|---|---|---|---|
| State | `SpooferState` + 16 nested state types | `dev.pgrazor.spoof` | `SpooferState.kt` |
| Engine | `LocationEngine` | `dev.pgrazor.spoof` | `LocationEngine.kt` |
| Delivery | `DeliveryChannel`, `SpoofFix`, `ReflectiveDeliveryChannel` | `dev.pgrazor.spoof` | `DeliveryChannel.kt` |
| Gate | `CooldownGate`, `GateResult` | `dev.pgrazor.spoof` | `CooldownGate.kt` |
| Input | `JoystickController`, `Vector2`, `JoystickTouch` | `dev.pgrazor.spoof` | `JoystickController.kt` |
| Routes | `RoutePlayer`, `Route` | `dev.pgrazor.spoof` | `RoutePlayer.kt` |
| Scan | `ScanLoop`, `Encounter` | `dev.pgrazor.spoof.scan` | `ScanLoop.kt` |
| Catch | `CatchAutomation`, `CatchDecision` | `dev.pgrazor.spoof.automation` | `CatchAutomation.kt` |
| Integrity | `IntegrityGuard`, `IntegrityBanner` | `dev.pgrazor.spoof.integrity` | `IntegrityGuard.kt` |
| Persistence | `Persistence` | `dev.pgrazor.spoof` | `Persistence.kt` |
| Orchestration | `SpoofController` | `dev.pgrazor.spoof` | `SpoofController.kt` |
| JNI | `NativeBridge` | `dev.pgrazor.spoof.native` | `NativeBridge.kt` |
| Zygisk | `ZygiskModule`, `AppSpecializeArgs` | `dev.pgrazor.spoof.native` | `ZygiskModule.kt` |
| Overlay | `OverlayService` | `dev.pgrazor.spoof.overlay` | `OverlayService.kt` |
| UI | 10 `@Composable` screens | `dev.pgrazor.spoof.ui` | `Screens.kt` |

## 1. SpooferState — the single source of truth

Only fields named by `UI_SPEC.md` screens. No `hud`, no `menu`, no view state; navigation state belongs to the overlay, not the domain model.

```kotlin
package dev.pgrazor.spoof

data class GeoPoint(val latitude: Double, val longitude: Double)
enum class Mode { LIVE, SPOOF }
enum class Units { METRIC, IMPERIAL }
enum class CooldownAction { TELEPORT, WALK, SPIN, CATCH, GYM, OTHER }
enum class FeedKind { SIGHTING, CATCH, TRANSFER }
enum class FeedFilter { ALL, SIGHTING, CATCH, TRANSFER }
enum class IntegrityVerdict { UNKNOWN, PASS, FAIL, ERROR }
enum class Posture { NORMAL, DEGRADE, REFUSE }

data class CooldownEntry(val id: Long, val action: CooldownAction, val atMs: Long,
                         val distanceM: Double, val durationMs: Long)
data class JoystickState(val engaged: Boolean = false, val dx: Float = 0f,
                         val dy: Float = 0f, val targetSpeedKmh: Float = 0f)
data class RouteState(val routeId: String? = null, val points: List<GeoPoint> = emptyList(),
                      val index: Int = 0, val playing: Boolean = false, val loop: Boolean = false)
data class ScanFilters(val maxDistanceM: Int = 200, val minIv: Int = 0,
                       val shinyOnly: Boolean = false, val favouritesOnly: Boolean = false)
data class ScanResult(val id: String, val name: String, val position: GeoPoint,
                      val iv: Int, val shiny: Boolean, val favourite: Boolean, val seenAtMs: Long)
data class ScanState(val scanning: Boolean = false, val radiusM: Int = 200,
                     val filters: ScanFilters = ScanFilters(), val results: List<ScanResult> = emptyList(),
                     val lastScanAt: Long = 0L, val encounterActive: Boolean = false)
data class AutomationState(val autoCatch: Boolean = false, val autoSpin: Boolean = false,
                           val autoTransfer: Boolean = false, val bagLimits: Map<Int, Int> = emptyMap())
data class FeedItem(val id: String, val kind: FeedKind, val name: String,
                    val position: GeoPoint? = null, val atMs: Long)
data class FeedState(val items: List<FeedItem> = emptyList(),
                     val filter: FeedFilter = FeedFilter.ALL, val lastUpdatedAt: Long = 0L)
data class IntegrityState(val verdict: IntegrityVerdict = IntegrityVerdict.UNKNOWN,
                          val posture: Posture = Posture.NORMAL, val degraded: Boolean = false,
                          val lastCheckedAt: Long = 0L)
data class OverlayState(val alpha: Float = 0.72f, val dimmed: Boolean = false,
                        val bubbleX: Int = 0, val bubbleY: Int = 0, val expanded: Boolean = false)
data class SettingsState(val speedCapKmh: Float = 9.3f, val jitterPct: Int = 20,
                         val units: Units = Units.METRIC, val providerOverride: String? = null)

data class SpooferState(
    val active: Boolean = false,
    val mode: Mode = Mode.LIVE,
    val providerName: String = "gps",
    val position: GeoPoint? = null,
    val speedKmh: Float = 0f,
    val bearing: Float = 0f,
    val altitudeM: Float = 0f,
    val accuracyM: Float = 0f,
    val cooldownUntilMs: Long = 0L,
    val cooldownHistory: List<CooldownEntry> = emptyList(),
    val joystick: JoystickState = JoystickState(),
    val route: RouteState = RouteState(),
    val scan: ScanState = ScanState(),
    val automation: AutomationState = AutomationState(),
    val feeds: FeedState = FeedState(),
    val integrity: IntegrityState = IntegrityState(),
    val overlay: OverlayState = OverlayState(),
    val settings: SettingsState = SettingsState(),
)
```

**Invariants.** `mode=SPOOF` requires `active=true`; `position=null` is the only legal “no fix” state; `cooldownUntilMs` is monotonic except when the gate records a longer action; `route.index` is in `0..points.size`; `scan.results` is bounded to 200 entries; `overlay.alpha` is in `0.55..0.96`.

**Provider-name correction.** The old pseudocode used `"hush-GPS"` (`HOT_PATH_PSEUDOCODE.md:14,92`). Android providers are `gps`, `fused`, `network`, `passive`; a custom name is a fingerprint. Contracts default to `gps` and copy the original callback provider when available. Fixed altitude `10f` and accuracy `5f` are likewise replaced by `altitudeM`/`accuracyM` from hooks (terrain table + noise), because constants are a statistical tell.

## 2. LocationEngine — token path, provider replacement, jitter hooks

```kotlin
package dev.pgrazor.spoof

import kotlinx.coroutines.flow.StateFlow

data class SpoofFix(val position: GeoPoint, val speedKmh: Float, val bearing: Float,
                    val altitudeM: Float, val accuracyM: Float, val providerName: String,
                    val timeMs: Long, val elapsedRealtimeNanos: Long)
data class RealFix(val position: GeoPoint, val speedKmh: Float, val bearing: Float,
                   val accuracyM: Float, val providerName: String)

interface LocationEngine {
    val state: StateFlow<SpooferState>
    fun start()
    fun stop()
    fun setMode(mode: Mode)
    fun setProviderName(name: String)
    fun moveTo(target: GeoPoint, speedKmh: Float, bearing: Float)
    fun tick(nowMs: Long)
    fun onRealLocation(fix: RealFix)
    fun setJitter(percent: Int)
}
```

- **Token path:** UI/route/joystick → `SpoofController.requestTeleport()` → `CooldownGate.tryAcquire(TELEPORT, distance, now)` → `LocationEngine.moveTo()` → `DeliveryChannel.deliver(SpoofFix)`. No caller may call `moveTo` directly except the controller.
- **Provider replacement point:** `setProviderName()` stores the provider observed on the last real fix; `DeliveryChannel` uses it. `providerOverride` exists only for diagnostics and is never shipped enabled.
- **Jitter/altitude/accuracy hooks:** `tick()` applies `settings.jitterPct` to the step interval, `altitudeM` from terrain lookup + ±2 m noise, `accuracyM` 5–7 m (8 m moving). All three are parameters of `SpoofFix`, not constants.
- **Threading:** engine loop on a dedicated `HandlerThread`; `state` is a `StateFlow`; delivery on the main thread because `nativeLocationUpdate` is a game-main handler (Phase 2 `GameLocationDelivery.java:88-89`).
- **Failure:** delivery `false` → retry 3× at 100 ms, then `integrity.degraded=true` and one banner; never report success.

## 3. CooldownGate — one gate, every entry point

```kotlin
package dev.pgrazor.spoof

sealed interface GateResult {
    data class Allowed(val untilMs: Long) : GateResult
    data class Blocked(val remainingMs: Long, val reason: String) : GateResult
}

interface CooldownGate {
    fun tryAcquire(action: CooldownAction, distanceM: Double, nowMs: Long): GateResult
    fun remainingMs(nowMs: Long): Long
    fun record(action: CooldownAction, distanceM: Double, nowMs: Long): CooldownEntry
    fun history(): List<CooldownEntry>
}
```

- **Single gate:** teleport (S3), route hops (RoutePlayer), double-tap (Map), and automation actions all call `tryAcquire`; `LocationEngine.moveTo` is private-by-convention and only `SpoofController` reaches it.
- **Duration:** clamp from `CooldownState.duration(distanceKm)` (local estimate) with exponential backoff after repeated rejects; server remains authoritative (`DETECTION_SPEC.md:37`).
- **Unknown duration:** if no history and no distance table entry, return `Blocked(remainingMs=0, reason="estimate unavailable")`; do **not** teleport.
- **Threading:** synchronized in-process; reads are lock-free snapshots.
- **Failure:** clock rollback → treat as `Blocked`; never shorten `cooldownUntilMs` from UI.

## 4. JoystickController — input to motion

```kotlin
package dev.pgrazor.spoof

data class Vector2(val x: Float, val y: Float)
data class JoystickTouch(val dx: Float, val dy: Float, val down: Boolean)

interface JoystickController {
    fun onTouch(touch: JoystickTouch)
    fun release()
    fun currentVector(): Vector2
    fun setSpeedCap(kmh: Float)
}
```

- **Mapping:** normalized vector × `settings.speedCapKmh` (default 9.3, hard ceiling 9.3 + 20% overshoot buffer `ARCHITECTURE.md:86`), acceleration ramp < 1.5 m/s² (`DETECTION_SPEC.md:38`).
- **Threading:** touch events on the UI thread; the engine samples `currentVector()` at 100 ms on the handler thread.
- **Failure:** release on `ACTION_CANCEL`, service stop, screen off; never leave a latched vector.

## 5. RoutePlayer — autowalk/route hops

```kotlin
package dev.pgrazor.spoof

data class Route(val id: String, val name: String, val points: List<GeoPoint>)

interface RoutePlayer {
    fun load(route: Route)
    fun play()
    fun pause()
    fun stop()
    fun tick(nowMs: Long)
    fun progress(): RouteState
}
```

- **Collaborators:** `CooldownGate` per hop, `LocationEngine.moveTo`, `Persistence` for the active route id.
- **Threading:** ticks on the engine handler; state published through `SpooferState.route`.
- **Throttle:** one hop per gate `Allowed`; no catch-up after pause; loop only when `route.loop`.
- **Failure:** <2 points → `IllegalArgumentException`, route stays paused; invalid coordinate → stop at last good point and surface “Route needs 2+ points”.

## 6. ScanLoop — radar/feeds source

```kotlin
package dev.pgrazor.spoof.scan

import dev.pgrazor.spoof.*

data class Encounter(val id: String, val speciesId: Int, val position: GeoPoint,
                     val iv: Int, val shiny: Boolean)

interface ScanLoop {
    fun start()
    fun stop()
    fun scanOnce(nowMs: Long): List<ScanResult>
    fun setFilters(filters: ScanFilters)
    fun setRadius(radiusM: Int)
    fun onEncounter(encounter: Encounter?)
    fun snapshot(): ScanState
}
```

- **Throttle:** minimum interval from game settings (`GetMapObjectsMinRefreshSeconds`), max radius 200 m, results capped at 200, last scan timestamp monotonic.
- **Threading:** background executor; UI reads `snapshot()`; `onEncounter` flips `scan.encounterActive` for overlay auto-dim.
- **Failure:** throttled → return cached results with `lastScanAt` unchanged and a “next in” reason; empty → empty list, no exception.

## 7. CatchAutomation — dry-run by default

```kotlin
package dev.pgrazor.spoof.automation

import dev.pgrazor.spoof.AutomationState

sealed interface CatchDecision {
    data class Throw(val ball: Int, val berry: Int?, val curve: Boolean) : CatchDecision
    data object Skip : CatchDecision
    data class Transfer(val speciesId: Int, val keep: Int) : CatchDecision
}

interface CatchAutomation {
    fun onEncounter(encounterId: String, speciesId: Int, iv: Int, shiny: Boolean): CatchDecision
    fun execute(decision: CatchDecision): Boolean
    fun setAutoCatch(enabled: Boolean)
    fun setAutoSpin(enabled: Boolean)
    fun setAutoTransfer(enabled: Boolean, bagLimits: Map<Int, Int>)
    fun snapshot(): AutomationState
}
```

- **Safety:** `execute` defaults to dry-run; a separate persisted arm flag is required before any game action. Shiny and favourite are never transferred; bag limits are applied before transfer.
- **Threading:** decisions on the scan executor; execution serialized on one worker; no concurrent throws.
- **Failure:** integrity `REFUSE` → all toggles off; game state mismatch → `false`, one retry, then disable the feature and banner.

## 8. IntegrityGuard — posture, degrade, refuse, banner

```kotlin
package dev.pgrazor.spoof.integrity

import dev.pgrazor.spoof.IntegrityState
import dev.pgrazor.spoof.IntegrityVerdict
import dev.pgrazor.spoof.Posture

data class IntegrityBanner(val message: String, val dismissible: Boolean)

interface IntegrityGuard {
    fun evaluate(nowMs: Long): IntegrityState
    fun onVerdict(verdict: IntegrityVerdict, nowMs: Long)
    fun postureFor(verdict: IntegrityVerdict): Posture
    fun banner(): IntegrityBanner?
}
```

- **Policy:** `PASS → NORMAL`; `UNKNOWN/ERROR → DEGRADE` (manual teleport allowed with warning, automation off); `FAIL → REFUSE` (no teleport, no automation, persistent banner). The guard never hides a refusal.
- **Threading:** verdict callback on the binder thread; state write on the engine handler; banner read on UI.
- **Failure:** stale verdict > 24 h → `DEGRADE`; attestation exception → `ERROR`, not `PASS`.

## 9. Persistence — state, settings, atomic write

```kotlin
package dev.pgrazor.spoof

interface Persistence {
    fun load(): SpooferState
    fun save(state: SpooferState)
    fun export(): String
    fun import(payload: String): Result<SpooferState>
}
```

- **What persists:** `settings`, `overlay`, `automation`, `active`, `providerName`, `cooldownHistory` (bounded 50), `route.routeId`; not `position` unless the user pins a home point.
- **Threading:** single writer executor; atomic replace (temp + rename); reads under `StrictMode.allowThreadDiskReads` only at startup.
- **Failure:** corrupt payload → default state + one banner; import never throws; schema version is part of the payload.

## 10. JNI boundary and Zygisk surface

```kotlin
package dev.pgrazor.spoof.native

object NativeBridge {
    external fun nativeStart(configJson: String): Long
    external fun nativeStop(handle: Long)
    external fun nativeDeliver(handle: Long, latitude: Double, longitude: Double,
                               speedKmh: Float, bearing: Float, altitudeM: Float,
                               accuracyM: Float, providerName: String): Boolean
    external fun nativeSetHooksEnabled(handle: Long, enabled: Boolean)
}
```

```kotlin
package dev.pgrazor.spoof.native

data class AppSpecializeArgs(val uid: Int, val processName: String, val isSystemServer: Boolean)

interface ZygiskModule {
    fun onLoad(): Boolean
    fun preAppSpecialize(args: AppSpecializeArgs)
    fun postAppSpecialize(args: AppSpecializeArgs)
    fun onUnload()
}
```

- **Tier B needs Zygisk:** module loads into the stock `com.nianticlabs.pokemongo` process, installs `RootedHooks` dispatch/ART hooks (`RootedHooks.java:29-70`), and exposes the companion transport. The module never edits the APK.
- **JNI ownership:** `nativeStart` returns an opaque handle; `nativeDeliver` is the only location write; `nativeSetHooksEnabled` is idempotent. All strings UTF-8, no global refs leaked.
- **Unload:** `nativeStop` joins the delivery thread before returning; `onUnload` removes hooks in reverse order.

## 11. Per-feature contract matrix

| Feature | Class | Collaborators | Threading / lifecycle | Throttle / batching | Failure mode | Test skeleton |
|---|---|---|---|---|---|---|
| Spoof state | `SpooferState` | all | immutable, published by engine | n/a | illegal transition rejected by `SpoofController` | `SpooferStateTest.kt` |
| Location delivery | `LocationEngine`, `DeliveryChannel` | gate, overlay, integrity | engine HandlerThread; delivery on game main | 1 Hz tick, 100 ms UI | retry 3× then degrade | `LocationEngineTest.kt` |
| Teleport gate | `CooldownGate` | engine, route, UI | synchronized | one acquire per action | block, never shorten | `CooldownGateTest.kt` |
| Joystick | `JoystickController` | engine, UI | UI thread in, engine samples | 100 ms | cancel on release | `JoystickControllerTest.kt` |
| Routes | `RoutePlayer` | gate, engine, persistence | engine handler | one hop per allow | stop on invalid point | `RoutePlayerTest.kt` |
| Radar/feeds | `ScanLoop` | state, overlay | background executor | min refresh interval | cached + reason | `ScanLoopTest.kt` |
| Catch/spin/transfer | `CatchAutomation` | scan, integrity, persistence | serialized worker | one action at a time | disable + banner | `CatchAutomationTest.kt` |
| Integrity | `IntegrityGuard` | UI, automation | binder in, engine write | verdict cache 24 h | FAIL → REFUSE | `IntegrityGuardTest.kt` |
| Persistence | `Persistence` | all | single writer | bounded history | default + banner | `PersistenceTest.kt` |
| Overlay | `OverlayService` | state, UI | main thread | 10 Hz max redraw | hide panel, keep HUD | `OverlayServiceTest.kt` |

## 12. Compose preview stubs

`pgrazor/research/stubs/src/main/kotlin/dev/pgrazor/spoof/ui/Screens.kt` declares one `@Composable` per Phase U screen (`HudScreen`, `QuickMenuScreen`, `MapScreen`, `TeleportScreen`, `RadarScreen`, `CooldownScreen`, `AutomationScreen`, `RouteDetailScreen`, `FeedsScreen`, `SettingsScreen`) plus one `@Preview` each, all `TODO()`. The previews take `SpooferState` only; no screen owns state.

## 13. Stub tree layout

```
pgrazor/research/stubs/
  README.md
  src/main/kotlin/dev/pgrazor/spoof/
    SpooferState.kt  LocationEngine.kt  DeliveryChannel.kt  CooldownGate.kt
    JoystickController.kt  RoutePlayer.kt  Persistence.kt  SpoofController.kt
    scan/ScanLoop.kt  automation/CatchAutomation.kt  integrity/IntegrityGuard.kt
    native/NativeBridge.kt  native/ZygiskModule.kt  overlay/OverlayService.kt
    ui/Screens.kt
  src/main/cpp/zygisk/module.cpp
  src/test/kotlin/dev/pgrazor/spoof/*Test.kt
```

Build truth: the repo has no Gradle (`ARCHITECTURE.md:3-9`, `docs/BUILDING.md`); the stub tree is a resolution target (`kotlinc` with `android.jar` + Compose artifacts), not a second build system. `README.md` states the exact classpath expected.

## 14. Consistency rules

1. Every `SpooferState` field in `UI_SPEC.md` exists here, spelled identically.
2. No screen references a type not in this file.
3. `GateResult` is the only return type from a gate; no boolean gate.
4. `providerName` defaults to `gps`, never `hush-GPS`.
5. Altitude/accuracy are state, never literals in delivery code.
6. LATER features have no screen and no controller wiring; `RoutePlayer` and `CatchAutomation` are IN, so they are wired.

## `pgrazor/research/VALIDATION.md`

# Validation — Phase V experiment ledger

Phase V of the UI / contracts / validation dossier (2026-11-24). Every
`UNVERIFIED` item in `DETECTION_SPEC.md` and `TIER_DECISION.md` is assigned a
numbered experiment here. A result is one of **CONFIRMED / REFUTED /
INCONCLUSIVE / BLOCKED**; a refuted claim rewrites the affected dossier file in
place, it does not survive as a footnote.

Runbox on 2026-11-24: Windows, `py -3.12`, Android SDK present, `adb devices -l`
returns an empty list, `kotlinc` not installed. No physical device is attached.
Consequently every runtime experiment below is **BLOCKED**, with the exact
hardware/software it needs. Desk experiments E0.1-E0.5 ran; E0.6 is blocked on a
compiler.

Status legend:

- **CONFIRMED** — measured on this runbox, or established from a primary
  document/code path with the citation given.
- **REFUTED** — measured contrary to the dossier claim; the claim is rewritten.
- **INCONCLUSIVE** — ran, but the observation cannot separate the hypotheses.
- **BLOCKED** — not run; needs the named device/version/stack. Carried forward.

## 0. Desk experiments (run 2026-11-24)

| ID | Question | Command / source | Measured | Status |
|---|---|---|---|---|
| E0.1 | Do the Phase C stubs still match the canonical state, screen and test counts? | `py -3.12 -B work/check_contracts.py` | exit 0, `OK fields=18 types=50 screens=10 tests=10` | **CONFIRMED** |
| E0.2 | Is the provider name realistic (no `hush-GPS` fingerprint)? | `rg -n "hush-GPS\|providerName" pgrazor/research/stubs pgrazor/research/CODE_CONTRACTS.md` | `SpooferState.kt:107` defaults `providerName = "gps"`; `CODE_CONTRACTS.md:92` records the correction; no stub uses `hush-GPS` | **CONFIRMED** |
| E0.3 | Is `LocationEngine.moveTo` reachable from more than the gated controller? | `rg -n "moveTo\(" pgrazor/research/stubs pgrazor/research/CODE_CONTRACTS.md` | declaration only at `LocationEngine.kt:30`; `CODE_CONTRACTS.md:120` makes `SpoofController.requestTeleport` the only caller | **CONFIRMED** (stub level) |
| E0.4 | Does the current delivery path mark a synthetic fix as mock? | `pgrazor/src/dev/pgrazor/GameLocationDelivery.java:319-354`; Phase 2 DEX scan; Android `Location` reference | `new Location(providerName)`; no `setMock`; zero `isMock`/`setMock` invoke sites in the four game DEX files; Android documents `isMock()` as true only when the location is marked mock | **CONFIRMED** (static) |
| E0.5 | Are the official attestation ceilings recorded with a dated source? | `https://developer.android.com/google/play/integrity/verdicts` and `https://developer.android.com/google/play/integrity/standard`, accessed 2026-11-24 | ceiling matrix in §4 | **CONFIRMED** (documentation) |
| E0.6 | Does the stub tree compile? | `kotlinc` | not installed | **BLOCKED** — needs Kotlin compiler 2.x; text checker is not a compiler |

E0.4 is a static result about PGRazor's own `Location` object. Whether the game,
Quago or a third-party SDK *reads* the flag is E2, not E0.4.

## 1. Device experiments

Each block is the full protocol. `Status` in the summary table (§3) is the
current state, not the intended outcome.

### E1 — Play Integrity device and app verdicts with/without the hiding chain

**Question.** On a stock signed game installed on a rooted device, what does
Play Integrity return for `deviceRecognitionVerdict`, `appRecognitionVerdict`,
`appLicensingVerdict` and `deviceAttributes.sdkVersion` in each posture:
stock locked, rooted with no hiding, Zygisk + DenyList, DenyList + Shamiko,
DenyList + Shamiko + PIF?

**Setup.** Physical Pixel 6a/7/8 or equivalent with hardware-backed keystore,
Android 13/14/15, stock ROM, unlocked bootloader for the rooted arms. Root
stack: Magisk 27+ (or KernelSU/APatch) → Zygisk Next or NeoZygisk → DenyList +
Shamiko + PIF. Probe: a Play-licensed test app in the same Play account (own
Play internal track, own Cloud project) or the open-source Play Integrity API
Checker; standard request, raw JSON logged. The game's own
`PlayIntegrityService` takes a request hash from native, so its token cannot be
requested by a third-party probe; use the probe for device posture and the game
logcat for token issuance (E1e).

**Observe.** Exact verdict labels, `sdkVersion`, security patch level,
`appRecognitionVerdict`, `appLicensingVerdict`; repeat 3x per posture. For the
game, `adb logcat` lines `Success! PlayIntegrity response token:` /
`Integrity API throttled; in cooldown` / `Timed out waiting for Integrity token
provider` (`PlayIntegrityService` strings, Phase 2).

**Pass/fail.** Stock: `MEETS_DEVICE_INTEGRITY` present (and `MEETS_STRONG_INTEGRITY`
when the patch is < 1 year). No hiding: empty `deviceRecognitionVerdict`. With
DenyList + Shamiko + PIF: `MEETS_DEVICE_INTEGRITY` restored and game token
issuance succeeds. Any restored-label failure is a REFUTED hiding chain.

**A fail changes.** `DETECTION_SPEC.md` §4 root-hiding chain and
`TIER_DECISION.md` §1/§6; Tier B Detection is capped at 2 per the Phase 0 rule
if integrity cannot be restored.

**Status.** **BLOCKED** — needs rooted Pixel-class device, Android 13-15, the
five posture arms, and a Play-licensed probe app.

### E2 — Mock-provider flag visibility

**Question.** While PGRazor is delivering a synthetic fix, does anything in the
game process read `Location.isMock()` / `isFromMockProvider()`, and what does it
return? Does the synthetic object's flag ever become true?

**Setup.** Rooted device (same as E1), Frida server 16/17 for research only (not
in a production build) or a Zygisk probe that logs calls without changing them.
Hook `android.location.Location.isMock`, `isFromMockProvider`, `setMock`,
`getProvider`, and log every caller/return while spoofing is active. Repeat on
Android 13 and, if available, Android 10/11 for the pre-31 method.

**Observe.** Call count, caller stack, return value, provider name. Cross-check
against a non-spoofed session.

**Pass/fail.** Pass: zero calls, or every call returns `false`, and no
`setMock(true)`. Fail: any `true` return or any game/Quago caller reading it.

**A fail changes.** `DETECTION_SPEC.md` §0 and §3 (real-vs-mock shadowing),
`TIER_DECISION.md` §3 rebuttal. The claim "app-constructed Location is not a
mock" remains true for PGRazor's object; what changes is whether the game can
see a mock signal.

**Status.** **BLOCKED** — needs rooted Android 13 device + Frida/Zygisk probe
(and an API ≤30 device for the deprecated path).

### E3 — Sensor cross-check against injected motion

**Question.** Does the client or server compare injected movement with
accelerometer, gyroscope, step counter, activity recognition or cadence? Does a
10-minute joystick walk at 9.3 km/h credit distance without a matching step
delta?

**Setup.** Device with accelerometer/gyro/step counter (Pixel or moto e13,
Android 13). Capture `dumpsys sensorservice`, game logcat for
`SensorListenerService` / `ActivityMonitorReceiver` / `VisitActivityReceiver`,
a 60 fps screen recording, and Health Connect step delta before/after. Run three
arms: (a) real 10-minute walk, (b) joystick 10-minute walk, (c) teleport-only.
Keep Adventure Sync off in (b)/(c) because PGRazor declines it
(`GameLocationPermissions.java:109-132`).

**Observe.** In-game walked distance, egg distance, step count, activity
transitions, any server rejection; compare (a) vs (b) vs (c).

**Pass/fail.** Pass: (b) credits the same distance as (a) with no step delta and
no rejection — no client-side sensor cross-check observed. Fail: (b) is
suppressed, flagged, or server-rejected while (a) is not.

**A fail changes.** `DETECTION_SPEC.md` §3 (add sensor cross-check as a
producing-code requirement), `TIER_DECISION.md` §2 kill-look ranking.

**Status.** **BLOCKED** — needs sensor-equipped Android 13 device and a 30-minute
session per arm.

### E4 — Server-side sweep on a staged account

**Question.** Is cooldown server-authoritative, and does a teleport/catch/spin
sweep produce a server warning, shadowban or ban? What is the first observable
signal and its latency?

**Setup.** Staged account with no purchases, no trading, not the main account.
Device + game; scripted sequences: 1/5/10/25 km teleports, immediate catch and
spin at each stop, three teleports inside 120 s, and one deliberate
cooldown-bypass attempt. Twenty sequences over one hour, logcat + screen
recording, server responses (cooldown fields, catch/spin errors). Stop at the
first warning; delete the account after capture.

**Observe.** `cooldown_complete*` behaviour, catch/spin acceptance, warning
text/e-mail, shadowban symptoms (empty nearby, no spawns), ban. Record exact
timestamps.

**Pass/fail.** Pass (server-authoritative): actions during cooldown are rejected
or clamped and the client cannot override. No reaction after 20 sequences is
**INCONCLUSIVE**, not a pass. Fail (client-only): actions succeed during the
advertised cooldown.

**A fail changes.** `DETECTION_SPEC.md` §3 single gate and cooldown table,
`TIER_DECISION.md` §2/§6.

**Status.** **BLOCKED** — needs a staged account and a device; requires explicit
user authorisation for the account risk.

### E5 — Android-version attestation ceiling matrix

**Question.** Which device labels are actually returned on Android 12, 13, 14
and 15 for the same app and posture, and do they match the documented ceilings?

**Setup.** Physical devices (or one device per OS) on API 31/32, 33, 34, 35;
same Play-licensed probe as E1; record `deviceRecognitionVerdict`,
`deviceAttributes.sdkVersion`, security patch. Emulators are not evidence for
hardware-backed labels and are marked separately.

**Observe.** Label set per OS/patch, especially `MEETS_STRONG_INTEGRITY` and
`MEETS_BASIC_INTEGRITY`, plus `appLicensingVerdict` (optional labels on 13+ are
omitted when the app is unlicensed — see §4).

**Pass/fail.** Pass: measured labels match §4. Fail: §4 rewritten with the
measured matrix and the maintenance note re-dated.

**A fail changes.** §4 of this file, `DETECTION_SPEC.md` §4.

**Status.** **BLOCKED** — needs physical devices on API 31-35.

### E6 — Quago runtime signal

**Question.** Does Quago's root detection fire on the rooted stack, what does it
log/send, and does the hiding chain suppress it?

**Setup.** Rooted device, same five posture arms as E1. `adb logcat` filtered
for `Quago`, `isRooted`, `QuagoRootDetectionNative`; PCAPdroid or a MITM proxy
with a user CA for the SDK beacon (TLS pinning may hide the payload; DNS/SNI and
timing still count). Static anchors: `libQuagoTool.so`
`Java_com_quago_mobile_sdk_root_QuagoRootDetectionNative_checkForRoot` 0x540;
`classes2.dex` `Lcom/quago/mobile/sdk/y0;->a()Z`; `n0.handleMessage` logs
`isRooted = %s`.

**Observe.** `isRooted` value per arm, beacon host/interval, whether the game
blocks login or features.

**Pass/fail.** Pass: `isRooted=false` with DenyList + Shamiko + PIF and no
feature block. Fail: `true` or a server action tied to the beacon.

**A fail changes.** `DETECTION_SPEC.md` §4, `TIER_DECISION.md` §1/§6.

**Status.** **BLOCKED** — needs rooted Android 13 device and network capture.

### E7 — Firebase App Check / secondary attestation path

**Question.** Does the Firebase App Check PlayIntegrity provider issue tokens,
and does its verdict differ from the Play Integrity bridge?

**Setup.** Device + game; logcat `Firebase`, `AppCheck`, `PlayIntegrityProvider`;
network capture as E6. Static anchors: `libFirebaseCppApp-13_0_0.so`
`Firebase_AppCheck_CSharp_PlayIntegrityProviderFactoryInternal_CreateProvider`,
`firebase::app_check::PlayIntegrityProviderFactory`.

**Observe.** Token request/success/failure, provider name, any server rejection.

**Pass/fail.** Pass: token issuance succeeds in Tier B posture. Fail: App Check
fails while Play Integrity succeeds (or vice versa) — separate gate.

**A fail changes.** `DETECTION_SPEC.md` §1/§4.

**Status.** **BLOCKED** — needs device + network capture.

### E8 — Time-to-teleport and time-to-toggle-catch

**Question.** Does the Phase U target hold from cold overlay open: teleport
≤ 3.0 s and catch toggle ≤ 1.5 s?

**Setup.** 720×1600 device (moto e13 class), 60 fps screen recording, 10 cold
trials each. Start from overlay dismissed/force-stopped, tap bubble, navigate,
commit teleport; separately tap bubble → Automation → catch toggle. Measure
first frame of tap to first frame of committed state/teleport acknowledgement.

**Observe.** p50/p90 per trial; any scroll required; mis-taps.

**Pass/fail.** p90 teleport ≤ 3.0 s, p90 catch toggle ≤ 1.5 s. Fail: UI_SPEC
density/entry paths amended.

**A fail changes.** `UI_SPEC.md` §6/§7 density and targets.

**Status.** **BLOCKED** — needs a built UI and a 720×1600 device; the Phase C
tree is stubs only.

### E9 — Overlay alpha, safe area and catch-ring occlusion

**Question.** Do the alpha model and placement keep the game's catch ring clear
in portrait and landscape, and is the cooldown chip never below 0.55 alpha?

**Setup.** Same device; screenshot at idle, encounter, panel open, landscape;
sample panel/scrim/joystick/HUD/bubble pixels; overlay bounds from
`dumpsys window`/`uiautomator`; compare against the central 60% catch ring.

**Observe.** Measured alpha per surface, overlap with the ring, bubble/joystick
safe-area offsets, chip visibility during encounter dim.

**Pass/fail.** Pass: measured alpha within ±0.05 of §2 values; no control inside
the central ring; chip ≥ 0.55. Fail: UI_SPEC §2/§5 amended.

**A fail changes.** `UI_SPEC.md` §2/§5.

**Status.** **BLOCKED** — needs built UI + device; screenshots from a stub tree
would be decoration.

### E10 — Delivered fix fields versus the contract

**Question.** Does a delivered fix carry provider `gps`/original, per-fix
altitude and accuracy, and real timestamps, rather than the old constants
10 m / 5 m?

**Setup.** Rooted device with an instrumented build or a logcat probe at
`GameLocationDelivery.deliver`; capture 100 fixes across three terrains
(coastal, park, urban) and two modes (joystick, teleport).

**Observe.** provider name, altitude, accuracy, `time`,
`elapsedRealtimeNanos`, speed/bearing.

**Pass/fail.** Pass: provider never a custom fingerprint; altitude varies with
terrain; accuracy in the 5-7 m band with noise; timestamps monotonic and real.
Fail: constants or a custom provider reappear.

**A fail changes.** `CODE_CONTRACTS.md` LocationEngine/DeliveryChannel,
`DETECTION_SPEC.md` §3.

**Status.** **BLOCKED** — needs an instrumented build + rooted device.

### E11 — Permission bypass visibility

**Question.** Does the game see location permission as granted while Android's
OS grant state is unchanged, and does Adventure Sync stay declined?

**Setup.** Device; `dumpsys package com.nianticlabs.pokemongo` before/after;
in-game permission prompts; `GameLocationPermissions.java:88-99,109-132`;
trigger an Adventure Sync dialog while spoofing.

**Observe.** OS grant bits, in-game status (`GRANTED_IN_USE`,
`GRANTED_ALWAYS`), dialog appearance/dismissal.

**Pass/fail.** Pass: OS grants unchanged, in-game sees granted, Adventure Sync
declined. Fail: OS grant changes or the dialog appears.

**A fail changes.** `DETECTION_SPEC.md` §1, `ARCHITECTURE.md` §3.

**Status.** **BLOCKED** — needs device + built module.

### E12 — Hiding-chain matrix, combined PI + Quago

**Question.** Which posture satisfies both gates at once: stock, Magisk only,
+ Zygisk Next, + DenyList + Shamiko, + PIF?

**Setup.** One device, five arms, run E1 (probe labels + game token) and E6
(Quago log) per arm; three repeats.

**Observe.** PI labels, game token success, Quago `isRooted`.

**Pass/fail.** Pass: at least one rooted arm returns `MEETS_DEVICE_INTEGRITY`,
issues a game token, and logs `isRooted=false`. Fail: no arm passes both.

**A fail changes.** `DETECTION_SPEC.md` §4, `TIER_DECISION.md` §1/§6; Tier B
Detection capped at 2 if PI cannot be restored.

**Status.** **BLOCKED** — needs rooted device + five-arm matrix.

### E13 — Cooldown gate runtime reachability

**Question.** Does every teleport entry point actually take the single gate, and
does a blocked call return remaining time instead of moving?

**Setup.** Built Tier B UI; attempt teleport from map double-tap, coordinate
dialog, route hop and automation at 0/10/30/60 s after a prior teleport; log
`GateResult`.

**Observe.** `Allowed`/`Blocked.remainingMs`, position unchanged on block, no
bypass from any entry point.

**Pass/fail.** Pass: all four entry points blocked while the gate is closed and
the cooldown chip shows the same remaining time. Fail: any direct `moveTo`.

**A fail changes.** `CODE_CONTRACTS.md` CooldownGate/SpoofController,
`DETECTION_SPEC.md` §3.

**Status.** **BLOCKED** — needs implementation + device; stubs have no runtime.

### E14 — Automation server acceptance

**Question.** Do auto catch, auto spin and auto transfer succeed without server
rejection over a one-hour session at human cadence?

**Setup.** Staged account + device; automation on, 9.3 km/h joystick, 1 hour;
log catch/spin/transfer results and any cooldown/softban; control arm with
manual play.

**Observe.** Success ratios, cooldown errors, warnings, inventory deltas.

**Pass/fail.** Pass: no rejection beyond normal cooldowns and no warning. Fail:
server rejects or flags automation at human cadence.

**A fail changes.** `DETECTION_SPEC.md` §3/§5, `TIER_DECISION.md` §2.

**Status.** **BLOCKED** — needs implementation + staged account + device.

## 2. Summary table

| ID | Question | Measured | Status | Files affected on result |
|---|---|---|---|---|
| E0.1 | Contract counts | `OK fields=18 types=50 screens=10 tests=10`, exit 0 | **CONFIRMED** | `CODE_CONTRACTS.md`, `UI_SPEC.md` |
| E0.2 | Provider realism | default `gps`; no `hush-GPS` | **CONFIRMED** | `CODE_CONTRACTS.md` |
| E0.3 | Single gate reachability | declaration only; controller is sole caller | **CONFIRMED** | `CODE_CONTRACTS.md` |
| E0.4 | Mock flag on synthetic fix | `new Location(providerName)`, no `setMock`; zero game invoke sites | **CONFIRMED** (static) | `DETECTION_SPEC.md` §0/§3 |
| E0.5 | Attestation ceilings | §4 matrix, dated source | **CONFIRMED** | this file, `DETECTION_SPEC.md` §4 |
| E0.6 | Stub compilation | `kotlinc` absent | **BLOCKED** — needs Kotlin 2.x | `stubs/` |
| E1 | Play Integrity labels per posture | not run | **BLOCKED** — needs rooted Pixel/Android 13-15 + Play-licensed probe | `DETECTION_SPEC.md` §4, `TIER_DECISION.md` §1/§6 |
| E2 | Mock flag read in game | not run | **BLOCKED** — needs rooted Android 13 + Frida/Zygisk probe | `DETECTION_SPEC.md` §0/§3 |
| E3 | Sensor cross-check | not run | **BLOCKED** — needs sensor device + 30 min/arm | `DETECTION_SPEC.md` §3 |
| E4 | Server sweep | not run | **BLOCKED** — needs staged account + device + authorisation | `DETECTION_SPEC.md` §3, `TIER_DECISION.md` §2 |
| E5 | OS ceiling matrix | not run | **BLOCKED** — needs physical API 31-35 devices | §4, `DETECTION_SPEC.md` §4 |
| E6 | Quago runtime | not run | **BLOCKED** — needs rooted device + PCAP | `DETECTION_SPEC.md` §4 |
| E7 | Firebase App Check | not run | **BLOCKED** — needs device + PCAP | `DETECTION_SPEC.md` §1 |
| E8 | UI timing | not run | **BLOCKED** — needs built UI + 720×1600 device | `UI_SPEC.md` §6/§7 |
| E9 | Alpha/occlusion | not run | **BLOCKED** — needs built UI + device | `UI_SPEC.md` §2/§5 |
| E10 | Delivery fields | not run | **BLOCKED** — needs instrumented build + rooted device | `CODE_CONTRACTS.md`, `DETECTION_SPEC.md` §3 |
| E11 | Permission bypass | not run | **BLOCKED** — needs built module + device | `DETECTION_SPEC.md` §1 |
| E12 | Hiding chain combined | not run | **BLOCKED** — needs five-arm rooted matrix | `DETECTION_SPEC.md` §4, `TIER_DECISION.md` §1 |
| E13 | Cooldown gate runtime | not run | **BLOCKED** — needs implementation + device | `CODE_CONTRACTS.md`, `DETECTION_SPEC.md` §3 |
| E14 | Automation acceptance | not run | **BLOCKED** — needs implementation + staged account + device | `DETECTION_SPEC.md` §3/§5 |

No item is left without an experiment. No result is currently REFUTED because
no runtime experiment has run; E0.4 narrows the mock claim to the object PGRazor
constructs, and E2 owns the remaining question.

## 3. Android-version attestation ceilings — standing maintenance note

**Source and check date.** Google Play Integrity verdict documentation,
`https://developer.android.com/google/play/integrity/verdicts`, and standard
request documentation,
`https://developer.android.com/google/play/integrity/standard`, both accessed
2026-11-24. These are the dated anchors for the matrix; if the pages change, the
matrix is re-dated and E5 is re-run.

| OS band | `MEETS_DEVICE_INTEGRITY` | `MEETS_BASIC_INTEGRITY` | `MEETS_STRONG_INTEGRITY` |
|---|---|---|---|
| Android 13+ (API 33+) | Hardware-backed proof the bootloader is locked and the OS is a certified manufacturer image | Google root of trust only; bootloader may be locked or unlocked | Device integrity plus security updates within the last year for all partitions |
| Android 12 and lower (API ≤32) | Device integrity label, but without the 13+ hardware-backed boot proof | Basic system integrity | Hardware-backed boot integrity only; no recent-security-update requirement — gate on `deviceAttributes.sdkVersion` as Google recommends |

Additional ceilings and conditions from the same pages:

- Standard API requests are supported on Android 5.0 (API 21) and higher; the
  game's `minSdk` is 28, so API 21-27 are out of scope for this product.
- On Android 13+, optional `MEETS_BASIC_INTEGRITY` and `MEETS_STRONG_INTEGRITY`
  labels are returned only if the requesting app is licensed (installed or
  updated from Google Play). An APKMirror-sideloaded game is expected to be
  `UNLICENSED`/`UNRECOGNIZED_VERSION`; that does not remove
  `MEETS_DEVICE_INTEGRITY`, but it can remove the optional labels.
- `appIntegrity` is `PLAY_RECOGNIZED` only when package, certificate and version
  match Play records. Tier B keeps the APK byte-identical and Niantic-signed, so
  the expected result is `PLAY_RECOGNIZED` only if the installed version is in
  Play's records; a repack is `UNRECOGNIZED_VERSION` by definition.
- Standard tokens are replay-protected: re-decrypting the same token clears the
  device verdict and sets app/licensing to `UNEVALUATED`. Any probe that caches
  and replays a token will report a false failure.
- `deviceAttributes.sdkVersion` is not evaluated when the device is not
  trustworthy enough; an empty `deviceAttributes` is a signal, not a missing
  field.

**Cadence.** Re-check this note quarterly (next 2027-02-24), after every Play
Integrity library / Google Play services update, and after every Android
security patch that changes the 12-month strong-integrity window. Record the
device's patch level with the verdict; a strong label on an old patch is a
ceiling event, not a pass.

## 4. What a pass buys, what a fail rewrites

- A pass on E1/E12 keeps Tier B at its current Detection score, with the caveat
  that the game's server verdict is still invisible; only the probe posture and
  the client token issuance are measured.
- A fail on E1/E12 rewrites `DETECTION_SPEC.md` §4 and `TIER_DECISION.md` §1/§6
  and caps Tier B Detection at 2.
- A pass on E2 keeps the "app-constructed location is not a mock" statement;
  a fail moves mock visibility into `DETECTION_SPEC.md` §0 and §3.
- A pass on E3 removes sensor cross-check from the kill-look list; a fail adds it
  as a producing-code requirement and raises the Tier B risk.
- A pass on E4 confirms the single gate as the only client-side cooldown control;
  a fail adds a server-response clamp to `DETECTION_SPEC.md` §3.
- A pass on E8/E9 keeps the Phase U density/alpha model; a fail rewrites
  `UI_SPEC.md` in place.
- A pass on E10 keeps the Phase C provider/altitude/accuracy contract; a fail
  rewrites `CODE_CONTRACTS.md` LocationEngine/DeliveryChannel.
- E5 and the maintenance note are never "done": they carry the dated re-check.

## `pgrazor/research/README.txt`

FRIDA RESEARCH TOOLS ONLY

Production builds use the compiled native/Java runtime. Frida is retained for explicitly selected research builds (--research-runtime), never as a production fallback. Keep research installs on the authorized MuMu; no physical phone operation is implied.

Retained entry points in ../diagnostics: il2cpp-survey.js, camera-probe.js, scene-probe.js, interaction-probe.js and nativebridge probes. ../embedded-agent.js supplies research bootstrap/location/auth/transport; ../runtime/bundles.json is the complete ordered research bundle manifest. ../vendor contains the required Frida Java bridge, its patch/provenance and licenses. These files are intentionally identifiable and not production APK assets.

Native schema inputs live at ../native/schema/routes.json and gifts.json. Update these validated descriptors after research, regenerate the corresponding headers using tools/native_routes_schema.py and tools/native_gift_schema.py, and verify actual native fixtures. Production builds must not extract metadata from research JavaScript.

Retired: JavaScript quick-close, quick-ball, quick-summary gameplay, runtime/features factories, and transitional adapters outside the retained research closure. Their native C++/Java replacements and native fixtures remain. Legacy adapter-only tests were retired with their implementations; retained research Node tests still run via tools/check.py.

Diagnostic results establish hypotheses, not native correctness. Check method ABI, thread ownership, rooted-object lifetimes, stale/revoked settings and failure paths in the compiled implementation before packaging production. Compilation does not make code unrecoverable or embedded secrets safe.

## `docs/APK_FIELD_GUIDE.md`

# The APK Field Guide

**Architecture-first notes for understanding, building, and maintaining Android game companions.**

Version 0.1 — evidence from four Pokémon GO 0.435.2 repacks, plus the PGRazor source tree.

> This is a study guide, not a cheat manual. It explains how these apps are put
> together and why the choices matter. It does not reproduce game protocols,
> anti-cheat bypasses, or account theft. Analyze only APKs you own or are
> authorized to inspect. Do not redistribute modified game clients.

---

## 0. How to use this guide

There are three ways to read it:

1. **As a map** — read Part 1 and Part 3 to understand the whole design space.
2. **As a case-study book** — read Part 4 after Part 1.
3. **As a build checklist** — read Part 5 and Part 7 when you start coding.

Every claim should be tagged in your own notes:

- **Verified** — seen directly in the APK, source, or a reproducible command.
- **Inference** — a reasonable conclusion from evidence, but not proven.
- **Open** — needs a device, clean stock baseline, or dynamic test.

The most common beginner mistake is treating a string in a binary as proof.
`frida`, `DexClassLoader`, or `overlay` can be a stock library string. Evidence
must connect the string to an execution path.

---

## 1. The mental model

### 1.1 An APK is a signed zip

An APK contains:

| Part | What it is | Why it matters |
|---|---|---|
| `AndroidManifest.xml` | binary XML | identity, permissions, exported components, startup |
| `classes*.dex` | Dalvik bytecode | Java/Kotlin logic, loaders, reflection |
| `resources.arsc` + `res/` | resources | layouts, strings, drawables, config |
| `lib/<abi>/*.so` | native ELF | JNI, Unity/IL2CPP hooks, crypto, rendering |
| `assets/` | arbitrary files | UI payloads, models, remote-loader resources |
| `META-INF/` | signing blocks | who built it and whether it was modified |

The package name is **not** identity. Four APKs in the lab all declare
`com.nianticlabs.pokemongo`; their signers are different:

| APK | Signer | Size |
|---|---|---|
| PGRazor | `CN=PGRazor Local Development` | 183.5 MB |
| PGS Delta | `CN=pgs` | 185.7 MB |
| PGS rhGEK | `CN=hela` | 211.2 MB |
| Rasiel | `CN=Mod` | 200.1 MB |

Android uses the signing certificate to decide whether an update is the same
app. A server may also use it, or a local integrity check may compare it. That
is why signature spoofing appears in this space: a repack wants local code to
believe it still has the original signer.

### 1.2 The process is the real boundary

An Android app is a Linux process with:

- a UID and SELinux domain,
- an ART runtime and app class loader,
- a main/UI thread and background threads,
- JNI native libraries,
- a game engine (Unity/IL2CPP here) with its own threads and GC.

A mod can live at several layers:

```
Input / UI
   ↓
Java control plane          ← settings, menu, lifecycle, permissions
   ↓
Transport / bridge          ← typed calls, JNI, reflection, DEX rewrite
   ↓
Native runtime              ← hooks, IL2CPP metadata, game-thread work
   ↓
Game / Unity / IL2CPP       ← engine objects, render loop, network
```

The layer you choose determines:

- how fast it is,
- how fragile it is across game updates,
- how detectable it is,
- how much of the app you must re-sign or patch,
- how hard it is to test.

### 1.3 Data flow, not feature list

Every feature can be described as a loop:

```
intent → state change → command → effect → observation → UI
```

For a location control:

```
joystick vector
  → movement state
  → native location command
  → game reads location
  → UI/telemetry observes the result
```

For an automation feature:

```
world observation
  → policy decision
  → one request
  → outcome (success / failure / uncertain)
  → cooldown or retry policy
```

If you cannot draw this loop, you do not understand the feature yet. A feature
that mutates game state without an explicit outcome state is a bug factory.

---

## 2. The toolchain and evidence discipline

### 2.1 Static tools

| Tool | Use | Limit |
|---|---|---|
| `aapt2 dump badging` | package, SDK, native ABIs | not code |
| `aapt2 dump xmltree` | decoded manifest | not resources |
| `apksigner verify --print-certs` | signer identity, scheme versions | not trustworthiness |
| `jadx` | DEX → Java-like source | reconstructs, not original source |
| `apktool` | resources + smali | not native |
| `dexdump -d` | bytecode truth when jadx is wrong | verbose |
| `readelf` / `objdump` | ELF sections, symbols, strings | not behavior |
| Ghidra | native disassembly/decompilation | time-consuming |
| Il2CppDumper | Unity metadata ↔ native offsets | version-specific |
| `strings` | quick leads | noisy; never proof |

### 2.2 Dynamic tools

Use only on a device you own, with an app you are authorized to test:

- `logcat` — lifecycle, crashes, JNI errors.
- Frida — runtime inspection and hook experiments.
- `mitmproxy` — TLS traffic you are allowed to inspect.
- `strace` / `perfetto` — syscalls, threads, timing.
- Android Studio profiler — CPU, memory, allocations.

Dynamic evidence is stronger than static strings, but it is still scoped to one
device, one build, and one moment.

### 2.3 Triage order

1. **Identity** — hash, package, version, signer, SDK, ABI.
2. **Manifest** — permissions, exported components, backup, cleartext, providers.
3. **DEX** — class count, mod namespace, loaders, reflection, native registration.
4. **Native** — extra libraries, JNI exports, hook engines, embedded ELF.
5. **Assets** — UI payloads, maps, fonts, hidden archives.
6. **Network** — URLs, hosts, auth flows, update channels.
7. **Behavior** — only then, on a device.

This order avoids the classic trap of spending hours in native code when the
manifest already proves the app exports an OAuth redirect with no permission.

---

## 3. The architecture patterns

### 3.1 Pattern A — patched client + injected DEX

The repack keeps the official game, rewrites a few call sites in DEX, adds a
small mod DEX, and re-signs the APK.

Examples: PGRazor non-root, PGS Delta, Rasiel.

**Strengths**

- No root required.
- Direct access to Java APIs and the game process.
- A small patch can be enough for a first version.

**Weaknesses**

- Every game update can invalidate offsets, method signatures, or DEX patterns.
- Re-signing breaks signature-based trust unless you spoof or patch checks.
- The patch tool must be transactional and must verify exact matches.
- Distribution is awkward: users must uninstall the official app.

**Good practice**

- Rewrite exact methods, not broad patterns.
- Preserve original bodies under a renamed method.
- Fail the build if a target is missing, duplicated, or overloaded.
- Record counts and hashes in a build receipt.
- Never silently fall back to a second engine on the same address.

### 3.2 Pattern B — root / Zygisk module

The official game stays untouched; a root module injects code at process
startup.

**Strengths**

- Official APK and signer remain intact.
- Can support many game versions with runtime discovery.
- Clean update story for the game.

**Weaknesses**

- Root is a hard requirement and a security trade-off.
- Module APIs and root implementations vary.
- Injection timing is everything: too early, the runtime is not ready; too
  late, the game has already cached state.
- Failures can crash the game before your logs exist.

**Good practice**

- Defer native work until the engine is observed.
- Keep a startup grace period.
- Make every hook idempotent.
- Validate the owner thread before touching engine state.
- Provide a visible health/status channel.

### 3.3 Pattern C — native-only

A single large `.so` contains the hooks and feature logic. PGS rhGEK is the
extreme case: `libmain.so` is 38.9 MB, with a second ELF embedded inside it.

**Strengths**

- Small DEX/resource surface.
- Native speed and direct IL2CPP access.
- Harder to read with Java-only tools.

**Weaknesses**

- Very hard to maintain and review.
- One binary carries all features and all risk.
- A tiny game update can break many offsets at once.
- Debugging is expensive.
- Huge binaries increase download, load, and memory costs.

**Rule:** native-only is a performance decision, not an architecture. If you
cannot explain the module boundaries inside the binary, you do not have an
architecture.

### 3.4 Pattern D — remote payload

A tiny bootstrapper downloads a signed payload (`menu.dex`, `libholomod.so`)
and loads it into the game process. Rasiel is the clearest example.

**Strengths**

- Update features without reinstalling the APK.
- Keep the shipped APK small.
- Can ship different payloads per game version.
- Cryptographic manifest can enforce version floors and hashes.

**Weaknesses**

- The update server becomes a code-execution trust boundary.
- A stolen signing key or compromised server means arbitrary code in the game.
- Offline behavior is limited.
- Users cannot audit what will run later.
- Revocation and key rotation are hard.

**Good practice**

- Sign the manifest, not just the hash.
- Verify game version, payload version, and rollback floor.
- Stage atomically; verify after write; never execute a partially written file.
- Use short manifest lifetimes, but have a safe offline policy.
- Separate the update key from the OAuth/client secrets.
- Log the exact payload identity.

### 3.5 Pattern E — separate app / accessibility / overlay / VPN

The mod is not inside the game process. It uses Android accessibility, an
overlay, a VPN, or mock location.

**Strengths**

- No game patching or re-signing.
- Easier distribution and update.
- Clear separation from the game.

**Weaknesses**

- Limited access to game state.
- Accessibility and overlay permissions are sensitive and visible.
- Mock location is easy to detect or block.
- Timing and input injection are less reliable.

This is often the right choice for a **legitimate companion app** and the wrong
choice for deep in-process automation.

### 3.6 Comparison matrix

| Dimension | Patched DEX | Root/Zygisk | Native-only | Remote payload | Separate app |
|---|---|---|---|---|---|
| Install friction | high | high | high | high | low |
| Game update fragility | high | medium | high | medium | low |
| Performance ceiling | high | high | highest | high | low |
| Auditability | medium | medium | low | low | high |
| Security risk | medium | high | high | highest | low |
| Feature depth | high | high | highest | high | low |
| Maintenance cost | medium | high | highest | medium | low |

There is no "best" row. There is only the row that matches the product.

---

## 4. Case studies

### 4.1 PGRazor — the transparent control plane

PGRazor is the only one of the four with source available in this workspace.
Its APK shows the same shape as the source:

- 4 DEX files, 28 native libraries, 2,249 assets.
- `assets/pgrazor/arm64-v8a/libpgrazor-core.so` (3.0 MB) and
  `libpgrazor-art.so` (0.5 MB), plus x86_64 variants.
- A `pgrazor.bootstrap` ContentProvider for startup.
- A Java `Control` API, a typed `NativeRuntimeTransport`, and a native runtime
  manager with feature hosts.
- A build pipeline that compiles Java, rewrites exact DEX call sites, packages
  assets, signs, and records source/DEX hashes.

**Why it is the best learning base**

- The layers are visible: Java control plane → transport → native manager →
  feature hosts.
- The build is reproducible without Gradle.
- The native boundary is a versioned C ABI, not a pile of ad-hoc JNI calls.
- The DEX rewriter preserves original method bodies and fails on ambiguity.
- The test gate is device-free and broad.

**What to improve**

- The largest files are too dense; split by feature and add boundaries.
- Device verification is still a separate evidence class.
- The repository needs a real history and a release discipline.
- UI layout and density handling need the same rigor as the native code.

### 4.2 PGS Delta — the modular Java + native product

PGS Delta has 6 DEX files, 30 native libraries, and 1,193 assets. Its mod code
is split into small, readable DEX modules:

- `classes4.dex` — signature spoofing: a dynamic `IPackageManager` proxy
  rewrites the app's own `PackageInfo` signatures to the original Niantic
  certificate and hides `REQUEST_INSTALL_PACKAGES`.
- `classes5.dex` — custom Google OAuth: authorization code + PKCE, encrypted
  refresh-token storage in Android Keystore, native token bridge.
- `classes6.dex` — map UI, premium delivery, APK update/verify.

The native side is a loader + payload design:

- `libmain.so` (200 KB) — scheduler and `pgs_*_tick` entry points.
- `libpgspayload.so` (10.5 MB) — hooks, IL2CPP integration, location, map,
  account, gym/raid/PvP, auto-catch/spin/transfer, IV, cooldown.
- `libshadowhook_nothing.so` (1.2 KB) — a tiny ShadowHook-related shim.

**Strengths**

- `allowBackup=false`, cleartext disabled, no-backup token storage.
- PKCE + state + redirect validation are implemented carefully.
- AES-256-GCM with Android Keystore and authenticated AAD.
- Atomic files and read-back verification.
- Update staging uses size/hash checks and `PackageInstaller`.

**Risks**

- Signature spoofing is a local trust-boundary attack.
- The ID token payload is parsed without verifying the JWT signature.
- The update path verifies SHA-256, but not the APK signature.
- The OAuth redirect is exported.
- The native payload is large and opaque.
- It shares the Google OAuth client ID with Rasiel.

**Lesson:** good crypto at rest does not fix a weak update trust chain.

### 4.3 PGS rhGEK — the native monolith

PGS rhGEK has only 3 DEX files and 28 native libraries, but `libmain.so` is
38.9 MB. Its `.text` is ~8.8 MB, `.data` is ~27 MB, and a second ELF begins at
file offset 9,913,909. Strings include Dobby, `JNI_OnLoad`, `dlopen`, Mapbox,
`libhela.so`, and access-token fields.

This is the "one big native library" architecture:

- no mod DEX to read,
- all feature logic in native code,
- an embedded payload or statically linked component,
- a large attack surface and a large update risk.

**Strengths**

- Very small Java surface.
- Direct native performance.
- Harder for casual inspection.

**Risks**

- Poor auditability.
- One game update can break everything.
- The embedded ELF and `libhela.so` relationship is unresolved.
- The binary is large enough that load time and memory matter.

**Lesson:** "harder to inspect" is not the same as "more secure."

### 4.4 Rasiel — the remote payload

Rasiel ships a 32 KB `classes4.dex` that:

- verifies the APK signer against a pinned hash (but fails open),
- probes an update endpoint,
- fetches and verifies a signed manifest,
- downloads `menu.dex` and `libholomod.so`,
- stages them under `codeCacheDir/payload-final`,
- loads them with `DexClassLoader`,
- hooks seven official call sites for location, lifecycle, sign-in, and redirect.

**Strengths**

- ECDSA P-256 manifest signature.
- SHA-256 for every artifact.
- Game-version match and rollback floor.
- 7-day manifest window.
- Atomic staging and read-only files.
- No offline fallback.

**Risks**

- The operator controls a signed code-execution channel inside the game.
- A compromised server or signing key is arbitrary code execution.
- Google sign-in is delegated to remote code.
- `GoogleWebAuth$Redirect` is exported and permissionless.
- The actual OAuth URI handling is in the remote payload, so it cannot be
  audited from the shipped APK.
- `SYSTEM_ALERT_WINDOW` is declared but no overlay code exists locally.

**Lesson:** remote updates are a product capability and a security liability.
Treat the update key like a release signing key, because it is one.

### 4.5 Cross-cutting observations

1. **Same package, different identity.** All four are
   `com.nianticlabs.pokemongo`; signers differ. Never trust the package name.
2. **Same OAuth client ID in PGS Delta and Rasiel.** The client ID
   `848232511240-dmrj3gba506c9svge2p9gq35p1fg654p` appears in both, despite
   different namespaces and signers. This is a shared ecosystem indicator.
3. **Signature spoofing is a local check, not a server check.** PGS Delta can
   make local `PackageManager` queries return the original certificate; that
   does not prove the server accepts the install.
4. **Manifest hygiene varies.** PGS Delta disables backup and cleartext; Rasiel
   and PGS rhGEK leave both on; PGRazor does too.
5. **Overlay permission is not overlay code.** Rasiel declares
   `SYSTEM_ALERT_WINDOW`, but no shipped code creates an overlay. The permission
   is for the remote payload.
6. **Update trust is the most common weak point.** Hash checks over the same
   channel are not a signature check. Verify the APK signer before install.

---

## 5. Building your own: the PGRazor blueprint

If the goal is a maintainable product, start from PGRazor's shape, not from a
native monolith.

### 5.1 Layers

```
UI / settings / overlays
        ↓
Control API (stable, testable)
        ↓
Transport (typed binary or JNI)
        ↓
Runtime manager (lifecycle, health, feature registry)
        ↓
Feature modules (one responsibility each)
        ↓
Game integration (hooks, metadata, offsets)
```

### 5.2 Rules that save months

1. **One writer per state domain.** Settings, location, and automation state
   need explicit owners.
2. **Stable public API.** Persisted keys and bridge signatures are contracts.
3. **Version every boundary.** ABI version + size, transport frame version,
   schema version.
4. **Fail closed.** Missing metadata, wrong thread, unknown opcode, or hash
   mismatch must stop the feature, not guess.
5. **No second engine on the same address.** One hook owner per target.
6. **Short leases.** A location or foreground state should expire.
7. **Uncertain outcome = pause.** Never retry an action whose result is unknown.
8. **Atomic persistence.** Write, verify, rename, and flush on background.
9. **Evidence classes.** Compile, unit test, fixture, device, and field are
   different claims.
10. **No secrets in the client.** OAuth client IDs are public; refresh tokens
    and signing keys are not.

### 5.3 Native boundary

- Expose a small C ABI with `version` and `size`.
- Hide everything else with visibility and a version script.
- Do not let C++ exceptions cross the boundary.
- Validate owner thread and metadata before touching game state.
- Use `CLOCK_BOOTTIME` for leases, not wall clock.
- Keep hook trampolines alive for the process lifetime.
- Log a startup receipt with game version, runtime, and feature states.

### 5.4 Security checklist

- [ ] Release build uses a dedicated key, never the local dev key.
- [ ] No keystore, token, password, or personal coordinate is tracked.
- [ ] OAuth uses PKCE, state, exact redirect validation, and a verified ID token.
- [ ] Refresh tokens use Android Keystore with authenticated encryption.
- [ ] Update APK is signature-verified, not just hash-verified.
- [ ] Exported components are minimized and permission-protected.
- [ ] `allowBackup`, cleartext, and legacy storage are deliberate choices.
- [ ] FileProviders expose only the minimum path.
- [ ] Logs redact tokens, account IDs, and precise location.
- [ ] Remote payload keys are separate from release keys and rotatable.

### 5.5 Performance checklist

- [ ] Startup path has a budget and a trace.
- [ ] No allocations in per-frame native callbacks.
- [ ] UI overlays are cheap and removable.
- [ ] Tile/map work is bounded and cancelable.
- [ ] Native calls are batched where possible.
- [ ] Logs are rate-limited.
- [ ] Slow tests are measured, not guessed.

---

## 6. A learning path

### Stage 0 — Android fundamentals

Build a hello-world app. Inspect its APK with `aapt2`, `apksigner`, and `jadx`.
Learn manifest, DEX, resources, signing, and ABI.

### Stage 1 — static analysis of your own app

Add a button, a setting, a background task, and a small JNI call. Find each in
the APK. Explain the data flow from tap to native.

### Stage 2 — Java control plane

Build a settings model with one writer, atomic persistence, and a unit test.
Add a fake transport so the UI can be tested without a device.

### Stage 3 — native bridge

Expose one C function with a versioned struct. Call it from Java. Test error
codes, wrong thread, and missing library.

### Stage 4 — hooking a toy app

Hook a harmless method in an app you wrote. Verify the original still runs,
the hook is idempotent, and unload is safe. Then stop; do not hook a game yet.

### Stage 5 — engine integration

Learn Unity/IL2CPP metadata, method discovery, and offset validation. Use a
test build and a schema, not hard-coded addresses.

### Stage 6 — security and auth

Implement OAuth with PKCE and state. Verify the ID token. Store the refresh
token in Keystore. Write a threat model for the update path.

### Stage 7 — release engineering

Produce a reproducible APK, a checksum, a changelog, a rollback, and a CI gate.
Sign with a release key that never touches the repo.

### Stage 8 — comparative case study

Re-read the four APKs with the guide. For each one, write:

- its trust boundaries,
- its update path,
- its failure modes,
- one thing it does better than PGRazor,
- one thing PGRazor does better.

That exercise is worth more than memorizing offsets.

---

## 7. Checklists

### New feature

- [ ] One sentence: what changes for the user?
- [ ] Data flow drawn.
- [ ] Owner of state named.
- [ ] Failure and cancel paths defined.
- [ ] Test at the lowest layer.
- [ ] Device check planned.
- [ ] Blast radius named.

### Native hook

- [ ] Exact target and signature verified.
- [ ] One hook owner.
- [ ] Original call preserved.
- [ ] Thread/GC assumptions checked.
- [ ] Trampoline lifetime documented.
- [ ] Failure leaves the game alive.
- [ ] Logs identify the hook and game version.

### Release

- [ ] Broad test gate green.
- [ ] APK signature verified.
- [ ] Hash and size recorded.
- [ ] Changelog and known issues written.
- [ ] Rollback artifact retained.
- [ ] No secrets or personal data in the build.
- [ ] Version and game profile match.

---

## 8. Glossary

- **ART** — Android Runtime; executes DEX.
- **DEX** — Dalvik Executable; bytecode container.
- **JNI** — Java Native Interface.
- **IL2CPP** — Unity's C++ translation of C# code.
- **Zygisk** — Magisk's process-injection module API.
- **PLT/GOT** — native dynamic-linking tables; common hook targets.
- **Trampoline** — code that preserves and forwards an original call.
- **PKCE** — proof key for code exchange; protects OAuth authorization codes.
- **AAD** — additional authenticated data; binds ciphertext to context.
- **Rollback floor** — minimum accepted update version; prevents downgrade.
- **Trust boundary** — a place where data or code crosses from one authority to
  another.

---

## 9. Open questions for the next edition

- Clean stock 0.435.2 baseline: which manifest flags and permissions are stock?
- PGS rhGEK: what is the embedded ELF, and what is `libhela.so`?
- PGS Delta: does the native payload verify token/account data independently?
- PGRazor: APK-to-source equivalence and release-key discipline.
- All four: which behaviors are local checks versus server-enforced?

Those questions are deliberate. A guide that pretends to know everything is
worse than a guide that labels its unknowns.

## `docs/APP_FEATURE_ATLAS.md`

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

## `docs/FEATURE_CATALOG.md`

# PGRazor Feature Catalog and Product Direction

Status: discovery draft  
Scope: user-facing capabilities observed in the four APKs in `apks/`  
Purpose: decide what to build, what to simplify, and what to deliberately not build

> **Looking for the actual in-game features?** This document is the strategic
> view. The detailed, per-app, per-capability inventory is in
> [`INGAME_FEATURE_MATRIX.md`](INGAME_FEATURE_MATRIX.md) -- 10 gameplay domains,
> ~200 named capabilities, evidence tags, and automation levels.

This is not a clone list. It is a capability map built from four different
architectures:

- **PGRazor** -- source-first Java control plane plus native runtime
- **PGS Delta** -- Java modules plus a large native payload
- **PGS rhGEK** -- native-only monolith
- **Rasiel** -- tiny DEX bootstrapper plus a remote signed menu payload

The most useful question is not "which app has the most features?" It is
"which capabilities make a person feel in control, and which ones only add
failure modes?"

## Evidence Legend

| Mark | Meaning |
|---|---|
| `S` | Verified in PGRazor source or project documentation |
| `D` | Verified in decompiled DEX/classes or DEX strings |
| `N` | Observed in native symbols/strings; behavior not independently verified |
| `A` | Observed in assets, labels, or tab names |
| `R` | Lives in a remote payload that was not present in the APK |
| `?` | Open question or insufficient evidence |

PGS Delta and PGS rhGEK feature names come largely from native symbols and
strings. They are evidence of capability, not proof that every capability is
reachable from the current UI. Rasiel's actual menu logic is remote, so its
feature set is inferred from assets and loader behavior.

## Executive Summary

1. All four products expose roughly the same **job map**: move, catch,
   collect, battle, manage, observe, configure, recover.
2. The differences are mostly **architecture and trust**, not imagination.
   PGRazor is visible and maintainable; PGS Delta is modular but opaque in
   the native payload; PGS rhGEK is a black box; Rasiel is a remote black box.
3. The category has a **feature-count trap**. More switches create more state
   combinations, more update fragility, and more ways to fail silently.
4. Users do not experience "features." They experience **outcomes and
   confidence**: "Did it move?", "Did it catch?", "Why did it stop?", "Is my
   account/settings safe?"
5. The strongest product position is a **trustworthy automation cockpit**:
   fewer promises, visible state, safe defaults, fast recovery, and a lab
   mode for power users.
6. The first foundation investment should be **observability**, not another
   automation feature. Every later feature becomes cheaper to debug and safer
   to ship when the app can explain itself.

## What A Person Is Actually Trying To Do

| Job | User thought | Product surface |
|---|---|---|
| Move | "Put me there without fiddling." | joystick, teleport, route, GPX, cooldown |
| Catch | "Catch this before it flees." | encounter, ball, berry, throw, catch chance |
| Collect | "Clear the map while I watch." | auto-catch, auto-spin, quests, gifts |
| Progress | "Finish this route/task." | routes, research, buddy, eggs, raids |
| Manage | "Keep the good ones, drop the rest." | inventory, IV, transfer rules, tags |
| Account | "Use the right account safely." | profiles, login, session, backup |
| Observe | "Tell me what is happening." | status, map, feed, logs, diagnostics |
| Configure | "Make it mine." | overlay, theme, positions, defaults |
| Recover | "Get me back to a known state." | update, restart, rollback, export |

These are **jobs**, not modules. A good architecture gives each job one
obvious home.

## Capability Inventory

### 1. Movement and Location

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Virtual joystick | S | N | N | A |
| Teleport / coordinate entry | S | N | N | A |
| Saved places / favorites | S | ? | ? | A |
| Hotspots | S | ? | ? | A |
| GPX route import/playback | S | ? | ? | A |
| Auto-walk / idle walk | S | N | N | A |
| Walk speed control | S | N | N | A |
| Map tap-to-move / POI | S | N | N | A |
| Route discovery/selection | S | ? | ? | A |
| Cooldown timer/history | S | N | N | A |
| Location repack / spoof mode | S | N | N | R |
| Last-location restore | S | ? | ? | ? |

Human read: movement is the **trust anchor**. If movement is visibly wrong,
nothing else feels safe. This domain needs a single location state, a clear
cooldown model, and a visible "why did it stop?" reason.

### 2. Encounter and Catching

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Manual encounter controls | S | N | N | A |
| Auto-catch | S | N | N | R |
| Quick ball | S | N | N | A |
| Berry selection / auto-berry | S | N | N | A |
| Throw timing / curve/excellent | S | N | N | R |
| Catch chance / IV preview | S | N | N | A |
| Shiny / hundo alerts | S | N | N | A |
| Encounter scanner / nearby feed | S | N | N | A |
| Uncertain-outcome pause | S | ? | ? | ? |
| Flee/retry rules | S | ? | ? | ? |

Human read: catching is the **highest-stakes loop**. A wrong tap is
recoverable; a duplicated or silent action is not. The UI should show one
current encounter, one action, and one outcome.

### 3. Collection and Inventory

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Auto-spin stops/gyms | S | N | N | R |
| Quest / research automation | S | N | N | A |
| Gifts / stickers | S | N | N | A |
| Buddy feeding / emotion | S | N | N | A |
| Egg incubation | S | N | N | A |
| Item cleanup / caps | S | N | N | A |
| Inventory / IV display | S | N | N | A |
| Transfer rules | S | N | N | A |
| Keep favorites / eggs / protected | S | N | N | A |
| Keep XXS / XXL | S | ? | ? | ? |
| Batch evolution | S | ? | ? | A |
| Evolve-transfer | S | ? | ? | ? |
| Tag / category management | S | ? | ? | A |

Human read: collection is where **rules beat toggles**. Users want to state
an intention ("keep PvP, shinies, favorites, eggs") and trust the app to
apply it consistently. This should be a policy engine, not twelve switches.

### 4. Battle and Raids

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Rocket battles / minigame | S | N | N | A |
| Gym battles | S | N | N | A |
| Raids / auto-raid | S | N | N | A |
| Dynamax | S | ? | ? | ? |
| PvP keep / rank rules | S | N | N | A |
| Remote gym | S | ? | ? | ? |
| Healing / revive | S | ? | ? | A |
| Battle team rules | S | ? | ? | ? |

Human read: battle automation is **high variance**. It needs conservative
defaults, explicit team rules, and a hard stop when the game state is
unexpected. It is a later-cycle feature, not foundation.

### 5. Accounts and Session

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Multi-account profiles | S | N | N | A |
| Account chooser | S | D | ? | A |
| Google OAuth | S | D | N | D |
| Encrypted token/session storage | S | D | N | R |
| Account-scoped settings | S | ? | ? | ? |
| Account-scoped location/cooldown | S | ? | ? | ? |
| Session restart/recovery | S | ? | ? | ? |
| Backup/export/import | S | ? | ? | ? |
| Signature spoof for local checks | - | D | ? | D |
| Exported OAuth redirect | - | D | ? | D |

Human read: accounts are **identity and safety**. The user must always know
which account is active, what is shared, and what is isolated. This domain
deserves the strongest state machine and the most conservative failure
behavior.

### 6. Map, Feed, and Observation

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| Live map | S | N | N | A |
| Map tiles / cache | S | D | N | ? |
| POI layer / markers | S | N | N | A |
| Pokémon feed / filters | S | N | N | A |
| Place search | S | ? | ? | ? |
| Event/log panel | S | D | N | A |
| Status overlays | S | N | N | A |
| Notifications | S | ? | ? | ? |
| Diagnostics / export | S | ? | ? | A |

Human read: observation is the **trust surface**. A map that flickers, a feed
that lies, or a status that says "running" when it is stuck destroys more
trust than a missing feature.

### 7. UI, Configuration, and Recovery

| Capability | PGRazor | PGS Delta | PGS rhGEK | Rasiel |
|---|---|---|---|---|
| In-game menu | S | N | N | A |
| Floating overlay | S | N | N | A |
| Themes / light/dark | S | ? | ? | A |
| Draggable overlays | S | ? | ? | A |
| Settings search | - | ? | ? | ? |
| Profiles / presets | - | ? | ? | ? |
| Permission onboarding | - | D | ? | A |
| Self-update / updater | - | D | N | R |
| APK hash/signature checks | S | D | ? | N |
| Crash/restart recovery | S | ? | ? | ? |
| Log export / redaction | S | ? | ? | A |
| Version/build identity | S | D | N | A |

Human read: configuration is where products become **legible or exhausting**.
The current PGRazor settings surface is large; the next step is not more
pages, but better information architecture and search.

## What The Four Apps Teach

### PGRazor

- **Strength**: visible Java control plane, native runtime boundaries, typed
  transport, generated game bindings, real device-free gate.
- **Weakness**: feature surface is already broad; settings and overlays are
  dense; device evidence lags source evidence.
- **Lesson**: this is the best base for a trustworthy product, but it needs
  observability and information architecture more than new features.

### PGS Delta

- **Strength**: modular Java domains for OAuth, map, update, and signature
  handling; strong Keystore AES-GCM token storage; no-backup storage.
- **Weakness**: native payload is large and opaque; signature spoofing is a
  local trust-boundary attack; update integrity is SHA-256 from the same
  channel, not APK-signature verification.
- **Lesson**: good security intentions do not compensate for an opaque
  execution surface. Integrity checks must be anchored in a key, not a hash
  delivered by the same server.

### PGS rhGEK

- **Strength**: one native monolith can be fast and compact at runtime; it
  embeds map and feature code behind a small Java surface.
- **Weakness**: 38.9 MB `libmain.so`, embedded ELF, no mod DEX; almost nothing
  is auditable or replaceable at the Java layer.
- **Lesson**: native-only maximizes control and minimizes maintainability.
  Use native for compute and hooks, not for product structure.

### Rasiel

- **Strength**: tiny bootstrapper; signed remote payload with ECDSA P-256,
  SHA-256, rollback floor, and a short manifest lifetime.
- **Weakness**: operator-controlled code execution inside the game process;
  exported OAuth redirect; key compromise or server compromise is game over.
- **Lesson**: remote loading is an operational trust boundary, not a feature.
  PGRazor should not adopt it for product code.

## The Human Hierarchy

When a person uses an automation app, the priorities are:

1. **Trust** -- "Is this safe for my account and data?"
2. **Reliability** -- "Does it do the same thing every time?"
3. **Legibility** -- "Can I tell what it is doing and why?"
4. **Speed** -- "Does it respond now?"
5. **Power** -- "Can it handle my advanced case?"
6. **Delight** -- "Does it feel good?"

Most feature lists optimize 5 and 6 while neglecting 1-3. That is backwards.
A product that is trustworthy and legible can afford fewer features.

## Three Product Modes

A practical way to serve both new and advanced users:

- **Simple** -- one status, three primary actions, safe defaults.
- **Advanced** -- full controls, rules, profiles, and per-domain settings.
- **Lab** -- read-only diagnostics, event replay, exports, and experiments.

Mode is a presentation and permission layer, not a second implementation.
The same state machine and domain APIs back all three.

## The Feature Value Matrix

### Build Now (foundation)

| Capability | Why now |
|---|---|
| Diagnostics panel with status/reason | Makes every later bug cheaper |
| Redacted log export | Support and learning without leaking data |
| Settings search and profile presets | Reduces the 824-line settings burden |
| One status header for automation | Answers "is it running?" in 10 seconds |
| Version/build identity cleanup | Removes confusion between 0.1.8, 0.3.2, and 0.1 |
| Preview/onboarding polish | First impression and trust |

### Build Next (one complete loop)

| Capability | Why next |
|---|---|
| One automation state machine | Replaces scattered toggles with a clear lifecycle |
| Catch/collect loop with pause/resume | High-value, bounded, testable |
| Uncertainty handling | Prevents silent duplicate actions |
| Route/journey domain | Turns movement into a user-visible plan |
| Encounter cockpit | One decision surface for ball/berry/throw |

### Build Later

- Map/feed reliability and tile performance
- Account/session hardening and recovery
- Battle/raid automation
- Native harness and device evidence
- Release/rollback engineering

### Deliberately Avoid

- Remote code loading in the production APK
- Anti-cheat evasion or detection bypass
- Hidden overlays or credential interception
- Telemetry that collects coordinates, account identifiers, or tokens
- Feature toggles with no owner, no status, and no test

## Foundation Gaps, Ranked

1. **Observability** -- no single answer to "what is running, why did it stop,
   and what happened last?"
2. **State ownership** -- settings, location, accounts, and automation each
   need one writer and one lifecycle.
3. **Information architecture** -- settings are a list of pages, not a map of
   jobs; search and profiles are missing.
4. **Version identity** -- local `VERSION`, preview `versionName`, and runtime
   module version disagree.
5. **Device evidence** -- source and fixture tests are strong; physical-device
   behavior is not routinely captured.
6. **Performance** -- startup, overlay, map, and menu budgets are not visible.
7. **Security/privacy** -- account vault and logging are strong, but export,
   backup, permissions, and update integrity need explicit review.
8. **Modularity** -- several files are 1,500-2,600 lines; domain boundaries
   blur under feature pressure.

## Recommended Product Thesis

**PGRazor as a trustworthy automation cockpit, with a read-only lab mode.**

Not "the app with the most features." Not "the app that loads code from a
server." The product promise is:

> You can see what it is doing, stop it safely, and recover to a known state.

That promise is compatible with learning, power features, and a good UI. It
is also the only promise that survives game updates and device variance.

## Next Three Passes

1. **Pass A -- Observability**: status header, diagnostics panel, redacted
   export, event reasons. No new automation.
2. **Pass B -- Information architecture**: settings search, presets/profiles,
   version identity, one-writer rules.
3. **Pass C -- One complete automation loop**: catch/collect with explicit
   states, uncertainty pause, and device evidence.

## Open Questions

- Which mode is the default for a new user: Simple or Advanced?
- Should presets be local-only, exportable, or both?
- Which account data may appear in logs, and which must be structurally
  impossible to log?
- Is map/feed a core job or an optional module?
- What is the minimum device matrix for release: one ARM64 phone, one
  emulator, one Android version?
- Which features are "learning lab" experiments and should never ship in the
  production APK?

## `docs/FEATURE_REGISTRY.md`

# Feature Registry and Diagnostics

Status: Pass 2 foundation, live signals
Scope: how the capability inventory becomes typed app data, what reports into it, and what the diagnostics screen shows

The product rule is simple: **one writer per truth**. The feature matrix is the
only place where capabilities are described; everything else is generated or
observed.

## The chain

```
docs/INGAME_FEATURE_MATRIX.md          the human inventory (10 domains, 167 capabilities)
        |
        |  tools/feature_registry.py
        v
docs/FEATURES.json                     machine-readable registry (all four apps)
        |
        |  same generator
        v
pgrazor/src/dev/pgrazor/FeatureRegistry.java   PGRazor capabilities, typed, shipped in the APK
```

Regenerate and verify:

```powershell
py -3 -B tools/feature_registry.py          # write both generated files
py -3 -B tools/feature_registry.py --check  # fail if either is stale
```

`tools/check.py` runs the check, and `pgrazor/test/test_feature_registry.py`
asserts sync, uniqueness, domain totals, and that the Java catalog carries
every PGRazor row and no competitor-only row.

## Why ids are domain-qualified

Titles repeat across domains. “Smart healing” exists under both Inventory and
Battles; “Tags/categories” appears in more than one place. A bare slug would
collide and silently merge two different capabilities.

Every feature id is therefore `<domain>.<slug>`:

```
movement.virtual-joystick
catching.quick-catch
hunting.shundo-sniper
inventory.auto-transfer
release.version-build-info
```

Ids are stable API. Renaming a title changes the slug, so rename both
deliberately and let the drift test catch the rest.

## Evidence stays attached

`docs/FEATURES.json` keeps the comparative evidence per app (`S`, `D`, `N`,
`A`, `R`, `?`, `-`) and a boolean `present` for PGRazor. The Java catalog drops
the competitor columns and keeps only what the app can honestly claim:

- `present=true` means “source-verified in this repository.”
- Absence means “not found in the inspected build,” not “impossible.”

A capability is never marked present because a native string exists in a
competitor APK. That evidence belongs in the JSON, not in our product.

## The status board

`FeatureStatus` is a bounded, thread-safe, in-memory record of what features
last did:

- outcomes: `ok`, `skipped`, `error`, `active`
- one latest entry per feature, plus a 64-row ring of recent activity
- lifetime counters for the summary line
- unknown feature ids and unknown outcomes are rejected, so a typo cannot
  invent a capability
- timestamps never move backwards, so “newest first” stays true even if a
  caller passes a stale clock
- no coordinates, account identifiers, tokens, or file contents are stored

Nothing writes to the board by hand. `FeatureSignals` is the only translator from
runtime events to reports, so every row has one author.

## Opening it

The quick menu has a **Diagnostics** entry with a heartbeat glyph. It is always
visible and not part of the customizable list, because a hidden diagnostics entry
is useless exactly when it is needed. The preview activity carries an **Open
diagnostics** button that opens the same screen without a game process.

The menu itself is organised into five tabs: **MOVE** (map, walking, routes,
favourites, hotspots, teleport), **CATCH** (feeds, research, automation),
**ITEMS** (custom keep list, gifts, mass evolve), **BATTLE** (auto-raid, gym
automation, shundo sniper), and **SYSTEM** (account, events, diagnostics, hide
overlay, settings). The three new shortcut rows on ITEMS and BATTLE open the
existing `TransferKeepDialog`, `GiftBatchDialog`, `BatchEvolutionSettings`,
`AutoRaidDialog`, `GymAutomationSettings`, and `ShundoSniper` screens. They do
not add a game capability.

`QuickMenuPreviewActivity` mounts the exact menu over a dark surface for visual
checks; it is a developer harness, not a playable client.

## The signal layer

`tools/event_vocabulary.py` lists every event kind the Java layer emits, how many
sites emit it, and which files own them. Run it before wiring a new family; if a
kind is not in `FeatureSignals`, it is deliberately unmapped.

`FeatureSignals` sits between the runtime and the board:

```
native + Java events  ->  Control.event / quickBallOutcome / vgpResult
                              |
                              v
                        FeatureSignals        one mapping table, no duplication
                              |
                              v
                        FeatureStatus         bounded ring, newest first
```

Rules the translator follows:

- **Mapped or ignored.** Each runtime event kind has one entry in a switch. A
  kind with no entry is dropped; it is never guessed at from its text.
- **Phases are closed.** Compound events carry JSON with a `phase`. Only known
  phases produce a report; `nonsense` produces silence, not a fake `ok`.
- **One capability per event.** A gym event lands in feeding or deploy, never
  both. A gift batch lands in sending or opening.
- **Repeats collapse.** The same outcome and reason within 30 seconds refreshes
  a row instead of flooding the ring.
- **Text is classified, not predicted.** For the few kinds that carry only the
  message the app already shows the user, the outcome comes from that message.
- **Failure is isolated.** Each call site is wrapped so a reporting error can
  never change a gameplay decision or stop an automation loop.

Signals worth knowing:
- `catching.quick-catch` — caught, broke free, fled
- `inventory.auto-transfer` — transferred, transfer failed
- `catching.auto-catch-nearby`, `collection.auto-spin-stops` — VGP results
- `catching.map-catch` — surface-badge catch phases
- `automation.fail-closed` and `automation.pause-resume` — readiness and
  suspension, so a stop always has a reason on screen
- the rest of the automation families — raids, gyms, gifts, research, buddy,
  evolution, healing, routes, cutscene skip, shundo.

## The diagnostics screen

`DiagnosticsActivity` renders the registry and the board:

- header: implemented capabilities, domains, build version
- status line: live outcome counts, red when any error is recorded
- one section per domain: title, `implemented/total`, and the player job
- one row per capability: status dot, title, automation level, and the latest
  reason when one exists
- recent activity: the last six reports with wall-clock time
- export: plain text to a user-chosen document URI

Export content is a capability list plus outcome lines. It contains no
settings, no coordinates, and no account data; settings export remains a
separate, explicit flow.

Colours are semantic, not decorative: green `ok`, amber `skipped`, red
`error`, blue `active`, grey `no report yet`.

## What this pass deliberately does not do

- Persist status across restarts.
- Report the map, feed, movement, and account families. They have events, but
  they are not wired yet; the next pass adds them with the same translator.
- Add search, filters, or profiles to the screen.
- Retire `RuntimeHealth`; native scheduler health and feature outcomes are
  different questions and should stay different.
- Treat a report as proof the user saw it. A report is what the app attempted
  or observed, not a guarantee about the game screen.

## Next consumers

1. Movement, map, feed, and account families through the same translator.
2. Settings search indexes the same registry instead of a hand-written list.
3. Profiles record which capabilities a preset enables, by id.

## `docs/GAME_SYSTEMS.md`

# Pokémon GO systems baseline (0.435.2)

This is the ground truth the atlas measures against: what the real game offers, what it
costs, what it limits, and which parts a client can actually see. It is written for the
person designing automation, not for a player looking for tips.

**Evidence.** The stock-game screenshots in `apks/pgo_original/` (24 images) and the
game's own English string table decoded from `assets/text/i18n_en-us.jgz` in the 0.435.2
build (43,327 keys). Quoted keys are from that table. No stock APK was available for
disassembly, and nothing here was executed or contacted. Where a number is community
knowledge rather than a client string, it is marked **[community]**.

**Scope.** Systems the four clients interact with. Not a full game guide: no Pokémon
lists, no event calendar, no raid boss tables.

---

## 1. The loop and the map

The map is the product. Everything else is a modal opened from it.

| Object | What it is | Player action | Automation surface |
|---|---|---|---|
| Wild spawn | A Pokémon at a spawn point, usually for 30 minutes **[community]**; incense and event spawns differ | Tap, catch | Detect, filter, encounter, throw, flee |
| PokéStop | Spinnable point, 5-minute cooldown **[community]** | Spin Photo Disc for items, field research, stickers | Detect, spin, read reward, route to next |
| Gym | Team-owned point with defenders and raids | Battle, deploy, feed berries, spin, raid | Detect team/slots/motivation, deploy, feed, attack |
| Power Spot | Temporary Max Battle location | Collect Max Particles, start Max Battle | Detect, collect, battle, chain |
| Route | A user-created walking line with a start and end | Follow, create, rate | Detect nearby, start, walk, complete |
| Showcase | A contest stop for a chosen Pokémon | Enter, score by size | Detect, enter, claim |
| Rocket stop / balloon | Team GO Rocket encounter | Battle grunt/leader, rescue Shadow Pokémon | Detect, battle, purify |
| Raid egg / raid | Timed gym event | Join lobby, battle, catch boss | Detect tier/boss, lobby count, join, catch |
| Lure / incense | Temporary spawn modifier | Walk or sit to attract spawns | Trigger, walk pattern, count spawns |
| Friend / gift | Social object, not on the map | Send/open gifts, trade, battle | Open, send, track friendship |

The core loop is **move → encounter → catch → appraise/transfer → spend resources →
repeat**, with spins and research feeding the resource side and raids/Max Battles/Gyms
feeding the battle side.

### The three distances

1. **Real distance** — what Adventure Sync and egg hatching count, derived from phone
   step/location data.
2. **In-game distance** — what the client reports for buddy candy, eggs, and routes.
3. **Synthetic distance** — what a location mod injects. The game cannot tell the
   difference at the API boundary; Niantic's server-side plausibility checks can.

Automation that moves the player is therefore not "walking the character"; it is
**choosing a synthetic position and speed that the client will report as movement**.
Everything about cooldowns, route completion, and egg distance follows from that.

---

## 2. Time, resets, and the cooldown myth

- **Daily reset** is local midnight for most counters: gifts, special trades, raid pass,
  research stamp, buddy swap, route bonuses, Max Particle daily cap.
- **Weekly challenges** run on a weekly boundary from the Social tab
  (`feature_weekly_challenges_name`).
- **Streaks** (catch, spin, research) are separate counters with their own UI.
- **Despawn** is per-spawn, not global. A feed that shows a 90-second timer is guessing or
  reading the client's spawn timer; both can be wrong after a relog.

**Cooldown is not a game mechanic.** The 0.435.2 string table contains no teleport
cooldown; the only "cooldown" strings are buddy feeding, Mega/Primal rest periods, referral
codes, and Max Particle collection. What exists is a server-side softban: after
implausible travel the account can be temporarily unable to catch or spin, with no
published formula. Every mod's "cooldown timer" — including PGRazor's — is an estimate
built from distance and last action, not a value read from the game.

This matters for the atlas: a competitor that presents cooldown as fact is presenting
folklore as telemetry. PGRazor labels its clock **EST** for the same reason.

---

## 3. Catching

Pipeline: spawn → tap → encounter modal → select ball and berry → throw → shake checks →
caught or fled. The client knows the species, level, IVs, moves, weight/height, shiny
state, and catch circle at encounter time. That is why encounter-time IV display and
"block non-shiny" are possible at all.

**Modifiers that stack in the catch calculation:**

- Ball tier (Poké, Great, Ultra, Premier, Master, Safari, Beast, event balls).
- Berry (Razz, Nanab, Pinap, Golden Razz, Silver Pinap) — Razz/Golden Razz improve catch,
  Nanab calms movement, Pinap/Silver Pinap multiply candy.
- Throw accuracy (Nice/Great/Excellent) and ring size.
- Curveball.
- Type medals (bronze/silver/gold/platinum per type).
- Weather boost (also raises the IV floor to 4/4/4 **[community]**).
- First-throw bonus, AR+ bonus, event bonuses.
- Target's base catch rate, level, and flee rate.

**Outcomes the client exposes:** caught, fled, broke out, attack/jump animation, shiny
sparkle, "Ditto" disguise reveal, "Zorua" reveal, research/mission encounter flags.

**Constructs that only mods have:** catch preview (show IV/shiny before throwing), auto
throw, guaranteed hit, frozen target, quick catch (skip the summary animation), block
non-shiny, auto berry, ball-selection strategy. None exist in the stock client.

**Shiny/hundo language:** hundo = 15/15/15; nundo = 0/0/0; shundo = shiny hundo. A "hundo
hunt" is a filter plus travel policy, not a game mode. Shiny rate is species/event
dependent and never shown by the client; any app that displays a "shiny rate" is showing
an estimate.

---

## 4. Collection and progression

| System | What it does | Constraints that automation must respect |
|---|---|---|
| Appraisal | Reveals IV stars and bars | Client shows 0–4 stars and 100%; exact IVs are third-party parsing or mod overlay |
| Power up | Raises Pokémon level with Stardust + Candy | Cost rises with level; Candy XL required above 40 |
| Evolve | Changes species, consumes Candy, sometimes an item | Some require walking, lures, time of day, party, or a specific item |
| Mega/Primal | Temporary boosted form, consumes Mega/Primal Energy | Rest period after use (`mega_perk_cooldown_days`); one Mega at a time |
| Fusion | Necrozma/Kyurem/Calyrex fusion (`fusion_feature_name`) | Cannot fuse buddy, Shadow, or Purified (`fusion_buddy_error_toast`, `error_fusion_shadow`, `error_fusion_purified`) |
| Purify | Shadow → Purified, raises IVs, cheaper power-ups | Costs Stardust/Candy; cannot purify a deployed defender |
| Transfer | Sends to professor for Candy | Favourites, defenders, eggs, and some event Pokémon are protected; Candy XL chance rises with level |
| Trade | Swaps with a nearby friend | Special trades capped (5/day base, `5_special_trades_total`), stardust cost by friendship/registration, lucky floor 12/12/12 **[community]** |
| Tags | Player-defined labels | Mods use tags as automation selectors (e.g. a "buddy" tag) — powerful and fragile |
| Storage | Pokémon and item capacity | Bought upgrades; full storage blocks catches and spins |

**Candy and Stardust are the two economies.** Candy is species-bound (catch, transfer,
walk, hatch, raid, research); Stardust is universal (catch, hatch, raid, GBL, research,
team gifts). Both have event multipliers and both are consumed by power-ups, trades,
second charged moves, and purification. Any "stardust farm" or "XP farm" is a policy for
choosing actions that pay one of these, not a separate game system.

**IV floors** (useful for filters, community-verified): wild 0/0/0, weather-boosted
4/4/4, raid/research/egg/GBL 10/10/10, lucky trade 12/12/12. A "hundo from raid" is
therefore 1 in 216; a wild hundo is 1 in 4,096.

---

## 5. Items, bag, and economy

Bag categories seen in the stock screenshots: Medicine, Berries, Gifts, Trainer Boosts,
TMs, Evolution Items, Key Items. Balls and incubation items live in their own sections.

- **Balls**: Poké, Great, Ultra, Master, Premier, Safari, Beast, event balls.
- **Healing**: Potion, Super, Hyper, Max, Revive, Max Revive.
- **Berries**: Razz, Nanab, Pinap, Golden Razz, Silver Pinap.
- **Battle items**: TMs (fast/charged/elite), Rare Candy/XL, evolution stones, lures,
  incense, star pieces, lucky eggs, raid passes (free/premium/remote), incubators.
- **Key items**: Rocket Radar, Super Rocket Radar, camera, postcard book, Zygarde Cube.
- **Max Particles** are a currency, not a bag item; they cap daily and are spent on Max
  Battles (`bonus_mp_cap_*`).

**PokéCoins** come from gym defence (50/day cap, `pokecoins_daily_limit_reached`) and
shop purchase. The shop sells boxes, tickets, and storage upgrades. Free daily items:
one raid pass from a gym spin, one single-use incubator from a PokéStop spin
(`daily_free_single_incubator`), Daily Adventure Incense.

**Discarding** is manual in the stock client and per-item. Mods add keep-limit rules and
presets ("Raid Prep", "Catch Prep") — a policy layer over the same discard call. Because
discard is destructive, a trustworthy client must show the keep table before applying it.

---

## 6. Research, quests, and passes

| Type | Source | Claim model |
|---|---|---|
| Field Research | PokéStop spin, up to 3 held **[community]** | Complete task, claim reward, one stamp/day |
| Special Research | Storyline, account milestones | Step-by-step, claim per step |
| Timed Research | Event window | Expires with event |
| Collection Challenge | Event | Catch/raid/hatch a list |
| Daily Research | Daily tab | Small task, PokéCoin reward |
| Research Breakthrough | 7 stamps | Weekly encounter + items |
| GO Pass | Season pass | Rank rewards, basic + deluxe track |
| Party Challenge | Party Play | Group task |
| Level-up research | Trainer level milestones | Unlocks at levels |

The client has a **claim flow** for each: task complete → reward bubble → claim. Auto-claim
is a mod construct that presses the same flow; it can fail silently if the reward bubble
is obscured by another modal. "Auto-delete task" is also a mod construct: it spends a
task slot to reroll until the desired task appears, and it must never delete a task whose
reward is already claimed or whose task is a gym-bonus task (PGRazor's exception).

**Passes.** One free Raid Pass per day from a gym spin; Premium Battle Passes bought in
the shop; Remote Raid Passes for remote joins. Remote raids have a daily cap that event
bonuses raise (strings show 20/30/uncapped variants). Max Battles use Max Particles, not
raid passes; remote Max Battles have their own cap.

---

## 7. Buddies, eggs, friends, social

**Buddy.** One active buddy; swapping is limited to once per day
(`buddy_swap_warning_normal`). Hearts come from feeding, playing, snapshotting, battling,
walking, and opening gifts; 20 hearts/day is the community cap. Buddy level rises through
hearts; Best Buddy gives a CP boost and a badge. Walking earns Candy by species distance.
Buddy excitement (knots) doubles hearts/candy while active **[community]**. Poffins fill
excitement. Feeding berries on the map also feeds the buddy.

**Eggs.** 2/5/7/10/12 km pools; one infinite incubator plus limited-use incubators; hatch
requires walking the distance (Adventure Sync can count real-world steps). Hatch IV floor
10/10/10 **[community]**. Eggs occupy Pokémon storage and cannot be transferred; they can
be queued but not skipped without an incubator.

**Friends.** Friendship levels Good/Great/Ultra/Best, raised by gifts, trades, battles,
and raids. Gifts: open cap 100/day base (`bonus_gift_open_daily_100`), send cap separate;
each gift contains items and a postcard. Stickers decorate gifts. Lucky Friends guarantee
the next trade is lucky. Trading is proximity-based, with special-trade and stardust costs.

**Party Play.** Up to four nearby trainers (`feature_party_play_name`), shared Party Power
in battles, event challenges. **Campfire** is the out-of-game meetup/raid coordination
layer, linked from the game (`browse_campfire`).

---

## 8. Battles

### Gyms

Defenders have motivation that decays; feeding berries restores it. Defeating all
defenders opens slots; deploying a Pokémon claims the gym for your team. Coins accrue
while defending (50/day cap). Gyms also host raids and can be spun.

### Raids

Tiers: 1, 3, 5, Mega, Primal, Elite, Shadow, and (in this build's strings) Super Mega.
Flow: egg hatches → lobby (up to 20 trainers, `feature_raid_desc`) → battle → Premier
Balls based on damage/friendship/team → catch. Passes: free daily, premium, remote.
Rewards: boss encounter, TMs, Rare Candy/XL, Golden Razz, Mega Energy. Remote joining
requires a Remote Raid Pass and has a daily cap.

### Max Battles

Power Spots host Dynamax/Gigantamax battles. Collect Max Particles (daily cap; strings
sell 1,600–10,000 as bonuses, base 800 **[community]**), spend them to start, battle with
Max Moves, then catch. Max Moves have levels and are upgraded with Max Particles/Candy.
Gigantamax requires many players. Remote Max Battles exist with their own cap.

### GO Battle League

Five free sets/day base (strings offer "10 additional ... total of 15"), each set = 5
battles. Rank 1–20 plus rating; Great/Ultra/Master leagues and cups rotate by season.
Rewards: Stardust, encounters, TMs, rare candy. Premium track costs a pass. Party Power
can apply in party battles.

### Team GO Rocket

Grunts at stops and in balloons; leaders require a Rocket Radar; Giovanni requires a Super
Radar. Shadow Pokémon must be purified; Frustration can be removed only during events.
Shadow raids are a separate raid tier. Rocket battles are the main source of Shadow
Pokémon and purification medals.

### Trainer battles

Nearby friend battles, QR-code battles, and remote friend battles. No ranked ladder
outside GBL.

---

## 9. Events and cadence

The game runs on **seasons** (roughly three months) with a season pass (GO Pass), rotating
spawns, and a calendar of:

- Community Day (one species, 3 hours, boosted shiny).
- Spotlight Hour (one species, 1 hour, bonus).
- Raid Hour / Raid Day / Max Battle Day.
- GO Fest, GO Tour, Safari Zone, Wild Area (ticketed, in-person or global).
- Research Day, Collection Challenges, Timed Research.
- Showcases, Route events, Party Play challenges.
- Campfire meetups with check-in rewards (`campfire_checkin_reward_notification_toast`).

For automation this means **the correct policy changes weekly**. A client that hardcodes
"best raid boss" or "best spawn" is always stale; a trustworthy client shows the policy
and its date, and lets the user override it.

---

## 10. Limits and anti-abuse

| Limit | Value / behaviour | Evidence |
|---|---|---|
| Gifts opened | 100/day base, 200 with bonus | `bonus_gift_open_daily_100`, `bonus_gift_open_daily_200` |
| Special trades | 5/day base | `5_special_trades_total` |
| Remote raids | Daily cap; event variants 20/30/uncapped | `bonus_rrp_limit_20_raids_max_battle`, `bonus_rrp_limit_uncap` |
| Max Particles | Daily cap; 1,600–10,000 event variants | `bonus_mp_cap_*` |
| PokéCoins from gyms | 50/day | `pokecoins_daily_limit_reached` |
| Buddy swap | Once/day | `buddy_swap_warning_normal` |
| Research stamps | One/day | `quests_collect_stamps_message` |
| Zygarde Cells | 3/day base, 5 with bonus | `breakfast_tappable_tutorial_body_temp2` |
| Mateo gift exchange | 3 Routes/day base, 25 with bonus | `mateo_3_routes` |
| GBL sets | 5/day base, 15 with bonus | `gbl_sets_extra_fifteen_total` |
| Catch/spin soft caps | ~4,800 catches and ~2,400 spins/day **[community]** | Not in client strings |
| Bag / storage | Purchasable caps | `itemstorageupgrade.1_description` |

**Anti-cheat is server-side and unpublished.** The client can be modified to report any
location, speed, or encounter; Niantic's server can compare travel time, IP/ASN, device
attestation, behaviour patterns, and report integrity. No mod can prove safety, and no
"cooldown" makes an action safe. This is the ethical ceiling of the whole category, and
the reason PGRazor's promise is transparency and recoverability rather than stealth.

---

## 11. What a client can and cannot know

| Observable at the client | Not observable / server-side |
|---|---|
| Species, level, IVs, moves, shiny, size, catch circle at encounter | Shiny rate, spawn algorithm, future spawns |
| Spawn position and despawn timer while in range | Other players' exact positions |
| Stop/gym state, raid egg timer, lobby count | Raid damage by other players before it resolves |
| Inventory, candy, stardust, XP, quests, friends list | Drop rates, anti-cheat flags, account trust score |
| Route line and completion distance | Route cell validity before submission |
| Max Particle count and cap | Server-side Max Battle matchmaking details |

**Feeds are not game data.** LivePokeMap, PoGoCoordinates, and similar services are
third-party aggregations of user reports/scans. They can be stale, duplicated, or bait.
An app that treats a feed as ground truth will teleport to empty ground; a trustworthy app
shows the source, age, and distance, and never hides that it is guessing.

---

## 12. Glossary used by the atlas

- **Spoof** — inject a synthetic location.
- **Cooldown** — a mod's estimate of how long to wait after travel; not a game value.
- **Softban** — temporary server-side block on catching/spinning after implausible travel.
- **Teleport** — jump to coordinates; **walk** — move continuously at a speed.
- **GPX** — a file of track points; **route** — either an in-game Route or a mod's saved
  path, disambiguated in the atlas.
- **Feed** — third-party spawn/raid/quest data.
- **Sniper** — teleport to a specific spawn, catch, return.
- **Shundo hunt** — repeatedly travel to 100% IV shiny candidates.
- **VGP / Go Plus** — a virtual version of the physical auto-catcher.
- **Catch preview** — show IV/shiny before the throw.
- **Keep rule** — a predicate that protects a Pokémon from transfer.
- **Automation level** — manual, assist, auto, background.

## `docs/INGAME_FEATURE_MATRIX.md`

# In-Game Feature Matrix

Status: product-discovery draft  
Scope: PGRazor, PGS Delta, PGS rhGEK, Rasiel  
Method: static source/DEX/native/asset inspection; no APK execution, login, or server contact

This is not a cheat-development guide. It is a comparison of user-facing
capabilities and the product decisions behind them. Native strings prove that
code paths exist; they do not prove that a feature is exposed, reliable, or
usable.

## How to read the evidence

| Tag | Meaning |
|---|---|
| `S` | Source-verified in the PGRazor repository |
| `D` | DEX-verified in a decompiled class |
| `N` | Native-string evidence (capability inferred, UI not verified) |
| `A` | Asset/UI evidence (tab, icon, label) |
| `R` | Remote component; not present locally, behavior inferred |
| `—` | Not found in the inspected build |
| `?` | Opaque or unverified |

Coverage is evidence of implementation, not a quality claim. A feature can be
present and still be unreliable, unsafe, or hard to discover.

## The seven player jobs

Players do not ask for “auto-transfer keep masks.” They ask:

1. **“Put me where I want to be.”** — teleport, walk, routes, map.
2. **“Catch what matters.”** — manual/auto catch, filters, shundo/hundo.
3. **“Collect without babysitting.”** — spins, quests, gifts, buddy, eggs.
4. **“Don’t lose what I earned.”** — transfer protection, inventory, healing.
5. **“Win the fight.”** — raids, gyms, Rocket, PvP, teams.
6. **“Tell me what happened.”** — status, logs, errors, diagnostics.
7. **“Keep my account and settings safe.”** — accounts, cooldown, update,
   backup, recovery.

Every feature below belongs to one of those jobs. That is the human map; the
tables are the implementation map.

## 1. Movement and navigation

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Virtual joystick | Walk without touching the map | S | N | N | A | Manual | Camera-relative option in PGRazor |
| Map tap behavior | Choose walk vs teleport | S | N | ? | A | Manual | Per-pin actions in PGRazor |
| Teleport to coordinates | Jump to a precise point | S | N | N | A | Manual | Cooldown estimate before jump |
| Teleport to saved place | Revisit a known point | S | N | ? | A | Manual | Favorites/saved places |
| Curated hotspots | Discover useful locations | S | N | ? | A | Manual | 14 curated PGRazor hotspots |
| Last location | Resume where you stopped | S | N | ? | ? | Auto | Persistence requirement |
| GPX import | Follow a recorded path | S | N | ? | A | Auto | File-based route |
| GPX playback | Walk a route automatically | S | N | ? | A | Auto | Looping and speed control |
| Custom route builder | Chain stops/gyms | S | N | ? | A | Auto | Route discovery/selection |
| In-game Routes | Walk official Routes | S | N | ? | A | Auto | Wait for each reward |
| Route reward wait | Avoid skipping rewards | S | N | ? | ? | Auto | State-machine dependency |
| Speed control | Match a safe walking speed | S | N | ? | A | Config | Must interact with cooldown |
| Cooldown timer | Know when a jump is safe | S | N | N | A | Config | Local estimate, not server truth |
| Cooldown-aware teleport | Block unsafe jumps | S | N | N | ? | Auto | Safety-critical |
| Remote gym travel | Reach a gym for feeding/battle | S | N | N | A | Assist | Bounded batch |
| Place search | Find a location by name | S | N | ? | A | Manual | Map dependency |
| Nearby layers | See stops/gyms/raids/quests | S | N | ? | A | Manual | POI refresh |
| Map gestures | Pan/zoom/inspect | S | N | ? | A | Manual | Projection correctness |
| Map tile cache | Keep the map usable | S | N | ? | ? | Auto | Bounded memory/disk |
| Per-account location | Keep accounts separate | S | N | ? | A | Auto | Identity boundary |

## 2. Catching

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Manual catch | Throw when I choose | S | N | N | A | Manual | Baseline |
| Quick catch | Skip the catch animation | S | N | N | A | Assist | Encounter control |
| Auto-throw in encounter | Throw without tapping | S | N | N | A | Auto | Ownership/pause rules |
| Map catch | Catch a tapped Pokémon | S | N | ? | A | Assist | No encounter screen |
| Auto-catch nearby | Catch while moving | S | N | N | A | Background | VGP/VGP+ |
| Ball selection | Use the right ball | S | N | N | A | Config | Red-ball-only default in VGP |
| Berry selection | Use the right berry | S | N | N | A | Config | Encounter priorities |
| Throw rating | Aim for better throws | S | N | N | A | Assist | Curve/excellent |
| Curveball | Improve catch odds | S | N | N | A | Assist | Throw policy |
| Catch chance | See estimated odds | S | N | ? | A | Config | UI/IV dependency |
| IV display | Decide whether to keep | S | N | N | A | Config | Overlay |
| Shiny check | Avoid losing a shiny | S | N | N | A | Auto | Protection rule |
| Encounter scanner | See what is nearby | S | N | ? | A | Manual | Feed/map dependency |
| Catch filter | Catch only what I want | S | N | N | A | Config | Species/IV/size |
| Flee/retry policy | Handle failed throws | S | N | N | ? | Auto | Uncertainty handling |
| Uncertain outcome pause | Never retry a maybe-catch | S | N | N | ? | Auto | Safety-critical |
| Raid bonus catch | Catch after a raid | S | N | N | A | Assist | Raid integration |
| Research encounter catch | Clear research encounters | S | N | N | A | Auto | Quest integration |
| GO Safari Ball | Use event-specific balls | S | N | ? | ? | Config | Event policy |
| Shiny-lock protection | Never transfer a shiny | S | N | N | A | Auto | Transfer boundary |

## 3. Collection and daily loops

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Auto-spin stops | Keep items stocked | S | N | N | A | Background | Radius/ownership |
| Spin radius | Avoid unsafe range | S | N | N | A | Config | Cooldown interaction |
| Quest claim | Claim completed research | S | N | N | A | Auto | Research service |
| Quest delete | Remove unwanted tasks | S | N | N | A | Auto | Filter policy |
| Quest encounter | Catch waiting encounters | S | N | N | A | Auto | Encounter ownership |
| Gift send | Clear gift inventory | S | N | N | A | Auto | Friend eligibility |
| Gift open | Collect friend items | S | N | N | A | Auto | Bag-space handling |
| Sticker attach | Use owned stickers | S | N | ? | A | Config | Optional |
| Friend management | Choose recipients | S | N | ? | A | Config | Eligibility rules |
| Buddy feed | Raise buddy mood | S | N | N | A | Auto | Reserve-aware |
| Buddy pet/snapshot | Complete buddy tasks | S | N | N | A | Auto | Menu-open behavior |
| Buddy swap | Switch active buddy | S | N | ? | A | Assist | Policy |
| Egg incubation | Use free incubators | S | N | N | A | Auto | Unlimited-only default |
| Incubator selection | Pick shortest/longest | S | N | ? | A | Config | Distance policy |
| Daily incense session | Hunt during one walk | S | N | ? | A | Assist | Timed session |
| Galarian bird watch | Watch loaded spawns | S | N | ? | A | Assist | Manual catch handoff |
| Item pickup | Collect rewards | S | N | N | A | Auto | Inventory boundary |
| Event boxes | Open visible map boxes | S | N | ? | ? | Auto | Events screen |
| Quick spin | Spin a stop without the full animation | S | N | ? | A | Assist | Readiness-gated; local only |

## 4. Inventory, transfer, and progression

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| IV display | Judge a Pokémon quickly | S | N | N | A | Config | Overlay |
| Transfer rules | Keep what matters | S | N | N | A | Config | Rule engine |
| Keep favorites | Never transfer favorites | S | N | N | A | Auto | Hard rule |
| Keep shiny | Never transfer shiny | S | N | N | A | Auto | Hard rule |
| Keep legendary/mythical | Protect rare species | S | N | N | A | Auto | Hard rule |
| Keep XXS/XXL | Protect size collection | S | N | N | A | Auto | Size rule |
| Keep PvP IV | Protect league spreads | S | N | N | A | Auto | PvP data dependency |
| Custom species keep | Protect a personal list | S | N | N | A | Config | User list |
| Auto-transfer | Clear low-value catches | S | N | N | A | Auto | Exact-ID safety |
| Mass transfer | Bulk cleanup | S | N | N | A | Assist | Confirmation |
| Batch evolution preview | See what will evolve | S | N | N | A | Assist | Tagged batch |
| Batch evolution | Evolve many at once | S | N | N | A | Auto | Cutscene skip |
| Evolve-transfer | Evolve then transfer | S | N | ? | A | Auto | Rule interaction |
| Smart healing | Use potions efficiently | S | N | N | A | Auto | Battle prep |
| Item discard | Keep bag under control | S | N | N | A | Config | Stock + new items |
| Bag cleanup | Apply keep caps | S | N | N | A | Auto | Inventory scope |
| Tags/categories | Organize a collection | S | N | ? | A | Config | UI/search |
| PvP rank | See league usefulness | S | N | ? | A | Config | PvP snapshot |

## 5. Battles

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Rocket battle assist | Beat grunts | S | N | N | A | Assist | Manual/auto boundary |
| Shadow encounter | Catch the shadow Pokémon | S | N | N | A | Assist | Encounter integration |
| Rocket mini-game | Handle the starter mini-game | S | N | N | A | Auto | “No mini-game” policy |
| Gym battle | Fight a gym | S | N | N | A | Assist | Team/health |
| Gym defender deploy | Fill an open slot | S | N | N | A | Auto | Tagged defender |
| Gym feeding | Feed own defenders | S | N | N | A | Auto | Berry reserve |
| Raid battle | Join and fight | S | N | N | A | Assist | Lobby wait |
| Auto-raid | Find/travel/fight a raid | S | N | N | A | Auto | Player threshold |
| Raid lobby wait | Avoid starting alone | S | N | N | A | Auto | Configurable |
| Remote gym | Feed/battle from afar | S | N | ? | A | Assist | Travel/cooldown |
| Dynamax/Max | Max battles | S | N | N | A | Assist | Team policy |
| PvP | Player battles | S | N | N | A | Assist | Team/seat |
| Counter teams | Pick effective attackers | S | N | N | A | Config | Metadata dependency |
| Dodge policy | Avoid charged moves | S | N | ? | A | Assist | Timing |
| Smart healing | Heal before battle | S | N | N | A | Auto | Potion/revive mix |
| Battle automation master | Stop all battle helpers | S | N | N | A | Config | Global gate |

## 6. Hunting and feeds

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Shundo sniper | Teleport to a 100% shiny | S | N | N | A | Auto | Experimental |
| Hundo hunt | Find perfect-IV spawns | S | N | N | A | Assist | Feed dependency |
| Shiny hunt | Find reported shinies | S | N | N | A | Assist | Feed dependency |
| IV feed | See reported Pokémon | S | N | ? | A | Manual | LivePokeMap/other |
| Spawn feed | See what is nearby | S | N | ? | A | Manual | Filtering |
| Raid feed | Find raids | S | N | ? | A | Manual | Map integration |
| Quest feed | Find quests | S | N | ? | A | Manual | POI integration |
| Gym feed | Monitor gyms | S | N | ? | A | Manual | Team/defender |
| Species filter | Hide noise | S | N | ? | A | Config | Feed UI |
| Distance filter | Keep hunts local | S | N | ? | A | Config | Map/cooldown |
| Cooldown-aware hunt | Do not jump too fast | S | N | N | ? | Auto | Safety-critical |
| LivePokeMap | Use a paid feed | S | — | — | A | Manual | User subscription |
| PoGoCoordinates | Discord/guest feed | S | — | — | A | Manual | External service |
| Discord sign-in | Authenticate to a feed | S | — | — | A | Manual | Account boundary |
| Guest feed | Browse without login | S | — | — | A | Manual | Capability |
| Map pin actions | Walk/teleport from a report | S | N | ? | A | Manual | Map bridge |

## 7. Accounts and identity

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Multi-account | Keep separate identities | S | N | ? | A | Config | Profile store |
| Account switch | Change account safely | S | D | ? | A | Assist | Logout/login transaction |
| Remembered accounts | Avoid retyping | S | D | ? | A | Config | Vault/journal |
| Google OAuth | Sign in with Google | S | D | ? | D/R | Manual | Custom OAuth in PGS/Rasiel |
| Token storage | Persist sessions securely | S | D | ? | D/R | Auto | Keystore |
| Profile isolation | Separate settings/location | S | N | ? | A | Auto | Per-profile paths |
| Per-account settings | Different behavior per account | S | N | ? | A | Config | Namespacing |
| Per-account location | Different last location | S | N | ? | A | Auto | Session boundary |
| Logout/login | Switch cleanly | S | D | ? | A | Assist | Game wrapper |
| Session recovery | Survive a crash | S | D | ? | A | Auto | Journal replay |
| Root/non-root mode | Choose install model | S | — | — | — | Config | PGRazor root module |
| Premium/license | Gate paid features | — | D | N | R | Config | PGS/Rasiel |
| Signature identity | Make the repack look official | — | D | ? | — | Auto | PGS `SignatureMock` |

## 8. Map, UI, and observability

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Quick menu | Reach features fast | S | N | N | A | Manual | R launcher |
| Draggable overlay | Put controls where I want | S | N | N | A | Manual | Persisted positions |
| Joystick style | Match my hand | S | N | ? | A | Config | Size/position |
| Themes | Light/dark comfort | S | ? | ? | A | Config | UI system |
| Overlay scaling | Fit my screen | S | ? | ? | A | Config | Density |
| Hide overlay | Make the game look stock | S | N | N | A | Config | Privacy/visual |
| Battery mode | Reduce graphics load | S | N | ? | A | Config | Performance |
| Local time | Know the spoofed local time | S | N | ? | A | Config | Clock overlay |
| Notifications | Know when something happens | S | N | ? | A | Config | Android notifications |
| Logs | See what happened | S | N | N | A | Config | Event log |
| Diagnostics | Explain failures | S | N | N | A | Config | Foundation gap |
| Export/import settings | Move a setup | S | N | ? | A | Config | JSON backup |
| Settings search | Find a toggle | — | ? | ? | A | Config | PGRazor gap |
| Profiles | Save complete setups | — | ? | ? | A | Config | PGRazor gap |
| Event screen | See current events | S | ? | ? | A | Manual | Boxes/events |
| Parent-off gating | Prevent accidental automation | S | ? | ? | ? | Config | Safety |
| Redacted log export | Share diagnostics safely | S | ? | ? | ? | Config | Security |
| Cutscene skip | Never watch the same animation twice | S | N | N | A | Assist | Suppresses cutscene and result screens |

## 9. Automation orchestration

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Master automation switch | Stop everything now | S | N | N | A | Config | Global gate |
| Per-feature toggles | Choose what runs | S | N | N | A | Config | Too many without status |
| Pause/resume | Stop without losing state | S | N | N | A | Auto | State machine |
| Ownership rules | One feature owns an action | S | N | N | A | Auto | Prevent double-catch |
| Cooldown gate | Never act too fast | S | N | N | A | Auto | Safety-critical |
| Fail-closed | Stop on uncertainty | S | N | N | A | Auto | Trust boundary |
| Error reason | Tell me why it stopped | S | N | N | A | Config | Diagnostics gap |
| Status overlay | See current activity | S | N | N | A | Config | At-a-glance |
| Background behavior | Keep working in background | S | N | N | A | Config | Lifecycle |
| Startup grace | Do not act during load | S | N | N | A | Auto | 1,500 ms |
| Session recovery | Resume after restart | S | N | N | A | Auto | Persistence |
| Schedule | Run at a time | S | N | ? | A | Config | Daily loops |
| One request at a time | Avoid overlapping actions | S | N | N | A | Auto | Concurrency |
| Uncertain outcome pause | Never retry a maybe | S | N | N | A | Auto | Data correctness |

## 10. Update, recovery, and release

| Feature | Player intent | PGRazor | PGS Delta | rhGEK | Rasiel | Level | Notes |
|---|---|---:|---:|---:|---:|---|---|
| Version/build info | Know what I run | S | D | N | A | Config | Local drift in PGRazor |
| Update check | Get a newer build | — | D | N | R | Config | PGS/Rasiel |
| APK download | Install an update | — | D | N | R | Auto | DownloadManager |
| SHA-256 verify | Reject corrupt updates | S | D | ? | R | Auto | PGS hash-only |
| APK signature verify | Reject wrong signer | S | — | ? | R | Auto | PGS gap |
| Rollback/floor | Prevent downgrade | S | D | ? | R | Auto | PGS release floor |
| Premium delivery | Deliver paid content | — | D | N | R | Config | PGS |
| Crash recovery | Recover after a crash | S | D | ? | A | Auto | Journal/vault |
| Restart | Apply a switch | S | — | ? | A | Assist | Separate process |
| Backup/restore | Move a setup | S | D | ? | A | Config | Export/import |
| Feature flags | Turn features on remotely | S | N | ? | R | Config | PGRazor mode flags |
| Remote config | Change behavior without update | — | D | ? | R | Config | Trust boundary |
| Telemetry | Understand failures | S | N | ? | R | Config | Privacy |
| Log export | Send a report | S | ? | ? | A | Config | Redaction |

## What the matrix says

### 1. The feature sets are converging

All four products cover the same core loops: movement, catching, transfer,
inventory, battles, accounts, map/feed, UI, update. The differences are mostly
*automation depth*, *integration quality*, and *trust model*.

### 2. PGRazor has the broadest visible feature vocabulary

PGRazor’s source exposes 35 user-facing guides across movement, catching,
automation, inventory, battles, interface, feeds, and accounts. It also has the
clearest separation between Java control plane, native hosts, and UI.

### 3. PGS Delta is the richest native automation engine

Its 10.5 MB `libpgspayload.so` contains operational strings for auto-catch,
auto-spin, auto-transfer, auto-discard, auto-heal/revive, quests, gifts,
buddy, eggs, gyms, raids, Rocket, PvP, routes, map/POI, accounts, premium,
and update. The strings are evidence of capability, not proof of a polished
UI. Its Java layer adds OAuth, encrypted token storage, map UI, signature
spoofing, and a hash-only updater.

The exact split is worth knowing, because it explains the product’s character.
Counting DEX class definitions:

| DEX | Classes | Contents |
|---|---:|---|
| `classes.dex` .. `classes3.dex` | 7,488 each | Stock Pokémon GO code, carried over |
| `classes4.dex` | 3 | `com.pgs.sig` — `NianticCert`, `SigPolicy`, `SignatureMock` |
| `classes5.dex` | 13 | `com.pgs.gauth` OAuth + `ProtectedTokenStore`, `com.pgs.security.PlatformServices` |
| `classes6.dex` | 19 | `com.pgs.mapui` — map overlay, tile source, file picker, `ApkUpdater`, `ApkVerify`, premium delivery |

So **35 Java classes** carry the entire visible product surface — identity,
login, map, update — and every gameplay feature lives in the 10.5 MB native
payload. That is a deliberate division: Java for UI and platform plumbing,
native for game interaction. It keeps the Java layer auditable and pushes all
feature behavior, and all feature risk, behind a symbol table.

### 4. PGS rhGEK is a native monolith

It has no mod DEX: its three DEX files are the game’s own code (7,488 class
definitions, byte-for-byte the same class and method counts as the stock
carried in PGS Delta, differing only in checksum and three string-pool
entries). All modification is outside the Java layer. A 38.9 MB `libmain.so`
contains a large `.data` section and an embedded ELF, plus Dobby, Mapbox,
OAuth/token/update/premium strings. The feature surface is opaque compared
with PGS Delta. This is the “one giant binary” architecture: fast to ship,
hard to audit and maintain.

Read the other way, that is a finding about the *mod itself*: rhGEK adds zero
Java classes and still delivers a broad feature set. The two PGS builds prove
that the gameplay layer does not need a large Java footprint — which is
exactly why the Java layer is where a trustworthy product should put its
control, and the native layer should stay as small as it can.

### 5. Rasiel is a remote-controlled menu

Its local assets expose tabs for accounts, bag, battle, buddy, catch, hunt,
logs, move, tasks, and transfer, plus movement icons (`mv_*`), feed tiers,
quick actions (`r_*`), and a clock widget. The actual menu logic is in a
downloaded `menu.dex`; the APK is a bootstrapper. That gives a small local
attack surface but a large remote trust boundary.

## The human view

### Feature count is not value

A player does not feel “84 toggles.” They feel:

- “It caught the thing I wanted.”
- “It stopped when I needed it to.”
- “It did not transfer my shiny.”
- “It told me why it stopped.”
- “It did not get me soft-banned.”
- “It started in under two seconds.”

Every toggle adds a state permutation. Reliability falls faster than perceived
power rises. The best product is not the one with the most features; it is the
one whose features are **legible, safe, and recoverable**.

### The automation ladder

1. **Manual** — the player taps.
2. **Assist** — the app suggests or performs one step.
3. **Auto** — the app performs the loop.
4. **Background** — the app performs the loop while the player does something
   else.

Each step up the ladder requires one more foundation capability: ownership,
state, cooldown, failure handling, and observability. Adding automation without
those is how “smart” features become account risks.

### Users remember exceptions, not averages

A 99% auto-transfer success rate is irrelevant if the 1% is a shiny. Trust is
built by hard rules, not probabilities:

- never transfer a shiny
- never retry an uncertain catch
- never teleport past cooldown
- never act before the session is ready
- never hide a failure

### Progressive disclosure

The same product should serve three users:

- **Basic:** joystick, map, catch, cooldown.
- **Automation:** VGP, transfer rules, routes, quests, gifts.
- **Expert:** native hosts, feeds, accounts, diagnostics, profiles.

Do not show the expert surface to a new user. Do not hide the status from an
expert.

## Foundation features the feature list depends on

These are not “nice to have”; they are what makes the in-game features
trustworthy.

1. **Feature registry** — one machine-readable list of every feature, its
   state, owner, dependencies, and evidence level.
2. **Diagnostics panel** — current activity, last error, reason, cooldown,
   account, native health, and redacted export.
3. **One automation state machine per domain** — catch, spin, transfer,
   route, battle, account. One owner per action.
4. **Settings search and profiles** — 80 toggles are unusable without search
   and saved setups.
5. **Cooldown and safety gate** — a single source of truth for “may I act?”
6. **Device evidence** — a feature is not done because it compiles; it is done
   when a real device shows the expected result and the failure path.
7. **Update integrity** — signature verification, version floor, rollback,
   and a visible version identity.
8. **Security boundaries** — no remote code execution, no credential
   interception, no hidden overlay, no whole-storage FileProvider.

## What to build, what to defer, what to avoid

### Build now

- Diagnostics + feature registry (read-only first).
- Settings search, profiles, import/export.
- Version identity: one source of truth.
- Preview/onboarding polish.
- Per-feature status and error reasons.

### Build next

- Catch/spin/transfer as one reliable state machine.
- Journey domain: map + walk + route + cooldown.
- Accounts/session hardening.
- Device test harness.

### Defer

- More battle automation.
- Full feed/map suite.
- Multi-account at scale.
- Root/Zygisk distribution.
- Advanced hunting workflows.

### Avoid

- Remote code loading.
- Anti-cheat evasion.
- Credential interception or token theft.
- Hidden overlays or misleading permissions.
- Feature toggles without status or recovery.

## Product thesis

PGRazor should not try to win on “most features.” It should win on:

> **The trustworthy automation cockpit: every feature is visible, every action
> has an owner, every failure has a reason, and every dangerous action has a
> hard stop.**

That thesis fits the source-first architecture and the learning goal. It also
gives a clear “no” to features that add power without legibility.

## Next three passes

1. **Pass A — Feature registry + diagnostics.** Make the existing feature
   surface observable before adding more.
2. **Pass B — Catch/spin/transfer state machine.** One reliable automation
   loop with pause, ownership, uncertainty, and status.
3. **Pass C — Journey domain.** Map, walk, route, and cooldown as one coherent
   workflow.

## Open questions

- Which PGS Delta native features are actually exposed in its UI? We have
  strings, not a UI map.
- What is inside the rhGEK embedded ELF, and is `libhela.so` loaded or just a
  string?
- Which Rasiel menu features exist only in the remote `menu.dex`?
- Which PGRazor features are device-verified versus source-only?
- Do we want a “basic / automation / expert” mode split, or a single surface
  with progressive disclosure?
- Is the product target a daily driver, a learning lab, or a feature leader?
  The matrix supports all three, but the roadmap must choose one.

## `docs/PROJECT_PLAN.md`

# PGRazor Engineering Plan

**Status:** planning pass, no implementation  
**Date:** 2026-11-16  
**Scope:** turn PGRazor from a working prototype into a maintainable, observable,
fast, and safe product — and use the work as a structured learning path.

Companion documents:

- [`ARCHITECTURE.md`](ARCHITECTURE.md) — current runtime and source map.
- [`MAINTAINABILITY.md`](MAINTAINABILITY.md) — known structural debt.
- [`BUILDING.md`](BUILDING.md) — toolchain and release workflow.
- [`APK_FIELD_GUIDE.md`](APK_FIELD_GUIDE.md) — architecture patterns from four
  real APKs, used as case studies.
- [`../CONTRIBUTING.md`](../CONTRIBUTING.md) — validation and PR rules.

---

## 1. Executive summary

PGRazor already has the hard parts of a serious product:

- a Java control plane,
- a typed native transport,
- a native runtime manager with feature hosts,
- a generated game-binding layer,
- a DEX rewrite pipeline,
- a device-free test gate,
- reproducible packaging and release tooling.

The next step is **not** to add more features. The next step is to make the
foundation trustworthy enough that features are cheap to add and safe to keep.

The recommended lifecycle is **Risk-Driven Incremental Delivery (RDID)**:

1. discover the unknown with short, evidence-producing spikes;
2. build a thin end-to-end slice;
3. harden it with tests and device evidence;
4. ship it behind a clear gate;
5. record the decision and the remaining risk;
6. repeat.

This is a synthesis of Spiral's risk-first thinking, RUP's architecture focus,
Scrum's short increments, Kanban's flow, and DevOps' automated verification. It
is not a heavyweight process. It is a small set of rules that prevents the two
failure modes this project is most exposed to:

- building features on top of an unverified foundation,
- confusing automated tests with real device/game behavior.

**First three cycles:**

1. **Baseline hardening** — finish the green preview and remove small build/UI
   defects.
2. **Diagnostics and observability** — make the runtime explain itself.
3. **UX and performance foundation** — make the product feel fast and coherent.

Native feature work comes after those, not before.

---

## 2. Product definition

### 2.1 What the product is

PGRazor is a compact Android companion for location controls and Pokémon GO
automation. It has two delivery models:

- a non-root patched APK for ARM64 phones and the MuMu emulator;
- an experimental root module that installs into the official game.

The product is a **system**, not a screen:

```
Android lifecycle
  → Java control plane
  → typed transport
  → native runtime manager
  → feature hosts
  → game integration
  → feedback, logs, and settings
```

### 2.2 Product pillars

| Pillar | Meaning | Why it wins |
|---|---|---|
| Trustworthy | no silent data loss, no uncertain retries, no leaked secrets | users forgive missing features, not lost accounts or settings |
| Fast | startup, menu, map, and settings feel immediate | speed is a feature users feel every session |
| Observable | the app can explain what it is doing and why it stopped | debugging and learning both depend on it |
| Maintainable | one owner per concern, versioned contracts, testable seams | game updates and new features are inevitable |
| Extensible | new feature = new module, not a new special case in a monolith | keeps the product from collapsing under its own success |

### 2.3 Non-goals and boundaries

- No account theft, credential harvesting, or redistribution of game assets.
- No anti-cheat evasion engineering.
- No remote code loading in PGRazor. Code ships in the signed APK; remote
  configuration may be data, never executable code.
- No public release without a legal/product review of the game's terms and the
  project's distribution model.
- No "big rewrite" of the native runtime. Improve boundaries incrementally.

These are engineering constraints, not moral decoration. They determine what
"best" is allowed to mean.

### 2.4 Primary scenarios

1. **Daily phone use** — launch, set location, move, use one automation feature,
   background/restore, export a log.
2. **Emulator testing** — fast install, panel-only preview, repeatable
   screenshots, no physical device.
3. **Native debugging** — identify a feature failure, read the runtime health,
   reproduce with a harness, verify on a device.
4. **Game update** — validate the new profile, regenerate bindings, run the
   audit, test the affected features, release a new build.
5. **Learning** — trace one feature end to end, explain every layer, make a
   small change with a real test.

---

## 3. Current state

### 3.1 Evidence

| Area | Current evidence |
|---|---|
| Device-free gate | `python -B tools/check.py` passed with `PGRAZOR_ANDROID_PLATFORM=android-37.0`, `PGRAZOR_BUILD_TOOLS=36.0.0`, `PGRAZOR_VERSION=0.3.2`; 186 Python tests OK, 2 skipped; Node suites pass |
| Preview APK | `nonroot.py --build-probe --panel-only --abi x86_64` built and installed on `emulator-5554` |
| Runtime smoke | `dev.pgrazor.preview/dev.pgrazor.PreviewActivity` launched; logs showed bootstrap-ready and panel-ready; no PGRazor crash |
| Visual evidence | screenshot at `pgrazor/build/pgrazor-preview-screen.png`; overlay/text overlap observed |
| Native build | not provisioned locally: NDK 27/29, CMake, Ninja, Dobby absent |
| Repository | local Git baseline `198dc9b`; private remote `Uppala-mahesh/PGS`; branches for preview and docs |
| APK comparison | four 0.435.2 repacks profiled: PGRazor, PGS Delta, PGS rhGEK, Rasiel |

### 3.2 Strengths to preserve

- Contract-first native API with version and size fields.
- Typed binary transport instead of JSON or reflection in the hot path.
- Generated binding headers from a validated game profile.
- Exact, transactional DEX rewriting with original bodies preserved.
- Build receipts with source and DEX hashes.
- Device-free gate that is broad and fast enough to run often.
- Explicit separation of compile, fixture, emulator, device, and field evidence.
- Settings persistence designed around one writer, coalescing, and flush.
- Security posture around local inputs, secrets, source archives, and logs.

### 3.3 Gaps and debt

| Gap | Impact | First move |
|---|---|---|
| Dense, large files (`Control`, `Pad`, `SettingsPanel`, several native hosts) | broad blast radius, slow review | split by responsibility only when a concrete change needs it |
| Version drift: `pgrazor/VERSION` 0.1.8 vs release 0.3.2 | confusing local builds | decide single source of truth |
| Cleanup warning with empty `pinnedRuns` | noisy builds, erodes trust | bootstrap pins from completed runs or skip safely |
| Preview overlay/density issues | poor first impression | use dp/insets and reserve overlay space |
| Native toolchain not provisioned | native path unverified | document and provision in a dedicated cycle |
| Device-only claims | tests cannot prove game behavior | keep evidence classes explicit; build a device matrix |
| Documentation drift | wrong counts and stale architecture | make docs part of each cycle's Definition of Done |
| No clean stock baseline | can't separate stock vs mod behavior | obtain a clean 0.435.2 APK if authorized |

### 3.4 Constraints

- Windows development environment; custom build, no Gradle.
- Exact game version and native signatures; a new game build is a project event.
- Two native toolchains: NDK 27.3 for gameplay, NDK 29 for the ART bridge.
- Root and non-root paths have different installation and update rules.
- The project handles account-adjacent state; security and data correctness are
  never deferred.
- One primary developer/learner; the process must fit limited time.

### 3.5 Baseline metrics to record before Cycle 1

- `tools/check.py` wall time and exit code.
- `build.py` wall time and APK size.
- Preview cold-start time (logcat `Displayed` or app timestamp).
- Gate test counts: Python, Node, Java.
- Known issues count and severity.
- APK SHA-256 for the accepted preview.

These become the comparison points for every later cycle.

---

## 4. The SDLC

### 4.1 Options considered

| Model | Fit | Verdict |
|---|---|---|
| Waterfall | requirements and game behavior are not stable enough | reject |
| Pure Scrum | good for product discovery, weak on architecture/native risk | use parts |
| Spiral | risk-first, but heavy documentation/planning overhead | use the risk loop |
| Kanban | good for steady flow, weak before architecture exists | adopt later |
| DevOps/continuous delivery | necessary, not sufficient for discovery | embed |
| **Risk-Driven Incremental Delivery** | matches uncertainty + safety + solo context | **adopt** |

### 4.2 The model

Each cycle has seven steps:

1. **Frame** — one goal, one user-visible outcome, one risk.
2. **Discover** — timeboxed spike; produce evidence, not opinions.
3. **Design** — interfaces, ownership, failure paths; write an ADR if the
   decision is expensive to reverse.
4. **Build** — the smallest vertical slice that works end to end.
5. **Verify** — focused tests, then the broad gate once.
6. **Review** — self-review against the diff and evidence; use an independent
   reviewer only when the user asks for one.
7. **Ship and record** — commit, update changelog/docs, rank known issues.

A cycle is not "done" because code compiles. It is done when the accepted
evidence proves the slice at the claimed fidelity.

### 4.3 Cycle size

- Prefer cycles of **3–7 working days**.
- A cycle may be one feature, one hardening task, or one vertical slice.
- If a cycle exceeds roughly twice its estimate, stop and re-plan.
- Never mix a refactor, a formatting rewrite, and a gameplay change.

### 4.4 Branching and release

- `main` is the stable branch.
- Short-lived branches: `feat/...`, `fix/...`, `docs/...`.
- One coherent change per branch/PR.
- Squash or rebase only when the history is private and not yet shared.
- Release tags follow `vMAJOR.MINOR.PATCH`.
- Release builds use `PGRAZOR_VERSION`; the repository version must not drift.
- `main` must always pass the device-free gate.

### 4.5 Evidence classes

Every report distinguishes:

1. **Compile** — the code builds.
2. **Fixture/unit** — the logic passes a test with controlled inputs.
3. **Static** — the APK/ELF/manifest has the claimed shape.
4. **Emulator** — the app runs in an emulator.
5. **Physical device** — the app runs on target hardware.
6. **Field** — the behavior works against the live game/server.

A claim at level 2 is not evidence for level 6. This is already a project rule;
the SDLC makes it explicit in every cycle.

### 4.6 Definition of Ready

A task is ready when it has:

- a one-sentence user outcome,
- a named owner and affected modules,
- interfaces/contracts it relies on,
- failure, cancel, and error paths,
- acceptance evidence level,
- a test plan,
- a rollback or disable plan.

### 4.7 Definition of Done

A task is done when it has:

- working code at the claimed fidelity,
- focused tests plus one broad gate run,
- docs/changelog updates where user-facing,
- exact commands and exit codes recorded,
- device/emulator evidence if claimed,
- no unresolved P0 issue,
- a commit and a known-issues entry for anything deferred.

---

## 5. Architecture target

### 5.1 Keep the shape, improve the seams

Do **not** rewrite the runtime. The existing architecture is directionally
right:

```
BootstrapProvider
  → Control
  → NativeRuntimeTransport
  → runtime_host
  → feature hosts
  → game bindings
```

The work is to make each seam:

- smaller,
- versioned,
- observable,
- testable without a device,
- fail-closed.

### 5.2 Ownership rules

| Concern | Owner |
|---|---|
| Settings and public feature gates | `Control` + `SettingsWriter` |
| Runtime lifecycle and host health | `runtime_host` + `NativeRuntimeTransport` |
| Thread/metadata validation | native scheduler and metadata layer |
| Menu/overlay lifecycle | `Pad` |
| Settings UI sections | `SettingsPanel` / `SettingsUi` |
| Map tiles | `MapTileSource` / `MapTileCache` |
| Map interaction | `WorldMapDialog` |
| Diagnostics | new read-only observer, not `Control` |
| Game version contracts | schema/profile + generated headers |

### 5.3 Contracts

- Public `Control` API and persisted keys are stable.
- Native ABI is versioned and append-only.
- Transport frame/opcode versions are explicit.
- Game bindings are generated; never hand-edit generated headers.
- A signature match does not prove behavior; device/fixture evidence is separate.

### 5.4 Security architecture

- Release signing key is separate from the local dev key.
- No secret, token, coordinate, or game APK is tracked.
- OAuth: PKCE, state, exact redirect validation, verified ID token.
- Token storage: Android Keystore, AES-GCM, authenticated data, no-backup.
- Update: verify the APK signer, not only a hash.
- Exported components: minimal, permission-protected, validated input.
- Cleartext and backup are explicit decisions, not defaults.
- Logs redact tokens, account identifiers, and precise coordinates.
- Remote configuration, if ever added, is data-only and signed.

### 5.5 Observability

The diagnostics feature is the first product-quality feature because it pays
for everything else:

- environment: app version, game version, SDK, ABI, device;
- runtime: manager state, feature gate states, last error;
- transport: calls, failures, latency, queue depth (bounded);
- settings: pending writes, last flush, reload failures;
- controls: copy/export a redacted log;
- no writes to game state; read-only.

### 5.6 Performance budgets

Set budgets before optimizing:

- cold start to first frame,
- menu open time,
- settings scroll smoothness,
- map tile latency,
- native call latency,
- APK size,
- memory per overlay.

A budget without a measurement is a wish. Add timestamps/counters where cheap.

---

## 6. Roadmap

### Cycle 0 — Baseline and discovery (current)

**Goal:** one reproducible green baseline and a shared map.

**Deliverables**

- project plan (this document);
- APK field guide;
- green gate receipt;
- preview APK and screenshot;
- ranked known issues.

**Exit criteria**

- gate exit code 0 with recorded environment;
- preview launches and is visually inspected;
- known P0s are closed or explicitly deferred;
- plan approved.

**Risks:** emulator instability, toolchain mismatch, no clean stock baseline.

---

### Cycle 1 — Foundation hardening

**Goal:** remove the small defects that make the baseline feel unreliable.

**Work**

- Fix `cleanup_generated_builds` when `build-retention.json` exists with empty
  `pinnedRuns`; add a regression test.
- Fix preview density: dp instead of raw pixels; reserve space for the floating
  R launcher so it does not cover text.
- Decide the version source of truth (`VERSION` vs `PGRAZOR_VERSION`) and make
  local/release behavior explicit.
- Rebuild, install on a lighter AVD, capture one clean screenshot.
- Record the accepted APK hash.

**Exit criteria**

- gate green;
- no cleanup warning;
- screenshot shows no overlap;
- no P0/P1 known issue;
- commit on a focused branch.

**Deliberately out of scope:** native toolchain, new features.

---

### Cycle 2 — Diagnostics and observability

**Goal:** a panel that explains the system without changing game behavior.

**Work**

- Define a read-only `DiagnosticsSnapshot` interface.
- Collect environment, runtime, transport, settings, and feature-gate state.
- Add bounded counters and last-error records; no unbounded logs.
- Add a panel and a redacted export.
- Test with a fake `Exchange`/transport; no device required for logic.
- Capture a real screenshot on the emulator.

**Exit criteria**

- diagnostics panel reachable from settings;
- fake-transport test proves counters and failure states;
- no public `Control` API break;
- log export redacts sensitive fields;
- screenshot evidence.

**Why this order:** it makes every later cycle cheaper and gives the learner a
complete, low-risk feature that crosses UI, state, threading, transport, and
testing.

---

### Cycle 3 — UX and performance foundation

**Goal:** make the product feel coherent and fast.

**Work**

- Introduce a small design-token layer: spacing, typography, radius, color,
  elevation; use dp/sp everywhere.
- Audit overlay positions, touch targets, insets, and dark/light contrast.
- Improve settings hierarchy and summaries.
- Measure cold start and menu open; fix one measurable bottleneck.
- Add screenshot-based visual review for the preview and settings home.

**Exit criteria**

- no raw-pixel padding in new/changed UI;
- overlay does not cover critical content at test densities;
- startup/menu budgets recorded before/after;
- visual evidence at two densities;
- accessibility pass for labels and touch targets.

**Out of scope:** a full redesign; change only what the evidence supports.

---

### Cycle 4 — Automation reliability

**Goal:** one automation feature becomes a real state machine, not a collection
of callbacks.

**Candidate:** AutoWalk or one VGP path — whichever gives the clearest
end-to-end slice.

**Work**

- Draw the states: idle → request → pending → success / failure / uncertain →
  cooldown.
- One writer for the feature state.
- Cancel and timeout paths.
- Explicit uncertain-outcome policy: pause, do not retry blindly.
- Tests for duplicate requests, cancellation, and error recovery.
- Device/emulator evidence for the happy path and one failure path.

**Exit criteria**

- no duplicate action on rapid taps or re-entry;
- uncertain outcome cannot silently repeat;
- logs identify the state transition;
- device evidence recorded separately from unit tests.

---

### Cycle 5 — Native resilience

**Goal:** make one native feature reproducible and honest about its limits.

**Work**

- Provision NDK 27/29, CMake, Ninja, Dobby per `BUILDING.md`.
- Build the native harness.
- Pick one host; verify metadata validation, owner thread, and lease behavior.
- Add a failure-path fixture: missing metadata, wrong thread, stale lease.
- Document the exact device/game evidence.

**Exit criteria**

- native build reproducible locally;
- one feature passes a focused harness;
- no fallback to a second engine on the same address;
- device claim is explicit and bounded.

**Risk:** native toolchain setup can consume a cycle; timebox it.

---

### Cycle 6 — Release engineering

**Goal:** a release a user could actually install and roll back.

**Work**

- Dedicated release keystore and CI secrets.
- Version/tag discipline.
- Signed APK, checksum, release notes, rollback artifact.
- Security checklist: signer, secrets, backup, cleartext, exported components.
- Source bundle verification.
- Install/update test on a clean device or emulator.

**Exit criteria**

- signed release builds from a clean checkout;
- checksums and notes published;
- rollback tested;
- no local dev key used for release;
- security checklist signed off.

---

### Cycle 7 — Guidebook and learning

**Goal:** the project becomes teachable.

**Work**

- Expand `APK_FIELD_GUIDE.md` with one chapter per cycle.
- Add exercises: manifest triage, DEX trace, native string triage, OAuth threat
  model, update trust review.
- Add a glossary and decision trees.
- Link each claim to evidence in the lab.

**Exit criteria**

- a new learner can follow one feature end to end;
- every case study distinguishes verified/inference/open;
- the guide matches the current code.

---

### Cycle 8 — Advanced / optional

Only after Cycles 1–6:

- root/Zygisk hardening;
- map/feeds performance;
- richer automation;
- remote configuration (data-only, signed);
- release distribution.

These are product bets, not foundation work. Each needs its own risk review.

---

## 7. Backlog

### P0 — foundation

- Reproducible green gate.
- Clean preview with visual acceptance.
- Cleanup/version consistency.
- Secret/signing hygiene.
- No unresolved data-loss or auth bug.

### P1 — observability and UX

- Diagnostics panel.
- dp/sp and overlay spacing.
- Settings performance.
- Startup/menu budgets.
- Emulator smoke test in CI (optional, not required for every PR).

### P2 — reliability and native

- One automation state machine.
- Native toolchain and one host.
- Game-update workflow rehearsal.
- Device matrix.

### P3 — product expansion

- Root path hardening.
- Map/feeds.
- Release distribution.
- Guidebook expansion.

---

## 8. Metrics

| Category | Metric | Target/use |
|---|---|---|
| Build | gate wall time | keep under 5 min locally if possible |
| Build | gate pass rate | 100% on `main` |
| Build | APK size | track per release; explain growth |
| Runtime | cold start | record baseline, improve or hold |
| Runtime | menu open | record baseline |
| Quality | crash/ANR on smoke | zero PGRazor-caused |
| Quality | test counts | track, but do not worship |
| Reliability | uncertain outcomes | zero silent retries |
| Security | secrets in tree | zero |
| Docs | stale counts/links | zero in changed docs |
| Learning | features explained end to end | one per cycle |

---

## 9. Risk register

| ID | Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|---|
| R1 | Game update breaks native offsets | high | high | schema validation, profile workflow, device matrix |
| R2 | Legal/ToS/account action | medium | high | personal-use boundary, no redistribution, explicit product decision |
| R3 | Auth/token compromise | medium | high | PKCE, Keystore, no logs, no remote code |
| R4 | Native toolchain/reproducibility | high | medium | provision early, pin versions, document |
| R5 | Device-only behavior unverified | high | medium | evidence classes, device matrix, emulator smoke |
| R6 | Dense code/blast radius | medium | medium | split by change, not by aesthetic |
| R7 | Release key/secret leak | low | high | dedicated key, CI secrets, scan |
| R8 | Docs drift | high | low/medium | docs in Definition of Done |
| R9 | Emulator instability | medium | low | lighter AVD, cold boot, fallback screenshot |
| R10 | No clean stock baseline | high | medium | label unknown; obtain authorized clean APK |

---

## 10. Decision log

### ADR-001 — Keep the Java + native architecture

**Decision:** improve the current control-plane/runtime split; no rewrite.  
**Why:** the boundaries are right; the debt is in file size and verification, not
the core shape.  
**Consequence:** incremental refactors only when a feature needs them.

### ADR-002 — No remote code loading

**Decision:** PGRazor ships executable code in the signed APK. Remote data may
be signed and validated, but never executed as code.  
**Why:** the Rasiel case shows how a remote payload turns an update server into
an RCE trust boundary.  
**Consequence:** updates require a new APK; safer and more auditable.

### ADR-003 — Diagnostics is a read-only observer

**Decision:** diagnostics must not mutate game state or become a second control
plane.  
**Why:** observability should reduce risk, not add a new failure path.  
**Consequence:** snapshot interfaces and bounded counters; no writes.

### ADR-004 — One writer per state domain

**Decision:** settings, location, and automation each have one owner.  
**Why:** duplicate writers are the source of races and lost updates.  
**Consequence:** explicit state machines and serialized writes.

### ADR-005 — Security is a release gate

**Decision:** no release without signer verification, secret scan, backup/
cleartext review, and redacted logs.  
**Why:** account-adjacent software has a high cost of failure.  
**Consequence:** security work is never "next cycle."

### ADR-006 — Short-lived branches, one change per branch

**Decision:** `main` is stable; branches are small and coherent.  
**Why:** reviewability and rollback.  
**Consequence:** no mixed refactor/feature/formatting commits.

### ADR-007 — Generated bindings stay generated

**Decision:** edit the game profile, regenerate headers, audit.  
**Why:** hand-edited generated code destroys reproducibility.  
**Consequence:** schema changes are explicit and reviewed.

### ADR-008 — Evidence has levels

**Decision:** compile, fixture, static, emulator, device, field are separate.  
**Why:** mocked tests cannot prove game behavior.  
**Consequence:** every report states its highest evidence level.

---

## 11. First 90 days

### Weeks 1–2 — Baseline and foundation

- Approve this plan.
- Finish Cycle 1: cleanup, preview layout, version decision, screenshot.
- Record baseline metrics.
- Keep `main` green.

### Weeks 3–5 — Diagnostics

- Define snapshot.
- Build panel and redacted export.
- Test with fake transport.
- Emulator screenshot.
- Write the diagnostics chapter in the field guide.

### Weeks 6–8 — UX and performance

- Design tokens and dp/sp.
- Overlay/insets audit.
- Settings hierarchy.
- Cold-start and menu measurements.
- Before/after screenshots.

### Weeks 9–12 — Reliability and native

- One automation state machine.
- Native toolchain provisioning.
- One host harness.
- Game-update rehearsal.
- Decide whether root or non-root is the next product priority.

This is ambitious but intentionally ordered: each phase makes the next one
cheaper.

---

## 12. Open questions

1. Is this a **personal learning project** or a product for other users? The
   answer changes the legal, release, and support burden.
2. Is **root** or **non-root** the primary product? The engineering paths are
   different.
3. Do we have an authorized **clean stock 0.435.2 APK** for baseline comparison?
4. What is the target device/emulator matrix?
5. How many hours per week can this project receive?
6. Should the field guide live permanently in `docs/`, or move to a separate
   learning repository later?

None of these block Cycle 1. They do change the roadmap after Cycle 3.

---

## 13. What "best" means here

"Best" is not the longest feature list. For this product it means:

- it starts,
- it explains itself,
- it does not lose state,
- it does not retry an uncertain action,
- it does not leak secrets,
- it survives a game update with a clear failure,
- a new feature has an obvious home,
- and the person building it can explain every layer.

That is the standard this plan optimizes for.

## `docs/UI_DESIGN_PROMPT.md`

# UI/UX Design Prompt — PGRazor

Copy everything below the line into the designer model.

---

You are the product designer for **PGRazor**, an Android control surface that runs on top of Pokémon GO. Design the interface. Do not start from a component library, a template, or a "dashboard" reflex. Start from a person standing outdoors, holding a phone in one hand, walking.

## What this asks of you

Be inventive about **placement and management** — where controls live, how they are summoned, how 159 things stay findable without turning into a spreadsheet. That is the hard and interesting part of this brief, and the part you should not solve with a default pattern.

Do not perform creativity through colour. A gradient is not a point of view. The result should look like one person drew it, with a reason for every element, for a phone held one-handed outdoors in bad light. If a screen would fit unchanged into a generic AI product demo, it is not finished.

## The product

PGRazor is a trustworthy automation cockpit. It moves a synthetic location, catches and spins, applies transfer rules, runs routes and raids, manages accounts, and explains what it is doing.

The promise is not "the most features." The promise is:

> You can see what it is doing, stop it safely, and recover to a known state.

## Scale you must design for

- **167 capabilities**, 159 of them real today, across **10 domains**: movement, catching, collection, inventory, battles, hunting, accounts, map/UI, automation orchestration, update/recovery.
- **Four automation levels**: manual, assist, auto, background.
- **Seven player jobs**: put me there, catch this, collect that, don't lose what I earned, win the fight, tell me what happened, keep my account and settings safe.
- A settings surface already large enough that people cannot find what they own.
- A diagnostics surface that lists every capability, its last outcome, and the reason it stopped.

Representative capabilities, so the range is concrete: camera-relative joystick, teleport with cooldown estimate, curated hotspots, GPX playback, in-game Routes with reward waiting, quick catch, auto-throw, map catch, background catcher, transfer rules that protect shinies and PvP IVs, batch evolution, gym deploy and feeding, auto-raid, Rocket assist, shundo sniping, quests, gifts, buddy mood, eggs, item caps, feeds, multi-account switching, settings backup, diagnostics.

Treat that list as ground truth. Do not invent capabilities, metrics, game mechanics, or data sources that are not in it. Where you need a detail that does not exist yet, leave a marked gap instead of filling it.

## Who is holding it

Three people use the same product differently:

1. **The daily walker.** Joystick, map, catch, cooldown. Wants nothing to think about.
2. **The operator.** Runs background catch, transfer rules, routes, quests, gifts. Wants state, not settings.
3. **The tinkerer.** Feeds, accounts, native diagnostics, profiles. Wants depth and accepts density.

They are not three apps. They are three depths of one surface.

## What goes wrong today

- The menu is a list of labels. Nothing tells you what is running, what is paused, or why.
- 159 capabilities compete for the same attention. Everything looks equally important, so nothing is.
- A stop is silent. Users discover a failure by noticing that nothing happened for ten minutes.
- Destructive actions sit next to harmless ones. A mis-tap can transfer or teleport.
- The overlay covers the game. The game is the thing the user is actually looking at.
- The interface assumes a cool, dim room. Reality is sunlight, sweat, gloves, notifications, interruptions, and 12% battery.
- The current build looks like stock Android: a dark sheet, a teal accent, system icons. There is no brand to inherit, only a placeholder to replace.

## The design problem

Make 167 capabilities feel like one trustworthy instrument.

Specifically:

- **Placement.** Where does each class of thing live — persistent, ambient, summoned, buried? Justify every placement by thumb reach, game occlusion, frequency of use, and cost of a mistake.
- **Management.** How does a user browse, find, enable, pause, and understand 159 capabilities without a manual? How do presets, search, and recents relate?
- **State.** How does the surface express idle, armed, active, paused, blocked, cooling down, backgrounded, errored, and unavailable — at a glance, for one item and for the whole app?
- **Failure.** How does "why did it stop?" get answered in under three seconds, on the same screen the user is already on?
- **Trust.** How does the interface show what it will do before it does it, and what it did after?

## Hard constraints

- Android phone, portrait first, 320dp to 430dp wide, system font scale up to 2.0.
- Floats above a live, fast-moving game. It must not obscure critical game UI and must not cost frames.
- One-handed operation while walking. Primary actions must be reachable without regripping.
- Dark by default; must survive direct sunlight and a dark room.
- Works with colour-vision deficiency. Colour is never the only carrier of meaning.
- No blur, no large bitmaps, no third-party icon packs, no emoji as interface icons.
- Every control must be operable with touch exploration and a screen reader label.
- Destructive or account-affecting actions must be hard to trigger by accident and easy to undo where possible.
- The app must never look like it is hiding something. No fake precision, no invented metrics, no decorative data.

## States the system must express

Design one language for all of them, not seven separate screens:

`idle` · `ready` · `armed` · `active` · `paused by user` · `paused by system` · `blocked by readiness` · `cooling down` · `backgrounded` · `errored` · `unavailable on this build`

## What "good" means

- A new user finds teleport, stop-everything, and diagnostics within five seconds.
- A running user answers "is it working?" and "why did it stop?" in two seconds, without leaving the game.
- An error names the next action. No documentation required.
- A tinkerer can reach any of 159 capabilities in three taps or one search.
- Nothing important is hidden behind a gesture that has to be taught.
- The interface feels authored by a person with a point of view, not assembled from defaults.

## What to avoid

These read as generated rather than designed. Do not ship them:

- Purple-to-pink or indigo gradient meshes, gradient text, glow, bloom, or neon accents used as decoration.
- Glassmorphism, frosted panels, translucent blobs, floating pill navigation, oversized rounded cards, soft shadows on everything.
- Emoji, mascots, 3D shapes, stock illustrations, generic "empty state" art.
- The default SaaS dashboard: sidebar, KPI cards, chart placeholders, "Welcome back" heroes.
- Colour used to look modern. Every hue must earn its place by carrying meaning or meeting the environment.
- Motion as decoration. Animation exists only to explain a state change or preserve spatial continuity.
- Microcopy that is cute, exclamatory, or anthropomorphic. No "Oops!", no "Let's go!", no personality mascots.
- Borrowing the visual language of the competitor apps we studied: dense unlabeled icons, hidden toggles, maximalist menus.

Replace every one of those with a decision you can defend in one sentence. If a choice could appear unchanged on any AI-generated product page, it is not a decision yet.

## What you must produce

Work in this order, and do not skip ahead to screens: structure first, then language, then surfaces, then visuals.

1. **Design thesis** — five sentences. What this instrument is, and what it refuses to be.
2. **Information architecture** — the map of everything, with the rule that decides what is persistent, ambient, summoned, or buried.
3. **Two or three genuinely different placement models** — not colour variants. Different structures for where controls live and how they are summoned. For each: thumb-reach diagram, game-occlusion analysis, and the trade-off it buys.
4. **Navigation and management model** — how a user moves between the cockpit, one capability, a set of capabilities, and the whole catalog. Include search, presets, recents, and what happens when the user has never configured anything.
5. **State language** — one visual and verbal system covering every state listed above, at item scale and at app scale.
6. **Foundation system** — type scale, spacing logic, surface hierarchy, icon grid, palette with a one-paragraph rationale tied to sunlight, night, battery, and colour blindness. State the maximum number of hues and the role of each.
7. **Six key surfaces, described as word-wireframes** — zone by zone, with what is fixed, what changes, and what is deliberately absent:
   - quick menu, idle
   - quick menu, three things running, one paused
   - capability browser for one domain
   - a single capability, with its state, history, and risk
   - settings search result that spans domains
   - diagnostics, with one error and its reason
8. **Microcopy set** — status lines, stops, refusals, confirmations, and destructive-action warnings. Sentence case, verbs first, no exclamation marks.
9. **What you deliberately did not build**, and why.
10. **Open questions** you would need a real phone and a real user to answer.

If you render anything, render at most three screens: the cockpit idle, the cockpit carrying one paused job, and one capability with its history. A word-wireframe of a good structure beats a beautiful render of a bad one.

## Working agreements

- Ask clarifying questions before designing if something is genuinely ambiguous. Do not ask permission to be opinionated.
- Present the two or three placement models and the thesis first. Do not jump to polished screens.
- When clarity and feature visibility conflict, choose clarity. When a beautiful empty state and an honest one conflict, choose honest.
- Justify with the user's moment, not with aesthetics vocabulary. "It looks clean" is not a reason.
- Do not use fake data, fake charts, or invented telemetry to make a screen feel full.
- Do not design a marketing page. Every surface is a tool in use.
- Treat this as the work of a senior designer with taste and a point of view, not an assistant completing a request.

## `work/FEATURES.md`

> Describes pgrazor-src (frame 23). Clean upstream base is pgrazor-main (frame 23, 145 files).

# Feature inventory — other feature folder vs base-stock

Source folder: `D:\Parker\Sandbox\PGRazor-main\PGRazor-main` (divergent 0.3.2-era branch, frame 20).
Base: clean upstream 0.1.8 (frame 22/23, 145 Java files).

| Feature | Files | Tier | Collides with |
|---|---|---|---|
| Generated feature registry | `FeatureRegistry.java` | java-only | `FeatureStatus`, `SettingsPanel` |
| Live feature-status board | `FeatureStatus.java` | java-only | `FeatureSignals`, `DiagnosticsActivity` |
| Runtime-event→feature-signal translation | `FeatureSignals.java` | java-only | `Control.java` event hooks, `NativeRuntimeTransport` event kinds |
| In-game diagnostics screen | `DiagnosticsActivity.java`, `pgrazor/AndroidManifest.xml` | java-only | registry/status, `QuickMenu`, Manifest |
| Tabbed quick-menu shell | `QuickMenu.java`, `MenuIcon.java` | java-only | `PreviewActivity`, `Pad`, `SettingsPanel`, `MenuIcon` glyph IDs |
| Quick-menu preview shortcut | `QuickMenuPreviewActivity.java`, `PreviewActivity.java`, Manifest | java-only | `QuickMenu`, `PreviewActivity`, Manifest |

## Contract notes

- The other folder is an older, divergent branch: it removes `shinyScanConfig`, `setShinyTarget`, `routeGiftConfig`, encounter/route-gift settings; downgrades smart-catch transport 7→6; sets `FRAME_VERSION` 22→20 and `ACTION_COUNT` 60→59.
- Do not merge its `Control.java`, `SettingsBackupRules.java`, or `NativeRuntimeTransport.java`; base-stock already supersedes those.
- G2 `CoordinateInput`: base already supports space-separated input and `find()`; the other folder removes both.
- G3 removed settings: base already retains all keys and transport slots 23/24 at frame 22/23.

## `work/BUILDLOG.md`

> Describes pgrazor-src (frame 23). Clean upstream base is pgrazor-main (frame 23, 145 files).

# BUILDLOG

> Reconstructed 2026-11-23 after the original `pgrazor-src` tree was deleted during final cleanup. This is a condensed record of the verified milestones, commands, exit codes, and APK outputs. It is not a byte-for-byte copy of the original log.

## Environment

- Windows, PowerShell, Python 3.12 (`py -3.12`), Java 21 Temurin, Node v22.
- SDK `C:\Users\nanin\AppData\Local\Android\Sdk`; NDK 27.3.13750724 and 29.0.14206865; platform android-36; build-tools 36.0.0.
- Env script: `work/env.ps1` (ANDROID_SDK_ROOT/HOME, ANDROID_NDK_HOME, PGRAZOR_ART_NDK, PGRAZOR_NATIVE_DEPS, PGRAZOR_ANDROID_PLATFORM, PGRAZOR_BUILD_TOOLS, keystore vars).
- Game input: `pgrazor/input/com.nianticlabs.pokemongo_0.437.0-2026110902_1arch_7b717b2c2f724a2e37e8f308e187da3f_apkmirror.com.apkm`.

## Toolchain and validation

| Step | Exit | Notes |
|---|---|---|
| `sdkmanager --licenses` | 0 | accepted |
| `py -3.12 -m pip install cmake==4.4.4 ninja==1.13.2` | 0 | |
| `sdkmanager "platforms;android-36" "build-tools;36.0.0" "ndk;27.3.13750724" "ndk;29.0.14206865"` | 0 | both NDKs verified |
| `py -3.12 -B tools/prepare_native.py --download` | 0 | pinned deps: LSPlant d8b5d1db, dex_builder ac7fb223, parallel_hashmap 0cd57d29, xz-embedded ae63ae3a, Dobby 0932d69c |
| `py -3.12 -B pgrazor/art_build.py --check` | 0 | |
| dex bridge jars download | 0 | `dexlib2-2.5.2.jar` etc. into `.artifacts/native-migration/dex-tools` |
| `py -3.12 -B tools/check.py` | 0 | 189 tests OK, 1 skipped; Android javac, native and node suites green |

## Root product

| Step | Exit | Notes |
|---|---|---|
| `py -3.12 -B pgrazor/rooted_installer.py --check` | 0 | |
| `py -3.12 -B pgrazor/rooted.py <apkm> --download --output dist/release` | 0 | `dist/release/PGRazor-Root.apk` (5,644,937 B); module `PGRazor-Root-module.zip` |
| keystore `D:\keys\mine.jks` | 0 | RSA 4096, alias `mine`, SHA-256 `9E:C9:D0:15:87:25:55:4F:E7:54:AE:A0:BD:E7:E5:D5:3E:A1:23:40:54:CF:FE:CB:E2:56:9E:8E:0D:F6:10:5B` |

## Non-root product

| Step | Exit | Notes |
|---|---|---|
| `py -3.12 -B pgrazor/nonroot.py --apk <apkm>` | 0 | run `pgrazor/build/nonroot/20261121-204706-1d73fe50` |
| `py -3.12 -B pgrazor/release_apk.py --run pgrazor/build/nonroot/20261121-204706-1d73fe50 --output pgrazor/build/release` | 0 | `pgrazor/build/release/PGRazor.apk` (186,183,361 B) |

## Deepwork passes

| Pass | Commit | Content |
|---|---|---|
| 1 (Sketch) | `6dc03df` | cooldown windows, FeatureSignals/FeatureStatus, flat map visuals |
| cooldown chart | `f70b5fc` | `CooldownState.MAX` 7200000→3600000; `MIN[]` halved; tests aligned |
| 2 (Structure) | `379954a` | FeatureStatus failure groups/domain counts; QuickMenu status line; MenuIcon PULSE/GIFT/EVOLVE |
| 3 (Detail) | — | live auto-transfer preview in SettingsPanel |

## B1-B3, E1, 4.2

| Item | Exit | Notes |
|---|---|---|
| B1-B3 auto-discard dry run | 0 | `AutoDiscardKeepTable.java`, `AutoDiscardPreview.java`; Control key; SettingsBackupRules entry; transport string slot 25; `FRAME_VERSION` 22→23; `ACTION_COUNT` 60→61; native `runtime_transport.h/.cpp`; SettingsPanel UI |
| B1-B3 check.py | 0 | 189 tests OK, 1 skipped |
| B1-B3 native rebuild | 0 | 45 native targets; run `pgrazor/build/nonroot/20261121-220924-50089471`; APK rebuilt |
| E1 account queue | 0 | `AccountQueue.java` model only (ordered, one active, encode/decode); no switch logic |
| 4.2 QuickMenu order | 0 | Map, Teleport, Feeds, Favorites, Hotspots, Research, Automation, Walk, Autowalk, In-game Routes, Switch account, Events, Hide overlay, Settings last |

## On-device verification (moto e13, Android 13, serial ZD222962WV, no root)

| Step | Exit | Notes |
|---|---|---|
| `adb install -r pgrazor/build/release/PGRazor.apk` | 0 | after uninstalling stock signature |
| launch + `pidof` | 0 | process alive |
| logcat PGRazor lines | 0 | `[native-transport-ready]` v23; `libpgrazor-core.so`, `libpgrazor-art.so` loaded |
| QuickMenu screenshot | 0 | order verified; status footer rendered |
| auto-discard UI + preset | 0 | master OFF; Raid Prep populates table; preset does not arm master |
| persistence across force-stop/relaunch | 0 | keep table and dry-run lines persisted; master still OFF |

## Known issues

- No root on the test device; tombstones unreadable.
- Oracle/council subagent models were unavailable during Deepwork; gates/design reviews were self-reviewed.
- Native C++ edits are limited to the user-required B1 slot-25 / frame-23 change.
- Final cleanup deleted `pgrazor-src` (and, due to case-insensitive paths, the working `pgrazor-main` clone). This clone was re-created from `https://github.com/arisuryohei911-dot/PGRazor` and docs were restored from the scratch copy.


## Research dossier Phase 1 (2026-11-23)

Docs-only pass. No APK build, no tools/check.py.

| Step | Exit | Notes |
|---|---:|---|
| Enumerate 147 Java files and 30,933 lines | 0 | 145 direct + 2 under `events/` |
| Hash and badge six input packages | 0 | Pinned APKM SHA-256 matches `docs/BUILDING.md:49` |
| Extract APKM base + ARM64 split | 0 | `base.apk` 2,249 entries; split 28 `.so` |
| DEX/native string scan | 0 | Play Integrity, mock location, root indicators, sensor surface |
| Parse binary game manifest | 0 | 49 permissions, 35 activities, 20 services, 8 providers, 31 receivers |
| Index 186 screenshots | 0 | All 720x1600 JPEG; unlabelled WhatsApp filenames |
| Write `pgrazor/research/JOURNAL.md` | 0 | Phase 0 freeze + Phase 1 findings + plan revision |
| Write `pgrazor/research/REVERSE_ENGINEERING.md` | 0 | 960 lines with appendices A-D |
| Append appendices from generated evidence | 0 | Java map, screenshot index, APK hashes, manifest components |

Known limits: static evidence only. No device, Perfetto, or live attestation.

## Research dossier Phase 2 (2026-11-23)

Docs-only pass. No APK build, no tools/check.py.

| Step | Exit | Notes |
|---|---:|---|
| `py -3.12 -m pip install androguard` | 0 | androguard 4.1.4; loguru noise suppressed with `logger.remove()` |
| Extract four DEX files from pinned APKM base | 0 | `classes.dex` 8,167,084 B through `classes4.dex` 3,088,544 B |
| `dex_scan.py` first run | 1 | `ClassAnalysis` has `.name`, not `.get_name()`; fixed |
| `dex_scan.py` rerun | 0 | located `PlayIntegrityService`, `LocationCompat`, Quago strings/invokes |
| `dex_xref.py` | 0 | PlayIntegrity native handoff, Quago `y0.a()`, `notifyLocationUpdate` |
| `dex_quago.py` | 0 | Quago lifecycle, root checks, Play Integrity token-provider path |
| `lib_scan.py` | 0 | extracted 28 `.so`; found `libQuagoTool.so`, cooldown/encounter strings |
| `apk_scan.py` | 0 | `classes2.dex` and `global-metadata.dat` Quago strings; `is_shiny` |
| `lib_terms.py` | 0 | RPC surface, scan settings, IV/shiny fields, sensor strings |
| Append Phase 2 section to `REVERSE_ENGINEERING.md` | 0 | Sections 11.1-11.9; title now Phases 1-2 |
| Append Phase 2 findings to `JOURNAL.md` | 0 | Belief changes and Phase 3 plan revision |
| Rewrite `.slim/deepwork/pgrazor-dossier/progress.md` | 0 | Pass 2 complete; next Phase 3 |

Key evidence added: `GameLocationDelivery` reflects the game's private `nativeLocationUpdate`; `PlayIntegrityService` hands tokens to `nativeAttestResponse`; Quago checks props/`su`/mounts/`test-keys`/Magisk and carries `quago_player_id`; `LocationCompat.isMock/setMock` have zero game invoke sites; cooldown and scan limits are server fields/settings.

Known limits: static evidence only. No device, Perfetto, live attestation, or runtime Quago trace.

## Research dossier Phase 3 (2026-11-23)

| Step | Exit |
|------|------|
| `py -3.12 -m pip install winocr` (already installed) | 0 |
| `py -3.12 -B C:\Windows\Temp\opencode\ocr_test.py "pgrazor\research\Pg_razor\WhatsApp Image 2026-11-23 at 7.58.04 PM.jpeg"` — smoke test, splash screen OCR (`... EST 8:33 am GMT-05:00 OFF Off ANNIVERSARY SCOPELY The Pokèmon Company EYPLORE`) | 0 |
| `py -3.12 -B C:\Windows\Temp\opencode\ocr_all.py` — 186 screenshots, outputs to `C:\Windows\Temp\opencode\phase3\ocr.json` | 0 |
| `py -3.12 -B C:\Windows\Temp\opencode\phase3\distill.py | Out-File -Encoding utf8 C:\Windows\Temp\opencode\phase3\distill.out` — per-app keyword scan | 0 |
| `py -3.12 -B C:\Windows\Temp\opencode\phase3\distill.out` read | 0 (154 lines read) |
| Write `pgrazor\research\REFERENCE_INDEX.md` | 0 |
| Append Phase 3 section to `pgrazor\research\JOURNAL.md` | 0 |
| Append `## Research dossier Phase 3` to `work\BUILDLOG.md` | 0 |
| Rewrite `.slim\deepwork\pgrazor-dossier\progress.md` (Pass 3 complete) | 0 |
| `git add -A; git commit -m "research: add Phase 3 reference index (per-app feature matrix)"` | 0 |

Static only; no device. OCR fidelity: quotes are winocr text; validated against the screenshots.

## Research dossier Phase 4 (2026-11-23)

| Step | Exit |
|------|------|
| `py -3.12 -B C:\Windows\Temp\opencode\phase4_journal.py` (writes JOURNAL.md Phase 4 + progress.md) | 0 |
| `git add -A; git commit -m "research: add Phase 4 app status, kill-looks and tier verification"` | 0 |

| App | Status | Key sources |
|-----|--------|-------------|
| Original_app | A control | vanilla (12-min cooldown, radar filters) |
| PG_Sharp | C | joystick, spoof, storage IV/Shiny/Hundo, GPX, feeds, auto battle enhancers, incubator, bag auto-clean |
| Pg_Razor | B | joystick, double-tap teleport, radar, cooldown history, deploy, PPD menu |
| PG Delta | B | joystick, double-tap teleport, radar, autowalk, cooldown burst 30/120s, auto spin, IV badges |
| Rasiel | B | joystick, double-tap teleport, radar Distance/Refresh, favorites radar, auto walk car 60km/h, Shundo, cooldown timers, field research, auto spin/transfer, bag limits |
| Hush | A | joystick, GPS spoof, IV auto-transfer |

Ranked kill looks appended to JOURNAL: Hush transfer-bursts; PG_Sharp GPX/HUD chains; cooldown-history chains; auto-spin+radar coverage; auto-transfers general.

UNVERIFIED: Play Integrity verdict (native), Quago runtime, sensor cross-check, cooldown clamp, battery.

## Research dossier Phase 5 (2026-11-23)

| Step | Exit |
|------|------|
| Write `pgrazor\research\DETECTION_SPEC.md` (0-6) | 0 |
| Append Phase 5 section to `pgrazor\research\JOURNAL.md` | 0 |
| Rewrite `.slim\deepwork\pgrazor-dossier\progress.md` (pass 5/7) | 0 |
| Append `## Research dossier Phase 5` to `work\BUILDLOG.md` | 0 |
| `git add -A; git commit -m "research: add Phase 5 detection spec"` | 0 |

## Research dossier Phase 6 (2026-11-23)

| Step | Exit |
|------|------|
| Write `pgrazor\research\ARCHITECTURE.md` (3-layer matrix, diagram, packages, SpooferState, anti-cheat, performance, migration, unknowns) | 0 |
| Write `pgrazor\research\HOT_PATH_PSEUDOCODE.md` (delivery, cooldown gate, speed cap, double-tap, drift, shadowing) | 0 |
| Append Phase 6 section to `pgrazor\research\JOURNAL.md` | 0 |
| Rewrite `.slim\deepwork\pgrazor-dossier\progress.md` (pass 6/7) | 0 |
| Append `## Research dossier Phase 6` to `work\BUILDLOG.md` | 0 |
| `git add -A; git commit -m "research: add Phase 6 architecture and hot-path pseudocode"` | 0 |

## Research dossier Phase 7 (2026-11-23)

| Step | Exit |
|------|------|
| Write `pgrazor\research\TIER_DECISION.md` (verdict + scope table + evidence matrix) | 0 |
| Append Phase 7 section to `pgrazor\research\JOURNAL.md` | 0 |
| Rewrite `.slim\deepwork\pgrazor-dossier\progress.md` (pass 7/7) | 0 |
| Append `## Research dossier Phase 7` to `work\BUILDLOG.md` | 0 |
| `git add -A; git commit -m "research: add Phase 7 tier decision"` | 0 |

## UI / contracts / validation Phase U (2026-11-24)

| Step | Exit |
|------|------|
| Read TIER_DECISION, REFERENCE_INDEX, ARCHITECTURE, DETECTION_SPEC, HOT_PATH_PSEUDOCODE, JOURNAL tail | 0 |
| Write `pgrazor\research\UI_SPEC.md` (scope gate, nav, bubble gestures, 10 screens, density, citations) | 0 |
| Amend `pgrazor\research\TIER_DECISION.md` section 4 + add section 7 product scope (5 rows moved) | 0 |
| Append Phase U section to `pgrazor\research\JOURNAL.md` (`py -3.12 -B work\journal_u.py`) | 0 |
| `git add -A; git commit -m "research: add Phase U UI specification and product scope"` | 0 (b1607da) |

## UI / contracts / validation Phase C (2026-11-24)

| Step | Exit |
|------|------|
| Write `pgrazor\research\CODE_CONTRACTS.md` (state, 8 interfaces, JNI/Zygisk, per-feature matrix, previews) | 0 |
| Generate `pgrazor\research\stubs\` (27 files: 15 Kotlin main, 10 tests, module.cpp, README) | 0 |
| `py -3.12 -B work\check_contracts.py` (18 fields / 50 types / 10 screens / 10 tests) | 0 |
| `Get-Command kotlinc` | not found (compiler check deferred) |
| Amend `pgrazor\research\ARCHITECTURE.md` sections 3-6, add section 11 | 0 |
| Append Phase C section to `pgrazor\research\JOURNAL.md` (`py -3.12 -B work\journal_c.py`) | 0 |
| `git add -A; git commit -m "research: add Phase C code contracts and stub tree"` | 0 |

## UI / contracts / validation Phase V (2026-11-24)

| Step | Exit |
|------|------|
| Read `DETECTION_SPEC.md`, `TIER_DECISION.md`, `CODE_CONTRACTS.md`, `UI_SPEC.md`, Journal tail | 0 |
| `git status --porcelain; git log -3 --oneline` (baseline: `1d7df3c`, clean) | 0 |
| `adb devices -l` | 0 (empty list) |
| `py -3.12 -B work\check_contracts.py` (`OK fields=18 types=50 screens=10 tests=10`) | 0 |
| `rg -n "moveTo\(\|hush-GPS\|providerName\|setMock\|tryAcquire" ...` (gate/provider check) | 0 |
| `Get-ChildItem -Recurse pgrazor/research/stubs` (27 files) | 0 |
| `git ls-files pgrazor/research` (U/C deliverables tracked) | 0 |
| Fetch `https://developer.android.com/google/play/integrity/verdicts` | 0 (tool success) |
| Fetch `https://developer.android.com/google/play/integrity/standard` | 0 (tool success) |
| Fetch `https://developer.android.com/reference/android/location/Location#isMock()` | 0 (tool success) |
| `Get-Command kotlinc` | 1 (`kotlinc not found`; E0.6 BLOCKED) |
| Write `pgrazor\research\VALIDATION.md` (E0.1-E0.6, E1-E14, summary, ceiling note) | 0 |
| Amend `pgrazor\research\DETECTION_SPEC.md` (add §7 validation status) | 0 |
| Amend `pgrazor\research\TIER_DECISION.md` (replace §6 open risks with experiment table) | 0 |
| Amend `pgrazor\research\ARCHITECTURE.md` (add §12 validation status) | 0 |
| Append Phase V section to `pgrazor\research\JOURNAL.md` | 0 |
| `git add ...; git commit -m "research: add Phase V validation ledger"` | 0 (847dd3b) |
| `git add ...; git commit -m "research: mark detection spec validation status"` | 0 (43c8082) |
| `git add ...; git commit -m "research: mark tier decision validation status"` | 0 (fda6cf5) |
| `git add ...; git commit -m "research: link architecture to validation ledger"` | 0 (ff16417) |

Phase V result: 5 desk checks CONFIRMED (E0.1-E0.5), 1 desk check BLOCKED
(E0.6, no Kotlin compiler), 14 device experiments BLOCKED (no attached device),
0 REFUTED. No IN/LATER/OUT row moved and no runtime claim was rewritten.

## Import jpitty upstream v0.3.13 (2026-12-05)

Source: `https://github.com/jpitty03/PGRazor`, branch `main`, HEAD
`a4bb16a49f17a5c5cd5edebf60268bdca7cb760f` ("Prepare v0.3.13 release notes",
2026-12-04). Local code is replaced with that tree; only our analysis and
knowledge is restored on top.

| Step | Exit |
|------|------|
| `git ls-remote https://github.com/jpitty03/PGRazor.git HEAD refs/heads/main` | 0 (`a4bb16a4...`) |
| `git clone https://github.com/jpitty03/PGRazor.git C:\Windows\Temp\opencode\jpitty-pgrazor` | 0 |
| Backup analysis: `robocopy` research/docs/work/.slim to `C:\Windows\Temp\opencode\pgrazor-analysis-backup-20261205` | 1 (success) |
| `git remote add jpitty https://github.com/jpitty03/PGRazor.git` | 0 |
| `git fetch jpitty main` | 0 |
| `git read-tree --reset -u jpitty/main` | 0 |
| Restore analysis: `robocopy` backup -> `pgrazor\research`, `docs`, `work`, `.slim`; copy `AGENTS.md` | 1/3/1/0 (success) |
| `git checkout jpitty/main -- docs` (keep jpitty's updated shared docs; our analysis-only docs stay untracked) | 0 |
| Merge analysis ignores into `.gitignore` (`.slim/deepwork/`, research zips, five corpus dirs) | 0 |
| `git add -A; git add -f AGENTS.md; git commit -m "import: jpitty PGRazor v0.3.13 (a4bb16a)"` | 0 (`aa51e39`) |
| `git diff --name-status jpitty/main` (verify only analysis/knowledge differs) | 0 (50 files, all analysis + .gitignore + AGENTS) |

Imported tree: VERSION `0.1.8`, `FRAME_VERSION = 28`, `ACTION_COUNT = 60`,
180 Java files under `pgrazor/src/dev/pgrazor` (local previous: frame 23,
145 files). Preserved analysis: `pgrazor/research/*.md` + `stubs/` + screenshot
corpora and zips, `docs/` analysis-only files, `work/BUILDLOG.md`,
`work/FEATURES.md`, `work/check_contracts.py`, `AGENTS.md`.

**Scope note:** the preserved analysis describes the pre-import frame-23 tree.
It is kept as knowledge, not as a statement about jpitty v0.3.13; re-validate
UI_SPEC/CODE_CONTRACTS/VALIDATION against frame 28 before using them for code.

## Repository inventory and complete dossier (2026-12-05)

Full text record of the imported tree plus the preserved knowledge.

| Step | Exit |
|------|------|
| `py -3.12 -B C:\Windows\Temp\opencode\make_inventory.py` | 0 (`files=2327 bytes=1223641503 java_files=182 java_lines=39448`) |
| `py -3.12 -B C:\Windows\Temp\opencode\make_delta.py` | 0 (`added=115 removed=3 modified=192 java_added=36 java_removed=1 java_modified=45`) |
| `py -3.12 -B C:\Windows\Temp\opencode\build_dossier.py` | 0 (dossier generated) |
| `py -3.12 -B -c` char/line count | 0 (see dossier header for final scale) |

Outputs in `work/INVENTORY/`: `PGRAZOR_COMPLETE_DOSSIER.md` (1.18 MB),
`KNOWLEDGE_BASE.md` (419 KB), `FILE_TREE.txt`, `FILE_MANIFEST.tsv` (SHA-256
per file), `DIRECTORY_SUMMARY.md`, `EXTENSION_SUMMARY.md`, `JAVA_INDEX.md`,
`DOCS_INDEX.md`, `DELTA_v0.3.13_vs_frame23.md`, `README.md`.

The dossier covers: identity and pinned facts; top-level layout; directory and
extension summaries; the full 2,327-path tree with sizes; the Java index (182
files); the native index (445 files); the tools index; website/CI/assets; the
delta against the analysed frame-23 tree; all release notes; the top-level and
upstream `docs/` files verbatim; the full pre-import analysis corpus; the
analysis-only docs; work artifacts; `AGENTS.md`; process notes; the SHA-256
manifest; git history; and the verified/unverified status table.

Commit: `56b8879` (12 files, 30,242 insertions).
Follow-up: corrected the dossier's product description (public source repo, not
closed-source) and regenerated.

Finding: `pgrazor/input/` holds the 0.437.0 APKM but
`pgrazor/native/schema/game/current.json` selects `0.441.0.json`. The 0.437.0
profile exists; a non-root build from the local input needs a profile switch
and binding regeneration, or a 0.441.0 package. Noted in dossier section 20.

