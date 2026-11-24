package dev.pgrazor.spoof.automation

import dev.pgrazor.spoof.AutomationState

sealed interface CatchDecision {
    data class Throw(val ball: Int, val berry: Int?, val curve: Boolean) : CatchDecision
    data object Skip : CatchDecision
    data class Transfer(val speciesId: Int, val keep: Int) : CatchDecision
}

interface CatchAutomation {
    fun onEncounter(encounterId: String, speciesId: Int, iv: Int, shiny: Boolean): CatchDecision
    fun execute(decision: CatchDecision): Boolean
    fun setAutoCatch(enabled: Boolean)
    fun setAutoSpin(enabled: Boolean)
    fun setAutoTransfer(enabled: Boolean, bagLimits: Map<Int, Int>)
    fun snapshot(): AutomationState
}
