package dev.pgrazor.spoof.native

object NativeBridge {
    external fun nativeStart(configJson: String): Long
    external fun nativeStop(handle: Long)
    external fun nativeDeliver(
        handle: Long,
        latitude: Double,
        longitude: Double,
        speedKmh: Float,
        bearing: Float,
        altitudeM: Float,
        accuracyM: Float,
        providerName: String,
    ): Boolean

    external fun nativeSetHooksEnabled(handle: Long, enabled: Boolean)
}
