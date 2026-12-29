package com.hcmcbustracker.core.model

import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe bounded ring-buffer retaining the last [MAX_SAMPLES] chronologically ordered GPS
 * samples per vehicle `(normalizedPlate, routeId, varId)`.
 *
 * Fixes the v1.2.0 dead-code defect where VehicleInterpolationEngine only passed 2 samples into
 * PositionCompensationEngine, preventing the 3+ sample kinematic acceleration branch from running.
 */
object VehicleTrajectoryBuffer {
    const val MAX_SAMPLES = 8
    const val SAMPLE_TTL_MS = 10 * 60 * 1000L

    private data class BufferKey(
        val normalizedPlate: String,
        val routeId: Int,
        val varId: Int
    )

    private val buffers = ConcurrentHashMap<BufferKey, ArrayDeque<VehicleGpsSample>>()

    fun record(
        plateNumber: String,
        routeId: Int,
        varId: Int,
        sample: VehicleGpsSample,
        nowMillis: Long = sample.responseReceivedMillis
    ): List<VehicleGpsSample> {
        val normPlate = LicensePlateNormalizer.normalize(plateNumber)
        if (normPlate.isBlank() || sample.timestampMillis <= 0L || sample.distanceMeters.isNaN()) {
            return emptyList()
        }
        val key = BufferKey(normPlate, routeId, varId)
        val deque = buffers.getOrPut(key) { ArrayDeque(MAX_SAMPLES) }
        synchronized(deque) {
            pruneExpired(deque, nowMillis)
            val existing = deque.lastOrNull()
            if (existing != null && existing.timestampMillis == sample.timestampMillis) {
                // Avoid duplicating frozen packets; update received time if newer.
                return deque.toList()
            }
            if (existing != null && sample.timestampMillis < existing.timestampMillis) {
                // Ignore out-of-order delayed telemetry packets.
                return deque.toList()
            }
            if (deque.size >= MAX_SAMPLES) {
                deque.removeFirst()
            }
            deque.addLast(sample)
            return deque.toList()
        }
    }

    fun getSamples(
        plateNumber: String,
        routeId: Int,
        varId: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): List<VehicleGpsSample> {
        val normPlate = LicensePlateNormalizer.normalize(plateNumber)
        if (normPlate.isBlank()) return emptyList()
        val key = BufferKey(normPlate, routeId, varId)
        val deque = buffers[key] ?: return emptyList()
        synchronized(deque) {
            pruneExpired(deque, nowMillis)
            return deque.toList()
        }
    }

    fun clearVehicle(plateNumber: String, routeId: Int, varId: Int) {
        val normPlate = LicensePlateNormalizer.normalize(plateNumber)
        if (normPlate.isBlank()) return
        buffers.remove(BufferKey(normPlate, routeId, varId))
    }

    fun clearAll() {
        buffers.clear()
    }

    private fun pruneExpired(deque: ArrayDeque<VehicleGpsSample>, nowMillis: Long) {
        val cutoff = nowMillis - SAMPLE_TTL_MS
        while (deque.isNotEmpty() && deque.first().responseReceivedMillis < cutoff) {
            deque.removeFirst()
        }
    }
}
