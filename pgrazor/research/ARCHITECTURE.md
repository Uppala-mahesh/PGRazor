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
