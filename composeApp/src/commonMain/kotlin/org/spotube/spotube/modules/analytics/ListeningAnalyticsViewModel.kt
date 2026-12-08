
package org.spotube.spotube.modules.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.spotube.spotube.core.analytics.ListeningAnalyticsCalculator
import org.spotube.spotube.core.analytics.ListeningAnalyticsSummary
import org.spotube.spotube.core.analytics.ListeningHistoryRepository
import org.spotube.spotube.modules.plugin.PluginManager
import org.spotube.spotube.modules.plugin.PluginManagerStates

data class ListeningAnalyticsUiState(
    val isLoading: Boolean = true,
    val summary: ListeningAnalyticsSummary? = null,
    val error: String? = null
)

class ListeningAnalyticsViewModel(
    private val repository: ListeningHistoryRepository,
    private val pluginManager: PluginManager
) : ViewModel() {

    private val logger = Logger.withTag("ListeningAnalyticsViewModel")

    private val _uiState = MutableStateFlow(ListeningAnalyticsUiState())
    val uiState: StateFlow<ListeningAnalyticsUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                error = null
            )

            try {
                // Load saved listening sessions.
                val sessions = repository.getSessions()

                // Wait until the installed plugin list is available.
                val pluginState = pluginManager.state
                    .filterIsInstance<PluginManagerStates.Data>()
                    .first()

                // Build a lookup from plugin ID to readable plugin name.
                val pluginNames = pluginState.plugins.associate {
                    it.id to it.name
                }

                // Resolve provider IDs for dashboard display only.
                // The original saved sessions remain unchanged.
                val displaySessions = sessions.map { session ->
                    session.copy(
                        provider = pluginNames[session.provider]
                            ?: if (session.provider == "unknown") {
                                "Unknown provider"
                            } else {
                                session.provider
                            }
                    )
                }

                val summary = ListeningAnalyticsCalculator.calculate(
                    displaySessions
                )

                _uiState.value = ListeningAnalyticsUiState(
                    isLoading = false,
                    summary = summary
                )

                logger.i {
                    "Loaded analytics: ${summary.totalSessions} sessions, " +
                        "${summary.totalListeningTimeMs} ms listened"
                }

            } catch (exception: Exception) {
                logger.e(exception) {
                    "Failed to load listening analytics"
                }

                _uiState.value = ListeningAnalyticsUiState(
                    isLoading = false,
                    error = exception.message
                        ?: "Unable to load listening analytics"
                )
            }
        }
    }
}
