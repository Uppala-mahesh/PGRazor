package dev.pgrazor.spoof

import kotlinx.coroutines.flow.StateFlow

data class SpoofFix(
    val position: GeoPoint,
    val speedKmh: Float,
    val bearing: Float,
    val altitudeM: Float,
    val accuracyM: Float,
    val providerName: String,
    val timeMs: Long,
    val elapsedRealtimeNanos: Long,
)

data class RealFix(
    val position: GeoPoint,
    val speedKmh: Float,
    val bearing: Float,
    val accuracyM: Float,
    val providerName: String,
)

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
