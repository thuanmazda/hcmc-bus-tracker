package com.hcmcbustracker.core.routing

import com.hcmcbustracker.core.routing.graph.WaterwayBarrierChecker
import com.hcmcbustracker.core.routing.model.StopNode
import com.hcmcbustracker.core.routing.model.StopOperationalStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterwayBarrierCheckerTest {

    private fun stop(id: Int, lat: Double, lng: Double) = StopNode(
        stopId = id,
        code = "S$id",
        name = "Stop $id",
        fullAddress = "",
        zone = "",
        lat = lat,
        lng = lng,
        supportDisability = true,
        operationalStatus = StopOperationalStatus.ACTIVE
    )

    private val checker = WaterwayBarrierChecker()

    @Test
    fun stopsCrossingUnbridgedKenhTeChannel_areRejected() {
        // Real HCMC coordinates across Kenh Te East (between Cau Kenh Te and Cau Tan Thuan)
        val q7Stop = stop(1990, 10.75174, 106.70905)
        val q4Stop = stop(2785, 10.75324, 106.70901)
        assertFalse(checker.isReachable(q7Stop, q4Stop, 167.0))
    }

    @Test
    fun stopsCrossingSaigonRiverChannel_areRejected() {
        val bachDang = stop(1, 10.7740, 106.7068)
        val thuThiem = stop(2, 10.7742, 106.7102)
        assertFalse(checker.isReachable(bachDang, thuThiem, 240.0))
    }

    @Test
    fun stopsAtActualBridgeGap_andSameSideStops_areReachable() {
        // Stops directly adjacent to Cau Kenh Te bridge (lng 106.7017) lie in the bridge gap
        val q7BridgeStop = stop(1440, 10.75169, 106.70171)
        val q4BridgeStop = stop(2783, 10.75271, 106.70174)
        assertTrue(checker.isReachable(q7BridgeStop, q4BridgeStop, 114.0))

        // Two stops on the same Q1 side
        val q1A = stop(10, 10.7710, 106.6980)
        val q1B = stop(11, 10.7718, 106.6995)
        assertTrue(checker.isReachable(q1A, q1B, 180.0))
    }
}
