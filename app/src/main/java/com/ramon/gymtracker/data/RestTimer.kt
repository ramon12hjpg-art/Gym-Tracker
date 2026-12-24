package com.ramon.gymtracker.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Descanso en curso: termina en [endsAt] (epoch ms) y dura [totalSeconds]. */
data class RestState(val endsAt: Long, val totalSeconds: Int)

/**
 * Temporizador de descanso entre series. Vive en el AppContainer para que siga corriendo al
 * cambiar de pantalla. Solo guarda la hora de fin; la UI calcula lo que falta.
 */
class RestTimer {
    private val _state = MutableStateFlow<RestState?>(null)
    val state: StateFlow<RestState?> = _state.asStateFlow()

    fun start(seconds: Int) {
        if (seconds <= 0) return
        _state.value = RestState(System.currentTimeMillis() + seconds * 1000L, seconds)
    }

    fun adjust(deltaSeconds: Int) {
        val current = _state.value ?: return
        val newEnd = current.endsAt + deltaSeconds * 1000L
        if (newEnd <= System.currentTimeMillis()) stop() else _state.value = RestState(newEnd, (current.totalSeconds + deltaSeconds).coerceAtLeast(1))
    }

    fun stop() {
        _state.value = null
    }
}
