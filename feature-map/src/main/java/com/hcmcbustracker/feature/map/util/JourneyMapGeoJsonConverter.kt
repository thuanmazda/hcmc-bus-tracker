package com.hcmcbustracker.feature.map.util

import com.hcmcbustracker.core.routing.model.GeoPoint
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLeg
import com.hcmcbustracker.core.routing.session.ActiveJourneySession
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

data class JourneyMapGeoJsonBundle(
    val altRoutesFc: FeatureCollection,
    val walkFc: FeatureCollection,
    val busFc: FeatureCollection,
    val markersFc: FeatureCollection,
    val journeyBounds: LatLngBounds?
)

/**
 * Converts an active A-to-B journey session into GeoJSON collections for MapLibre visualization
 * (dashed walking transfers, solid route-colored bus legs, alternative outlines, and A/B/transfer hubs).
 */
object JourneyMapGeoJsonConverter {

    fun toGeoJsonBundle(session: ActiveJourneySession): JourneyMapGeoJsonBundle {
        val selected = session.selectedItinerary
        val boundsBuilder = LatLngBounds.Builder()
        var boundsPointCount = 0

        fun includePoint(lat: Double, lng: Double) {
            if (RoutePathGeoJsonConverter.isValidCoordinate(lat, lng)) {
                boundsBuilder.include(LatLng(lat, lng))
                boundsPointCount++
            }
        }

        // 1. Alternative itineraries muted outlines
        val altFeatures = ArrayList<Feature>()
        for (alt in session.alternatives) {
            if (alt.id == selected.id) continue
            for (leg in alt.busLegs) {
                val pts = validGeoPoints(leg.polylinePoints)
                if (pts.size >= 2) {
                    val f = Feature.fromGeometry(LineString.fromLngLats(pts))
                    f.addStringProperty("itinerary_id", alt.id)
                    f.addStringProperty("route_no", leg.routeNo)
                    altFeatures.add(f)
                }
            }
        }

        // 2. Selected itinerary walking & bus legs + markers
        val walkFeatures = ArrayList<Feature>()
        val busFeatures = ArrayList<Feature>()
        val markerFeatures = ArrayList<Feature>()

        val originPt = session.origin.coordinates
        includePoint(originPt.lat, originPt.lng)
        if (RoutePathGeoJsonConverter.isValidCoordinate(originPt.lat, originPt.lng)) {
            markerFeatures.add(
                Feature.fromGeometry(Point.fromLngLat(originPt.lng, originPt.lat)).apply {
                    addStringProperty("kind", "origin")
                    addStringProperty("label", session.origin.displayName)
                }
            )
        }

        val destPt = session.destination.coordinates
        includePoint(destPt.lat, destPt.lng)
        if (RoutePathGeoJsonConverter.isValidCoordinate(destPt.lat, destPt.lng)) {
            markerFeatures.add(
                Feature.fromGeometry(Point.fromLngLat(destPt.lng, destPt.lat)).apply {
                    addStringProperty("kind", "destination")
                    addStringProperty("label", session.destination.displayName)
                }
            )
        }

        val busLegs = selected.busLegs
        var seenFirstBoard = false

        selected.legs.forEachIndexed { index, leg ->
            val isHighlighted = index == session.highlightedLegIndex
            when (leg) {
                is JourneyLeg.WalkLeg -> {
                    val p1 = leg.fromPoint
                    val p2 = leg.toPoint
                    if (RoutePathGeoJsonConverter.isValidCoordinate(p1.lat, p1.lng) &&
                        RoutePathGeoJsonConverter.isValidCoordinate(p2.lat, p2.lng)
                    ) {
                        includePoint(p1.lat, p1.lng)
                        includePoint(p2.lat, p2.lng)
                        val f = Feature.fromGeometry(
                            LineString.fromLngLats(
                                listOf(
                                    Point.fromLngLat(p1.lng, p1.lat),
                                    Point.fromLngLat(p2.lng, p2.lat)
                                )
                            )
                        )
                        f.addBooleanProperty("is_transfer", leg.isTransferWalk)
                        f.addBooleanProperty("is_active", isHighlighted)
                        walkFeatures.add(f)
                    }
                }

                is JourneyLeg.BusLeg -> {
                    val pts = validGeoPoints(leg.polylinePoints)
                    if (pts.size >= 2) {
                        for (pt in leg.polylinePoints) {
                            includePoint(pt.lat, pt.lng)
                        }
                        val colorHex = normalizeHexColor(leg.routeColorHex, isHighlighted)
                        val f = Feature.fromGeometry(LineString.fromLngLats(pts))
                        f.addStringProperty("route_no", leg.routeNo)
                        f.addStringProperty("color", colorHex)
                        f.addBooleanProperty("is_active", isHighlighted)
                        f.addNumberProperty("leg_index", index)
                        busFeatures.add(f)
                    }

                    val firstPoly = leg.polylinePoints.firstOrNull { RoutePathGeoJsonConverter.isValidCoordinate(it.lat, it.lng) }
                    val lastPoly = leg.polylinePoints.lastOrNull { RoutePathGeoJsonConverter.isValidCoordinate(it.lat, it.lng) }

                    val boardPt = leg.intermediateStops.firstOrNull()?.let { GeoPoint(it.lat, it.lng) } ?: firstPoly
                    if (boardPt != null && RoutePathGeoJsonConverter.isValidCoordinate(boardPt.lat, boardPt.lng)) {
                        val kind = if (seenFirstBoard) "transfer" else "board"
                        markerFeatures.add(
                            Feature.fromGeometry(Point.fromLngLat(boardPt.lng, boardPt.lat)).apply {
                                addStringProperty("kind", kind)
                                addStringProperty("label", leg.boardingStopName)
                                addStringProperty("route_no", leg.routeNo)
                            }
                        )
                        seenFirstBoard = true
                    }

                    val alightPt = leg.intermediateStops.lastOrNull()?.let { GeoPoint(it.lat, it.lng) } ?: lastPoly
                    if (alightPt != null && RoutePathGeoJsonConverter.isValidCoordinate(alightPt.lat, alightPt.lng)) {
                        val isLastBus = leg === busLegs.lastOrNull()
                        val kind = if (isLastBus) "alight" else "transfer"
                        markerFeatures.add(
                            Feature.fromGeometry(Point.fromLngLat(alightPt.lng, alightPt.lat)).apply {
                                addStringProperty("kind", kind)
                                addStringProperty("label", leg.alightingStopName)
                                addStringProperty("route_no", leg.routeNo)
                            }
                        )
                    }
                }

                is JourneyLeg.WaitLeg -> Unit
            }
        }

        val bounds = if (boundsPointCount >= 2) boundsBuilder.build() else null
        return JourneyMapGeoJsonBundle(
            altRoutesFc = FeatureCollection.fromFeatures(altFeatures),
            walkFc = FeatureCollection.fromFeatures(walkFeatures),
            busFc = FeatureCollection.fromFeatures(busFeatures),
            markersFc = FeatureCollection.fromFeatures(markerFeatures),
            journeyBounds = bounds
        )
    }

    fun findFirstTransferLatLng(itinerary: JourneyItinerary): LatLng? {
        val firstBus = itinerary.busLegs.firstOrNull() ?: return null
        if (itinerary.busLegs.size < 2) return null
        val pt = firstBus.intermediateStops.lastOrNull()?.let { GeoPoint(it.lat, it.lng) }
            ?: firstBus.polylinePoints.lastOrNull()
            ?: return null
        return if (RoutePathGeoJsonConverter.isValidCoordinate(pt.lat, pt.lng)) {
            LatLng(pt.lat, pt.lng)
        } else {
            null
        }
    }

    fun calculateLegBounds(leg: JourneyLeg): LatLngBounds? {
        val builder = LatLngBounds.Builder()
        var count = 0
        fun addIfValid(lat: Double, lng: Double) {
            if (RoutePathGeoJsonConverter.isValidCoordinate(lat, lng)) {
                builder.include(LatLng(lat, lng))
                count++
            }
        }
        when (leg) {
            is JourneyLeg.WalkLeg -> {
                addIfValid(leg.fromPoint.lat, leg.fromPoint.lng)
                addIfValid(leg.toPoint.lat, leg.toPoint.lng)
            }
            is JourneyLeg.BusLeg -> {
                leg.polylinePoints.forEach { addIfValid(it.lat, it.lng) }
            }
            is JourneyLeg.WaitLeg -> Unit
        }
        return if (count >= 2) builder.build() else null
    }

    private fun validGeoPoints(points: List<GeoPoint>): List<Point> {
        val list = ArrayList<Point>(points.size)
        for (pt in points) {
            if (RoutePathGeoJsonConverter.isValidCoordinate(pt.lat, pt.lng)) {
                list.add(Point.fromLngLat(pt.lng, pt.lat))
            }
        }
        return list
    }

    private fun normalizeHexColor(rawHex: String?, isActive: Boolean): String {
        val fallback = if (isActive) "#00A86B" else "#2563EB"
        if (rawHex.isNullOrBlank()) return fallback
        val clean = if (rawHex.startsWith("#")) rawHex else "#$rawHex"
        return if (clean.length == 7 || clean.length == 9) clean else fallback
    }
}
