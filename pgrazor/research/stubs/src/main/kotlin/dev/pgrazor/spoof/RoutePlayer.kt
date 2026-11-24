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
