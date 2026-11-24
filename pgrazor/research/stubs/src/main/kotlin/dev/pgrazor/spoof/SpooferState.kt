package dev.pgrazor.spoof

data class GeoPoint(val latitude: Double, val longitude: Double)
enum class Mode { LIVE, SPOOF }
enum class Units { METRIC, IMPERIAL }
enum class CooldownAction { TELEPORT, WALK, SPIN, CATCH, GYM, OTHER }
enum class FeedKind { SIGHTING, CATCH, TRANSFER }
enum class FeedFilter { ALL, SIGHTING, CATCH, TRANSFER }
enum class IntegrityVerdict { UNKNOWN, PASS, FAIL, ERROR }
enum class Posture { NORMAL, DEGRADE, REFUSE }

data class CooldownEntry(
    val id: Long,
    val action: CooldownAction,
    val atMs: Long,
    val distanceM: Double,
    val durationMs: Long,
)

data class JoystickState(
    val engaged: Boolean = false,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val targetSpeedKmh: Float = 0f,
)

data class RouteState(
    val routeId: String? = null,
    val points: List<GeoPoint> = emptyList(),
    val index: Int = 0,
    val playing: Boolean = false,
    val loop: Boolean = false,
)

data class ScanFilters(
    val maxDistanceM: Int = 200,
    val minIv: Int = 0,
    val shinyOnly: Boolean = false,
    val favouritesOnly: Boolean = false,
)

data class ScanResult(
    val id: String,
    val name: String,
    val position: GeoPoint,
    val iv: Int,
    val shiny: Boolean,
    val favourite: Boolean,
    val seenAtMs: Long,
)

data class ScanState(
    val scanning: Boolean = false,
    val radiusM: Int = 200,
    val filters: ScanFilters = ScanFilters(),
    val results: List<ScanResult> = emptyList(),
    val lastScanAt: Long = 0L,
    val encounterActive: Boolean = false,
)

data class AutomationState(
    val autoCatch: Boolean = false,
    val autoSpin: Boolean = false,
    val autoTransfer: Boolean = false,
    val bagLimits: Map<Int, Int> = emptyMap(),
)

data class FeedItem(
    val id: String,
    val kind: FeedKind,
    val name: String,
    val position: GeoPoint? = null,
    val atMs: Long,
)

data class FeedState(
    val items: List<FeedItem> = emptyList(),
    val filter: FeedFilter = FeedFilter.ALL,
    val lastUpdatedAt: Long = 0L,
)

data class IntegrityState(
    val verdict: IntegrityVerdict = IntegrityVerdict.UNKNOWN,
    val posture: Posture = Posture.NORMAL,
    val degraded: Boolean = false,
    val lastCheckedAt: Long = 0L,
)

data class OverlayState(
    val alpha: Float = 0.72f,
    val dimmed: Boolean = false,
    val bubbleX: Int = 0,
    val bubbleY: Int = 0,
    val expanded: Boolean = false,
)

data class SettingsState(
    val speedCapKmh: Float = 9.3f,
    val jitterPct: Int = 20,
    val units: Units = Units.METRIC,
    val providerOverride: String? = null,
)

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
