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
