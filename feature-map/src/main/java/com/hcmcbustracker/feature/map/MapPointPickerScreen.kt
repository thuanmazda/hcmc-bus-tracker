package com.hcmcbustracker.feature.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.designsystem.component.TransitPrimaryButton
import com.hcmcbustracker.core.designsystem.theme.BlueSecondary
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.endpointOrigin
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.borderSubtle
import com.hcmcbustracker.core.routing.geometry.PolylineStopProjector
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.session.ActiveJourneySessionHolder
import com.hcmcbustracker.core.routing.session.JourneyLocationSlot
import com.hcmcbustracker.feature.map.tile.TileProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.util.Locale
import javax.inject.Inject

data class MapPointPickerUiState(
    val lat: Double = 10.7769,
    val lng: Double = 106.7009,
    val resolvedLabel: String = "Kéo bản đồ để chọn vị trí",
    val nearestStopDistanceMeters: Double? = null
)

@HiltViewModel
class MapPointPickerViewModel @Inject constructor(
    private val busRepository: BusRepository,
    private val activeJourneySessionHolder: ActiveJourneySessionHolder
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapPointPickerUiState())
    val uiState: StateFlow<MapPointPickerUiState> = _uiState.asStateFlow()

    private var lookupJob: Job? = null

    fun onCameraMoved(lat: Double, lng: Double) {
        if (!lat.isFinite() || !lng.isFinite()) return
        val coordLabel = String.format(Locale.US, "Vị trí (%.4f, %.4f)", lat, lng)
        _uiState.update {
            it.copy(
                lat = lat,
                lng = lng,
                resolvedLabel = coordLabel,
                nearestStopDistanceMeters = null
            )
        }

        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            val delta = 0.004
            val nearby = try {
                busRepository.getStopsInBounds(lat - delta, lat + delta, lng - delta, lng + delta)
                    .firstOrNull()
                    .orEmpty()
            } catch (_: Exception) {
                emptyList()
            }

            val nearest = nearby.minByOrNull { stop ->
                PolylineStopProjector.haversineMeters(lat, lng, stop.lat, stop.lng)
            }
            val dist = nearest?.let { PolylineStopProjector.haversineMeters(lat, lng, it.lat, it.lng) }

            if (nearest != null && dist != null && dist <= 400.0) {
                _uiState.update {
                    it.copy(
                        resolvedLabel = "Gần trạm ${nearest.name}",
                        nearestStopDistanceMeters = dist
                    )
                }
            }
        }
    }

    fun confirmSelection(slot: JourneyLocationSlot) {
        val current = _uiState.value
        activeJourneySessionHolder.deliverPickedMapPoint(
            slot = slot,
            point = JourneyLocation.MapPoint(
                lat = current.lat,
                lng = current.lng,
                label = current.resolvedLabel
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapPointPickerScreen(
    slot: JourneyLocationSlot,
    viewModel: MapPointPickerViewModel,
    onBackClick: () -> Unit,
    onPointConfirmed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    remember { MapLibre.getInstance(context) }

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
            getMapAsync { map ->
                val defaultStyle = TileProvider.CARTO_VOYAGER.toStyleJson()
                map.setStyle(Style.Builder().fromJson(defaultStyle)) {
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(state.lat, state.lng))
                        .zoom(14.5)
                        .build()

                    viewModel.onCameraMoved(state.lat, state.lng)

                    map.addOnCameraIdleListener {
                        val center = map.cameraPosition.target ?: return@addOnCameraIdleListener
                        viewModel.onCameraMoved(center.latitude, center.longitude)
                    }
                }
            }
        }
    }

    DisposableEffect(mapView) {
        mapView.onStart()
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    val pinColor = if (slot == JourneyLocationSlot.ORIGIN) MaterialTheme.colorScheme.endpointOrigin else BlueSecondary

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại"
                        )
                    }
                },
                title = {
                    Text(
                        text = if (slot == JourneyLocationSlot.ORIGIN) {
                            "Chọn điểm đi trên bản đồ"
                        } else {
                            "Chọn điểm đến trên bản đồ"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = modifier
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize()
            )

            // Center Pin Crosshair
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = pinColor.copy(alpha = 0.2f),
                    modifier = Modifier.size(44.dp)
                ) {}
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(pinColor)
                )
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = "Vị trí tâm bản đồ",
                    tint = pinColor,
                    modifier = Modifier
                        .size(36.dp)
                        .padding(bottom = 12.dp)
                )
            }

            // Bottom Selection Card
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(TransitDimens.SpacingBase),
                shape = CardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(TransitDimens.CardBorderWidth, MaterialTheme.colorScheme.borderSubtle),
                elevation = CardDefaults.cardElevation(defaultElevation = TransitDimens.ElevationFloating)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(TransitDimens.SpacingBase),
                    verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = null,
                            tint = pinColor
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.resolvedLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(Locale.US, "%.5f, %.5f", state.lat, state.lng),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    TransitPrimaryButton(
                        text = "Xác nhận vị trí này",
                        icon = Icons.Default.Check,
                        onClick = {
                            viewModel.confirmSelection(slot)
                            onPointConfirmed()
                        },
                        containerColor = pinColor,
                        contentColor = Color.White,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
