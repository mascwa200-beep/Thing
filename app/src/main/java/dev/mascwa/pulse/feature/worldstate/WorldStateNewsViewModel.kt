package dev.mascwa.pulse.feature.worldstate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.mascwa.pulse.data.worldstate.StoriesFeed
import dev.mascwa.pulse.data.worldstate.WorldStateRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Backs World State inside the News tab: its own tab, and the band at the top of Breaking.
 *
 * Scoped to the News destination, so the feed is read once when News opens and kept across its tabs.
 */
class WorldStateNewsViewModel(private val repository: WorldStateRepository) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val feed: WorldStateRepository.Feed? = null,
        /** Clusters opened to show every article, by id. */
        val expanded: Set<String> = emptySet(),
        /** Whether the clusters only one outlet reported are listed too. */
        val showSingles: Boolean = false,
        /** The written story opened in place, by id; one at a time. */
        val opened: String? = null,
        /** The stories in full, read the first time one is opened. */
        val stories: StoriesFeed? = null,
        val storiesNote: String? = null,
        val storiesLoading: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var reading: Job? = null

    init { refresh() }

    fun refresh() {
        reading?.cancel()
        _state.update { it.copy(loading = true) }
        reading = viewModelScope.launch {
            val feed = repository.news()
            _state.update { it.copy(loading = false, feed = feed) }
        }
    }

    fun toggle(id: String) = _state.update { s -> s.copy(expanded = if (id in s.expanded) s.expanded - id else s.expanded + id) }

    /** Opened from the band on Breaking: that cluster shows all its articles when its tab appears. */
    fun expand(id: String) = _state.update { it.copy(expanded = it.expanded + id) }

    fun toggleSingles() = _state.update { it.copy(showSingles = !it.showSingles) }

    /**
     * Opens a written story in place, or closes it when it is already open. Its full text comes from
     * `v1.stories.json`, which is read the first time and again only when a newer run has published.
     */
    fun open(id: String) {
        if (_state.value.opened == id) {
            _state.update { it.copy(opened = null) }
            return
        }
        _state.update { it.copy(opened = id) }
        val feed = _state.value.feed ?: return
        val have = _state.value.stories
        val run = WorldStateRepository.manifestOf(feed.manifest)?.generatedAt
        if (have != null && have.generatedAt != null && have.generatedAt == run) return
        _state.update { it.copy(storiesLoading = true) }
        viewModelScope.launch {
            val (stories, note) = repository.stories(feed)
            _state.update { it.copy(storiesLoading = false, stories = stories ?: it.stories, storiesNote = note) }
        }
    }
}
