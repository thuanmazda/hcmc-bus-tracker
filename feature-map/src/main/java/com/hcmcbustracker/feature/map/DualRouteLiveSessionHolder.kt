package com.hcmcbustracker.feature.map

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class DualRouteLivePair(
    val routeAId: Int,
    val routeANo: String,
    val varAId: Int = -1,
    val routeBId: Int,
    val routeBNo: String,
    val varBId: Int = -1
)

/**
 * Shared in-memory session connecting CompareRoutesScreen ("Mở bản đồ trực tiếp 2 tuyến")
 * and MapScreen Dual-Route Live mode.
 */
@Singleton
class DualRouteLiveSessionHolder @Inject constructor() {
    private val _activePair = MutableStateFlow<DualRouteLivePair?>(null)
    val activePair: StateFlow<DualRouteLivePair?> = _activePair.asStateFlow()

    fun setPair(pair: DualRouteLivePair?) {
        _activePair.value = pair
    }

    fun swapSides() {
        val cur = _activePair.value ?: return
        _activePair.value = DualRouteLivePair(
            routeAId = cur.routeBId,
            routeANo = cur.routeBNo,
            varAId = cur.varBId,
            routeBId = cur.routeAId,
            routeBNo = cur.routeANo,
            varBId = cur.varAId
        )
    }

    fun clear() {
        _activePair.value = null
    }
}
