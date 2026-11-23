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
