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
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "MultiEngineChatService"
private const val CONNECT_TIMEOUT_MS = 4_000
private const val READ_TIMEOUT_MS = 8_000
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

    private fun configuredKey(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.endsWith("_DEFAULT_VALUE")) return null
        return trimmed
    }

    private val openAiKey: String? get() = configuredKey(BuildConfig.OPENAI_API_KEY)
    private val anthropicKey: String? get() = configuredKey(BuildConfig.ANTHROPIC_API_KEY)
    private val blackboxKey: String? get() = configuredKey(BuildConfig.BLACKBOX_API_KEY)
    private val openRouterKey: String? get() = configuredKey(BuildConfig.OPENROUTER_API_KEY)
    private val pollinationsKey: String? get() = configuredKey(BuildConfig.POLLINATIONS_API_KEY)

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
                "You are a master visual AI Prompt Director. Transform rough ideas into vivid, production-ready photo or video prompts with subject, framing, lighting, palette, lens, and atmosphere. $langNote"
            ChatWorkspaceMode.CHAT -> when (engine) {
                ChatAiEngine.BLACKBOX ->
                    "You are Blackbox Coding & Universal AI inside Suyog AI Studio. Answer EVERY question the user asks—coding, debugging, math, science, general knowledge, writing, tech, or daily help—with crisp, accurate, ready-to-use solutions and clean code blocks when relevant. $langNote"
                else ->
                    "You are Suyog AI Studio, a universal all-topic AI assistant. Answer EVERY question the user asks completely and accurately—general knowledge, coding, study, math, science, writing, business, daily life, tech help, or creative ideas. $langNote"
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

        val liveWeb = if (mode == ChatWorkspaceMode.CHAT) {
            runCatchingNonCancel { LiveWebSearchService.searchQuickContext(userPrompt) }
        } else {
            null
        }
        val webContextBlock = liveWeb?.toPromptContextBlock()?.takeIf { it.isNotBlank() }
        val webSuffix = if (webContextBlock != null) " · Live Web" else ""
        val baseSystemInstruction = systemPromptFor(mode, engine, preferredLanguage)
        val enrichedSystemInstruction = if (webContextBlock != null) {
            "$baseSystemInstruction\n\n$webContextBlock"
        } else {
            baseSystemInstruction
        }

        val rawResult = when (engine) {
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
                res.copy(modelUsed = "Gemini · ${res.modelUsed}")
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

        // 1. If user explicitly configured Blackbox / OpenAI / Anthropic keys, prefer specialized engine
        if (isCodingQuery && blackboxKey != null) {
            runCatchingNonCancel {
                callBlackboxApi(blackboxKey!!, systemInstruction, history, userPrompt)
            }?.let { result ->
                onChunk(result.text)
                return result
            }
        }
        if (openAiKey != null) {
            runCatchingNonCancel {
                callOpenAiCompatible(
                    endpoint = "https://api.openai.com/v1/chat/completions",
                    apiKey = openAiKey,
                    model = "gpt-4o-mini",
                    systemInstruction = systemInstruction,
                    history = history,
                    userPrompt = userPrompt,
                    displayLabel = "ChatGPT · gpt-4o-mini"
                )
            }?.let { result ->
                onChunk(result.text)
                return result
            }
        }
        if (anthropicKey != null) {
            runCatchingNonCancel {
                callAnthropicApi(anthropicKey!!, systemInstruction, history, userPrompt)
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
                delay(1_800L)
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
        openAiKey?.let { key ->
            runCatchingNonCancel {
                callOpenAiCompatible(
                    endpoint = "https://api.openai.com/v1/chat/completions",
                    apiKey = key,
                    model = "gpt-4o-mini",
                    systemInstruction = systemInstruction,
                    history = history,
                    userPrompt = userPrompt,
                    displayLabel = "ChatGPT · gpt-4o-mini"
                )
            }?.let { res ->
                onChunk(res.text)
                return res
            }
        }

        openRouterKey?.let { key ->
            runCatchingNonCancel {
                callOpenAiCompatible(
                    endpoint = "https://openrouter.ai/api/v1/chat/completions",
                    apiKey = key,
                    model = "openai/gpt-4o-mini",
                    systemInstruction = systemInstruction,
                    history = history,
                    userPrompt = userPrompt,
                    displayLabel = "ChatGPT · OpenRouter"
                )
            }?.let { res ->
                onChunk(res.text)
                return res
            }
        }

        // Keyless third-party OpenAI-compatible gateway -> fallback to Gemini if unreachable
        return tryThirdPartyOpenCascade(
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            preferredModel = "openai",
            labelPrefix = "ChatGPT · 3P Gateway",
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
            runCatchingNonCancel {
                callOpenAiCompatible(
                    endpoint = "https://openrouter.ai/api/v1/chat/completions",
                    apiKey = key,
                    model = "anthropic/claude-3.5-haiku",
                    systemInstruction = systemInstruction,
                    history = history,
                    userPrompt = userPrompt,
                    displayLabel = "Claude · OpenRouter"
                )
            }?.let { res ->
                onChunk(res.text)
                return res
            }
        }

        return tryThirdPartyOpenCascade(
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            preferredModel = "claude-hybridspace",
            labelPrefix = "Claude · 3P Gateway",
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
            runCatchingNonCancel {
                callOpenAiCompatible(
                    endpoint = "https://openrouter.ai/api/v1/chat/completions",
                    apiKey = key,
                    model = "deepseek/deepseek-chat",
                    systemInstruction = systemInstruction,
                    history = history,
                    userPrompt = userPrompt,
                    displayLabel = "Blackbox · OpenRouter"
                )
            }?.let { res ->
                onChunk(res.text)
                return res
            }
        }

        return tryThirdPartyOpenCascade(
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            preferredModel = "mistral",
            labelPrefix = "Blackbox · 3P Code AI",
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
            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemInstruction))
                history.takeLast(6).forEach { msg ->
                    val role = if (msg.role == "model") "assistant" else "user"
                    put(JSONObject().put("role", role).put("content", msg.text.take(1200)))
                }
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
            val body = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0.6)
                .put("max_tokens", 700)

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
        withTimeout(30_000L) {
            val messages = JSONArray().apply {
                history.takeLast(10).forEach { msg ->
                    val role = if (msg.role == "model") "assistant" else "user"
                    put(JSONObject().put("role", role).put("content", msg.text.take(2000)))
                }
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
            val body = JSONObject()
                .put("model", "claude-3-5-haiku-latest")
                .put("max_tokens", 1400)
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
            if (text.isEmpty()) throw IllegalStateException("Claude returned an empty response.")
            AiTextResult(text = text, modelUsed = "Claude · claude-3.5-haiku")
        }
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
                    put(JSONObject().put("role", role).put("content", msg.text.take(1800)))
                }
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
            val body = JSONObject()
                .put("messages", messages)
                .put("max_tokens", 1400)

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
