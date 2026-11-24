package dev.pgrazor.spoof.overlay

import android.content.Context
import dev.pgrazor.spoof.SpooferState

class OverlayService(private val context: Context) {
    fun show(state: SpooferState): Unit = TODO("WindowManager overlay, TYPE_APPLICATION_OVERLAY")

    fun hide(): Unit = TODO("remove view and stop the HUD ticker")

    fun applyDim(dimmed: Boolean): Unit = TODO("alpha model without dropping the cooldown chip below 0.55")

    fun moveBubble(x: Int, y: Int): Unit = TODO("snap to edge and persist bubbleX/bubbleY")
}
