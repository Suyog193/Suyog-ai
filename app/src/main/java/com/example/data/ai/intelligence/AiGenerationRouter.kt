package com.example.data.ai.intelligence

import com.example.data.ai.AdobeFireflyService
import com.example.data.ai.Veo3VideoApiService
import com.example.data.model.ThirdPartyImageEngine
import com.example.data.model.VideoGenerationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class ProviderHealthStatus {
    HEALTHY,
    DEGRADED,
    UNAVAILABLE
}

data class ProviderHealthSnapshot(
    val providerId: String,
    val displayName: String,
    val isConfigured: Boolean,
    val status: ProviderHealthStatus,
    val consecutiveFailures: Int = 0,
    val lastLatencyMs: Long = 0L,
    val lastError: String? = null
)

enum class GenerationJobType {
    IMAGE,
    VIDEO
}

enum class GenerationJobStatus {
    QUEUED,
    ANALYZING_PROMPT,
    GENERATING,
    QUALITY_CHECK,
    RETRYING,
    COMPLETED,
    FAILED
}

data class GenerationJobRecord(
    val jobId: String,
    val userId: String,
    val jobType: GenerationJobType,
    val promptPreview: String,
    val status: GenerationJobStatus,
    val providerUsed: String = "",
    val attemptCount: Int = 0,
    val maxRetries: Int = AiGenerationRouter.MAX_GENERATION_RETRIES,
    val qualityScore: Int? = null,
    val qualityPassed: Boolean? = null,
    val errorReason: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class ImageProviderDescriptor(
    val id: String,
    val displayName: String,
    val engine: ThirdPartyImageEngine,
    val supportsHighRes: Boolean,
    val supportsReferenceGuidance: Boolean,
    val requiresApiKey: Boolean,
    val qualityTier: Int, // 1..10
    val speedTier: Int    // 1..10
)

data class VideoProviderDescriptor(
    val id: String,
    val displayName: String,
    val engine: VideoGenerationEngine,
    val supportsNativeAudio: Boolean,
    val supportsMultiSceneStoryboard: Boolean,
    val requiresApiKey: Boolean,
    val qualityTier: Int,
    val speedTier: Int
)

/**
 * MODULE 4 & MODULE 7: Independent Background AI Router, Provider Health Monitor,
 * Rate Limiter, and Separate Image & Video Job Queues.
 *
 * Key guarantees:
 * - Strictly separate Image and Video provider registries.
 * - Never pretends search engines or text-only LLMs (Wikipedia, Google Search, ChatGPT text, Claude)
 *   are image/video generators.
 * - Checks actual configuration status & live circuit-breaker health before routing.
 * - Automatically fails over to the next compatible healthy provider on failure.
 * - Enforces burst rate limiting & bounded retry caps (MAX_GENERATION_RETRIES = 2) to prevent runaway costs.
 * - Tracks live image & video job statuses independently.
 */
object AiGenerationRouter {

    const val MAX_GENERATION_RETRIES = 2
    private const val CIRCUIT_COOLDOWN_MS = 60_000L
    private const val RATE_LIMIT_WINDOW_MS = 60_000L
    private const val MAX_REQUESTS_PER_MINUTE_PER_USER = 12

    private data class MutableProviderHealth(
        var consecutiveFailures: Int = 0,
        var lastFailureAtMs: Long = 0L,
        var lastLatencyMs: Long = 0L,
        var lastError: String? = null
    )

    private val providerHealth = ConcurrentHashMap<String, MutableProviderHealth>()
    private val userRequestTimestamps = ConcurrentHashMap<String, ArrayDeque<Long>>()

    private val _imageJobs = MutableStateFlow<List<GenerationJobRecord>>(emptyList())
    val imageJobs: StateFlow<List<GenerationJobRecord>> = _imageJobs.asStateFlow()

    private val _videoJobs = MutableStateFlow<List<GenerationJobRecord>>(emptyList())
    val videoJobs: StateFlow<List<GenerationJobRecord>> = _videoJobs.asStateFlow()

    val imageProviders: List<ImageProviderDescriptor> = listOf(
        ImageProviderDescriptor(
            id = "adobe_firefly_v3_ultra",
            displayName = "Adobe Firefly v3 Ultra",
            engine = ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA,
            supportsHighRes = true,
            supportsReferenceGuidance = true,
            requiresApiKey = true,
            qualityTier = 10,
            speedTier = 8
        ),
        ImageProviderDescriptor(
            id = "pollinations_flux",
            displayName = "FLUX Realism Engine",
            engine = ThirdPartyImageEngine.POLLINATIONS_FLUX,
            supportsHighRes = true,
            supportsReferenceGuidance = false,
            requiresApiKey = false,
            qualityTier = 9,
            speedTier = 8
        ),
        ImageProviderDescriptor(
            id = "pollinations_turbo",
            displayName = "Turbo HD Engine",
            engine = ThirdPartyImageEngine.POLLINATIONS_TURBO,
            supportsHighRes = true,
            supportsReferenceGuidance = false,
            requiresApiKey = false,
            qualityTier = 8,
            speedTier = 10
        ),
        ImageProviderDescriptor(
            id = "ai_horde_sdxl",
            displayName = "AI Horde SDXL Cluster",
            engine = ThirdPartyImageEngine.AI_HORDE_SDXL,
            supportsHighRes = true,
            supportsReferenceGuidance = false,
            requiresApiKey = false,
            qualityTier = 8,
            speedTier = 5
        )
    )

    val videoProviders: List<VideoProviderDescriptor> = listOf(
        VideoProviderDescriptor(
            id = "google_flow_veo3",
            displayName = "Google Flow (Veo 3.1)",
            engine = VideoGenerationEngine.GOOGLE_FLOW,
            supportsNativeAudio = true,
            supportsMultiSceneStoryboard = false,
            requiresApiKey = true,
            qualityTier = 10,
            speedTier = 8
        ),
        VideoProviderDescriptor(
            id = "youtube_studio_engine",
            displayName = "YouTube Studio Engine (30 FPS + Clear Audio)",
            engine = VideoGenerationEngine.YOUTUBE_ENGINE,
            supportsNativeAudio = true,
            supportsMultiSceneStoryboard = true,
            requiresApiKey = false,
            qualityTier = 9,
            speedTier = 9
        )
    )

    fun isImageProviderConfigured(engine: ThirdPartyImageEngine): Boolean = when (engine) {
        ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA -> AdobeFireflyService.isConfigured
        ThirdPartyImageEngine.AUTO_UNLIMITED,
        ThirdPartyImageEngine.POLLINATIONS_FLUX,
        ThirdPartyImageEngine.POLLINATIONS_TURBO,
        ThirdPartyImageEngine.AI_HORDE_SDXL -> true
    }

    fun isVideoProviderConfigured(engine: VideoGenerationEngine): Boolean = when (engine) {
        VideoGenerationEngine.GOOGLE_FLOW -> Veo3VideoApiService.isConfigured
        VideoGenerationEngine.YOUTUBE_ENGINE -> true
    }

    /**
     * Ranks compatible, configured, and healthy Image providers for automatic failover.
     * Respects user's preferred engine first while falling back cleanly to alternate healthy providers.
     */
    fun selectImageProviderChain(
        preferred: ThirdPartyImageEngine,
        nowMs: Long = System.currentTimeMillis(),
        configuredOverride: ((ThirdPartyImageEngine) -> Boolean)? = null
    ): List<ThirdPartyImageEngine> {
        val isCfg = configuredOverride ?: ::isImageProviderConfigured
        val ordered = when (preferred) {
            ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA -> listOf(
                ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA,
                ThirdPartyImageEngine.POLLINATIONS_FLUX,
                ThirdPartyImageEngine.POLLINATIONS_TURBO,
                ThirdPartyImageEngine.AI_HORDE_SDXL
            )
            ThirdPartyImageEngine.POLLINATIONS_FLUX -> listOf(
                ThirdPartyImageEngine.POLLINATIONS_FLUX,
                ThirdPartyImageEngine.POLLINATIONS_TURBO,
                ThirdPartyImageEngine.AI_HORDE_SDXL
            )
            ThirdPartyImageEngine.POLLINATIONS_TURBO -> listOf(
                ThirdPartyImageEngine.POLLINATIONS_TURBO,
                ThirdPartyImageEngine.POLLINATIONS_FLUX,
                ThirdPartyImageEngine.AI_HORDE_SDXL
            )
            ThirdPartyImageEngine.AI_HORDE_SDXL -> listOf(
                ThirdPartyImageEngine.AI_HORDE_SDXL,
                ThirdPartyImageEngine.POLLINATIONS_FLUX,
                ThirdPartyImageEngine.POLLINATIONS_TURBO
            )
            ThirdPartyImageEngine.AUTO_UNLIMITED -> listOf(
                ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA,
                ThirdPartyImageEngine.POLLINATIONS_FLUX,
                ThirdPartyImageEngine.POLLINATIONS_TURBO,
                ThirdPartyImageEngine.AI_HORDE_SDXL
            )
        }
        val configured = ordered.filter { isCfg(it) }
        val healthyFirst = configured.sortedBy { engine ->
            val id = imageProviderIdFor(engine)
            when (healthStatusFor(id, nowMs)) {
                ProviderHealthStatus.HEALTHY -> 0
                ProviderHealthStatus.DEGRADED -> 1
                ProviderHealthStatus.UNAVAILABLE -> 2
            }
        }
        return healthyFirst.ifEmpty { listOf(ThirdPartyImageEngine.POLLINATIONS_FLUX) }
    }

    /**
     * Ranks compatible, configured, and healthy Video providers for automatic failover.
     */
    fun selectVideoProviderChain(
        preferred: VideoGenerationEngine,
        nowMs: Long = System.currentTimeMillis(),
        configuredOverride: ((VideoGenerationEngine) -> Boolean)? = null
    ): List<VideoGenerationEngine> {
        val isCfg = configuredOverride ?: ::isVideoProviderConfigured
        val ordered = when (preferred) {
            VideoGenerationEngine.GOOGLE_FLOW -> listOf(
                VideoGenerationEngine.GOOGLE_FLOW,
                VideoGenerationEngine.YOUTUBE_ENGINE
            )
            VideoGenerationEngine.YOUTUBE_ENGINE -> listOf(
                VideoGenerationEngine.YOUTUBE_ENGINE
            )
        }
        val configured = ordered.filter { isCfg(it) }
        return configured.sortedBy { engine ->
            val id = videoProviderIdFor(engine)
            when (healthStatusFor(id, nowMs)) {
                ProviderHealthStatus.HEALTHY -> 0
                ProviderHealthStatus.DEGRADED -> 1
                ProviderHealthStatus.UNAVAILABLE -> 2
            }
        }.ifEmpty { listOf(VideoGenerationEngine.YOUTUBE_ENGINE) }
    }

    fun imageProviderIdFor(engine: ThirdPartyImageEngine): String = when (engine) {
        ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA -> "adobe_firefly_v3_ultra"
        ThirdPartyImageEngine.POLLINATIONS_FLUX -> "pollinations_flux"
        ThirdPartyImageEngine.POLLINATIONS_TURBO -> "pollinations_turbo"
        ThirdPartyImageEngine.AI_HORDE_SDXL -> "ai_horde_sdxl"
        ThirdPartyImageEngine.AUTO_UNLIMITED -> "pollinations_flux"
    }

    fun videoProviderIdFor(engine: VideoGenerationEngine): String = when (engine) {
        VideoGenerationEngine.GOOGLE_FLOW -> "google_flow_veo3"
        VideoGenerationEngine.YOUTUBE_ENGINE -> "youtube_studio_engine"
    }

    fun recordProviderSuccess(providerId: String, latencyMs: Long) {
        val state = providerHealth.getOrPut(providerId) { MutableProviderHealth() }
        synchronized(state) {
            state.consecutiveFailures = 0
            state.lastFailureAtMs = 0L
            state.lastLatencyMs = latencyMs.coerceAtLeast(0L)
            state.lastError = null
        }
    }

    fun recordProviderFailure(
        providerId: String,
        error: String?,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val state = providerHealth.getOrPut(providerId) { MutableProviderHealth() }
        synchronized(state) {
            state.consecutiveFailures++
            state.lastFailureAtMs = nowMs
            state.lastError = error?.take(180)
        }
    }

    fun healthStatusFor(
        providerId: String,
        nowMs: Long = System.currentTimeMillis()
    ): ProviderHealthStatus {
        val state = providerHealth[providerId] ?: return ProviderHealthStatus.HEALTHY
        synchronized(state) {
            if (state.consecutiveFailures <= 0) return ProviderHealthStatus.HEALTHY
            val elapsed = (nowMs - state.lastFailureAtMs).coerceAtLeast(0L)
            if (elapsed >= CIRCUIT_COOLDOWN_MS) return ProviderHealthStatus.HEALTHY
            return if (state.consecutiveFailures >= 3) {
                ProviderHealthStatus.UNAVAILABLE
            } else {
                ProviderHealthStatus.DEGRADED
            }
        }
    }

    fun snapshotAllProviderHealth(nowMs: Long = System.currentTimeMillis()): List<ProviderHealthSnapshot> {
        val imgSnaps = imageProviders.map { p ->
            val st = providerHealth[p.id]
            ProviderHealthSnapshot(
                providerId = p.id,
                displayName = p.displayName,
                isConfigured = isImageProviderConfigured(p.engine),
                status = healthStatusFor(p.id, nowMs),
                consecutiveFailures = st?.consecutiveFailures ?: 0,
                lastLatencyMs = st?.lastLatencyMs ?: 0L,
                lastError = st?.lastError
            )
        }
        val vidSnaps = videoProviders.map { p ->
            val st = providerHealth[p.id]
            ProviderHealthSnapshot(
                providerId = p.id,
                displayName = p.displayName,
                isConfigured = isVideoProviderConfigured(p.engine),
                status = healthStatusFor(p.id, nowMs),
                consecutiveFailures = st?.consecutiveFailures ?: 0,
                lastLatencyMs = st?.lastLatencyMs ?: 0L,
                lastError = st?.lastError
            )
        }
        return imgSnaps + vidSnaps
    }

    /**
     * Sliding-window per-user rate limiter to protect generation providers from burst abuse.
     * Returns true if allowed, false if rate-limited.
     */
    fun tryAcquireRateLimitSlot(
        userId: String,
        nowMs: Long = System.currentTimeMillis(),
        maxPerMinute: Int = MAX_REQUESTS_PER_MINUTE_PER_USER
    ): Boolean {
        val key = userId.ifBlank { "anonymous" }
        val deque = userRequestTimestamps.getOrPut(key) { ArrayDeque() }
        synchronized(deque) {
            while (deque.isNotEmpty() && nowMs - deque.first() > RATE_LIMIT_WINDOW_MS) {
                deque.removeFirst()
            }
            if (deque.size >= maxPerMinute) return false
            deque.addLast(nowMs)
            return true
        }
    }

    fun enqueueJob(
        userId: String,
        jobType: GenerationJobType,
        prompt: String
    ): GenerationJobRecord {
        val record = GenerationJobRecord(
            jobId = "${jobType.name.lowercase()}_${UUID.randomUUID().toString().take(8)}",
            userId = userId.ifBlank { "guest" },
            jobType = jobType,
            promptPreview = prompt.trim().take(100),
            status = GenerationJobStatus.QUEUED
        )
        upsertJob(record)
        return record
    }

    fun updateJob(
        jobId: String,
        jobType: GenerationJobType,
        transform: (GenerationJobRecord) -> GenerationJobRecord
    ): GenerationJobRecord? {
        val flow = if (jobType == GenerationJobType.IMAGE) _imageJobs else _videoJobs
        var updatedRecord: GenerationJobRecord? = null
        val updatedList = flow.value.map { item ->
            if (item.jobId == jobId) {
                val next = transform(item).copy(updatedAtMs = System.currentTimeMillis())
                updatedRecord = next
                next
            } else {
                item
            }
        }
        flow.value = updatedList
        return updatedRecord
    }

    private fun upsertJob(record: GenerationJobRecord) {
        val flow = if (record.jobType == GenerationJobType.IMAGE) _imageJobs else _videoJobs
        flow.value = (listOf(record) + flow.value.filterNot { it.jobId == record.jobId }).take(25)
    }

    internal fun resetForTesting() {
        providerHealth.clear()
        userRequestTimestamps.clear()
        _imageJobs.value = emptyList()
        _videoJobs.value = emptyList()
    }
}
