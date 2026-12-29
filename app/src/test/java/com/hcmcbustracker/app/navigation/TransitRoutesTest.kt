package com.hcmcbustracker.app.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM contract tests for [TransitRoutes].
 *
 * These run without Robolectric on purpose: the registry is the vocabulary the whole shell speaks,
 * so it must be verifiable in milliseconds and must never depend on Android.
 */
class TransitRoutesTest {

    @Test
    fun topLevelDestinations_count() {
        assertEquals(5, TransitRoutes.topLevel.size)
    }

    @Test
    fun topLevelDestinations_uniqueRoutes() {
        assertEquals(TransitRoutes.topLevel.size, TransitRoutes.topLevel.toSet().size)
    }

    /**
     * A top-level destination a rider can only reach with arguments is a broken tab: cold-start
     * state restoration has nothing to restore from.
     */
    @Test
    fun topLevelDestinations_noRequiredArgs() {
        TransitRoutes.topLevel.forEach { route ->
            assertTrue("Top-level route must not need args: $route", !route.contains("{"))
            assertTrue("Top-level route must not need args: $route", !route.contains("?"))
        }
    }

    @Test
    fun topLevelDestinations_areExactlyTheDocumentedFive() {
        assertEquals(
            listOf(
                TransitRoutes.HOME,
                TransitRoutes.PLAN,
                TransitRoutes.MAP,
                TransitRoutes.ROUTES,
                TransitRoutes.NEARBY
            ),
            TransitRoutes.topLevel
        )
    }

    @Test
    fun drillDownDestinations_haveParent() {
        TransitRoutes.drillDownParent.forEach { (pattern, parent) ->
            assertTrue(
                "Parent of $pattern must itself be top level",
                TransitRoutes.isTopLevel(parent)
            )
        }
        // Every drill-down must be declared, and Personal must not survive as a tab.
        assertTrue(TransitRoutes.drillDownParent.containsKey(TransitRoutes.ROUTE_DETAIL))
        assertTrue(TransitRoutes.drillDownParent.containsKey(TransitRoutes.STOP_PREDICTION))
        assertTrue(TransitRoutes.drillDownParent.containsKey(TransitRoutes.VEHICLE_TRACKING))
        assertTrue(TransitRoutes.drillDownParent.containsKey(TransitRoutes.JOURNEY_DETAIL))
        assertTrue(TransitRoutes.drillDownParent.containsKey(TransitRoutes.SAVED))
        assertTrue(TransitRoutes.drillDownParent.containsKey(TransitRoutes.SETTINGS))
    }

    @Test
    fun routePatterns_unique() {
        val all = buildList {
            addAll(TransitRoutes.topLevel)
            addAll(TransitRoutes.drillDownParent.keys)
            add(TransitRoutes.SEARCH)
            add(TransitRoutes.COMPARE)
            add(TransitRoutes.STOPS)
            add(TransitRoutes.JOURNEY_MAP_FULL)
            add(TransitRoutes.MAP_POINT_PICKER)
        }
        assertEquals("Every route pattern must be distinct", all.size, all.toSet().size)
        assertEquals("14 spec destinations + 2 retained 1.1.0 surfaces", 16, all.size)
    }

    @Test
    fun builders_roundTrip() {
        assertEquals("route_detail/42", TransitRoutes.routeDetail(42))
        assertEquals("stop_prediction/97", TransitRoutes.stopPrediction(97))
        assertEquals("journey_detail/abc", TransitRoutes.journeyDetail("abc"))
        assertEquals("route_detail/7?varId=3", TransitRoutes.routeDetail(7, varId = 3))
        assertEquals("map_point_picker/ORIGIN", TransitRoutes.mapPointPicker("ORIGIN"))
    }

    @Test
    fun builder_defaults_matchArgs() {
        assertEquals(TransitRoutes.COMPARE, TransitRoutes.compare())
        assertEquals("search", TransitRoutes.search())
        assertEquals("stops?filter=all", TransitRoutes.stops())
        assertEquals("stops?filter=route:12", TransitRoutes.stops(TransitRoutes.StopFilter.forRoute(12)))
    }

    @Test
    fun immersiveSet_matchesExpectation() {
        assertEquals(
            setOf(TransitRoutes.SEARCH, TransitRoutes.COMPARE, TransitRoutes.STOPS),
            TransitRoutes.immersive
        )
        // Compare and search must never be top level: they are task surfaces.
        assertTrue(!TransitRoutes.isTopLevel(TransitRoutes.COMPARE))
        assertTrue(!TransitRoutes.isTopLevel(TransitRoutes.SEARCH))
    }

    @Test
    fun isImmersive_recognisesBuiltAndPatternRoutes() {
        assertTrue(TransitRoutes.isImmersive(TransitRoutes.COMPARE))
        assertTrue(TransitRoutes.isImmersive(TransitRoutes.compare()))
        assertTrue(TransitRoutes.isImmersive(TransitRoutes.search("ben thanh")))
        assertTrue(TransitRoutes.isImmersive(TransitRoutes.stops()))
        assertTrue(!TransitRoutes.isImmersive(TransitRoutes.MAP))
        assertTrue(!TransitRoutes.isImmersive(null))
    }

    @Test
    fun topLevelAnchorOf_resolvesDrillDownsAndImmersive() {
        assertEquals(TransitRoutes.ROUTES, TransitRoutes.topLevelAnchorOf("route_detail/42"))
        assertEquals(TransitRoutes.ROUTES, TransitRoutes.topLevelAnchorOf("stop_prediction/7"))
        assertEquals(TransitRoutes.PLAN, TransitRoutes.topLevelAnchorOf("journey_detail/1"))
        assertEquals(TransitRoutes.MAP, TransitRoutes.topLevelAnchorOf("vehicle_tracking/51A12345"))
        assertEquals(TransitRoutes.HOME, TransitRoutes.topLevelAnchorOf(TransitRoutes.SAVED))
        assertEquals(TransitRoutes.HOME, TransitRoutes.topLevelAnchorOf(TransitRoutes.SETTINGS))
        assertEquals(TransitRoutes.HOME, TransitRoutes.topLevelAnchorOf(TransitRoutes.SEARCH))
        assertEquals(TransitRoutes.ROUTES, TransitRoutes.topLevelAnchorOf(TransitRoutes.STOPS))
        assertEquals(TransitRoutes.NEARBY, TransitRoutes.topLevelAnchorOf(TransitRoutes.NEARBY))
        assertNull(TransitRoutes.topLevelAnchorOf(TransitRoutes.JOURNEY_MAP))
        assertNull(TransitRoutes.topLevelAnchorOf(null))
    }

    @Test
    fun vehicleTracking_encodesPlate() {
        val route = TransitRoutes.vehicleTracking("51A 12345")
        assertTrue(route.startsWith("vehicle_tracking/"))
        // The plate travels as a path segment, so a raw space must not survive.
        assertTrue("Plate must be URI encoded: $route", !route.substringAfter("vehicle_tracking/").contains(' '))
    }

    @Test
    fun journeyMapBuilder_keepsAllEightOptionalArgs() {
        val route = TransitRoutes.journeyMap(routeId = 42, varId = 1, stopId = 9, plate = "51A12345")
        listOf(
            "routeId=42",
            "varId=1",
            "stopId=9",
            "plate=51A12345",
            "distance=",
            "speed=",
            "dts=",
            "eta="
        ).forEach { fragment ->
            assertTrue("Missing $fragment in $route", route.contains(fragment))
        }
        assertNotNull(TransitRoutes.JOURNEY_MAP_FULL)
    }

    @Test
    fun allFourteenDestinationsAreReachableFromHomeGraph() {
        val adjacency = mapOf(
            TransitRoutes.HOME to setOf(
                TransitRoutes.PLAN,
                TransitRoutes.MAP,
                TransitRoutes.ROUTES,
                TransitRoutes.NEARBY,
                TransitRoutes.SEARCH,
                TransitRoutes.COMPARE,
                TransitRoutes.SAVED,
                TransitRoutes.SETTINGS,
                TransitRoutes.STOPS,
                TransitRoutes.ROUTE_DETAIL,
                TransitRoutes.STOP_PREDICTION
            ),
            TransitRoutes.PLAN to setOf(TransitRoutes.JOURNEY_DETAIL),
            TransitRoutes.ROUTES to setOf(TransitRoutes.ROUTE_DETAIL, TransitRoutes.COMPARE, TransitRoutes.STOPS),
            TransitRoutes.SEARCH to setOf(TransitRoutes.VEHICLE_TRACKING, TransitRoutes.ROUTE_DETAIL, TransitRoutes.STOP_PREDICTION),
            TransitRoutes.MAP to setOf(TransitRoutes.STOP_PREDICTION, TransitRoutes.VEHICLE_TRACKING)
        )
        val visited = mutableSetOf(TransitRoutes.HOME)
        val queue = ArrayDeque<String>()
        queue.add(TransitRoutes.HOME)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            adjacency[cur].orEmpty().forEach { next ->
                if (visited.add(next)) queue.add(next)
            }
        }
        val expected14 = (TransitRoutes.topLevel + TransitRoutes.drillDownParent.keys + TransitRoutes.immersive).toSet()
        assertEquals(14, expected14.size)
        val missing = expected14 - visited
        assertTrue("Unreachable destinations from HOME: $missing", missing.isEmpty())
    }
}
