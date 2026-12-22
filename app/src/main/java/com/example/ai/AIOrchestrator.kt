package com.example.ai

import android.content.Context
import com.example.core.ServiceCircuitBreaker
import com.example.data.ai.GeminiAiService
import com.example.data.ai.MultiEngineChatService
import com.example.data.ai.ThirdPartyMediaAiService
import com.example.data.ai.intelligence.ImageIntelligenceEngine
import com.example.data.ai.intelligence.PromptIntelligenceEngine
import com.example.data.ai.intelligence.VideoIntelligenceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class AIType {
    CHAT, IMAGE, VIDEO, VOICE
}

data class AIRequest(
    val type: AIType,
    val prompt: String,
    val metadata: Map<String, String> = emptyMap()
)

data class AIResult(
    val success: Boolean,
    val output: String? = null,
    val error: String? = null,
    val attemptsUsed: Int = 1,
    val elapsedMs: Long = 0L,
    val providerUsed: String? = null
)

data class ModuleJobState(
    val isLoading: Boolean = false,
    val activeCount: Int = 0,
    val totalRequests: Int = 0,
    val totalFailures: Int = 0,
    val lastError: String? = null,
    val lastSuccessAtMs: Long = 0L
)

interface AIProvider {
    val providerName: String get() = this::class.java.simpleName
    suspend fun generate(request: AIRequest): AIResult
}

/**
 * Central AI Orchestration Engine coordinating Chat, Image, Video, and Voice modules with:
 * - Bounded concurrency (`Semaphore(maxConcurrentRequests)`, default 2 permits)
 * - Isolated per-module `StateFlow<ModuleJobState>` (parallel features never clobber each other!)
 * - Automatic exponential backoff retries (`retryBaseDelayMs * 2^(attempt-1)`)
 * - Configured fallback provider chains when primary provider fails
 * - Duplicate rapid request protection (`dedupWindowMs`)
 * - Request timeout guards (`requestTimeoutMs`)
 * - Usage and error telemetry per module
 * - Clean `CancellationException` propagation
 */
class AIOrchestrator(
    private val providers: Map<AIType, AIProvider>,
    private val fallbackProviders: Map<AIType, List<AIProvider>> = emptyMap(),
    maxConcurrentRequests: Int = 2,
    private val maxRetries: Int = 2,
    private val retryBaseDelayMs: Long = 1000L,
    private val requestTimeoutMs: Long = 60_000L,
    private val dedupWindowMs: Long = 1_200L
) {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO
    )

    private val semaphore = Semaphore(maxConcurrentRequests.coerceAtLeast(1))
    private val activeCounter = AtomicInteger(0)
    private val recentRequestTimestamps = ConcurrentHashMap<String, Long>()
    private val circuitBreakers = ConcurrentHashMap<String, ServiceCircuitBreaker>()

    private fun breakerFor(providerKey: String): ServiceCircuitBreaker =
        circuitBreakers.computeIfAbsent(providerKey) { ServiceCircuitBreaker() }

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _activeJobCount = MutableStateFlow(0)
    val activeJobCount: StateFlow<Int> = _activeJobCount.asStateFlow()

    private val _activeTypes = MutableStateFlow<Set<AIType>>(emptySet())
    val activeTypes: StateFlow<Set<AIType>> = _activeTypes.asStateFlow()

    private val _moduleStates = MutableStateFlow(
        AIType.entries.associateWith { ModuleJobState() }
    )
    val moduleStates: StateFlow<Map<AIType, ModuleJobState>> = _moduleStates.asStateFlow()

    private val typeLock = Any()

    fun isModuleLoading(type: AIType): Boolean = _moduleStates.value[type]?.isLoading == true

    private fun markActive(type: AIType) {
        val globalCount = activeCounter.incrementAndGet()
        _activeJobCount.value = globalCount
        _loading.value = globalCount > 0
        synchronized(typeLock) {
            _moduleStates.update { current ->
                val prev = current[type] ?: ModuleJobState()
                val nextActive = prev.activeCount + 1
                current + (type to prev.copy(
                    isLoading = nextActive > 0,
                    activeCount = nextActive,
                    totalRequests = prev.totalRequests + 1
                ))
            }
            _activeTypes.value = _moduleStates.value.filterValues { it.activeCount > 0 }.keys
        }
    }

    private fun markFinished(type: AIType, success: Boolean, errorMessage: String?) {
        val globalCount = activeCounter.decrementAndGet().coerceAtLeast(0)
        _activeJobCount.value = globalCount
        _loading.value = globalCount > 0
        synchronized(typeLock) {
            _moduleStates.update { current ->
                val prev = current[type] ?: ModuleJobState()
                val nextActive = (prev.activeCount - 1).coerceAtLeast(0)
                current + (type to prev.copy(
                    isLoading = nextActive > 0,
                    activeCount = nextActive,
                    totalFailures = if (success) prev.totalFailures else prev.totalFailures + 1,
                    lastError = if (success) null else errorMessage,
                    lastSuccessAtMs = if (success) System.currentTimeMillis() else prev.lastSuccessAtMs
                ))
            }
            _activeTypes.value = _moduleStates.value.filterValues { it.activeCount > 0 }.keys
        }
    }

    private fun isDuplicateRapidRequest(request: AIRequest): Boolean {
        if (dedupWindowMs <= 0L) return false
        val dedupKey = "${request.type.name}|${request.prompt.trim().lowercase()}|${request.metadata["mode"].orEmpty()}"
        val now = System.currentTimeMillis()
        val prev = recentRequestTimestamps.put(dedupKey, now)
        if (recentRequestTimestamps.size > 64) {
            recentRequestTimestamps.entries.removeIf { now - it.value > dedupWindowMs * 4 }
        }
        return prev != null && (now - prev) < dedupWindowMs
    }

    suspend fun generate(request: AIRequest): AIResult {
        if (request.metadata["allowDuplicate"] != "true" && isDuplicateRapidRequest(request)) {
            return AIResult(
                success = false,
                error = "Duplicate request skipped. Please wait a moment.",
                attemptsUsed = 0
            )
        }

        return semaphore.withPermit {
            val startedMs = System.currentTimeMillis()
            markActive(request.type)
            var finalSuccess = false
            var finalError: String? = null

            try {
                val providerChain = buildList {
                    providers[request.type]?.let { add(it) }
                    fallbackProviders[request.type]?.forEach { add(it) }
                }
                if (providerChain.isEmpty()) {
                    finalError = "Provider not configured"
                    return@withPermit AIResult(
                        success = false,
                        error = finalError,
                        attemptsUsed = 0,
                        elapsedMs = System.currentTimeMillis() - startedMs
                    )
                }

                var totalAttempts = 0
                var lastResult = AIResult(success = false, error = "Generation failed")

                for ((index, provider) in providerChain.withIndex()) {
                    val breakerKey = "${request.type.name}:${provider.providerName}:$index"
                    val breaker = breakerFor(breakerKey)
                    val hasFallbackRemaining = index < providerChain.lastIndex
                    if (!breaker.allowRequest() && hasFallbackRemaining) {
                        lastResult = AIResult(
                            success = false,
                            error = "${provider.providerName} temporarily paused; failing over",
                            providerUsed = provider.providerName
                        )
                        continue
                    }

                    var providerAttempt = 0
                    while (providerAttempt <= maxRetries) {
                        if (providerAttempt > 0) {
                            // Exponential backoff: base * 2^(attempt-1)
                            val backoffMs = retryBaseDelayMs * (1L shl (providerAttempt - 1).coerceAtMost(4))
                            delay(backoffMs)
                        }
                        totalAttempts++
                        lastResult = try {
                            withTimeout(requestTimeoutMs) {
                                provider.generate(request)
                            }
                        } catch (e: TimeoutCancellationException) {
                            AIResult(
                                success = false,
                                error = "Request timed out after ${requestTimeoutMs / 1000}s",
                                providerUsed = provider.providerName
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            AIResult(
                                success = false,
                                error = e.message ?: "Generation failed",
                                providerUsed = provider.providerName
                            )
                        }
                        if (lastResult.success) {
                            breaker.recordSuccess()
                            finalSuccess = true
                            return@withPermit lastResult.copy(
                                attemptsUsed = totalAttempts,
                                elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L),
                                providerUsed = lastResult.providerUsed ?: provider.providerName
                            )
                        }
                        breaker.recordFailure()
                        providerAttempt++
                    }
                }

                finalError = lastResult.error ?: "Generation failed"
                lastResult.copy(
                    attemptsUsed = totalAttempts.coerceAtLeast(1),
                    elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                finalError = e.message ?: "Generation failed"
                AIResult(
                    success = false,
                    error = finalError,
                    elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
                )
            } finally {
                markFinished(request.type, finalSuccess, finalError)
            }
        }
    }

    /**
     * Runs a strongly-typed streaming or media generation pipeline under the orchestrator's
     * concurrency semaphore and isolated per-module state tracking.
     */
    suspend fun <T> runManaged(
        type: AIType,
        block: suspend () -> T
    ): T = semaphore.withPermit {
        markActive(type)
        var ok = false
        var errMsg: String? = null
        try {
            val out = block()
            ok = true
            out
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errMsg = e.localizedMessage ?: e.message
            throw e
        } finally {
            markFinished(type, ok, errMsg)
        }
    }

    fun launchGenerate(
        request: AIRequest,
        onResult: (AIResult) -> Unit
    ): Job = scope.launch {
        val res = generate(request)
        onResult(res)
    }

    fun shutdown() {
        scope.cancel()
        activeCounter.set(0)
        _activeJobCount.value = 0
        _loading.value = false
        synchronized(typeLock) {
            _activeTypes.value = emptySet()
            _moduleStates.value = AIType.entries.associateWith { ModuleJobState() }
        }
    }

    companion object {
        fun createDefault(
            context: Context,
            geminiAiService: GeminiAiService = GeminiAiService(),
            thirdPartyMediaAi: ThirdPartyMediaAiService = ThirdPartyMediaAiService(geminiAiService)
        ): AIOrchestrator {
            val appContext = context.applicationContext
            val promptEngine = PromptIntelligenceEngine()
            val multiEngineChat = MultiEngineChatService(geminiAiService)
            val imageIntelligence = ImageIntelligenceEngine(
                promptEngine = promptEngine,
                mediaProvider = thirdPartyMediaAi
            )
            val videoIntelligence = VideoIntelligenceEngine(promptEngine = promptEngine)

            return AIOrchestrator(
                providers = mapOf(
                    AIType.CHAT to ChatEngine(multiEngineChat),
                    AIType.IMAGE to ImageEngine(appContext, imageIntelligence),
                    AIType.VIDEO to VideoEngine(geminiAiService, videoIntelligence),
                    AIType.VOICE to VoiceEngine(appContext, geminiAiService)
                )
            )
        }
    }
}
