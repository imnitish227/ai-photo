package com.example.backend.service

import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.ConcurrentHashMap

/**
 * Enterprise metrics tracker interface for capturing and reporting real-time image generation telemetry.
 */
interface IMetricsService {
    fun recordSuccess(latencyMs: Long)
    fun recordFailure(errorCode: String)
    fun getMetrics(): DashboardMetrics
}

/**
 * Serializable data transfer object modeling the real-time AI cluster metrics.
 */
@kotlinx.serialization.Serializable
data class DashboardMetrics(
    val totalRequests: Long,
    val successfulGenerations: Long,
    val failedGenerations: Long,
    val averageLatencyMs: Double,
    val minLatencyMs: Long,
    val maxLatencyMs: Long,
    val lastLatencyMs: Long,
    val failureCountByErrorCode: Map<String, Long>
)

/**
 * Thread-safe implementation of IMetricsService using atomic registers and concurrent map structures.
 */
class MetricsService : IMetricsService {
    private val totalRequests = AtomicLong(0)
    private val successfulGenerations = AtomicLong(0)
    private val failedGenerations = AtomicLong(0)

    private val totalLatencySum = AtomicLong(0)
    private val minLatency = AtomicLong(Long.MAX_VALUE)
    private val maxLatency = AtomicLong(0)
    private val lastLatency = AtomicLong(0)

    private val failureCounts = ConcurrentHashMap<String, AtomicLong>()

    override fun recordSuccess(latencyMs: Long) {
        totalRequests.incrementAndGet()
        successfulGenerations.incrementAndGet()

        totalLatencySum.addAndGet(latencyMs)
        lastLatency.set(latencyMs)

        // CAS loops to securely update min/max latencies without locking
        while (true) {
            val currentMin = minLatency.get()
            if (latencyMs >= currentMin) break
            if (minLatency.compareAndSet(currentMin, latencyMs)) break
        }

        while (true) {
            val currentMax = maxLatency.get()
            if (latencyMs <= currentMax) break
            if (maxLatency.compareAndSet(currentMax, latencyMs)) break
        }
    }

    override fun recordFailure(errorCode: String) {
        totalRequests.incrementAndGet()
        failedGenerations.incrementAndGet()

        failureCounts.computeIfAbsent(errorCode) { AtomicLong(0) }.incrementAndGet()
    }

    override fun getMetrics(): DashboardMetrics {
        val successCount = successfulGenerations.get()
        val avgLatency = if (successCount > 0) {
            totalLatencySum.get().toDouble() / successCount
        } else {
            0.0
        }

        val minLat = if (successCount > 0) minLatency.get() else 0L

        val failuresMap = failureCounts.mapValues { it.value.get() }

        return DashboardMetrics(
            totalRequests = totalRequests.get(),
            successfulGenerations = successCount,
            failedGenerations = failedGenerations.get(),
            averageLatencyMs = avgLatency,
            minLatencyMs = minLat,
            maxLatencyMs = maxLatency.get(),
            lastLatencyMs = lastLatency.get(),
            failureCountByErrorCode = failuresMap
        )
    }
}
