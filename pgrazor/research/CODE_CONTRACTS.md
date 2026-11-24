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
