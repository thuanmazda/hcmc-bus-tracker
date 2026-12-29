package com.hcmcbustracker.feature.compare

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.hcmcbustracker.feature.map.render.MapLayerManager
import com.hcmcbustracker.feature.map.render.MapLibreStyleOperations
import com.hcmcbustracker.feature.map.tile.TileProvider
import com.hcmcbustracker.feature.map.util.CompareMapGeoJsonBundle
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * Hosts the MapLibre surface that draws both compared routes at once.
 *
 * Design constraints this honours:
 *  - It owns **no** styling knowledge. Layer ordering, colours and source ids all come from
 *    `feature-map`'s [MapLayerManager.applyCompareOverlay], which keeps the compare overlay in
 *    the same canonical layer order as every other map in the app (`FULL_LAYER_ORDER`).
 *  - It owns **no** geometry knowledge. [bundle] is produced by the ViewModel from
 *    `CompareMapGeoJsonConverter`, so what is drawn is exactly what the engine computed.
 *  - With nothing drawable it stays a plain basemap centred on the city rather than drawing
 *    an invented alignment.
 */
@Composable
fun CompareRoutesMap(
    bundle: CompareMapGeoJsonBundle?,
    modifier: Modifier = Modifier,
    tileProvider: TileProvider = TileProvider.FPT_STIS,
    cameraPaddingTop: Int = 96,
    cameraPaddingBottom: Int = 360
) {
    val context = LocalContext.current

    remember { MapLibre.getInstance(context) }

    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleInstance by remember { mutableStateOf<Style?>(null) }

    val mapView = remember {
        MapView(context).apply { onCreate(null) }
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

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                val initialStyleJson = tileProvider.toStyleJson()
                mapView.getMapAsync { map ->
                    mapInstance = map
                    map.setStyle(Style.Builder().fromJson(initialStyleJson)) { style ->
                        styleInstance = style
                        map.cameraPosition = CameraPosition.Builder()
                            .target(LatLng(DEFAULT_LAT, DEFAULT_LNG))
                            .zoom(DEFAULT_ZOOM)
                            .build()
                        // Apply whatever the comparison already holds so restoring this screen
                        // after a tab switch never flashes an empty basemap.
                        MapLayerManager.applyCompareOverlay(
                            MapLibreStyleOperations(style),
                            bundle
                        )
                    }
                }
                mapView
            },
            modifier = Modifier.fillMaxSize()
        )
    }

    // Re-apply on every bundle change and on every style (re)load: a style reload drops all
    // layers, while a new comparison only changes sources, so both must be covered.
    LaunchedEffect(bundle, styleInstance, mapInstance) {
        val style = styleInstance ?: return@LaunchedEffect
        MapLayerManager.applyCompareOverlay(MapLibreStyleOperations(style), bundle)
    }

    // Fit the camera to the compared geometry. Separate from style loading so a reload cannot
    // silently strand the camera at the default zoom.
    LaunchedEffect(bundle?.compareBounds, mapInstance) {
        val map = mapInstance ?: return@LaunchedEffect
        val bounds = bundle?.compareBounds ?: return@LaunchedEffect
        map.animateCamera(
            CameraUpdateFactory.newLatLngBounds(
                bounds,
                64,
                cameraPaddingTop,
                64,
                cameraPaddingBottom
            ),
            750
        )
    }
}

private const val DEFAULT_LAT = 10.77079
private const val DEFAULT_LNG = 106.700152
private const val DEFAULT_ZOOM = 13.0
