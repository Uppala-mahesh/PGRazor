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
