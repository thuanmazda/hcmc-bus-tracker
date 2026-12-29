package com.hcmcbustracker.app

import com.hcmcbustracker.app.navigation.TransitRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTabTest {

    @Test
    fun `top level navigation is the five shell destinations in display order`() {
        assertEquals(
            listOf(TransitRoutes.HOME, TransitRoutes.PLAN, TransitRoutes.MAP, TransitRoutes.ROUTES, TransitRoutes.NEARBY),
            TransitRoutes.topLevel
        )
        TransitRoutes.topLevel.forEach { assertTrue(TransitRoutes.isTopLevel(it)) }
    }

    @Test
    fun `complete declared destination contract has five top level six drill down three immersive`() {
        val declared = TransitRoutes.topLevel + TransitRoutes.drillDownParent.keys + TransitRoutes.immersive
        assertEquals(14, declared.toSet().size)
        assertEquals(5, TransitRoutes.topLevel.size)
        assertEquals(6, TransitRoutes.drillDownParent.size)
        assertEquals(3, TransitRoutes.immersive.size)
        assertEquals(
            setOf("journey_detail/{journeyId}", "route_detail/{routeId}", "stop_prediction/{stopId}",
                "vehicle_tracking/{plate}", TransitRoutes.SAVED, TransitRoutes.SETTINGS),
            TransitRoutes.drillDownParent.keys
        )
    }

    @Test
    fun `all drill down destinations retain their documented top level selection`() {
        assertEquals(TransitRoutes.PLAN, TransitRoutes.topLevelAnchorOf("journey_detail/example"))
        assertEquals(TransitRoutes.ROUTES, TransitRoutes.topLevelAnchorOf("route_detail/42"))
        assertEquals(TransitRoutes.ROUTES, TransitRoutes.topLevelAnchorOf("stop_prediction/17"))
        assertEquals(TransitRoutes.MAP, TransitRoutes.topLevelAnchorOf("vehicle_tracking/ABC123"))
        assertEquals(TransitRoutes.HOME, TransitRoutes.topLevelAnchorOf(TransitRoutes.SAVED))
        assertEquals(TransitRoutes.HOME, TransitRoutes.topLevelAnchorOf(TransitRoutes.SETTINGS))
    }

    @Test
    fun `immersive destinations hide navigation and anchor appropriately`() {
        assertTrue(TransitRoutes.isImmersive(TransitRoutes.SEARCH))
        assertTrue(TransitRoutes.isImmersive("search?initialQuery=foo"))
        assertTrue(TransitRoutes.isImmersive(TransitRoutes.STOPS))
        assertTrue(TransitRoutes.isImmersive(TransitRoutes.COMPARE))
        assertFalse(TransitRoutes.isImmersive(TransitRoutes.ROUTES))
        assertEquals(TransitRoutes.HOME, TransitRoutes.topLevelAnchorOf(TransitRoutes.SEARCH))
        assertEquals(TransitRoutes.ROUTES, TransitRoutes.topLevelAnchorOf(TransitRoutes.STOPS))
    }

    @Test
    fun `retained map destinations do not claim a top level selection`() {
        assertNull(TransitRoutes.topLevelAnchorOf(TransitRoutes.JOURNEY_MAP))
        assertNull(TransitRoutes.topLevelAnchorOf("map_point_picker/ORIGIN"))
    }
}
