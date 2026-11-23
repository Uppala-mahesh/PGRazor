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
