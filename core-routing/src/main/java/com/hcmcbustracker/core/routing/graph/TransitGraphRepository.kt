package com.hcmcbustracker.core.routing.graph

import com.hcmcbustracker.core.database.repository.BusRepository
import com.hcmcbustracker.core.routing.model.TransitGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thread-safe cached holder for the active HCMC [TransitGraph].
 * Automatically rebuilds only when dataset checksum changes or [forceRebuild] is requested.
 */
@Singleton
class TransitGraphRepository @Inject constructor(
    private val busRepository: BusRepository,
    private val graphBuilder: TransitGraphBuilder
) {
    private val buildMutex = Mutex()

    @Volatile
    private var cachedGraph: TransitGraph? = null

    suspend fun getGraph(forceRebuild: Boolean = false): TransitGraph {
        val current = cachedGraph
        if (!forceRebuild && current != null) {
            return current
        }

        return buildMutex.withLock {
            val latest = cachedGraph
            val snapshot = busRepository.loadTransitStaticSnapshot()
            if (!forceRebuild &&
                latest != null &&
                snapshot.checksum.isNotBlank() &&
                latest.datasetChecksum == snapshot.checksum
            ) {
                return@withLock latest
            }

            val built = withContext(Dispatchers.Default) {
                graphBuilder.build(snapshot)
            }
            cachedGraph = built
            built
        }
    }

    fun invalidate() {
        cachedGraph = null
    }
}
