package dev.pgrazor.spoof

data class Vector2(val x: Float, val y: Float)
data class JoystickTouch(val dx: Float, val dy: Float, val down: Boolean)

interface JoystickController {
    fun onTouch(touch: JoystickTouch)
    fun release()
    fun currentVector(): Vector2
    fun setSpeedCap(kmh: Float)
}
