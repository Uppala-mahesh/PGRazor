package dev.pgrazor.spoof

interface DeliveryChannel {
    fun deliver(fix: SpoofFix): Boolean
    fun isReady(): Boolean
}

class ReflectiveDeliveryChannel(private val context: Any) : DeliveryChannel {
    override fun deliver(fix: SpoofFix): Boolean =
        TODO("invoke NianticLocationManager.nativeLocationUpdate with the original provider name")

    override fun isReady(): Boolean =
        TODO("resolve manager instance, method and callback lock")
}
