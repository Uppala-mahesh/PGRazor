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

| Package | Classes |
|---------|---------|
| `dev.pgrazor.spoof` | `SpooferState`, `LocationEngine`, `DeliveryChannel`, `SensorFusion`, `DriftModel` |
| `dev.pgrazor.spoof.antiCheat` | `AntiCheat`, `ScanCaps`, `AccuracyClass` |
| `dev.pgrazor.spoof.telemetry` | `Telemetry`, `OptIn`, `SessionSampler` |
| `dev.pgrazor.spoof.integrity` | `PlayIntegrityClient`, `VerdictCache` |
| `dev.pgrazor.spoof.storage` | `StateBackup` (Control key + SettingsBackupRules entry + native slot) |
| `dev.pgrazor.spoof.codingkit` | `CodeGenerator` (PGSharp-style codegen, Phase 7.3) |

## 4. Spoof state (single source)

```kotlin
data class SpooferState(
    val providerName: String = "hush-GPS",          // realistic name
    val latitude: Double, val longitude: Double,    // target
    val speed: Float = 0f, val bearing: Float = 0f, // m/s, 0-360
    val altitude: Float = 10f, val accuracy: Float = 5f,
    val active: Boolean = true,                      // spoof on/off
    val jitter: Int = 20,                            // ±20% per-teleport cadence jitter
)
```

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

    fun teleport(to: GeoPoint, whenCooldown: () -> Boolean) {
        if (whenCooldown()) return                   // server cooldown gate
        state = state.copy(target = to)
    }
}
```

Full pseudocode in HOT_PATH_PSEUDOCODE.md.

## 6. Anti-cheat model

- `ScanCaps` — max radius (engagement 25 m, public 20 m), max speed (≤ 9.3 km/h + 20% overshoot buffer), enable flags.
- `Cooldown` — uses `CooldownState.duration()` as floor; warns when cooldown > 30 s without reason.
- `AccuracyClass` — 5-7 m; boosted to 8 m when moving.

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
