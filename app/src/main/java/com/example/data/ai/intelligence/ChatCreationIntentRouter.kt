package com.example.data.ai.intelligence

import com.example.data.model.AspectRatioOption
import com.example.data.model.ChatMessage
import com.example.data.model.PromptTarget
import java.util.Locale

data class ChatCreationSuggestion(
    val target: PromptTarget,
    val originalUserRequest: String,
    val enhancedPrompt: String,
    val negativePrompt: String,
    val stylePreset: String,
    val mainSubject: String,
    val isFollowUp: Boolean = false
)

/**
 * MODULE 6: Smart Chatbot Creation & Follow-Up Context Router.
 *
 * Connects the existing AI Chatbot cleanly to both [ImageIntelligenceEngine] and
 * [VideoIntelligenceEngine]:
 * - Distinguishes image vs video creation requests accurately (never confuses the two).
 * - Remembers the latest visual creation context within the chat session.
 * - Understands natural follow-up modifications ("change the camera angle", "make another forest",
 *   "remove the human", "make it cinematic", "change weather to rain", etc.) in English & Hinglish.
 * - Builds structured prompt + negative prompt instructions ready for one-tap execution in
 *   Photo Studio or Video Studio.
 */
object ChatCreationIntentRouter {

    private val VIDEO_KEYWORDS = listOf(
        "video", "reel", "clip", "movie", "trailer", "animation", "animate",
        "shorts", "short film", "story video", "cartoon video", "वीडियो", "रील", "एनीमेशन"
    )

    private val IMAGE_KEYWORDS = listOf(
        "image", "photo", "picture", "pic", "wallpaper", "illustration", "drawing",
        "draw", "paint", "sketch", "poster", "logo", "artwork", "portrait", "thumbnail",
        "फ़ोटो", "फोटो", "तस्वीर", "इमेज", "चित्र"
    )

    private val CREATE_ACTION_VERBS = listOf(
        "generate", "create", "make", "design", "render", "draw", "paint",
        "banao", "bana do", "banakar do", "dikhao", "बनाओ", "बना दो", "दिखाओ"
    )

    private val FOLLOW_UP_MODIFICATION_PATTERNS = listOf(
        "change the camera", "camera angle", "different angle", "wide angle", "close up", "aerial view",
        "make another", "another version", "new variation", "try again", "different location",
        "remove the human", "remove human", "no human", "remove people", "without people", "remove person",
        "make it cinematic", "make it realistic", "make it 3d", "make it cartoon", "make it 2d", "anime style",
        "change lighting", "night version", "sunset version", "add rain", "snowy", "foggy", "change weather",
        "change background", "dark moody", "bright sunny",
        "angle badlo", "camera badlo", "insaan hatao", "human hatao", "dusra banao", "cinematic karo", "lighting badlo"
    )

    /**
     * Detects whether a chat prompt (given recent session messages) is a creation or follow-up
     * visual edit request. Returns null for regular non-creation Q&A/coding/chat queries.
     */
    fun detectCreationSuggestion(
        userMessage: String,
        recentMessages: List<ChatMessage>,
        lastCreationContext: ChatCreationSuggestion? = null
    ): ChatCreationSuggestion? {
        val trimmed = userMessage.trim()
        if (trimmed.length < 3) return null
        val lower = trimmed.lowercase(Locale.US)

        val explicitlyVideo = VIDEO_KEYWORDS.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(lower) || it in lower && !it.all { c -> c.isLetter() && c.code < 128 } }
        val explicitlyImage = IMAGE_KEYWORDS.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(lower) || it in lower && !it.all { c -> c.isLetter() && c.code < 128 } }
        val hasCreateVerb = CREATE_ACTION_VERBS.any { it in lower }
        val isFollowUpCue = FOLLOW_UP_MODIFICATION_PATTERNS.any { it in lower }

        // Resolve prior creation context either from explicit state or by scanning recent user messages
        val priorContext = lastCreationContext ?: inferPriorContextFromHistory(recentMessages)

        // Never hijack general chat / coding / math / factual questions
        if (!explicitlyVideo && !explicitlyImage && !(isFollowUpCue && priorContext != null)) {
            return null
        }
        if ((explicitlyImage || explicitlyVideo) && !hasCreateVerb && !isFollowUpCue && lower.startsWith("what is") || lower.startsWith("explain") || lower.startsWith("how does")) {
            return null
        }

        val target = when {
            explicitlyVideo -> PromptTarget.VIDEO
            explicitlyImage -> PromptTarget.PHOTO
            priorContext != null -> priorContext.target
            else -> PromptTarget.PHOTO
        }

        val inferredStyle = inferStyleFromPrompt(lower, priorContext?.stylePreset)
        val isFollowUp = isFollowUpCue && priorContext != null

        val mergedPrompt = if (isFollowUp && priorContext != null) {
            mergeFollowUpPrompt(priorContext, trimmed)
        } else {
            stripCommandPrefix(trimmed)
        }

        val explicitUserNegative = extractExplicitNegativeCues(lower, priorContext?.negativePrompt.orEmpty())
        val plan = PromptIntelligenceEngine.buildDeterministicPlan(
            rawPrompt = mergedPrompt,
            target = target,
            stylePreset = inferredStyle,
            aspectRatio = if (target == PromptTarget.VIDEO) AspectRatioOption.LANDSCAPE_16_9 else AspectRatioOption.SQUARE_1_1,
            userNegativePrompt = explicitUserNegative
        )

        return ChatCreationSuggestion(
            target = target,
            originalUserRequest = trimmed,
            enhancedPrompt = plan.enhancedPrompt,
            negativePrompt = plan.negativePrompt,
            stylePreset = inferredStyle,
            mainSubject = if (isFollowUp && priorContext != null && !containsNewMainSubject(lower)) {
                priorContext.mainSubject
            } else {
                plan.mainSubject
            },
            isFollowUp = isFollowUp
        )
    }

    private fun inferPriorContextFromHistory(messages: List<ChatMessage>): ChatCreationSuggestion? {
        val recentUserMsgs = messages.asReversed().filter { it.role.equals("user", ignoreCase = true) }.take(6)
        for (msg in recentUserMsgs) {
            val lower = msg.text.lowercase(Locale.US)
            val isVid = VIDEO_KEYWORDS.any { it in lower }
            val isImg = IMAGE_KEYWORDS.any { it in lower }
            if (isVid || isImg) {
                val cleaned = stripCommandPrefix(msg.text.trim())
                val target = if (isVid) PromptTarget.VIDEO else PromptTarget.PHOTO
                val style = inferStyleFromPrompt(lower, null)
                val plan = PromptIntelligenceEngine.buildDeterministicPlan(
                    rawPrompt = cleaned,
                    target = target,
                    stylePreset = style,
                    aspectRatio = if (target == PromptTarget.VIDEO) AspectRatioOption.LANDSCAPE_16_9 else AspectRatioOption.SQUARE_1_1
                )
                return ChatCreationSuggestion(
                    target = target,
                    originalUserRequest = msg.text.trim(),
                    enhancedPrompt = plan.enhancedPrompt,
                    negativePrompt = plan.negativePrompt,
                    stylePreset = style,
                    mainSubject = plan.mainSubject,
                    isFollowUp = false
                )
            }
        }
        return null
    }

    private fun mergeFollowUpPrompt(
        prior: ChatCreationSuggestion,
        followUp: String
    ): String {
        val lower = followUp.lowercase(Locale.US)
        if (containsNewMainSubject(lower)) {
            return stripCommandPrefix(followUp)
        }
        val cleanBase = prior.originalUserRequest.let(::stripCommandPrefix).trim().trimEnd('.')
        return "$cleanBase, updated with: ${followUp.trim()}"
    }

    private fun containsNewMainSubject(lower: String): Boolean {
        return lower.startsWith("make another ") ||
            lower.startsWith("create another ") ||
            lower.startsWith("generate another ")
    }

    private fun stripCommandPrefix(raw: String): String {
        return raw.replace(
            Regex("^(please\\s+)?(generate|create|make|draw|render)\\s+(an?\\s+)?(ai\\s+)?(image|photo|picture|video|reel|clip)\\s+(of\\s+)?", RegexOption.IGNORE_CASE),
            ""
        ).trim().ifBlank { raw.trim() }
    }

    private fun inferStyleFromPrompt(lower: String, fallback: String?): String = when {
        "3d" in lower || "pixar" in lower -> "3D Animation"
        "2d" in lower || "cartoon" in lower -> "2D Cartoon"
        "anime" in lower -> "Anime"
        "cinematic" in lower -> "Cinematic"
        "cyberpunk" in lower || "neon" in lower -> "Cyberpunk"
        "watercolor" in lower || "painting" in lower -> "Oil Painting"
        "realistic" in lower || "photorealistic" in lower -> "Photorealistic"
        !fallback.isNullOrBlank() -> fallback
        else -> "Photorealistic"
    }

    private fun extractExplicitNegativeCues(lower: String, priorNegative: String): String {
        val parts = linkedSetOf<String>()
        if (priorNegative.isNotBlank()) {
            priorNegative.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { parts += it }
        }
        if ("remove the human" in lower || "remove human" in lower || "no human" in lower || "insaan hatao" in lower || "human hatao" in lower || "without people" in lower || "remove people" in lower) {
            parts += "human"
            parts += "person"
            parts += "face"
            parts += "people"
            parts += "human body"
        }
        if ("no text" in lower || "without text" in lower) {
            parts += "text"
            parts += "letters"
        }
        return parts.joinToString(", ")
    }
}
