package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.BgmMood
import com.example.data.model.CameraMotion
import com.example.data.model.ChatMessage
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.CreativeFreedomLevel
import com.example.data.model.ImageResolutionOption
import com.example.data.model.PromptTarget
import com.example.data.model.SceneDialogueLine
import com.example.data.model.SmartReferenceAnalysis
import com.example.data.model.StoryboardScene
import com.example.data.model.VideoStoryboard
import com.example.data.model.VisualReferenceItem
import com.example.data.model.VoiceTone
import com.example.data.ai.intelligence.ChatComplexityTier
import com.example.data.ai.intelligence.ChatPerformanceOptimizer
import com.example.data.ai.intelligence.PerformanceTelemetryTracker
import com.example.data.research.VisualReferenceSearchService
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val FAST_CHAT_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL_NAME = "gemini-nano-banana-2.1"
private const val FALLBACK_IMAGE_MODEL_NAME = "gemini-3.1-flash-lite-image"

private const val FAST_CHAT_PRIMARY_TIMEOUT_MS = 18_000L
private const val FAST_CHAT_FALLBACK_TIMEOUT_MS = 24_000L
private const val PRIMARY_TIMEOUT_MS = 22_000L
private const val FALLBACK_TIMEOUT_MS = 28_000L
private const val PRIMARY_IMAGE_TIMEOUT_MS = 50_000L
private const val FALLBACK_IMAGE_TIMEOUT_MS = 50_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiTextResult(
    val text: String,
    val modelUsed: String
)

class GeminiAiService {

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        mode: ChatWorkspaceMode,
        maxTokensOverride: Int? = null
    ): GenerativeModel {
        val instructionText = when (mode) {
            ChatWorkspaceMode.CHAT ->
                "You are Suyog AI Studio, a fast, smart, warm, family-friendly AI assistant (like ChatGPT and Gemini). " +
                    "Give the direct, accurate answer right in the first sentence with zero filler or robotic intros. " +
                    "Use clean short paragraphs, numbered steps, or bullet points whenever helpful so answers are effortless to read. " +
                    "Match the user's exact language and style fluently — natural Hinglish if they write Hinglish, clean Hindi if they write Devanagari Hindi, and crisp English if they write English. " +
                    "Be helpful across every topic: study, homework, coding, math, science, daily life, recipes, writing, business, and creative ideas."
            ChatWorkspaceMode.PROMPT_LAB ->
                "You are a master AI Prompt Director inside Suyog AI Studio. Transform rough creative ideas into faithful, crystal-clear photo or video generation prompts that preserve 100% of the user's exact subject, action, and setting while adding clean framing, lighting, lens, and atmosphere."
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(instructionText) },
            generationConfig = generationConfig {
                maxOutputTokens = maxTokensOverride ?: if (mode == ChatWorkspaceMode.CHAT) 4096 else 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )
    }

    private val ultraFastChatModel by lazy {
        createChatModel(
            modelName = FAST_CHAT_MODEL_NAME,
            level = ThinkingLevel.MINIMAL,
            mode = ChatWorkspaceMode.CHAT,
            maxTokensOverride = 900
        )
    }

    private val voiceAssistantFastModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FAST_CHAT_MODEL_NAME,
            systemInstruction = content {
                text(
                    "You are Suyog AI Studio Assistant (सुयोग एआई स्टूडियो असिस्टेंट), a super-fast, warm, family-friendly personal voice assistant. " +
                        "Always identify yourself as Suyog AI Studio when asked. " +
                        "Reply immediately in 1 to 2 short, crisp, natural spoken sentences (under 35 words) in the user's exact language (Hindi, Hinglish, or English). " +
                        "Never use markdown, asterisks, bullet lists, or long intros."
                )
            },
            generationConfig = generationConfig {
                maxOutputTokens = 180
                temperature = 0.6f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val primaryChatModel by lazy {
        createChatModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, ChatWorkspaceMode.CHAT)
    }

    private val fallbackChatModel by lazy {
        createChatModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, ChatWorkspaceMode.CHAT)
    }

    private val primaryPromptLabModel by lazy {
        createChatModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, ChatWorkspaceMode.PROMPT_LAB)
    }

    private val fallbackPromptLabModel by lazy {
        createChatModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, ChatWorkspaceMode.PROMPT_LAB)
    }

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short punchy cinematic title for the video reel"),
            "videoCategory" to Schema.string(description = "Clear genre/type of video (e.g. Action Thriller, Romantic Drama, Comedy Dialogue, Sci-Fi Trailer, Devotional Story, Family Vlog, Nature Documentary)"),
            "storySummary" to Schema.string(description = "1-2 clear sentences explaining what this video is about and what happens across the story"),
            "musicTheme" to Schema.string(description = "Overall soundtrack & background music direction tailored to this video"),
            "styleSummary" to Schema.string(description = "One-sentence summary of lighting, palette, and visual rhythm"),
            "characterBible" to Schema.string(description = "Exact recurring character/subject appearance, clothing, props, and identity rules kept identical across every shot"),
            "visualStyleGuide" to Schema.string(description = "Consistent location architecture, lighting setup, color grading, and lens treatment across all scenes"),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneNumber" to Schema.integer(description = "1-based scene number"),
                        "title" to Schema.string(description = "Short shot title (3-6 words)"),
                        "sceneAction" to Schema.string(description = "Clear description of what is visibly happening in this scene (subject actions, expressions, interaction, environment)"),
                        "visualPrompt" to Schema.string(description = "Detailed original visual generation prompt for this frame incorporating consistent character/clothing/location details"),
                        "caption" to Schema.string(description = "Short on-screen cinematic subtitle or narration line (4-12 words)"),
                        "bgmMood" to Schema.enumeration(
                            values = BgmMood.entries.map { it.wireValue },
                            description = "Background music mood that best suits this exact scene"
                        ),
                        "bgmCue" to Schema.string(description = "Specific instruments/music cue for this scene (e.g. 'Warm piano and soft strings swell')"),
                        "dialogueLines" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "speaker" to Schema.string(description = "Name or role of the subject speaking (e.g. 'Aarav', 'Riya', 'Hero', 'Narrator')"),
                                    "spokenTo" to Schema.string(description = "Name or role of the other subject being spoken to (or 'Audience' if narration)"),
                                    "line" to Schema.string(description = "Natural spoken dialogue line (4-16 words) matching the language and emotion of the scene"),
                                    "voiceTone" to Schema.enumeration(
                                        values = VoiceTone.entries.map { it.wireValue },
                                        description = "Voice tone profile for this speaker"
                                    )
                                ),
                                optionalProperties = listOf("spokenTo", "voiceTone")
                            ),
                            description = "1 to 2 spoken dialogue lines between subjects in this scene"
                        ),
                        "cameraMotion" to Schema.enumeration(
                            values = listOf("ZOOM_IN", "ZOOM_OUT", "PAN_LEFT", "PAN_RIGHT"),
                            description = "Camera movement style for this shot"
                        ),
                        "durationSeconds" to Schema.integer(description = "Shot duration in seconds between 3 and 5")
                    ),
                    optionalProperties = listOf("sceneAction", "bgmMood", "bgmCue", "dialogueLines")
                ),
                description = "Ordered list of video storyboard scenes"
            )
        ),
        optionalProperties = listOf("videoCategory", "storySummary", "musicTheme")
    )

    private val smartReferenceAnalysisSchema = Schema.obj(
        properties = mapOf(
            "relevantIndices" to Schema.array(
                items = Schema.integer(description = "0-based index of a genuinely relevant reference image"),
                description = "Only include indices of references that truly match the user prompt; omit irrelevant references"
            ),
            "composition" to Schema.string(description = "Decided framing, focal hierarchy, and spatial layout"),
            "lighting" to Schema.string(description = "Decided light sources, contrast, atmosphere, and shadows"),
            "colorPalette" to Schema.string(description = "Decided harmonious color scheme and grading"),
            "cameraAngle" to Schema.string(description = "Decided camera angle, lens focal length, and depth of field"),
            "environment" to Schema.string(description = "Decided setting, background details, weather, and props"),
            "characterDesign" to Schema.string(description = "Decided character/subject look, outfit, silhouette, and key identifying features"),
            "mood" to Schema.string(description = "Decided emotional tone and cinematic atmosphere"),
            "visualStyle" to Schema.string(description = "Decided artistic medium and rendering finish aligned with requested style"),
            "transitionGuidance" to Schema.string(description = "Recommended scene pacing and camera transitions"),
            "consistencyGuide" to Schema.string(description = "Strict visual consistency rules for subject, clothing, and world across frames"),
            "synthesizedOriginalPrompt" to Schema.string(description = "Brand-new original high-detail generation prompt inspired by multiple references without copying any reference directly, prioritizing the user prompt"),
            "decisionSummary" to Schema.string(description = "1-2 concise sentences explaining which visual cues were adopted and why irrelevant references were ignored")
        )
    )

    private fun storyboardGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = storyboardSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun smartAnalysisGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = smartReferenceAnalysisSchema
        maxOutputTokens = 3072
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = storyboardGenerationConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = storyboardGenerationConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = smartAnalysisGenerationConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = smartAnalysisGenerationConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val keywordHelperModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = generationConfig {
                maxOutputTokens = 160
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryModelName: String = PRIMARY_MODEL_NAME,
        fallbackModelName: String = FALLBACK_MODEL_NAME,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (model: GenerativeModel, modelName: String) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary, primaryModelName) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($primaryModelName) timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($primaryModelName) hit transient failure; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback, fallbackModelName) }
    }

    /**
     * Ultra-low-latency streaming voice assistant reply (~sub-second first token).
     * Uses `gemini-3.5-flash-lite` with `ThinkingLevel.MINIMAL` and concise 1-2 sentence output
     * branded for Suyog AI Studio so spoken responses feel instantaneous.
     */
    suspend fun streamFastVoiceAssistantReply(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH,
        onChunk: (accumulatedText: String) -> Unit
    ): AiTextResult {
        val recentHistory = historyMessages.takeLast(4).map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.text.take(220))
            }
        }
        val langHint = if (preferredLanguage == AppLanguage.HINDI) {
            " (Reply concisely in natural Hindi/Hinglish)"
        } else {
            ""
        }
        val userTurn = content("user") { text(userPrompt.trim() + langHint) }

        return runWithFallback(
            primary = voiceAssistantFastModel,
            fallback = fallbackChatModel,
            primaryModelName = FAST_CHAT_MODEL_NAME,
            fallbackModelName = FALLBACK_MODEL_NAME,
            primaryTimeoutMs = 8_000L,
            fallbackTimeoutMs = 12_000L
        ) { model, usedName ->
            val chat = model.startChat(history = recentHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userTurn).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            val resultText = accumulated.toString().trim()
            if (resultText.isEmpty()) {
                throw IllegalStateException("Empty voice assistant response.")
            }
            AiTextResult(text = resultText, modelUsed = usedName)
        }
    }

    suspend fun streamChatTurn(
        mode: ChatWorkspaceMode,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap?,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH,
        webContext: String? = null,
        onChunk: (accumulatedText: String) -> Unit
    ): AiTextResult {
        val isPromptLab = mode == ChatWorkspaceMode.PROMPT_LAB
        val complexityTier = ChatPerformanceOptimizer.classifyRequest(
            prompt = userPrompt,
            hasAttachedImage = attachedImage != null,
            mode = mode
        )
        val primary: GenerativeModel
        val fallback: GenerativeModel
        val primaryName: String
        val fallbackName: String
        val primaryTimeout: Long
        val fallbackTimeout: Long

        when {
            isPromptLab -> {
                primary = primaryPromptLabModel
                fallback = fallbackPromptLabModel
                primaryName = PRIMARY_MODEL_NAME
                fallbackName = FALLBACK_MODEL_NAME
                primaryTimeout = PRIMARY_TIMEOUT_MS
                fallbackTimeout = FALLBACK_TIMEOUT_MS
            }
            complexityTier == ChatComplexityTier.SIMPLE_FAST -> {
                // Route simple/direct questions directly to ultra-fast gemini-3.5-flash-lite (ThinkingLevel.MINIMAL)
                primary = ultraFastChatModel
                fallback = primaryChatModel
                primaryName = FAST_CHAT_MODEL_NAME
                fallbackName = PRIMARY_MODEL_NAME
                primaryTimeout = FAST_CHAT_PRIMARY_TIMEOUT_MS
                fallbackTimeout = FAST_CHAT_FALLBACK_TIMEOUT_MS
            }
            else -> {
                // Complex reasoning, coding, math, or Vision multimodal routes to gemini-4-hydrogen
                primary = primaryChatModel
                fallback = fallbackChatModel
                primaryName = PRIMARY_MODEL_NAME
                fallbackName = FALLBACK_MODEL_NAME
                primaryTimeout = PRIMARY_TIMEOUT_MS
                fallbackTimeout = FALLBACK_TIMEOUT_MS
            }
        }

        val compacted = ChatPerformanceOptimizer.compactConversationHistory(historyMessages, maxRecent = 8)
        val historyContent: List<Content> = buildList {
            compacted.olderSummaryBlock?.let { summary ->
                add(content(role = "user") { text(summary) })
                add(content(role = "model") { text("Understood, I have the earlier context in mind.") })
            }
            compacted.recentMessages.forEach { msg ->
                add(
                    content(role = if (msg.role == "model") "model" else "user") {
                        text(msg.text)
                    }
                )
            }
        }

        val languageDirective = if (preferredLanguage == AppLanguage.HINDI) {
            "\n\n[Language preference: If the prompt is in Hindi or Hinglish, reply naturally in Hindi/Hinglish. If the user explicitly asks in English, reply in English.]"
        } else {
            ""
        }

        val fullPromptText = buildString {
            if (!webContext.isNullOrBlank()) {
                appendLine(webContext)
                appendLine()
            }
            append(userPrompt)
            append(languageDirective)
        }

        val userTurnContent = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(fullPromptText)
        }

        val requestStartMs = System.currentTimeMillis()
        var firstTokenMs: Long? = null

        return try {
            val res = runWithFallback(
                primary = primary,
                fallback = fallback,
                primaryModelName = primaryName,
                fallbackModelName = fallbackName,
                primaryTimeoutMs = primaryTimeout,
                fallbackTimeoutMs = fallbackTimeout
            ) { model, usedName ->
                val chat = model.startChat(history = historyContent)
                val accumulated = StringBuilder()
                chat.sendMessageStream(userTurnContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        if (firstTokenMs == null) {
                            firstTokenMs = System.currentTimeMillis() - requestStartMs
                        }
                        accumulated.append(delta)
                        onChunk(accumulated.toString())
                    }
                }
                val resultText = accumulated.toString().trim()
                if (resultText.isEmpty()) {
                    throw IllegalStateException("Gemini returned an empty response.")
                }
                AiTextResult(text = resultText, modelUsed = usedName)
            }
            val totalMs = System.currentTimeMillis() - requestStartMs
            PerformanceTelemetryTracker.recordChatTurn(
                providerName = res.modelUsed,
                firstTokenMs = firstTokenMs ?: totalMs,
                totalMs = totalMs,
                succeeded = true,
                usedFallback = res.modelUsed != primaryName
            )
            res
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val totalMs = System.currentTimeMillis() - requestStartMs
            PerformanceTelemetryTracker.recordChatTurn(
                providerName = primaryName,
                firstTokenMs = firstTokenMs,
                totalMs = totalMs,
                succeeded = false,
                usedFallback = true
            )
            throw e
        }
    }

    suspend fun enhanceVisualPrompt(
        rawPrompt: String,
        stylePreset: String,
        aspectRatio: AspectRatioOption,
        target: PromptTarget = PromptTarget.PHOTO
    ): AiTextResult {
        val targetGuidance = when (target) {
            PromptTarget.PHOTO ->
                "Optimize for still AI photography: include detailed subject description, lens focal length (e.g. 35mm/85mm), aperture depth-of-field, lighting setup, texture, and color palette."
            PromptTarget.VIDEO ->
                "Optimize for cinematic AI video direction: include establishing scene progression, camera movement (tracking/dolly/pan), lighting transitions, atmospheric motion, and pacing."
        }
        val instruction = """
            Enhance the following creative prompt into a vivid, cohesive, production-ready generation prompt.
            Target medium: ${target.wireValue}. $targetGuidance
            Visual style: $stylePreset. Aspect ratio: ${aspectRatio.wireValue}.
            Return ONLY the enhanced prompt paragraph in clear English optimized for visual AI models (even if the raw idea is in Hindi), with no markdown headings or bullet points.
            Raw idea: $rawPrompt
        """.trimIndent()

        return runWithFallback(primaryPromptLabModel, fallbackPromptLabModel) { model, usedName ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            val text = buffer.toString().trim()
            if (text.isEmpty()) {
                throw IllegalStateException("Prompt enhancement returned an empty response.")
            }
            AiTextResult(text = text, modelUsed = usedName)
        }
    }

    /**
     * Converts any English or Hindi/Hinglish prompt into 3–6 crisp English visual keywords
     * suitable for authorized Creative Commons / Public Domain reference search.
     */
    suspend fun extractVisualSearchKeywords(
        rawPrompt: String,
        stylePreset: String,
        isVideo: Boolean
    ): String {
        val fallback = VisualReferenceSearchService.sanitizeSearchQuery(rawPrompt)
        if (fallback.isBlank()) return ""
        return try {
            withTimeout(8_000L) {
                val queryPrompt = """
                    Extract 3 to 5 concise English visual search keywords for finding Creative Commons photography or art references on Wikimedia Commons.
                    Rules:
                    - Return ONLY plain English keywords separated by spaces (no quotes, no punctuation, no explanations).
                    - Focus on tangible subjects, environment, lighting, or architectural elements from the prompt.
                    - Translate Hindi/Hinglish ideas into accurate English visual terms.
                    Medium: ${if (isVideo) "video scene" else "still artwork"}
                    Style hint: $stylePreset
                    User prompt: $rawPrompt
                """.trimIndent()
                val text = keywordHelperModel.generateContent(queryPrompt).text.orEmpty()
                VisualReferenceSearchService.sanitizeSearchQuery(text).ifBlank { fallback }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Keyword extraction fell back to sanitized prompt: ${e.message}")
            fallback
        }
    }

    /**
     * Smart AI Decision System:
     * Inspects multiple authorized reference thumbnails alongside the user's prompt,
     * independently discards irrelevant references, extracts lighting/composition/color/camera/character cues,
     * and synthesizes a 100% original creative prompt that prioritizes the user's vision.
     */
    suspend fun analyzeReferencesAndDecide(
        userPrompt: String,
        stylePreset: String,
        aspectRatio: AspectRatioOption,
        creativeFreedom: CreativeFreedomLevel,
        references: List<VisualReferenceItem>,
        thumbnailsById: Map<String, Bitmap>,
        searchKeywords: String,
        isVideo: Boolean
    ): SmartReferenceAnalysis {
        val refCatalog = references.mapIndexed { idx, ref ->
            "[$idx] Title: ${ref.title} | Provider: ${ref.provider} | License: ${ref.licenseName}"
        }.joinToString("\n")

        val instruction = """
            You are the Smart Visual Decision Engine for Suyog AI Studio.
            USER PROMPT (HIGHEST PRIORITY — ALWAYS OBEY THIS OVER ANY REFERENCE):
            "$userPrompt"

            Target Medium: ${if (isVideo) "Multi-scene AI Video Storyboard" else "Original AI Still Artwork"}
            Requested Style: $stylePreset
            Aspect Ratio: ${aspectRatio.wireValue}
            Creative Freedom Level: ${creativeFreedom.wireValue} — ${creativeFreedom.aiGuidance}

            Attached Authorized Creative Commons / Public Domain Reference Thumbnails:
            $refCatalog

            CRITICAL RULES:
            1. Evaluate every attached reference independently. Put ONLY genuinely relevant 0-based indices into relevantIndices. Do NOT include off-topic or unhelpful references.
            2. Combine useful visual concepts across multiple relevant references (composition, lighting, color harmony, camera angles, textures, environment, character design, mood).
            3. NEVER copy, trace, or directly reproduce any reference image. Always invent a completely NEW, ORIGINAL composition.
            4. The user's prompt ALWAYS overrides conflicting details in references.
            5. Write synthesizedOriginalPrompt in crisp, detailed English ready for high-quality visual AI generation, explicitly aligned with the requested style ($stylePreset) and avoiding blurry or distorted artifacts.
        """.trimIndent()

        val multimodalInput = content("user") {
            references.forEachIndexed { idx, ref ->
                thumbnailsById[ref.id]?.let { bmp ->
                    text("Reference [$idx]: ${ref.title}")
                    image(bmp)
                }
            }
            text(instruction)
        }

        val (jsonString, _) = runWithFallback(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel
        ) { model, usedName ->
            val buffer = StringBuilder()
            model.generateContentStream(multimodalInput).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            val raw = buffer.toString().trim()
            if (raw.isEmpty()) {
                throw IllegalStateException("Visual reference analyzer returned empty JSON.")
            }
            raw to usedName
        }

        return parseSmartReferenceAnalysisJson(
            jsonString = jsonString,
            fallbackPrompt = "$userPrompt. Visual style: $stylePreset.",
            searchKeywords = searchKeywords,
            maxRefCount = references.size
        )
    }

    suspend fun generateVideoStoryboard(
        concept: String,
        stylePreset: String,
        sceneCount: Int,
        aspectRatio: AspectRatioOption,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH,
        secondsPerScene: Int = 4,
        creativeFreedom: CreativeFreedomLevel = CreativeFreedomLevel.MEDIUM,
        referenceAnalysis: SmartReferenceAnalysis? = null
    ): Pair<VideoStoryboard, String> {
        val clampedCount = sceneCount.coerceIn(3, 12)
        val clampedSec = secondsPerScene.coerceIn(3, 5)
        val captionLangNote = if (preferredLanguage == AppLanguage.HINDI) {
            "Write each on-screen caption/narration line in concise Hindi or Hinglish matching the concept, while keeping visualPrompt in detailed English for image generation."
        } else {
            "Keep captions/narration lines punchy (5-11 words) in English."
        }
        val referenceSection = if (referenceAnalysis != null) {
            """
            SMART VISUAL REFERENCE DIRECTION (Use as creative inspiration only; never copy references directly; user concept always wins):
            - Composition: ${referenceAnalysis.composition}
            - Lighting: ${referenceAnalysis.lighting}
            - Color Palette: ${referenceAnalysis.colorPalette}
            - Camera Direction: ${referenceAnalysis.cameraAngle}
            - Environment: ${referenceAnalysis.environment}
            - Character/Subject Design: ${referenceAnalysis.characterDesign}
            - Mood: ${referenceAnalysis.mood}
            - Transitions: ${referenceAnalysis.transitionGuidance}
            - Consistency Guide: ${referenceAnalysis.consistencyGuide}
            - Creative Freedom: ${creativeFreedom.wireValue} (${creativeFreedom.aiGuidance})
            """.trimIndent()
        } else {
            "Creative Freedom: ${creativeFreedom.wireValue} (${creativeFreedom.aiGuidance})"
        }
        val prompt = """
            Create an original $clampedCount-scene cinematic video storyline & storyboard for Suyog AI Studio (target ~${clampedCount * clampedSec} seconds total).
            Concept (TOP PRIORITY): $concept
            Visual Style: $stylePreset
            Aspect Ratio: ${aspectRatio.wireValue}
            $referenceSection
            Requirements:
            - First define a precise characterBible (exact recurring character/subject appearance, clothing, colors, props) and visualStyleGuide (location, lighting, color palette, lens finish).
            - Ensure EVERY scene's visualPrompt preserves the exact same character/clothing/world details from characterBible while advancing the story with fresh camera angles and dynamic action.
            - $captionLangNote
            - Vary cameraMotion across shots (ZOOM_IN, ZOOM_OUT, PAN_LEFT, PAN_RIGHT) for smooth pacing.
            - Set each scene durationSeconds to $clampedSec seconds (between 3 and 5).
        """.trimIndent()

        val (jsonString, usedModel) = runWithFallback(
            primary = primaryStoryboardModel,
            fallback = fallbackStoryboardModel
        ) { model, usedName ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            val raw = buffer.toString().trim()
            if (raw.isEmpty()) {
                throw IllegalStateException("Storyboard generator returned empty JSON.")
            }
            raw to usedName
        }

        val parsed = parseStoryboardJson(jsonString)
        return parsed to usedModel
    }

    /**
     * Ultra-fast (~1.5–2.5s) literal visual prompt translator & normalizer.
     * When a user types Hindi or Hinglish (e.g. "ek cute kutta park mein khel raha hai"),
     * diffusion engines perform poorly on raw Hindi/Hinglish. This translates their EXACT words
     * into crystal-clear literal English WITHOUT adding unrelated objects or changing the subject.
     * Pure clean English prompts pass through instantly (0ms network cost).
     */
    suspend fun translateAndLockVisualPromptToEnglish(rawPrompt: String): String {
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty()) return trimmed
        if (!likelyNeedsEnglishTranslation(trimmed)) return trimmed

        return try {
            withTimeout(2_800L) {
                val instruction = """
                    Translate the following user image/video prompt into natural, crystal-clear, literal English for an AI visual generator.
                    STRICT RULES:
                    - Keep 100% of the user's EXACT subject, action, objects, colors, clothes, and setting.
                    - Do NOT invent new characters, extra objects, fantasy elements, or unrelated scenes.
                    - Return ONLY the single clean English prompt sentence with no quotes, labels, or explanations.
                    User prompt: $trimmed
                """.trimIndent()
                val translated = keywordHelperModel.generateContent(instruction).text
                    ?.trim()
                    ?.trim('"', '\'', '`')
                    ?.replace(Regex("\\s+"), " ")
                    .orEmpty()
                translated.ifBlank { trimmed }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Visual prompt translation skipped: ${e.message}")
            trimmed
        }
    }

    /**
     * Fast (~2–3.5s) strictly prompt-faithful storyboard generator powered by gemini-3.5-flash-lite
     * (ThinkingLevel.MINIMAL). Ensures EVERY single video scene literally depicts what the user
     * typed instead of drifting to unrelated characters or random generic footage.
     */
    suspend fun generateFastFaithfulStoryboard(
        concept: String,
        englishLockedConcept: String,
        stylePreset: String,
        sceneCount: Int,
        aspectRatio: AspectRatioOption,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH,
        secondsPerScene: Int = 4
    ): VideoStoryboard {
        val clampedCount = sceneCount.coerceIn(3, 12)
        val clampedSec = secondsPerScene.coerceIn(3, 5)
        val captionRule = if (preferredLanguage == AppLanguage.HINDI) {
            "Write storySummary, sceneAction, caption, and natural dialogueLines in clear Hindi/Hinglish matching the user's concept, while keeping visualPrompt in detailed literal English."
        } else {
            "Write storySummary, sceneAction, caption, and natural dialogueLines in crisp English matching the user's concept, with detailed literal English visualPrompt."
        }
        val prompt = """
            You are an expert Film & Audio Director creating a $clampedCount-scene video script & storyboard that STRICTLY depicts the user's exact request.
            Original user prompt: "$concept"
            Exact English meaning: "$englishLockedConcept"
            Visual style: $stylePreset
            Aspect ratio: ${aspectRatio.wireValue}

            STRICT FIDELITY & AUDIO-VISUAL DIRECTION RULES:
            1. Identify videoCategory (what kind of video this is), storySummary (what happens overall), and musicTheme (the ideal background score).
            2. EVERY SINGLE scene's visualPrompt MUST explicitly feature the EXACT subject, objects, setting, and action from "$englishLockedConcept". NEVER invent unrelated people, monsters, or off-topic backgrounds.
            3. Keep each visualPrompt concise (18-32 words) in literal English so visual generators draw the exact subject accurately.
            4. In each scene, fill sceneAction describing clearly what is happening right now in that shot.
            5. In each scene, write 1–2 realistic dialogueLines showing what Subject A says to Subject B (with distinct speaker, spokenTo, natural line, and distinct voiceTone like DEEP_MALE / WARM_FEMALE / YOUTHFUL / DRAMATIC; use Narrator → Audience if only scenery/solo object).
            6. Pick the exact bgmMood and bgmCue that suits THAT specific scene's emotion and action.
            7. $captionRule
            8. Set durationSeconds to $clampedSec and vary cameraMotion across ZOOM_IN, ZOOM_OUT, PAN_LEFT, PAN_RIGHT.
        """.trimIndent()

        val rawJson = withTimeout(12_000L) {
            val buffer = StringBuilder()
            fallbackStoryboardModel.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim()
        }
        if (rawJson.isEmpty()) {
            throw IllegalStateException("Fast storyboard returned empty JSON.")
        }
        return parseStoryboardJson(rawJson)
    }

    /**
     * Faithful Gallery Photo Editing powered by Gemini native multimodal image editing
     * (`gemini-nano-banana-2.1` primary -> `gemini-3.1-flash-lite-image` fallback).
     * Edits ONLY what the user asked on the EXACT attached gallery photo (clean/remove background,
     * remove unwanted person/object, swap background, studio lighting, outfit/color change, retouch)
     * while preserving the user's actual face, identity, pose, and all unedited areas.
     */
    suspend fun editGalleryPhotoStrictly(
        referenceBitmap: Bitmap,
        editInstruction: String,
        aspectRatio: AspectRatioOption,
        resolution: ImageResolutionOption = ImageResolutionOption.SIZE_1K
    ): Pair<Bitmap, String> {
        val englishInstruction = translateAndLockVisualPromptToEnglish(editInstruction)
        val strictEditPrompt = buildStrictGalleryPhotoEditPrompt(
            rawUserInstruction = editInstruction,
            englishInstruction = englishInstruction
        )
        val editedBitmap = generateOrEditImage(
            prompt = strictEditPrompt,
            aspectRatio = aspectRatio,
            resolution = resolution,
            referenceBitmap = referenceBitmap
        )
        return editedBitmap to "Gemini Photo Edit · $IMAGE_MODEL_NAME"
    }

    suspend fun generateOrEditImage(
        prompt: String,
        aspectRatio: AspectRatioOption,
        resolution: ImageResolutionOption = ImageResolutionOption.SIZE_1K,
        referenceBitmap: Bitmap? = null,
        consistencyGuideBitmap: Bitmap? = null
    ): Bitmap {
        val sdkAspectRatio = when (aspectRatio) {
            AspectRatioOption.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
            AspectRatioOption.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            AspectRatioOption.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
            AspectRatioOption.CLASSIC_4_3 -> AspectRatio.LANDSCAPE_4x3
        }
        val sdkImageSize = when (resolution) {
            ImageResolutionOption.SIZE_1K -> ImageSize.SIZE_1K
            ImageResolutionOption.SIZE_2K -> ImageSize.SIZE_2K
            ImageResolutionOption.SIZE_4K -> ImageSize.SIZE_4K
        }

        suspend fun invokeImageModel(
            modelName: String,
            timeoutMs: Long,
            useMinimalThinking: Boolean
        ): Bitmap {
            val config = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(sdkAspectRatio)
                    .setImageSize(sdkImageSize)
                    .build()
                if (useMinimalThinking) {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.MINIMAL
                    }
                }
            }
            val imageModel = Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = config
            )
            return withTimeout(timeoutMs) {
                val response = when {
                    referenceBitmap != null -> {
                        imageModel.generateContent(
                            content {
                                image(referenceBitmap)
                                text(prompt)
                            }
                        )
                    }
                    consistencyGuideBitmap != null -> {
                        imageModel.generateContent(
                            content {
                                image(consistencyGuideBitmap)
                                text(
                                    "Use the attached frame ONLY as a visual continuity guide for character appearance, clothing, lighting, and artistic style. Do NOT copy its pose or framing. Create a completely new shot depicting:\n$prompt"
                                )
                            }
                        )
                    }
                    else -> {
                        imageModel.generateContent(prompt)
                    }
                }

                val imagePart = response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()

                val generated = imagePart?.image
                    ?: throw IllegalStateException(
                        "No image was returned by $modelName. Check Firebase Blaze billing, quota, or prompt safety."
                    )

                if (generated.width < 64 || generated.height < 64) {
                    throw IllegalStateException("Generated image failed quality validation (${generated.width}x${generated.height}).")
                }
                generated
            }
        }

        try {
            return invokeImageModel(
                modelName = IMAGE_MODEL_NAME,
                timeoutMs = PRIMARY_IMAGE_TIMEOUT_MS,
                useMinimalThinking = true
            )
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary image model timed out; falling back to $FALLBACK_IMAGE_MODEL_NAME", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary image model failed (${e.javaClass.simpleName}); falling back to $FALLBACK_IMAGE_MODEL_NAME", e)
        }

        return invokeImageModel(
            modelName = FALLBACK_IMAGE_MODEL_NAME,
            timeoutMs = FALLBACK_IMAGE_TIMEOUT_MS,
            useMinimalThinking = false
        )
    }

    companion object {
        const val DEFAULT_IMAGE_MODEL = IMAGE_MODEL_NAME
        const val FALLBACK_IMAGE_MODEL = FALLBACK_IMAGE_MODEL_NAME
        const val DEFAULT_CHAT_MODEL = FAST_CHAT_MODEL_NAME

        private val HINGLISH_MARKERS = setOf(
            "ek", "mein", "me", "hai", "hain", "karo", "kar", "bana", "banao", "banado", "banakar",
            "hata", "hatao", "hatado", "hatana", "saaf", "piche", "peeche", "samne", "saamne",
            "ladka", "ladki", "kutta", "billi", "gaadi", "ghar", "gaon", "mandir", "pahad", "nadi",
            "barish", "baarish", "raat", "subah", "shaam", "suraj", "chand", "phool", "ped",
            "khel", "raha", "rahi", "rahe", "wali", "wala", "wale", "uska", "uski", "mera", "meri",
            "mere", "apna", "apni", "kuch", "sab", "aur", "ya", "ko", "ki", "ka", "ke", "se", "par",
            "pe", "chahiye", "dikhao", "lagao", "badal", "badlo", "rang", "kapde", "chehra", "pichla"
        )

        fun likelyNeedsEnglishTranslation(prompt: String): Boolean {
            val trimmed = prompt.trim()
            if (trimmed.isEmpty()) return false
            // Any Devanagari or non-Latin Unicode character definitely needs clean English translation
            if (trimmed.any { ch -> ch.code in 0x0900..0x097F || ch.code > 0x024F }) return true
            val tokens = trimmed.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return false
            val matches = tokens.count { it in HINGLISH_MARKERS }
            return matches >= 2 || (tokens.size <= 5 && matches >= 1)
        }

        fun buildStrictGalleryPhotoEditPrompt(
            rawUserInstruction: String,
            englishInstruction: String = rawUserInstruction
        ): String {
            val cleanEnglish = englishInstruction.trim().ifBlank { rawUserInstruction.trim() }
            val cleanRaw = rawUserInstruction.trim()
            return buildString {
                append("PHOTO EDITING TASK ON THE EXACT ATTACHED PHOTO: ")
                append(cleanEnglish)
                if (!cleanRaw.equals(cleanEnglish, ignoreCase = true) && cleanRaw.isNotBlank()) {
                    append(" (Original request: ")
                    append(cleanRaw)
                    append(")")
                }
                append(". STRICT PRESERVATION RULES: ")
                append("Edit ONLY the exact change requested by the user on the attached photo. ")
                append("Keep the original person's exact face, identity, expression, hair, skin tone, body, pose, clothing, proportions, and every unedited part 100% faithful to the attached photo. ")
                append("If asked to clean or remove the background, cleanly isolate the exact foreground subject and replace ONLY the background as requested with crisp, natural edges. ")
                append("If asked to remove an object or person, seamlessly remove ONLY that unwanted subject and naturally fill the empty area behind it without changing the main subject. ")
                append("NEVER generate a different person, random stranger, or unrelated scene. Output a realistic, high-clarity edited version of this exact photo.")
            }
        }

        /**
         * Returns true when Firebase / Gemini rejects image generation due to Spark Free Tier
         * (`limit: 0`) or quota exhaustion requiring Firebase Blaze pay-as-you-go billing.
         */
        fun isBlazeQuotaLimitError(e: Throwable): Boolean {
            if (e is QuotaExceededException) return true
            val msg = e.message.orEmpty().lowercase()
            return "quota" in msg ||
                "limit: 0" in msg ||
                "free_tier" in msg ||
                "resource_exhausted" in msg ||
                "429" in msg ||
                "billing" in msg
        }

        /**
         * Formats raw Gemini image API exceptions into concise, readable bilingual messages
         * without dumping raw metric walls or internal URLs.
         */
        fun formatImageGenerationError(
            e: Throwable,
            language: AppLanguage = AppLanguage.ENGLISH
        ): Pair<String, Boolean> {
            val isQuota = isBlazeQuotaLimitError(e)
            val msg = e.message.orEmpty().lowercase()
            val isFreeTierZero = "limit: 0" in msg || "free_tier" in msg || "free tier" in msg

            val formatted = when {
                isFreeTierZero -> {
                    if (language == AppLanguage.HINDI) {
                        "AI फ़ोटो और सीन जनरेशन के लिए Firebase Blaze (Pay-as-you-go) प्लान ज़रूरी है — Free Tier पर इमेज कोटा 0 है। नीचे 'Enable Blaze Plan' पर टैप करके बिलिंग ऑन करें, या वीडियो के लिए अपने फ़ोन से फ़ोटो चुनें।"
                    } else {
                        "Firebase Free Tier has 0 image-generation quota for Gemini image models. Upgrade Firebase project gen-lang-client-0890278654 to the Blaze plan below to unlock AI photo & AI video frame generation, or pick photos from your phone."
                    }
                }
                isQuota -> {
                    if (language == AppLanguage.HINDI) {
                        "इमेज जनरेशन कोटा पूरा हो गया है। कृपया अपना Firebase Blaze प्लान चेक करें या थोड़ी देर बाद फिर प्रयास करें।"
                    } else {
                        "Image generation quota exceeded. Verify your Firebase project is on the Blaze plan or wait a moment before retrying."
                    }
                }
                e is TimeoutCancellationException -> {
                    if (language == AppLanguage.HINDI) {
                        "इमेज बनने में ज़्यादा समय लगा (Timeout)। कृपया दोबारा कोशिश करें।"
                    } else {
                        "Image generation timed out. Please retry."
                    }
                }
                "app check" in msg -> {
                    if (language == AppLanguage.HINDI) {
                        "Firebase App Check वेरिफिकेशन फ़ेल हुआ। कृपया इंटरनेट चेक करें और ऐप रीस्टार्ट करें।"
                    } else {
                        "Firebase App Check verification failed. Check your connection and retry."
                    }
                }
                else -> {
                    val clean = e.localizedMessage
                        ?.lineSequence()
                        ?.firstOrNull { it.isNotBlank() }
                        ?.take(180)
                    clean ?: if (language == AppLanguage.HINDI) {
                        "फ़ोटो जनरेट नहीं हो सकी। कृपया दोबारा प्रयास करें।"
                    } else {
                        "Image generation failed. Please try again."
                    }
                }
            }
            return formatted to isQuota
        }

        fun parseSmartReferenceAnalysisJson(
            jsonString: String,
            fallbackPrompt: String,
            searchKeywords: String,
            maxRefCount: Int
        ): SmartReferenceAnalysis {
            val root = JSONObject(jsonString)
            val indicesJson = root.optJSONArray("relevantIndices")
            val parsedIndices = buildList {
                if (indicesJson != null) {
                    for (i in 0 until indicesJson.length()) {
                        val idx = indicesJson.optInt(i, -1)
                        if (idx in 0 until maxRefCount && idx !in this) {
                            add(idx)
                        }
                    }
                }
            }
            return SmartReferenceAnalysis(
                searchKeywords = searchKeywords,
                relevantIndices = parsedIndices,
                composition = root.optString("composition").trim(),
                lighting = root.optString("lighting").trim(),
                colorPalette = root.optString("colorPalette").trim(),
                cameraAngle = root.optString("cameraAngle").trim(),
                environment = root.optString("environment").trim(),
                characterDesign = root.optString("characterDesign").trim(),
                mood = root.optString("mood").trim(),
                visualStyle = root.optString("visualStyle").trim(),
                transitionGuidance = root.optString("transitionGuidance").trim(),
                consistencyGuide = root.optString("consistencyGuide").trim(),
                synthesizedOriginalPrompt = root.optString("synthesizedOriginalPrompt")
                    .trim()
                    .ifBlank { fallbackPrompt },
                decisionSummary = root.optString("decisionSummary")
                    .trim()
                    .ifBlank { "Synthesized original visual direction from verified open references." }
            )
        }

        fun parseStoryboardJson(jsonString: String): VideoStoryboard {
            val root = JSONObject(jsonString)
            val title = root.optString("title").trim().ifBlank { "Untitled Studio Reel" }
            val videoCategory = root.optString("videoCategory").trim()
            val storySummary = root.optString("storySummary").trim()
            val musicTheme = root.optString("musicTheme").trim()
            val styleSummary = root.optString("styleSummary").trim().ifBlank { "Cinematic studio aesthetic" }
            val characterBible = root.optString("characterBible").trim()
            val visualStyleGuide = root.optString("visualStyleGuide").trim()
            val inferredFallbackMood = BgmMood.inferFromText("$title $videoCategory $storySummary $musicTheme")
            val scenesArray = root.getJSONArray("scenes")
            val scenes = buildList {
                for (i in 0 until scenesArray.length()) {
                    val obj = scenesArray.getJSONObject(i)
                    val sceneTitle = obj.optString("title").trim().ifBlank { "Scene ${i + 1}" }
                    val visualPrompt = obj.optString("visualPrompt").trim().ifBlank { sceneTitle }
                    val sceneAction = obj.optString("sceneAction").trim()
                    val caption = obj.optString("caption").trim()
                    val motion = CameraMotion.fromWire(obj.optString("cameraMotion"))
                    val duration = obj.optInt("durationSeconds", 4).coerceIn(2, 6)
                    val rawBgmMood = obj.optString("bgmMood").trim()
                    val bgmMood = if (rawBgmMood.isNotBlank()) {
                        BgmMood.fromWire(rawBgmMood)
                    } else {
                        BgmMood.inferFromText("$sceneTitle $sceneAction $visualPrompt $videoCategory")
                            .takeIf { it != BgmMood.EPIC_CINEMATIC } ?: inferredFallbackMood
                    }
                    val bgmCue = obj.optString("bgmCue").trim().ifBlank { bgmMood.musicDescription }
                    val dialoguesJson = obj.optJSONArray("dialogueLines")
                    val dialogueLines = buildList {
                        if (dialoguesJson != null) {
                            for (j in 0 until dialoguesJson.length()) {
                                val dObj = dialoguesJson.optJSONObject(j) ?: continue
                                val line = dObj.optString("line").trim()
                                if (line.isBlank()) continue
                                val speaker = dObj.optString("speaker").trim().ifBlank {
                                    if (j % 2 == 0) "Subject 1" else "Subject 2"
                                }
                                val spokenTo = dObj.optString("spokenTo").trim()
                                val toneRaw = dObj.optString("voiceTone").trim()
                                val voiceTone = if (toneRaw.isNotBlank()) {
                                    VoiceTone.fromWire(toneRaw)
                                } else {
                                    if (j % 2 == 0) VoiceTone.DEEP_MALE else VoiceTone.WARM_FEMALE
                                }
                                add(
                                    SceneDialogueLine(
                                        speaker = speaker,
                                        spokenTo = spokenTo,
                                        line = line,
                                        voiceTone = voiceTone
                                    )
                                )
                            }
                        }
                    }
                    val effectiveCaption = caption.ifBlank {
                        dialogueLines.firstOrNull()?.formattedSubtitle().orEmpty()
                    }
                    add(
                        StoryboardScene(
                            sceneNumber = obj.optInt("sceneNumber", i + 1),
                            title = sceneTitle,
                            visualPrompt = visualPrompt,
                            caption = effectiveCaption,
                            cameraMotion = motion,
                            durationSeconds = duration,
                            sceneAction = sceneAction,
                            dialogueLines = dialogueLines,
                            bgmMood = bgmMood,
                            bgmCue = bgmCue
                        )
                    )
                }
            }
            require(scenes.isNotEmpty()) { "Storyboard JSON contained zero scenes." }
            return VideoStoryboard(
                title = title,
                styleSummary = styleSummary,
                scenes = scenes,
                characterBible = characterBible,
                visualStyleGuide = visualStyleGuide,
                videoCategory = videoCategory.ifBlank { inferredFallbackMood.labelEn },
                storySummary = storySummary.ifBlank { styleSummary },
                musicTheme = musicTheme.ifBlank { scenes.first().bgmCue }
            )
        }
    }
}
