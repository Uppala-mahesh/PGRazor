package dev.pgrazor.spoof

interface Persistence {
    fun load(): SpooferState
    fun save(state: SpooferState)
    fun export(): String
    fun import(payload: String): Result<SpooferState>
}
