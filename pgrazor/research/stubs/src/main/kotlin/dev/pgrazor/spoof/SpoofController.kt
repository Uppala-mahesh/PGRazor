package dev.pgrazor.spoof

import dev.pgrazor.spoof.automation.CatchAutomation
import dev.pgrazor.spoof.integrity.IntegrityGuard
import dev.pgrazor.spoof.scan.ScanLoop

class SpoofController(
    private val engine: LocationEngine,
    private val gate: CooldownGate,
    private val joystick: JoystickController,
    private val routes: RoutePlayer,
    private val scans: ScanLoop,
    private val catches: CatchAutomation,
    private val integrity: IntegrityGuard,
    private val persistence: Persistence,
) {
    fun requestTeleport(target: GeoPoint, nowMs: Long): GateResult = TODO("gate, then engine.moveTo")

    fun tick(nowMs: Long): Unit = TODO("engine, routes, scans, overlay dim")

    fun toggleCatch(enabled: Boolean): Unit = TODO("refuse when integrity posture is REFUSE")
}
