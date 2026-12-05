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

## Phase 0R - Baseline and pin (2026-12-05)

### What I did
- Pinned `git log --oneline -30`, `git status --porcelain`, `git remote -v`,
  `pgrazor/VERSION`, `pgrazor/input/` and
  `pgrazor/native/schema/game/current.json`.
- Computed the SHA-256 of the only game package on disk and compared it with
  the profile's `input_sha256`.
- Found `current.json` pointing at `0.441.0.json` while the input is `0.437.0`.
  Switched the profile to `0.437.0.json`, regenerated the six outputs, verified
  the input, checked the generated tree, and committed `13401ab`.
- Diffed the old analysed tree (`3b0c45a`, frame 23) against upstream
  `a4bb16a` (v0.3.13, frame 28) on the location, cooldown, speed, provider,
  scan and automation paths.
- Listed the surviving analysis and marked it stale by default.

### What I found
- The triple is green at `0.437.0` / `2026110902`: the APKM SHA-256
  `5be1ff...` matches the `0.437.0` profile exactly. The `0.441.0` profile
  expects `b96f5e...` and that package is not on disk.
- `verify-input` reports `identity_verified: true`, `gameplay_verified: false`.
  The package is the right one; gameplay compatibility is unproven.
- The old tree had 145 Java files; the imported tree has 180, and
  `FRAME_VERSION` moved 23 -> 28.
- Targeted upstream delta: `shared_host.cpp` 52 lines, `vgp_controller.cpp`
  183, `Control.java` 347, `Cooldown.java` 2, `GameRoutesController.java` 141,
  `NativeRuntimeTransport.java` 31, `Pad.java` 337.

### What surprised me
- The previous import left `current.json` at `0.441.0` even though the only
  input package is `0.437.0`. The import was a tree replacement, not a working
  build; the profile was never reconciled with the input.
- The old dossier's line-level claims are all about frame 23. Nothing in the
  preserved research files says "this is stale"; only the BUILDLOG note does.

### What it changes
- Prior belief "the local build targets 0.441.0" is dead. The local triple is
  `0.437.0`.
- Prior line-level beliefs about location, cooldown, speed, provider, scan and
  automation are reset to **RE-READ**.
- Session baseline is `13401ab`; every claim below is as of that commit.

### Revised plan
- Carry the ten rules, not the old conclusions. Audit each rule against the
  current tree before writing any prose about the product.

## Phase 1R - Carry the rules (2026-12-05)

### What I did
- Wrote `pgrazor/research/AUDIT_CHECKLIST.md`: ten rules, one line each, with
  source and a violation test.
- Rewrote rule 1 as an invariant, not a feature: "No code path may write
  position without calling `CooldownGate.check(destination)` first."
- Grepped the current tree for each rule's evidence.

### What I found
- Statuses: rule 1 **ABSENT**, 2 **VIOLATED**, 3 **VIOLATED**, 4
  **SATISFIED**, 5 **VIOLATED**, 6 **VIOLATED**, 7 **VIOLATED**, 8
  **VIOLATED**, 9 **ABSENT**, 10 **ABSENT**.
- Rule 4 is the only satisfied rule: the product never calls `setMock`. That
  is a narrow win; it says nothing about whether the fix is gated or plausible.

### What surprised me
- The product has no cooldown gate at all, not a weak one. `Cooldown` is a
  history estimate, and its own UI note says teleporting and walking do not
  reset it. The old dossier treated "one gate" as a design requirement; the
  current code does not implement it.

### What it changes
- Prior belief "the cooldown UI enforces the cooldown" is dead. The dialog
  warns; it does not deny.
- Prior belief "the 9.3 km/h cap is a product invariant" is dead. The setter
  accepts 30, and the UI offers 16 and 30.

### Revised plan
- Audit every mutation site and every synthetic-fix field; write findings with
  path:line, blast radius, fix direction, severity and ownership.

## Phase 2R - The audit (2026-12-05)

### What I did
- Enumerated every `Control.teleport` / `walkTo` / `walkRoute` caller and every
  direct `MotionEngine` write.
- Read `GameLocationDelivery.java`, `MotionEngine.java`, `Cooldown.java`,
  `TeleportDialog.java`, `LocationState.java`, the scan path, the transfer
  path and the root docs.
- Wrote `pgrazor/research/AUDIT.md` with 16 findings and a SUSPECTED appendix.

### What I found
- Distinct cooldown gates: **0**. Twenty-plus call sites write position
  directly, including history recall, route hops, automation, startup restore
  and settings import.
- Speed: `MotionEngine.speed` accepts 0.5..30 km/h; presets are 0/9.3/16/30;
  `OneShotAutomation` sets 10.5; restore accepts 30; `step` has no acceleration
  ramp.
- Synthetic fix: fixed provider `"fused"` on the 1 Hz tick, fixed accuracy 5 m,
  fixed altitude 10 m, fixed 1000 ms cadence. The callback path does read the
  real provider name, which makes the tick inconsistency worse, not better.
- Scan: 80 m shiny, 2 km nearby, 1000 km feed search, 10,000 entries, 15 s
  fetch; `GetMapObjectsMinRefreshSeconds` does not exist in the repo.
- Transfer: one release per submit, 10 s timeout, no batch loop, no delay
  primitive anywhere in native code.
- Root: no Shamiko, PIF, DenyList, Zygisk Next or NeoZygisk mention; the docs
  stop at Magisk/KernelSU/APatch + Zygisk API v5.

### What surprised me
- The fixed cadence and constants are in the same 30-line block as the
  `new Location(providerName)` construction. The product builds a synthetic fix
  that is internally consistent but externally implausible: it claims `fused`
  forever, 5 m accuracy forever, 10 m altitude forever, once per second.
- The transfer code has no delay at all, not even a short one. The 10 s timeout
  serializes requests but does not space them.
- Every code finding is upstream-owned. The only fork-local code change is the
  profile retarget. The fork has no location code of its own to fix, so every
  fix is a merge liability.

### What it changes
- Prior belief "Tier B product has a single gate" is dead. The current product
  is a direct-write implementation with an advisory cooldown estimate.
- Prior belief "the synthetic fix is plausible because it avoids setMock" is
  dead. Avoiding the mock flag is necessary, not sufficient.
- Prior belief "scan is 20/200/200" is dead. The product scans much wider.

### Revised plan
- Rank by account risk, attach a merge strategy and rollback note to every row,
  and block UI work until the location path is gated and capped.

## Phase 3R - Fork strategy and backlog (2026-12-05)

### What I did
- Wrote `pgrazor/research/BACKLOG.md`: 16 rows ordered by risk, then cost, with
  strategy (`private-fix-now`, `topic-branch PR`, `wait`) and rollback notes.
- Named the items that must land before any UI work: A-01 (gate, including
  A-07/A-09/A-10/A-11), A-02 (cap, including A-16), A-04 (provider), A-08
  (dialog deny path).

### What I found
- A-01 and A-02 are critical and small enough to fix locally first. A-03 is
  high risk and needs a queue behind a flag. A-05 is docs/installer only.
- A-06, A-13 and A-15 are design changes and belong on topic branches; A-06
  also needs a product decision on the 80 m shiny radius.

### What surprised me
- The cheapest high-risk fixes are one-file changes (`GameLocationDelivery`,
  `MotionEngine`), but they are upstream-owned. The expensive part is not the
  edit; it is carrying the patch without diverging from a daily-moving
  upstream.

### What it changes
- Prior plan "patch locally and keep going" is replaced by "private fix only
  where small and testable; topic branch for design; PR upstream when stable."
- UI work is explicitly blocked until the location path is safe; a UI change
  before the gate would encode the wrong behaviour twice.

### Revised plan
- Implement A-01 and A-02 first, with an enumeration test that fails when a
  position write bypasses the gate. Then A-03 and A-04. Then A-05 docs. Re-run
  the audit at the next upstream import; do not assume these findings survive a
  new frame.
