package com.hcmcbustracker.feature.prediction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.model.BusStop
import com.hcmcbustracker.core.model.FavoriteRoutePair
import com.hcmcbustracker.core.model.RecentPlace
import com.hcmcbustracker.core.model.Route
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SavedSection(val label: String) {
    STOPS("Trạm"),
    ROUTES("Tuyến"),
    PAIRS("Cặp tuyến"),
    PLACES("Địa điểm")
}

data class SavedUiState(
    val selectedSection: SavedSection = SavedSection.STOPS,
    val favoriteStops: List<BusStop> = emptyList(),
    val favoriteRoutes: List<Route> = emptyList(),
    val favoritePairs: List<FavoriteRoutePair> = emptyList(),
    val recentPlaces: List<RecentPlace> = emptyList(),
    val disabledStopNotificationIds: Set<Int> = emptySet()
)

@HiltViewModel
class SavedViewModel @Inject constructor(
    private val repository: BusRepository
) : ViewModel() {

    private val _selectedSection = MutableStateFlow(SavedSection.STOPS)

    val uiState: StateFlow<SavedUiState> = combine(
        _selectedSection,
        repository.getFavoriteStops(),
        repository.getFavoriteRoutes(),
        repository.getUserPreferences(),
        repository.observeRecentPlaces(limit = 20)
    ) { section, stops, routes, prefs, places ->
        SavedUiState(
            selectedSection = section,
            favoriteStops = stops,
            favoriteRoutes = routes,
            favoritePairs = prefs.favoriteRoutePairs,
            recentPlaces = places,
            disabledStopNotificationIds = prefs.disabledStopNotificationIds
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SavedUiState()
    )

    fun selectSection(section: SavedSection) {
        _selectedSection.value = section
    }

    fun removeFavoriteStop(stopId: Int) {
        viewModelScope.launch { repository.toggleFavoriteStop(stopId) }
    }

    fun removeFavoriteRoute(routeId: Int) {
        viewModelScope.launch { repository.toggleFavoriteRoute(routeId) }
    }

    fun removeFavoritePair(pair: FavoriteRoutePair) {
        viewModelScope.launch { repository.toggleFavoriteRoutePair(pair) }
    }

    fun removeRecentPlace(placeKey: String) {
        viewModelScope.launch { repository.deleteRecentPlace(placeKey) }
    }

    fun toggleStopNotification(stopId: Int, enabled: Boolean) {
        viewModelScope.launch { repository.toggleStopNotification(stopId, enabled) }
    }
}
