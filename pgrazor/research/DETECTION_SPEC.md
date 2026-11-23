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
