package com.hcmcbustracker.feature.map

import android.graphics.Bitmap
import android.util.DisplayMetrics
import com.hcmcbustracker.core.model.LatLngPoint
import com.hcmcbustracker.core.model.RouteVehicleTelemetry
import com.hcmcbustracker.core.routing.model.EtaConfidence
import com.hcmcbustracker.core.routing.model.GeoPoint
import com.hcmcbustracker.core.routing.model.IntermediateStopEstimate
import com.hcmcbustracker.core.routing.model.JourneyItinerary
import com.hcmcbustracker.core.routing.model.JourneyLeg
import com.hcmcbustracker.core.routing.model.JourneyLocation
import com.hcmcbustracker.core.routing.session.ActiveJourneySession
import com.hcmcbustracker.feature.map.engine.InterpolatedVehiclePosition
import com.hcmcbustracker.feature.map.render.LayerAnchor
import com.hcmcbustracker.feature.map.render.MapLayerManager
import com.hcmcbustracker.feature.map.render.StyleLayerOperations
import com.hcmcbustracker.feature.map.render.VehicleMarkerBitmapFactory
import com.hcmcbustracker.feature.map.render.VehicleRenderDiffer
import com.hcmcbustracker.feature.map.util.JourneyMapGeoJsonConverter
import com.hcmcbustracker.feature.map.util.RoutePathGeoJsonConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.style.layers.Layer
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JourneyMapOverlayTest {

    private class RecordingOps : StyleLayerOperations {
        val layerIds = mutableListOf<String>()
        val sourceIds = mutableSetOf<String>()
        val imageIds = mutableSetOf<String>()

        override fun hasLayer(layerId: String): Boolean = layerId in layerIds
        override fun hasSource(sourceId: String): Boolean = sourceId in sourceIds
        override fun addGeoJsonSource(sourceId: String, featureCollection: FeatureCollection, clusterMaxZoom: Int?, clusterRadius: Int?) {
            sourceIds.add(sourceId)
        }
        override fun addGeoJsonFeatureSource(sourceId: String, feature: Feature) {
            sourceIds.add(sourceId)
        }
        override fun updateSourceGeoJson(sourceId: String, featureCollection: FeatureCollection) = Unit
        override fun updateSourceFeature(sourceId: String, feature: Feature) = Unit
        override fun addAnchoredLayer(layerId: String, anchor: LayerAnchor, createLayer: () -> Layer) {
            if (layerId in layerIds) return
            when (anchor) {
                is LayerAnchor.Below -> {
                    val idx = layerIds.indexOf(anchor.anchorLayerId)
                    if (idx >= 0) layerIds.add(idx, layerId) else layerIds.add(0, layerId)
                }
                is LayerAnchor.Above -> {
                    val idx = layerIds.indexOf(anchor.anchorLayerId)
                    if (idx >= 0) layerIds.add(idx + 1, layerId) else layerIds.add(layerId)
                }
                LayerAnchor.Top -> layerIds.add(layerId)
            }
        }
        override fun removeLayer(layerId: String) {
            layerIds.remove(layerId)
        }
        override fun removeSource(sourceId: String) {
            sourceIds.remove(sourceId)
        }
        override fun hasImage(imageId: String): Boolean = imageId in imageIds
        override fun addImages(images: HashMap<String, Bitmap>) {
            imageIds.addAll(images.keys)
        }
    }

    private fun sampleSession(): ActiveJourneySession {
        val walk1 = JourneyLeg.WalkLeg(
            fromName = "Bến Thành",
            toName = "Trạm Lê Lai",
            fromPoint = GeoPoint(10.770, 106.697),
            toPoint = GeoPoint(10.769, 106.695),
            straightDistanceMeters = 180.0,
            distanceMeters = 230.0,
            durationSeconds = 184,
            startTimeMillis = 1000L,
            endTimeMillis = 185_000L,
            isTransferWalk = false
        )
        val bus1 = JourneyLeg.BusLeg(
            routeId = 1,
            routeNo = "01",
            routeName = "Bến Thành - Chợ Lớn",
            routeColorHex = "#00A86B",
            varId = 101,
            variantShortName = "Đi",
            boardingStopId = 10,
            boardingStopName = "Trạm Lê Lai",
            boardingStopCode = "Q1_1",
            alightingStopId = 20,
            alightingStopName = "Ngã tư An Dương Vương",
            alightingStopCode = "Q5_1",
            boardingSequenceIndex = 0,
            alightingSequenceIndex = 1,
            stopCount = 2,
            intermediateStops = listOf(
                IntermediateStopEstimate(10, "Trạm Lê Lai", "Q1_1", 0, 10.769, 106.695, 0.0, 200_000L, 0),
                IntermediateStopEstimate(20, "Ngã tư ADV", "Q5_1", 1, 10.758, 106.670, 3000.0, 800_000L, 600)
            ),
            rideDistanceMeters = 3000.0,
            rideDurationSeconds = 600,
            departureTimeMillis = 200_000L,
            arrivalTimeMillis = 800_000L,
            polylinePoints = listOf(GeoPoint(10.769, 106.695), GeoPoint(10.763, 106.682), GeoPoint(10.758, 106.670)),
            confidence = EtaConfidence.LIVE_VEHICLE
        )
        val busAlt = bus1.copy(
            routeId = 56,
            routeNo = "56",
            routeColorHex = "#2563EB",
            polylinePoints = listOf(GeoPoint(10.771, 106.696), GeoPoint(10.760, 106.672))
        )

        val selected = JourneyItinerary(
            id = "sel_1",
            legs = listOf(walk1, bus1),
            busRouteNos = listOf("01"),
            transferCount = 0,
            transferStopNames = emptyList(),
            totalWalkDistanceMeters = 230.0,
            accessWalkSeconds = 184,
            initialWaitSeconds = 15,
            totalBusRideSeconds = 600,
            totalTransferWalkSeconds = 0,
            totalTransferWaitSeconds = 0,
            egressWalkSeconds = 0,
            totalDurationSeconds = 799,
            departureTimeMillis = 1000L,
            arrivalTimeMillis = 800_000L,
            overallConfidence = EtaConfidence.LIVE_VEHICLE,
            routePatternSignature = "1"
        )
        val alt = selected.copy(
            id = "alt_56",
            legs = listOf(busAlt),
            busRouteNos = listOf("56"),
            routePatternSignature = "56"
        )

        return ActiveJourneySession(
            origin = JourneyLocation.MapPoint(10.770, 106.697, "Điểm đi A"),
            destination = JourneyLocation.MapPoint(10.758, 106.670, "Điểm đến B"),
            selectedItinerary = selected,
            alternatives = listOf(selected, alt),
            highlightedLegIndex = 1
        )
    }

    @Test
    fun `JourneyMapGeoJsonConverter emits alt walk bus and markers features with valid bounds`() {
        val session = sampleSession()
        val bundle = JourneyMapGeoJsonConverter.toGeoJsonBundle(session)

        assertEquals(1, bundle.altRoutesFc.features()?.size)
        assertEquals(1, bundle.walkFc.features()?.size)
        assertEquals(1, bundle.busFc.features()?.size)
        assertEquals("#00A86B", bundle.busFc.features()!![0].getStringProperty("color"))
        assertTrue(bundle.busFc.features()!![0].getBooleanProperty("is_active"))
        // Origin + destination + board + alight = 4 markers
        assertEquals(4, bundle.markersFc.features()?.size)
        assertNotNull(bundle.journeyBounds)
        assertNotNull(JourneyMapGeoJsonConverter.calculateLegBounds(session.selectedItinerary.legs[1]))
        assertNull(JourneyMapGeoJsonConverter.findFirstTransferLatLng(session.selectedItinerary))
    }

    @Test
    fun `MapLayerManager places Journey layers cleanly below vehicle markers and removes them on clear`() {
        val ops = RecordingOps()
        val factory = VehicleMarkerBitmapFactory(DisplayMetrics.DENSITY_XHIGH)
        val bundle = JourneyMapGeoJsonConverter.toGeoJsonBundle(sampleSession())

        val vehicles = listOf(
            RouteActiveVehicleUiModel(
                telemetry = RouteVehicleTelemetry(
                    routeId = 1, varId = 101, plateNumber = "51B12345", formattedPlate = "51B-123.45",
                    checkpointStopId = 10, checkpointStopName = "S", rawDistanceMeters = 100.0,
                    speedKmH = 20.0, etaSeconds = 30, gpsTimestampIso = "2026-11-26T12:00:00Z",
                    gpsTimestampMillis = 1000L, requestStartedAtMillis = 1000L, responseReceivedAtMillis = 1000L,
                    predictionReceivedAtMillis = 1000L, statusCode = 0
                ),
                position = InterpolatedVehiclePosition(10.769, 106.695, 90f, "51B12345", 20.0)
            )
        )
        val snaps = VehicleRenderDiffer.buildSnapshots(vehicles, null)
        val vehiclesFc = RoutePathGeoJsonConverter.toRouteVehiclesFeatureCollection(vehicles, null)

        // Add vehicles FIRST, then overlay AFTER -> MapLayerManager must insert journey layers below vehicles
        MapLayerManager.applyVehicles(ops, vehiclesFc, snaps.values, factory)
        MapLayerManager.applyJourneyOverlay(ops, bundle)

        assertTrue(MapLayerManager.isFullCanonicalOrderPreserved(ops.layerIds))
        assertTrue(ops.layerIds.indexOf(MapLayerManager.JOURNEY_BUS_LAYER_ID) < ops.layerIds.indexOf(MapLayerManager.VEHICLE_NORMAL_LAYER_ID))
        assertTrue(ops.layerIds.indexOf(MapLayerManager.JOURNEY_MARKERS_LAYER_ID) < ops.layerIds.indexOf(MapLayerManager.VEHICLE_NORMAL_LAYER_ID))

        MapLayerManager.applyJourneyOverlay(ops, null)
        assertFalse(ops.hasLayer(MapLayerManager.JOURNEY_BUS_LAYER_ID))
        assertFalse(ops.hasLayer(MapLayerManager.JOURNEY_WALK_LAYER_ID))
        assertFalse(ops.hasLayer(MapLayerManager.JOURNEY_MARKERS_LAYER_ID))
        assertTrue(ops.hasLayer(MapLayerManager.VEHICLE_NORMAL_LAYER_ID))
    }
}
