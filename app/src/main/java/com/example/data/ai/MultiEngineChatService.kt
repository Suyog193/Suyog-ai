package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.AppLanguage
import com.example.data.model.ChatAiEngine
import com.example.data.model.ChatMessage
import com.example.data.model.ChatWorkspaceMode
import com.example.data.research.LiveWebSearchService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "MultiEngineChatService"
private const val CONNECT_TIMEOUT_MS = 4_000
private const val READ_TIMEOUT_MS = 8_000
private const val STREAM_READ_TIMEOUT_MS = 35_000
private const val FAST_GATEWAY_TIMEOUT_MS = 6_500L
private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 // 2 MB cap for JSON/text responses

/**
 * Multi-engine universal AI Chatbot router supporting:
 * - Gemini (Firebase AI Logic, keyless multimodal)
 * - ChatGPT (OpenAI REST API via BuildConfig.OPENAI_API_KEY, OpenRouter, or Pollinations OpenAI gateway)
 * - Claude (Anthropic Messages API via BuildConfig.ANTHROPIC_API_KEY, OpenRouter, or Pollinations gateway)
 * - Blackbox AI (Blackbox / coding-specialist gateway via BuildConfig.BLACKBOX_API_KEY, OpenRouter, or open coding model)
 * - Third-Party Open AI (Pollinations Open Text + AI Horde crowdsourced LLM cluster)
 * - Auto All-AI (intelligent automatic routing + failover so every question gets a real answer)
 */
class MultiEngineChatService(
    private val geminiService: GeminiAiService
) {

    init {
        // Reuse persistent HTTP/1.1 & TLS keep-alive connections across AI gateway calls
        runCatching {
            System.setProperty("http.keepAlive", "true")
            System.setProperty("http.maxConnections", "16")
        }
    }

    private fun configuredKey(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.endsWith("_DEFAULT_VALUE")) return null
        return trimmed
    }

    private val openAiKey: String? get() = configuredKey(BuildConfig.OPENAI_API_KEY)
    private val customChatServerUrl: String?
        get() = configuredKey(BuildConfig.CUSTOM_CHAT_SERVER_URL)?.takeIf { isSafePublicHttpsUrl(it) }
    private val anthropicKey: String? get() = configuredKey(BuildConfig.ANTHROPIC_API_KEY)
    private val blackboxKey: String? get() = configuredKey(BuildConfig.BLACKBOX_API_KEY)
    private val emergentKey: String? get() = configuredKey(BuildConfig.EMERGENT_API_KEY)
    private val emergentBaseUrl: String?
        get() = configuredKey(BuildConfig.EMERGENT_API_BASE_URL)?.takeIf { isSafePublicHttpsUrl(it) }
    private val openRouterKey: String? get() = configuredKey(BuildConfig.OPENROUTER_API_KEY)
    private val pollinationsKey: String? get() = configuredKey(BuildConfig.POLLINATIONS_API_KEY)

    private fun isSafePublicHttpsUrl(rawUrl: String): Boolean {
        return runCatching {
            val parsed = URL(rawUrl)
            if (!parsed.protocol.equals("https", ignoreCase = true)) return false
            val host = parsed.host.lowercase()
            if (host.isBlank() ||
                host == "localhost" ||
                host.endsWith(".local") ||
                host == "127.0.0.1" ||
                host == "0.0.0.0" ||
                host == "::1" ||
                host.startsWith("10.") ||
                host.startsWith("192.168.") ||
                host.startsWith("169.254.") ||
                Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\.").containsMatchIn(host)
            ) {
                return false
            }
            true
        }.getOrDefault(false)
    }

    private fun systemPromptFor(
        mode: ChatWorkspaceMode,
        engine: ChatAiEngine,
        language: AppLanguage
    ): String {
        val langNote = if (language == AppLanguage.HINDI) {
            "Reply naturally in Hindi/Hinglish if the user asks in Hindi or Hinglish, and in English if the user asks in English."
        } else {
            "Match the user's language fluently (English, Hindi, or Hinglish)."
        }
        return when (mode) {
            ChatWorkspaceMode.PROMPT_LAB ->
                "You are a master visual AI Prompt Director. Transform rough ideas into faithful, crisp photo or video prompts that keep 100% of the user's exact subject, action, and setting with clear framing, lighting, and atmosphere. $langNote"
            ChatWorkspaceMode.CHAT -> when (engine) {
                ChatAiEngine.BLACKBOX ->
                    "You are Blackbox Coding & Universal AI inside Suyog AI Studio. Give the direct solution immediately with zero fluff, clean copy-pasteable code blocks, and concise explanations across coding, debugging, math, science, and daily help. $langNote"
                else ->
                    "You are Suyog AI Studio, a fast, smart, warm, family-friendly universal AI assistant. Give a direct, helpful answer right in the first sentence with zero filler. Format clearly with short paragraphs or bullet points when helpful across study, coding, math, science, recipes, stories, writing, business, and daily life. $langNote"
            }
        }
    }

    suspend fun streamOrFetchChatTurn(
        engine: ChatAiEngine,
        mode: ChatWorkspaceMode,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap?,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH,
        onChunk: (accumulatedText: String) -> Unit
    ): AiTextResult {
        // Attached photo multimodal analysis always leverages Gemini vision directly for accuracy
        if (attachedImage != null) {
            return geminiService.streamChatTurn(
                mode = mode,
                historyMessages = historyMessages,
                userPrompt = userPrompt,
                attachedImage = attachedImage,
                preferredLanguage = preferredLanguage,
                onChunk = onChunk
            )
        }

        val forceGoogleSearch = engine == ChatAiEngine.GOOGLE_SEARCH
        val liveWeb = if (forceGoogleSearch || (mode == ChatWorkspaceMode.CHAT && LiveWebSearchService.needsLiveWebLookup(userPrompt))) {
            runCatchingNonCancel {
                LiveWebSearchService.searchQuickContext(userPrompt, forceSearch = forceGoogleSearch)
            }
        } else {
            null
        }
        val webContextBlock = liveWeb?.toPromptContextBlock()?.takeIf { it.isNotBlank() }
        val webSuffix = if (webContextBlock != null && !forceGoogleSearch) " · Live Web" else ""
        val baseSystemInstruction = systemPromptFor(mode, engine, preferredLanguage)
        val enrichedSystemInstruction = if (webContextBlock != null) {
            "$baseSystemInstruction\n\n$webContextBlock"
        } else {
            baseSystemInstruction
        }

        val rawResult = when (engine) {
            ChatAiEngine.GOOGLE_SEARCH -> {
                val res = geminiService.streamChatTurn(
                    mode = mode,
                    historyMessages = historyMessages,
                    userPrompt = userPrompt,
                    attachedImage = null,
                    preferredLanguage = preferredLanguage,
                    webContext = webContextBlock,
                    onChunk = onChunk
                )
                val sourceHint = liveWeb?.sourceSummaryLabel()?.takeIf { it.isNotBlank() }
                val label = if (sourceHint != null) "Google Search · $sourceHint" else "Google Search · Google AI"
                res.copy(modelUsed = label)
            }

            ChatAiEngine.GEMINI -> {
                val res = geminiService.streamChatTurn(
                    mode = mode,
                    historyMessages = historyMessages,
                    userPrompt = userPrompt,
                    attachedImage = null,
                    preferredLanguage = preferredLanguage,
                    webContext = webContextBlock,
                    onChunk = onChunk
                )
                res.copy(modelUsed = "Google AI Ultra · ${res.modelUsed}")
            }

            ChatAiEngine.CHATGPT -> {
                tryChatGptCascade(
                    systemInstruction = enrichedSystemInstruction,
                    history = historyMessages,
                    userPrompt = userPrompt,
                    mode = mode,
                    preferredLanguage = preferredLanguage,
                    webContext = webContextBlock,
                    onChunk = onChunk
                )
            }

            ChatAiEngine.CLAUDE -> {
                tryClaudeCascade(
                    systemInstruction = enrichedSystemInstruction,
                    history = historyMessages,
                    userPrompt = userPrompt,
                    mode = mode,
                    preferredLanguage = preferredLanguage,
                    webContext = webContextBlock,
                    onChunk = onChunk
                )
            }

            ChatAiEngine.BLACKBOX -> {
                tryBlackboxCascade(
                    systemInstruction = enrichedSystemInstruction,
                    history = historyMessages,
                    userPrompt = userPrompt,
                    mode = mode,
                    preferredLanguage = preferredLanguage,
                    webContext = webContextBlock,
                    onChunk = onChunk
                )
            }

            ChatAiEngine.EMERGENT -> {
                tryEmergentCascade(
                    systemInstruction = enrichedSystemInstruction,
                    history = historyMessages,
                    userPrompt = userPrompt,
                    mode = mode,
                    preferredLanguage = preferredLanguage,
                    webContext = webContextBlock,
                    onChunk = onChunk
                )
            }

            ChatAiEngine.THIRD_PARTY -> {
                tryThirdPartyOpenCascade(
                    systemInstruction = enrichedSystemInstruction,
                    history = historyMessages,
                    userPrompt = userPrompt,
                    preferredModel = "openai",
                    labelPrefix = "3P Open AI",
                    mode = mode,
                    preferredLanguage = preferredLanguage,
                    webContext = webContextBlock,
                    onChunk = onChunk
                )
            }

            ChatAiEngine.AUTO -> {
                tryAutoSmartRouter(
                    systemInstruction = enrichedSystemInstruction,
                    history = historyMessages,
                    userPrompt = userPrompt,
                    mode = mode,
                    preferredLanguage = preferredLanguage,
                    webContext = webContextBlock,
                    onChunk = onChunk
                )
            }
        }
        return rawResult.copy(modelUsed = "${rawResult.modelUsed}$webSuffix")
    }

    private suspend fun tryAutoSmartRouter(
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        mode: ChatWorkspaceMode,
        preferredLanguage: AppLanguage,
        webContext: String?,
        onChunk: (String) -> Unit
    ): AiTextResult {
        val lower = userPrompt.lowercase()
        val isCodingQuery = CODING_HINTS.any { it in lower }

        // 1. If user configured flagship third-party keys (Blackbox, Emergent, OpenAI, Anthropic), use top variants
        val activeBlackboxKey = blackboxKey
        if (isCodingQuery && activeBlackboxKey != null) {
            runCatchingNonCancel {
                callBlackboxApi(activeBlackboxKey, systemInstruction, history, userPrompt)
            }?.let { result ->
                onChunk(result.text)
                return result
            }
        }
        val activeEmergentKey = emergentKey
        val activeEmergentBaseUrl = emergentBaseUrl
        if (isCodingQuery && activeEmergentKey != null && activeEmergentBaseUrl != null) {
            runCatchingNonCancel {
                callEmergentApi(activeEmergentBaseUrl, activeEmergentKey, systemInstruction, history, userPrompt)
            }?.let { result ->
                onChunk(result.text)
                return result
            }
        }
        val activeCustomServer = customChatServerUrl
        if (activeCustomServer != null) {
            runCatchingNonCancel {
                streamCustomExpressChatServer(
                    baseOrEndpointUrl = activeCustomServer,
                    systemInstruction = systemInstruction,
                    history = history,
                    userPrompt = userPrompt,
                    onChunk = onChunk
                )
            }?.let { return it }
        }
        val activeOpenAiKey = openAiKey
        if (activeOpenAiKey != null) {
            for (modelId in listOf("gpt-4.1", "gpt-5", "gpt-4o")) {
                runCatchingNonCancel {
                    streamOpenAiCompatible(
                        endpoint = "https://api.openai.com/v1/chat/completions",
                        apiKey = activeOpenAiKey,
                        model = modelId,
                        systemInstruction = systemInstruction,
                        history = history,
                        userPrompt = userPrompt,
                        displayLabel = "ChatGPT Ultra · $modelId",
                        onChunk = onChunk
                    )
                }?.let { return it }
            }
        }
        val activeAnthropicKey = anthropicKey
        if (activeAnthropicKey != null) {
            runCatchingNonCancel {
                callAnthropicApi(activeAnthropicKey, systemInstruction, history, userPrompt)
            }?.let { result ->
                onChunk(result.text)
                return result
            }
        }

        // 2. Smart fast-hedged streaming: Gemini starts immediately; if no first token arrives within 2.2s
        //    (or Gemini fails/times out), 3P OpenAI gateway runs in parallel so the user gets a real reply fast!
        return coroutineScope {
            val winnerChannel = Channel<AiTextResult?>(capacity = 2)
            val geminiStartedStreaming = AtomicBoolean(false)
            val winnerChosen = AtomicBoolean(false)

            val geminiJob = launch {
                val res = try {
                    val out = geminiService.streamChatTurn(
                        mode = mode,
                        historyMessages = history,
                        userPrompt = userPrompt,
                        attachedImage = null,
                        preferredLanguage = preferredLanguage,
                        webContext = webContext,
                        onChunk = { accumulated ->
                            if (!winnerChosen.get()) {
                                geminiStartedStreaming.set(true)
                                onChunk(accumulated)
                            }
                        }
                    )
                    out.copy(modelUsed = "Auto · Gemini")
                } catch (e: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    Log.w(TAG, "Auto router Gemini timed out; handing off to 3P failover", e)
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Auto router Gemini failed; handing off to 3P failover", e)
                    null
                }
                winnerChannel.trySend(res)
            }

            val hedgeJob = launch {
                // Wait briefly so fast Gemini streams win with zero wasted network calls
                delay(1_450L)
                if (geminiStartedStreaming.get() || winnerChosen.get()) {
                    winnerChannel.trySend(null)
                    return@launch
                }
                val fallback = runCatchingNonCancel {
                    callThirdPartyTextOnly(
                        systemInstruction = systemInstruction,
                        history = history,
                        userPrompt = userPrompt,
                        preferredModel = if (isCodingQuery) "mistral" else "openai",
                        labelPrefix = "Auto · 3P AI"
                    )
                }
                winnerChannel.trySend(fallback)
            }

            var chosen: AiTextResult? = null
            try {
                val first = winnerChannel.receive()
                if (first != null) {
                    winnerChosen.set(true)
                    chosen = first
                } else {
                    val second = winnerChannel.receive()
                    if (second != null) {
                        winnerChosen.set(true)
                        chosen = second
                    }
                }
            } finally {
                geminiJob.cancel()
                hedgeJob.cancel()
                winnerChannel.close()
            }

            if (chosen != null) {
                onChunk(chosen.text)
                return@coroutineScope chosen
            }

            // Final direct 3P recovery attempt (including AI Horde cluster) before giving up
            val emergency = callThirdPartyTextOnly(
                systemInstruction = systemInstruction,
                history = history,
                userPrompt = userPrompt,
                preferredModel = if (isCodingQuery) "mistral" else "openai",
                labelPrefix = "Auto · 3P AI",
                allowAiHordeFallback = true
            )
            onChunk(emergency.text)
            emergency
        }
    }

    private suspend fun tryChatGptCascade(
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        mode: ChatWorkspaceMode,
        preferredLanguage: AppLanguage,
        webContext: String?,
        onChunk: (String) -> Unit
    ): AiTextResult {
        customChatServerUrl?.let { serverUrl ->
            runCatchingNonCancel {
                streamCustomExpressChatServer(
                    baseOrEndpointUrl = serverUrl,
                    systemInstruction = systemInstruction,
                    history = history,
                    userPrompt = userPrompt,
                    onChunk = onChunk
                )
            }?.let { return it }
        }

        openAiKey?.let { key ->
            for (modelId in listOf("gpt-4.1", "gpt-5", "gpt-4o")) {
                runCatchingNonCancel {
                    streamOpenAiCompatible(
                        endpoint = "https://api.openai.com/v1/chat/completions",
                        apiKey = key,
                        model = modelId,
                        systemInstruction = systemInstruction,
                        history = history,
                        userPrompt = userPrompt,
                        displayLabel = "ChatGPT Ultra · $modelId",
                        onChunk = onChunk
                    )
                }?.let { return it }
            }
        }

        openRouterKey?.let { key ->
            for (modelId in listOf("openai/gpt-5", "openai/gpt-4.1", "openai/gpt-4o")) {
                runCatchingNonCancel {
                    callOpenAiCompatible(
                        endpoint = "https://openrouter.ai/api/v1/chat/completions",
                        apiKey = key,
                        model = modelId,
                        systemInstruction = systemInstruction,
                        history = history,
                        userPrompt = userPrompt,
                        displayLabel = "ChatGPT Ultra · OpenRouter"
                    )
                }?.let { res ->
                    onChunk(res.text)
                    return res
                }
            }
        }

        // Keyless third-party OpenAI-compatible gateway -> fallback to Google AI flagship if unreachable
        return tryThirdPartyOpenCascade(
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            preferredModel = "openai-large",
            labelPrefix = "ChatGPT Ultra · 3P",
            mode = mode,
            preferredLanguage = preferredLanguage,
            webContext = webContext,
            onChunk = onChunk
        )
    }

    private suspend fun tryClaudeCascade(
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        mode: ChatWorkspaceMode,
        preferredLanguage: AppLanguage,
        webContext: String?,
        onChunk: (String) -> Unit
    ): AiTextResult {
        anthropicKey?.let { key ->
            runCatchingNonCancel {
                callAnthropicApi(key, systemInstruction, history, userPrompt)
            }?.let { res ->
                onChunk(res.text)
                return res
            }
        }

        openRouterKey?.let { key ->
            for (modelId in listOf("anthropic/claude-opus-4", "anthropic/claude-sonnet-4")) {
                runCatchingNonCancel {
                    callOpenAiCompatible(
                        endpoint = "https://openrouter.ai/api/v1/chat/completions",
                        apiKey = key,
                        model = modelId,
                        systemInstruction = systemInstruction,
                        history = history,
                        userPrompt = userPrompt,
                        displayLabel = "Claude Opus · OpenRouter"
                    )
                }?.let { res ->
                    onChunk(res.text)
                    return res
                }
            }
        }

        return tryThirdPartyOpenCascade(
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            preferredModel = "claude-hybridspace",
            labelPrefix = "Claude Opus · 3P",
            mode = mode,
            preferredLanguage = preferredLanguage,
            webContext = webContext,
            onChunk = onChunk
        )
    }

    private suspend fun tryBlackboxCascade(
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        mode: ChatWorkspaceMode,
        preferredLanguage: AppLanguage,
        webContext: String?,
        onChunk: (String) -> Unit
    ): AiTextResult {
        blackboxKey?.let { key ->
            runCatchingNonCancel {
                callBlackboxApi(key, systemInstruction, history, userPrompt)
            }?.let { res ->
                onChunk(res.text)
                return res
            }
        }

        openRouterKey?.let { key ->
            for (modelId in listOf("deepseek/deepseek-r1", "deepseek/deepseek-chat")) {
                runCatchingNonCancel {
                    callOpenAiCompatible(
                        endpoint = "https://openrouter.ai/api/v1/chat/completions",
                        apiKey = key,
                        model = modelId,
                        systemInstruction = systemInstruction,
                        history = history,
                        userPrompt = userPrompt,
                        displayLabel = "Blackbox Pro · OpenRouter"
                    )
                }?.let { res ->
                    onChunk(res.text)
                    return res
                }
            }
        }

        return tryThirdPartyOpenCascade(
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            preferredModel = "deepseek-reasoning",
            labelPrefix = "Blackbox Pro · 3P",
            mode = mode,
            preferredLanguage = preferredLanguage,
            webContext = webContext,
            onChunk = onChunk
        )
    }

    private suspend fun tryEmergentCascade(
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        mode: ChatWorkspaceMode,
        preferredLanguage: AppLanguage,
        webContext: String?,
        onChunk: (String) -> Unit
    ): AiTextResult {
        val base = emergentBaseUrl
        val key = emergentKey
        if (base != null && key != null) {
            runCatchingNonCancel {
                callEmergentApi(base, key, systemInstruction, history, userPrompt)
            }?.let { res ->
                onChunk(res.text)
                return res
            }
        }

        openRouterKey?.let { routerKey ->
            for (modelId in listOf("anthropic/claude-opus-4", "openai/gpt-5")) {
                runCatchingNonCancel {
                    callOpenAiCompatible(
                        endpoint = "https://openrouter.ai/api/v1/chat/completions",
                        apiKey = routerKey,
                        model = modelId,
                        systemInstruction = systemInstruction,
                        history = history,
                        userPrompt = userPrompt,
                        displayLabel = "Emergent AI · OpenRouter"
                    )
                }?.let { res ->
                    onChunk(res.text)
                    return res
                }
            }
        }

        return tryThirdPartyOpenCascade(
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            preferredModel = "openai-large",
            labelPrefix = "Emergent AI",
            mode = mode,
            preferredLanguage = preferredLanguage,
            webContext = webContext,
            onChunk = onChunk
        )
    }

    private suspend fun tryThirdPartyOpenCascade(
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        preferredModel: String,
        labelPrefix: String,
        mode: ChatWorkspaceMode,
        preferredLanguage: AppLanguage,
        webContext: String?,
        onChunk: (String) -> Unit
    ): AiTextResult {
        runCatchingNonCancel {
            callThirdPartyTextOnly(
                systemInstruction = systemInstruction,
                history = history,
                userPrompt = userPrompt,
                preferredModel = preferredModel,
                labelPrefix = labelPrefix
            )
        }?.let { res ->
            onChunk(res.text)
            return res
        }

        // Seamless backup via Gemini so user always receives a reliable answer in Chatbot
        val backup = geminiService.streamChatTurn(
            mode = mode,
            historyMessages = history,
            userPrompt = userPrompt,
            attachedImage = null,
            preferredLanguage = preferredLanguage,
            webContext = webContext,
            onChunk = onChunk
        )
        return backup.copy(modelUsed = "$labelPrefix (Gemini Backup)")
    }

    private suspend fun callThirdPartyTextOnly(
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        preferredModel: String,
        labelPrefix: String,
        allowAiHordeFallback: Boolean = false
    ): AiTextResult {
        // 1. Pollinations OpenAI-compatible endpoint (with optional API key if provided)
        val pollinationsEndpoints = buildList {
            if (pollinationsKey != null) {
                add("https://gen.pollinations.ai/v1/chat/completions" to pollinationsKey)
            }
            add("https://text.pollinations.ai/openai" to pollinationsKey)
        }

        for ((endpoint, key) in pollinationsEndpoints) {
            runCatchingNonCancel {
                withTimeout(FAST_GATEWAY_TIMEOUT_MS) {
                    callOpenAiCompatible(
                        endpoint = endpoint,
                        apiKey = key,
                        model = preferredModel,
                        systemInstruction = systemInstruction,
                        history = history,
                        userPrompt = userPrompt,
                        displayLabel = "$labelPrefix · $preferredModel"
                    )
                }
            }?.let { return it }
        }

        // 2. Fast lightweight GET fallback
        runCatchingNonCancel {
            withTimeout(FAST_GATEWAY_TIMEOUT_MS) {
                callPollinationsSimpleText(systemInstruction, userPrompt, labelPrefix)
            }
        }?.let { return it }

        // 3. Optional AI Horde crowdsourced LLM cluster fallback so users never get stuck
        if (allowAiHordeFallback) {
            runCatchingNonCancel {
                callAiHordeText(systemInstruction, userPrompt, labelPrefix)
            }?.let { return it }
        }

        throw IllegalStateException("AI gateway busy. Please tap Send again or switch engine.")
    }

    /**
     * Streams live text/plain (or SSE/JSON) responses from a custom Express `/api/chat` backend:
     *   POST /api/chat { "messages": [ { "role": "...", "content": "..." } ] }
     */
    private suspend fun streamCustomExpressChatServer(
        baseOrEndpointUrl: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        onChunk: (String) -> Unit
    ): AiTextResult = withContext(Dispatchers.IO) {
        withTimeout(45_000L) {
            val endpoint = resolveExpressChatEndpoint(baseOrEndpointUrl)
            require(isSafePublicHttpsUrl(endpoint)) { "Custom chat server must use a public HTTPS URL." }
            val body = JSONObject().put(
                "messages",
                buildChatMessagesJson(systemInstruction, history, userPrompt)
            )
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = STREAM_READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "text/plain, text/event-stream, application/json")
                setRequestProperty("User-Agent", "SuyogAIStudio/${BuildConfig.VERSION_NAME}")
            }
            try {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Custom AI server HTTP $code")
                }
                val contentType = conn.contentType.orEmpty().lowercase()
                if (contentType.contains("application/json")) {
                    val raw = readBoundedString(conn.inputStream)
                    val text = parseOpenAiCompatibleText(raw)
                        ?: runCatching { JSONObject(raw).optString("content").trim().ifBlank { JSONObject(raw).optString("text").trim() } }.getOrNull()
                        ?: throw IllegalStateException("Empty JSON response from custom AI server")
                    onChunk(text)
                    return@withTimeout AiTextResult(text = text, modelUsed = "Custom AI Server · gpt-4.1")
                }

                val accumulated = StringBuilder()
                val charBuf = CharArray(512)
                var totalChars = 0
                InputStreamReader(conn.inputStream, Charsets.UTF_8).use { reader ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = reader.read(charBuf)
                        if (count == -1) break
                        totalChars += count
                        if (totalChars > MAX_RESPONSE_BYTES / 2) {
                            throw IllegalStateException("Streamed response exceeded size limit.")
                        }
                        accumulated.append(charBuf, 0, count)
                        if (accumulated.isNotEmpty()) {
                            onChunk(accumulated.toString())
                        }
                    }
                }
                val finalText = accumulated.toString().trim()
                if (finalText.isEmpty() || finalText.startsWith("<!DOCTYPE", ignoreCase = true) || finalText.startsWith("<html", ignoreCase = true)) {
                    throw IllegalStateException("Invalid response from custom AI server")
                }
                AiTextResult(text = finalText, modelUsed = "Custom AI Server · gpt-4.1")
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Streams token-by-token responses from OpenAI-compatible SSE endpoints (`stream: true`),
     * with automatic fallback to standard JSON parsing if the server returns `application/json`.
     */
    private suspend fun streamOpenAiCompatible(
        endpoint: String,
        apiKey: String?,
        model: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        displayLabel: String,
        onChunk: (String) -> Unit
    ): AiTextResult = withContext(Dispatchers.IO) {
        withTimeout(45_000L) {
            require(endpoint.startsWith("https://")) { "Only HTTPS endpoints are permitted." }
            val body = JSONObject()
                .put("model", model)
                .put("messages", buildChatMessagesJson(systemInstruction, history, userPrompt))
                .put("temperature", 0.6)
                .put("max_tokens", 1024)
                .put("stream", true)

            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = STREAM_READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "text/event-stream, application/json")
                setRequestProperty("User-Agent", "SuyogAIStudio/${BuildConfig.VERSION_NAME}")
                if (!apiKey.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
                if (endpoint.contains("openrouter.ai")) {
                    setRequestProperty("X-Title", "Suyog AI Studio")
                }
            }
            try {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code from ${URL(endpoint).host}")
                }
                val contentType = conn.contentType.orEmpty().lowercase()
                if (contentType.contains("application/json")) {
                    val raw = readBoundedString(conn.inputStream)
                    val parsed = parseOpenAiCompatibleText(raw)
                        ?: throw IllegalStateException("Empty response from $displayLabel")
                    onChunk(parsed)
                    return@withTimeout AiTextResult(text = parsed, modelUsed = displayLabel)
                }

                val accumulated = StringBuilder()
                var totalBytes = 0
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        totalBytes += line.length
                        if (totalBytes > MAX_RESPONSE_BYTES) {
                            throw IllegalStateException("Streamed response exceeded size limit.")
                        }
                        val delta = parseOpenAiSseDelta(line)
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            onChunk(accumulated.toString())
                        }
                    }
                }
                val finalText = accumulated.toString().trim()
                if (finalText.isEmpty()) {
                    throw IllegalStateException("Empty SSE stream from $displayLabel")
                }
                AiTextResult(text = finalText, modelUsed = displayLabel)
            } finally {
                conn.disconnect()
            }
        }
    }

    private suspend fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String?,
        model: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        displayLabel: String
    ): AiTextResult = withContext(Dispatchers.IO) {
        withTimeout(9_000L) {
            val messages = buildChatMessagesJson(systemInstruction, history, userPrompt)
            val body = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0.6)
                .put("max_tokens", 1024)

            val headers = buildMap {
                put("Content-Type", "application/json")
                put("Accept", "application/json")
                put("User-Agent", "SuyogAIStudio/${BuildConfig.VERSION_NAME}")
                if (!apiKey.isNullOrBlank()) {
                    put("Authorization", "Bearer $apiKey")
                }
                if (endpoint.contains("openrouter.ai")) {
                    put("X-Title", "Suyog AI Studio")
                }
            }

            val raw = postJson(endpoint, body.toString(), headers)
            val parsed = parseOpenAiCompatibleText(raw)
                ?: throw IllegalStateException("Empty response from $displayLabel")
            AiTextResult(text = parsed, modelUsed = displayLabel)
        }
    }

    private suspend fun callAnthropicApi(
        apiKey: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String
    ): AiTextResult = withContext(Dispatchers.IO) {
        withTimeout(32_000L) {
            val messages = JSONArray().apply {
                history.takeLast(10).forEach { msg ->
                    val role = if (msg.role == "model") "assistant" else "user"
                    put(JSONObject().put("role", role).put("content", msg.text.take(2400)))
                }
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
            var lastError: Exception? = null
            for (claudeModel in listOf("claude-opus-4-20250514", "claude-sonnet-4-20250514")) {
                try {
                    val body = JSONObject()
                        .put("model", claudeModel)
                        .put("max_tokens", 2048)
                        .put("system", systemInstruction)
                        .put("messages", messages)

                    val raw = postJson(
                        endpoint = "https://api.anthropic.com/v1/messages",
                        jsonBody = body.toString(),
                        headers = mapOf(
                            "Content-Type" to "application/json",
                            "x-api-key" to apiKey,
                            "anthropic-version" to "2023-06-01",
                            "User-Agent" to "SuyogAIStudio/${BuildConfig.VERSION_NAME}"
                        )
                    )
                    val root = JSONObject(raw)
                    val contentArray = root.optJSONArray("content")
                    val text = buildString {
                        if (contentArray != null) {
                            for (i in 0 until contentArray.length()) {
                                val part = contentArray.optJSONObject(i)
                                if (part?.optString("type") == "text") {
                                    append(part.optString("text"))
                                }
                            }
                        }
                    }.trim()
                    if (text.isNotEmpty()) {
                        val badge = if (claudeModel.contains("opus")) "Claude Opus 4" else "Claude Sonnet 4"
                        return@withTimeout AiTextResult(text = text, modelUsed = badge)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw (lastError ?: IllegalStateException("Claude returned an empty response."))
        }
    }

    private suspend fun callEmergentApi(
        baseUrl: String,
        apiKey: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String
    ): AiTextResult {
        val cleanBase = baseUrl.trimEnd('/')
        val endpoint = if (cleanBase.endsWith("/chat/completions")) {
            cleanBase
        } else if (cleanBase.endsWith("/v1")) {
            "$cleanBase/chat/completions"
        } else {
            "$cleanBase/v1/chat/completions"
        }
        var lastError: Exception? = null
        for (modelId in listOf("gpt-5", "claude-opus-4-20250514", "gpt-4.1")) {
            try {
                return callOpenAiCompatible(
                    endpoint = endpoint,
                    apiKey = apiKey,
                    model = modelId,
                    systemInstruction = systemInstruction,
                    history = history,
                    userPrompt = userPrompt,
                    displayLabel = "Emergent AI · $modelId"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw (lastError ?: IllegalStateException("Emergent AI endpoint returned an empty response."))
    }

    private suspend fun callBlackboxApi(
        apiKey: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String
    ): AiTextResult = withContext(Dispatchers.IO) {
        withTimeout(30_000L) {
            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemInstruction))
                history.takeLast(8).forEach { msg ->
                    val role = if (msg.role == "model") "assistant" else "user"
                    put(JSONObject().put("role", role).put("content", msg.text.take(2000)))
                }
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
            val body = JSONObject()
                .put("model", "blackboxai-pro")
                .put("messages", messages)
                .put("max_tokens", 2048)

            val raw = postJson(
                endpoint = "https://api.blackbox.ai/api/chat",
                jsonBody = body.toString(),
                headers = mapOf(
                    "Content-Type" to "application/json",
                    "Authorization" to "Bearer $apiKey",
                    "User-Agent" to "SuyogAIStudio/${BuildConfig.VERSION_NAME}"
                )
            )
            val parsed = parseOpenAiCompatibleText(raw)
                ?: raw.trim().takeIf { it.isNotEmpty() && !it.startsWith("<") }
                ?: throw IllegalStateException("Blackbox AI returned an empty response.")
            AiTextResult(text = parsed, modelUsed = "Blackbox AI")
        }
    }

    private suspend fun callPollinationsSimpleText(
        systemInstruction: String,
        userPrompt: String,
        labelPrefix: String
    ): AiTextResult = withContext(Dispatchers.IO) {
        withTimeout(20_000L) {
            val combined = "$systemInstruction\n\nUser: $userPrompt".take(1200)
            val encoded = URLEncoder.encode(combined, "UTF-8").replace("+", "%20")
            val endpoint = "https://text.pollinations.ai/$encoded?model=openai"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "text/plain")
                setRequestProperty("User-Agent", "SuyogAIStudio/${BuildConfig.VERSION_NAME}")
                pollinationsKey?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Pollinations text HTTP $code")
                }
                val text = readBoundedString(conn.inputStream).trim()
                if (text.isEmpty() || text.startsWith("<!DOCTYPE", ignoreCase = true) || text.startsWith("<html", ignoreCase = true)) {
                    throw IllegalStateException("Invalid Pollinations text payload")
                }
                AiTextResult(text = text, modelUsed = "$labelPrefix · Pollinations")
            } finally {
                conn.disconnect()
            }
        }
    }

    private suspend fun callAiHordeText(
        systemInstruction: String,
        userPrompt: String,
        labelPrefix: String
    ): AiTextResult = withContext(Dispatchers.IO) {
        withTimeout(38_000L) {
            val promptBlock = """
                ### System:
                $systemInstruction

                ### User:
                $userPrompt

                ### Assistant:
            """.trimIndent()

            val payload = JSONObject()
                .put("prompt", promptBlock)
                .put(
                    "params",
                    JSONObject()
                        .put("max_length", 384)
                        .put("max_context_length", 2048)
                        .put("temperature", 0.7)
                )

            val submitRaw = postJson(
                endpoint = "https://aihorde.net/api/v2/generate/text/async",
                jsonBody = payload.toString(),
                headers = mapOf(
                    "Content-Type" to "application/json",
                    "apikey" to "0000000000",
                    "Client-Agent" to "SuyogAIStudio:${BuildConfig.VERSION_NAME}:android"
                )
            )
            val jobId = JSONObject(submitRaw).optString("id").trim()
            if (jobId.isEmpty()) throw IllegalStateException("AI Horde text job did not return an ID.")

            repeat(16) {
                currentCoroutineContext().ensureActive()
                delay(2_000L)
                val statusRaw = getJson(
                    endpoint = "https://aihorde.net/api/v2/generate/text/status/$jobId",
                    headers = mapOf(
                        "apikey" to "0000000000",
                        "Client-Agent" to "SuyogAIStudio:${BuildConfig.VERSION_NAME}:android"
                    )
                )
                val statusJson = JSONObject(statusRaw)
                if (statusJson.optBoolean("done", false)) {
                    val gens = statusJson.optJSONArray("generations")
                    val first = gens?.optJSONObject(0)
                    val answer = first?.optString("text")?.trim().orEmpty()
                    val modelName = first?.optString("model")?.trim().orEmpty().ifBlank { "AI Horde" }
                    if (answer.isNotEmpty()) {
                        return@withTimeout AiTextResult(
                            text = answer,
                            modelUsed = "$labelPrefix · $modelName"
                        )
                    }
                    throw IllegalStateException("AI Horde text generation returned empty text.")
                }
            }
            throw IllegalStateException("AI Horde text cluster timed out.")
        }
    }

    private suspend inline fun <T> runCatchingNonCancel(block: () -> T): T? {
        return try {
            block()
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Chat engine candidate timed out: ${e.message}")
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Chat engine candidate failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    private fun postJson(endpoint: String, jsonBody: String, headers: Map<String, String>): String {
        require(endpoint.startsWith("https://")) { "Only HTTPS endpoints are permitted." }
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code from ${URL(endpoint).host}")
            }
            readBoundedString(conn.inputStream)
        } finally {
            conn.disconnect()
        }
    }

    private fun getJson(endpoint: String, headers: Map<String, String>): String {
        require(endpoint.startsWith("https://")) { "Only HTTPS endpoints are permitted." }
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code from ${URL(endpoint).host}")
            }
            readBoundedString(conn.inputStream)
        } finally {
            conn.disconnect()
        }
    }

    private fun readBoundedString(stream: InputStream): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        stream.use { input ->
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > MAX_RESPONSE_BYTES) {
                    throw IllegalStateException("Response exceeded size limit.")
                }
                out.write(buf, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        private val CODING_HINTS = listOf(
            "code", "kotlin", "java", "python", "javascript", "html", "css", "sql",
            "bug", "error", "fix", "algorithm", "function", "script", "react", "android", "api"
        )

        fun buildChatMessagesList(
            systemInstruction: String,
            history: List<ChatMessage>,
            userPrompt: String
        ): List<Pair<String, String>> = buildList {
            if (systemInstruction.isNotBlank()) {
                add("system" to systemInstruction)
            }
            history.takeLast(6).forEach { msg ->
                val role = if (msg.role == "model") "assistant" else "user"
                add(role to msg.text.take(1200))
            }
            add("user" to userPrompt)
        }

        fun buildChatMessagesJson(
            systemInstruction: String,
            history: List<ChatMessage>,
            userPrompt: String
        ): JSONArray = JSONArray().apply {
            buildChatMessagesList(systemInstruction, history, userPrompt).forEach { (role, content) ->
                put(JSONObject().put("role", role).put("content", content))
            }
        }

        fun resolveExpressChatEndpoint(baseOrEndpointUrl: String): String {
            val clean = baseOrEndpointUrl.trim().trimEnd('/')
            return if (clean.endsWith("/api/chat", ignoreCase = true)) {
                clean
            } else {
                "$clean/api/chat"
            }
        }

        fun parseOpenAiSseDelta(rawLine: String): String? {
            val trimmed = rawLine.trim()
            if (!trimmed.startsWith("data:")) return null
            val payload = trimmed.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") return null
            val deltaIdx = payload.indexOf("\"delta\"")
            if (deltaIdx < 0) return null
            val contentKeyIdx = payload.indexOf("\"content\"", startIndex = deltaIdx)
            if (contentKeyIdx < 0) return null
            val colonIdx = payload.indexOf(':', startIndex = contentKeyIdx + 9)
            if (colonIdx < 0) return null
            var i = colonIdx + 1
            while (i < payload.length && payload[i].isWhitespace()) i++
            if (i >= payload.length || payload[i] != '"') return null
            i++ // skip opening quote
            val sb = StringBuilder()
            while (i < payload.length) {
                val ch = payload[i]
                if (ch == '"') {
                    return sb.toString().takeIf { it.isNotEmpty() }
                }
                if (ch == '\\' && i + 1 < payload.length) {
                    i++
                    when (val esc = payload[i]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            if (i + 4 < payload.length) {
                                val hex = payload.substring(i + 1, i + 5)
                                hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                i += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
                i++
            }
            return null
        }

        fun parseOpenAiCompatibleText(rawJson: String): String? {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
            val root = JSONObject(trimmed)
            val choices = root.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val first = choices.optJSONObject(0) ?: return null
            val message = first.optJSONObject("message")
            val content = message?.optString("content")?.trim()
                ?: first.optString("text").trim()
            return content.takeIf { it.isNotEmpty() }
        }
    }
}
