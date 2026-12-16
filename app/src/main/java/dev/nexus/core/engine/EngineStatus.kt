package dev.nexus.core.engine

enum class EnginePhase {
    IDLE, INITIALIZING, READY, STARTING_GAME, RUNNING, STOPPING, FAILED
}

data class EngineStatus(
    val phase: EnginePhase = EnginePhase.IDLE,
    val message: String = "Engine initialized",
    val detail: String = "Waiting for runtime integration"
)

interface EngineListener {
    fun onStatusChanged(status: EngineStatus)
}
