package com.example.data.ai.intelligence

import com.example.data.model.ChatMessage
import com.example.data.model.ChatWorkspaceMode
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class ChatComplexityTier {
    /** Fast model (`gemini-3.5-flash-lite`, ThinkingLevel.MINIMAL) for 1–2s first-token latency. */
    SIMPLE_FAST,

    /** Advanced reasoning model (`gemini-4-hydrogen`, ThinkingLevel.LOW) for coding/math/deep analysis. */
    COMPLEX_ADVANCED,

    /** Vision-capable multimodal model (`gemini-4-hydrogen` with vision fallback) for image attachments. */
    VISION_MULTIMODAL
}

data class CompactedConversationContext(
    val olderSummaryBlock: String?,
    val recentMessages: List<ChatMessage>
)

/**
 * MODULE 1 & MODULE 5: Ultra-Fast Chat Complexity Router, Zero-Latency Context Summarizer,
 * and Request Deduplicator.
 *
 * Ensures:
 * - Simple & everyday questions route immediately to the lowest-latency model (1–2s TTFT target).
 * - Complex coding, math, architecture, debugging, or multi-step reasoning routes to the advanced model.
 * - Multimodal image attachments always route to vision-capable Gemini models.
 * - Long conversations stay compact by deterministically summarizing older turns (>8 messages)
 *   with zero extra LLM round-trip cost.
 * - Rapid accidental duplicate submissions are deduplicated cleanly.
 */
object ChatPerformanceOptimizer {

    private const val DEFAULT_RECENT_TURNS = 8
    private const val MAX_SUMMARY_CHARS = 700
    private const val MAX_RECENT_MESSAGE_CHARS = 1_100
    private const val DEDUP_WINDOW_MS = 1_200L

    private val COMPLEX_REASONING_CUES = listOf(
        "write code", "kotlin", "python", "javascript", "typescript", "java", "c++", "sql",
        "algorithm", "debug", "refactor", "architecture", "system design", "prove", "derive",
        "theorem", "integral", "differential", "equation", "step by step", "step-by-step",
        "compare and contrast", "in-depth", "detailed analysis", "business plan", "essay",
        "research paper", "microservices", "database schema", "security audit", "optimize",
        "code likho", "program banao", "detail me samjhao", "vistar se"
    )

    private val recentRequestTimestamps = ConcurrentHashMap<String, Long>()

    fun classifyRequest(
        prompt: String,
        hasAttachedImage: Boolean,
        mode: ChatWorkspaceMode
    ): ChatComplexityTier {
        if (hasAttachedImage) return ChatComplexityTier.VISION_MULTIMODAL
        if (mode == ChatWorkspaceMode.PROMPT_LAB) return ChatComplexityTier.COMPLEX_ADVANCED

        val trimmed = prompt.trim()
        val lower = trimmed.lowercase(Locale.US)
        val wordCount = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }

        // Long multi-sentence prompts or explicit coding/math/deep-reasoning cues go to Advanced model
        if (trimmed.length >= 220 || wordCount >= 42) {
            return ChatComplexityTier.COMPLEX_ADVANCED
        }
        if (trimmed.contains("```") || trimmed.contains("fun ") || trimmed.contains("class ") || trimmed.contains("def ")) {
            return ChatComplexityTier.COMPLEX_ADVANCED
        }
        if (COMPLEX_REASONING_CUES.any { cue -> cue in lower }) {
            return ChatComplexityTier.COMPLEX_ADVANCED
        }

        // Everything else (greetings, facts, daily help, Hinglish/Hindi Q&A, short writing) goes to Ultra-Fast model!
        return ChatComplexityTier.SIMPLE_FAST
    }

    /**
     * Keeps the most recent [maxRecent] turns verbatim (trimmed to safe token size) and compresses
     * any earlier turns into a single compact memory summary with 0ms network overhead.
     */
    fun compactConversationHistory(
        messages: List<ChatMessage>,
        maxRecent: Int = DEFAULT_RECENT_TURNS
    ): CompactedConversationContext {
        if (messages.isEmpty()) {
            return CompactedConversationContext(olderSummaryBlock = null, recentMessages = emptyList())
        }
        val recent = messages.takeLast(maxRecent).map { msg ->
            if (msg.text.length > MAX_RECENT_MESSAGE_CHARS) {
                msg.copy(text = msg.text.take(MAX_RECENT_MESSAGE_CHARS) + "…")
            } else {
                msg
            }
        }
        if (messages.size <= maxRecent) {
            return CompactedConversationContext(olderSummaryBlock = null, recentMessages = recent)
        }

        val older = messages.dropLast(maxRecent)
        val summaryBuilder = StringBuilder("[Earlier conversation summary (${older.size} prior turns)]: ")
        for (msg in older.takeLast(10)) {
            val speaker = if (msg.role == "model") "AI" else "User"
            val snippet = msg.text
                .replace('\n', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(72)
            if (snippet.isNotBlank()) {
                val piece = "$speaker: $snippet; "
                if (summaryBuilder.length + piece.length > MAX_SUMMARY_CHARS) break
                summaryBuilder.append(piece)
            }
        }
        val summary = summaryBuilder.toString().trim().takeIf { it.length > 44 }
        return CompactedConversationContext(
            olderSummaryBlock = summary,
            recentMessages = recent
        )
    }

    /**
     * Prevents accidental rapid duplicate requests (e.g., double-tap on Send/Generate).
     * Returns true if this request is fresh and allowed to execute, false if it is a rapid duplicate.
     */
    fun tryAcquireDedupToken(
        scope: String,
        fingerprint: String,
        nowMs: Long = System.currentTimeMillis(),
        windowMs: Long = DEDUP_WINDOW_MS
    ): Boolean {
        val key = "$scope:${fingerprint.trim().lowercase(Locale.US).hashCode()}"
        val previous = recentRequestTimestamps[key]
        if (previous != null && (nowMs - previous) in 0 until windowMs) {
            return false
        }
        recentRequestTimestamps[key] = nowMs
        if (recentRequestTimestamps.size > 200) {
            recentRequestTimestamps.entries.removeIf { nowMs - it.value > windowMs * 4 }
        }
        return true
    }

    internal fun resetForTesting() {
        recentRequestTimestamps.clear()
    }
}
