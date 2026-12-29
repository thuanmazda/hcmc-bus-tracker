package com.hcmcbustracker.feature.map.util

import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.routing.compare.RouteComparisonResult
import com.hcmcbustracker.core.routing.compare.StopRelation
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * GeoJSON payload for the dual-route comparison overlay.
 *
 * Mirrors the contract of [JourneyMapGeoJsonBundle]: four [FeatureCollection]s plus an optional
 * camera bounds. Each collection is consumed by exactly one layer (or layer pair) in
 * `MapLayerManager.applyCompareOverlay`, so a collection that is empty simply removes its layer
 * instead of drawing nothing-but-a-legend.
 *
 * The two route collections carry no per-feature colour: side colours are layer styling, which
 * keeps the theme decision in `MapPalette` rather than duplicated onto every vertex.
 */
data class CompareMapGeoJsonBundle(
    val routeAFc: FeatureCollection,
    val routeBFc: FeatureCollection,
    val sharedCorridorFc: FeatureCollection,
    val stopsFc: FeatureCollection,
    val compareBounds: LatLngBounds?
) {
    /** True when at least one side carries drawable alignment. */
    val hasRouteGeometry: Boolean
        get() = !routeAFc.features().isNullOrEmpty() || !routeBFc.features().isNullOrEmpty()

    val hasStops: Boolean
        get() = !stopsFc.features().isNullOrEmpty()
}

/**
 * Builds the dual-route comparison overlay from a [RouteComparisonResult].
 *
 * Honesty rules preserved from the engine:
 *  - A side with fewer than two polyline points contributes **no** line feature. It is rendered as
 *    "no map geometry published", never as a degenerate or interpolated line.
 *  - The shared corridor is only drawn when the engine actually produced corridor geometry, which
 *    in turn only happens when both sides serve two or more consecutive shared stops.
 *  - Stop markers keep their [StopRelation] so the three stop layers can filter on it; a shared
 *    stop is drawn once, in the shared layer, and is never double-drawn per side.
 */
object CompareMapGeoJsonConverter {

    const val PROP_RELATION = "relation"
    const val PROP_STOP_ID = "stop_id"
    const val PROP_STOP_CODE = "code"
    const val PROP_STOP_NAME = "name"
    const val PROP_SIDE = "side"

    const val RELATION_SHARED = "shared"
    const val RELATION_UNIQUE_A = "unique_a"
    const val RELATION_UNIQUE_B = "unique_b"

    fun toGeoJsonBundle(result: RouteComparisonResult): CompareMapGeoJsonBundle {
        val boundsBuilder = LatLngBounds.Builder()
        var boundsPointCount = 0

        fun include(lat: Double, lng: Double) {
            if (RoutePathGeoJsonConverter.isValidCoordinate(lat, lng)) {
                boundsBuilder.include(LatLng(lat, lng))
                boundsPointCount++
            }
        }

        val routeAFc = lineCollection(result.sideA.polyline, "A", ::include)
        val routeBFc = lineCollection(result.sideB.polyline, "B", ::include)

        val corridorFeatures = ArrayList<Feature>(result.corridors.size)
        result.corridors.forEachIndexed { index, corridor ->
            val points = validPoints(corridor.polyline)
            if (points.size >= 2) {
                corridorFeatures += Feature.fromGeometry(LineString.fromLngLats(points)).apply {
                    addNumberProperty("corridor_index", index)
                    addNumberProperty("stop_count", corridor.stopCount)
                }
                for (p in corridor.polyline) include(p.lat, p.lng)
            }
        }

        val stopFeatures = ArrayList<Feature>(result.comparedStops.size)
        for (stop in result.comparedStops) {
            if (!RoutePathGeoJsonConverter.isValidCoordinate(stop.lat, stop.lng)) continue
            stopFeatures += Feature.fromGeometry(
                Point.fromLngLat(stop.lng, stop.lat)
            ).apply {
                addStringProperty(PROP_RELATION, stop.relation.token())
                addNumberProperty(PROP_STOP_ID, stop.stopId)
                addStringProperty(PROP_STOP_CODE, stop.code)
                addStringProperty(PROP_STOP_NAME, stop.name)
            }
            // Stops alone are enough to frame the camera when neither side has alignment.
            include(stop.lat, stop.lng)
        }

        val bounds = if (boundsPointCount >= 2) boundsBuilder.build() else null

        return CompareMapGeoJsonBundle(
            routeAFc = FeatureCollection.fromFeatures(routeAFc),
            routeBFc = FeatureCollection.fromFeatures(routeBFc),
            sharedCorridorFc = FeatureCollection.fromFeatures(corridorFeatures),
            stopsFc = FeatureCollection.fromFeatures(stopFeatures),
            compareBounds = bounds
        )
    }

    /** Empty bundle used to clear the overlay without re-running the engine. */
    fun emptyBundle(): CompareMapGeoJsonBundle = CompareMapGeoJsonBundle(
        routeAFc = FeatureCollection.fromFeatures(emptyList()),
        routeBFc = FeatureCollection.fromFeatures(emptyList()),
        sharedCorridorFc = FeatureCollection.fromFeatures(emptyList()),
        stopsFc = FeatureCollection.fromFeatures(emptyList()),
        compareBounds = null
    )

    private fun lineCollection(
        polyline: List<LatLngPoint>,
        side: String,
        include: (Double, Double) -> Unit
    ): List<Feature> {
        val points = validPoints(polyline)
        if (points.size < 2) return emptyList()
        for (p in polyline) include(p.lat, p.lng)
        return listOf(
            Feature.fromGeometry(LineString.fromLngLats(points)).apply {
                addStringProperty(PROP_SIDE, side)
            }
        )
    }

    private fun validPoints(points: List<LatLngPoint>): List<Point> {
        val out = ArrayList<Point>(points.size)
        for (p in points) {
            if (RoutePathGeoJsonConverter.isValidCoordinate(p.lat, p.lng)) {
                out.add(Point.fromLngLat(p.lng, p.lat))
            }
        }
        return out
    }

    private fun StopRelation.token(): String = when (this) {
        StopRelation.SHARED -> RELATION_SHARED
        StopRelation.UNIQUE_A -> RELATION_UNIQUE_A
        StopRelation.UNIQUE_B -> RELATION_UNIQUE_B
    }
}
