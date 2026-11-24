package dev.pgrazor.spoof.scan

import dev.pgrazor.spoof.GeoPoint
import dev.pgrazor.spoof.ScanFilters
import dev.pgrazor.spoof.ScanResult
import dev.pgrazor.spoof.ScanState

data class Encounter(
    val id: String,
    val speciesId: Int,
    val position: GeoPoint,
    val iv: Int,
    val shiny: Boolean,
)

interface ScanLoop {
    fun start()
    fun stop()
    fun scanOnce(nowMs: Long): List<ScanResult>
    fun setFilters(filters: ScanFilters)
    fun setRadius(radiusM: Int)
    fun onEncounter(encounter: Encounter?)
    fun snapshot(): ScanState
}
