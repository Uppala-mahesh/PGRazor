package dev.pgrazor.spoof.native

data class AppSpecializeArgs(
    val uid: Int,
    val processName: String,
    val isSystemServer: Boolean,
)

interface ZygiskModule {
    fun onLoad(): Boolean
    fun preAppSpecialize(args: AppSpecializeArgs)
    fun postAppSpecialize(args: AppSpecializeArgs)
    fun onUnload()
}
