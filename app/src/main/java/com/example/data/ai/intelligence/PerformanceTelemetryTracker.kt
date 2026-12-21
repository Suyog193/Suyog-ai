package com.example.data.ai.intelligence

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class LatencyStats(
    val sampleCount: Int = 0,
    val lastMs: Long = 0L,
    val avgMs: Long = 0L,
    val p50Ms: Long = 0L,
    val p95Ms: Long = 0L
)

data class ProviderPerformanceStats(
    val providerName: String,
    val totalCalls: Int,
    val successes: Int,
    val failures: Int,
    val avgLatencyMs: Long,
    val lastLatencyMs: Long
) {
    val successRatePercent: Int
        get() = if (totalCalls <= 0) 0 else ((successes * 100.0) / totalCalls).toInt().coerceIn(0, 100)
}

data class PerformanceMetricsSnapshot(
    val chatFirstToken: LatencyStats = LatencyStats(),
    val chatTotalResponse: LatencyStats = LatencyStats(),
    val imageGeneration: LatencyStats = LatencyStats(),
    val videoCompletion: LatencyStats = LatencyStats(),
    val queueWait: LatencyStats = LatencyStats(),
    val totalRequests: Int = 0,
    val totalSuccesses: Int = 0,
    val totalFailures: Int = 0,
    val totalRetries: Int = 0,
    val totalFallbacks: Int = 0,
    val providerStats: List<ProviderPerformanceStats> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val apiFailureRatePercent: Int
        get() = if (totalRequests <= 0) 0 else ((totalFailures * 100.0) / totalRequests).toInt().coerceIn(0, 100)

    val generationSuccessRatePercent: Int
        get() = if (totalRequests <= 0) 0 else ((totalSuccesses * 100.0) / totalRequests).toInt().coerceIn(0, 100)

    val providerFallbackRatePercent: Int
        get() = if (totalRequests <= 0) 0 else ((totalFallbacks * 100.0) / totalRequests).toInt().coerceIn(0, 100)
}

/**
 * MODULE 6: Real Performance Monitoring Telemetry Engine.
 *
 * Measures genuine runtime latencies and reliability across Chat, Image, and Video engines:
 * - Chat first-token latency (TTFT) & total completion latency
 * - Image generation completion time
 * - Video job completion time
 * - Queue wait time
 * - API failure rate, retry count, fallback rate, generation success rate
 * - Per-provider latency & success breakdown
 *
 * STRICT HONESTY: Never fabricates or pre-populates sample numbers.
 * When zero requests have executed, all sample counts are 0.
 */
object PerformanceTelemetryTracker {

    private const val MAX_WINDOW_SAMPLES = 100

    private val lock = Any()
    private val chatTtftSamples = ArrayDeque<Long>()
    private val chatTotalSamples = ArrayDeque<Long>()
    private val imageGenSamples = ArrayDeque<Long>()
    private val videoGenSamples = ArrayDeque<Long>()
    private val queueWaitSamples = ArrayDeque<Long>()

    private var totalRequests = 0
    private var totalSuccesses = 0
    private var totalFailures = 0
    private var totalRetries = 0
    private var totalFallbacks = 0

    private data class MutableProviderBucket(
        var totalCalls: Int = 0,
        var successes: Int = 0,
        var failures: Int = 0,
        var totalLatencyMs: Long = 0L,
        var lastLatencyMs: Long = 0L
    )

    private val providerBuckets = ConcurrentHashMap<String, MutableProviderBucket>()

    private val _metrics = MutableStateFlow(PerformanceMetricsSnapshot())
    val metrics: StateFlow<PerformanceMetricsSnapshot> = _metrics.asStateFlow()

    fun recordChatTurn(
        providerName: String,
        firstTokenMs: Long?,
        totalMs: Long,
        succeeded: Boolean,
        usedFallback: Boolean = false
    ) {
        synchronized(lock) {
            totalRequests++
            if (succeeded) {
                totalSuccesses++
                if (firstTokenMs != null && firstTokenMs >= 0L) {
                    pushSample(chatTtftSamples, firstTokenMs)
                }
                if (totalMs >= 0L) {
                    pushSample(chatTotalSamples, totalMs)
                }
            } else {
                totalFailures++
            }
            if (usedFallback) totalFallbacks++
            recordProviderLocked(providerName, totalMs.coerceAtLeast(0L), succeeded)
            publishLocked()
        }
    }

    fun recordImageGeneration(
        providerName: String,
        durationMs: Long,
        queueWaitMs: Long,
        retryCount: Int,
        usedFallback: Boolean,
        succeeded: Boolean
    ) {
        synchronized(lock) {
            totalRequests++
            totalRetries += retryCount.coerceAtLeast(0)
            if (usedFallback) totalFallbacks++
            if (queueWaitMs >= 0L) pushSample(queueWaitSamples, queueWaitMs)
            if (succeeded) {
                totalSuccesses++
                if (durationMs >= 0L) pushSample(imageGenSamples, durationMs)
            } else {
                totalFailures++
            }
            recordProviderLocked(providerName, durationMs.coerceAtLeast(0L), succeeded)
            publishLocked()
        }
    }

    fun recordVideoGeneration(
        providerName: String,
        durationMs: Long,
        queueWaitMs: Long,
        retryCount: Int,
        usedFallback: Boolean,
        succeeded: Boolean
    ) {
        synchronized(lock) {
            totalRequests++
            totalRetries += retryCount.coerceAtLeast(0)
            if (usedFallback) totalFallbacks++
            if (queueWaitMs >= 0L) pushSample(queueWaitSamples, queueWaitMs)
            if (succeeded) {
                totalSuccesses++
                if (durationMs >= 0L) pushSample(videoGenSamples, durationMs)
            } else {
                totalFailures++
            }
            recordProviderLocked(providerName, durationMs.coerceAtLeast(0L), succeeded)
            publishLocked()
        }
    }

    fun recordProviderCall(
        providerName: String,
        latencyMs: Long,
        succeeded: Boolean
    ) {
        synchronized(lock) {
            recordProviderLocked(providerName, latencyMs.coerceAtLeast(0L), succeeded)
            publishLocked()
        }
    }

    private fun recordProviderLocked(providerName: String, latencyMs: Long, succeeded: Boolean) {
        val key = providerName.trim().ifBlank { "Unknown Provider" }
        val bucket = providerBuckets.getOrPut(key) { MutableProviderBucket() }
        bucket.totalCalls++
        if (succeeded) bucket.successes++ else bucket.failures++
        bucket.totalLatencyMs += latencyMs
        bucket.lastLatencyMs = latencyMs
    }

    private fun pushSample(deque: ArrayDeque<Long>, value: Long) {
        if (deque.size >= MAX_WINDOW_SAMPLES) {
            deque.removeFirst()
        }
        deque.addLast(value)
    }

    private fun computeStats(samples: ArrayDeque<Long>): LatencyStats {
        if (samples.isEmpty()) return LatencyStats()
        val list = samples.toList()
        val sorted = list.sorted()
        val avg = list.sum() / list.size
        val p50 = sorted[((sorted.size - 1) * 0.50).toInt()]
        val p95 = sorted[((sorted.size - 1) * 0.95).toInt()]
        return LatencyStats(
            sampleCount = list.size,
            lastMs = list.last(),
            avgMs = avg,
            p50Ms = p50,
            p95Ms = p95
        )
    }

    private fun publishLocked() {
        val providers = providerBuckets.entries
            .map { (name, b) ->
                ProviderPerformanceStats(
                    providerName = name,
                    totalCalls = b.totalCalls,
                    successes = b.successes,
                    failures = b.failures,
                    avgLatencyMs = if (b.totalCalls > 0) b.totalLatencyMs / b.totalCalls else 0L,
                    lastLatencyMs = b.lastLatencyMs
                )
            }
            .sortedByDescending { it.totalCalls }

        _metrics.value = PerformanceMetricsSnapshot(
            chatFirstToken = computeStats(chatTtftSamples),
            chatTotalResponse = computeStats(chatTotalSamples),
            imageGeneration = computeStats(imageGenSamples),
            videoCompletion = computeStats(videoGenSamples),
            queueWait = computeStats(queueWaitSamples),
            totalRequests = totalRequests,
            totalSuccesses = totalSuccesses,
            totalFailures = totalFailures,
            totalRetries = totalRetries,
            totalFallbacks = totalFallbacks,
            providerStats = providers,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun reset() {
        synchronized(lock) {
            chatTtftSamples.clear()
            chatTotalSamples.clear()
            imageGenSamples.clear()
            videoGenSamples.clear()
            queueWaitSamples.clear()
            totalRequests = 0
            totalSuccesses = 0
            totalFailures = 0
            totalRetries = 0
            totalFallbacks = 0
            providerBuckets.clear()
            publishLocked()
        }
    }
}
