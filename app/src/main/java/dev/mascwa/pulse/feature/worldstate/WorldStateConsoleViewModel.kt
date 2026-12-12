package dev.mascwa.pulse.feature.worldstate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.mascwa.pulse.data.worldstate.WorldStateConsoleRepository
import dev.mascwa.pulse.data.worldstate.WorldStateConsoleRepository.Environment
import dev.mascwa.pulse.data.worldstate.WorldStateConsoleRepository.Load
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Backs the World State owner console: one environment's manifest at a time, read on open and on REFRESH. */
class WorldStateConsoleViewModel(private val repository: WorldStateConsoleRepository) : ViewModel() {

    data class UiState(
        // Staging first: it is the only environment the engine publishes until Phase 1 is accepted.
        val environment: Environment = Environment.STAGING,
        val loading: Boolean = false,
        val load: Load? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var reading: Job? = null

    init { refresh() }

    fun select(environment: Environment) {
        if (environment == _state.value.environment) return
        _state.value = UiState(environment = environment)
        refresh()
    }

    fun refresh() {
        reading?.cancel()
        val environment = _state.value.environment
        _state.update { it.copy(loading = true) }
        reading = viewModelScope.launch {
            val load = repository.load(environment)
            // A switch of environment while this read was in flight wins over its answer.
            _state.update { if (it.environment == environment) it.copy(loading = false, load = load) else it }
        }
    }
}
