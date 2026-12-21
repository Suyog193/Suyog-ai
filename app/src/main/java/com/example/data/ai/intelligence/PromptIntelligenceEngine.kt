package com.example.data.ai.intelligence

import android.util.Log
import com.example.data.model.AspectRatioOption
import com.example.data.model.PromptTarget
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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
import java.util.Locale

private const val TAG = "PromptIntelligence"
private const val PRIMARY_TIMEOUT_MS = 16_000L
private const val FALLBACK_TIMEOUT_MS = 18_000L

/**
 * Structured output from Module 3 (Smart Prompt Enhancement Engine).
 * Preserves exact user intent, extracts constraints & forbidden elements,
 * supports English / Hindi / Hinglish, and detects contradictory instructions.
 */
data class StructuredPromptPlan(
    val originalPrompt: String,
    val enhancedPrompt: String,
    val negativePrompt: String,
    val mainSubject: String,
    val environment: String = "",
    val objects: List<String> = emptyList(),
    val visualStyle: String = "Photorealistic",
    val cameraAngle: String = "",
    val lighting: String = "",
    val composition: String = "",
    val aspectRatio: String = "1:1",
    val targetType: PromptTarget = PromptTarget.PHOTO,
    val forbiddenElements: List<String> = emptyList(),
    val hasContradiction: Boolean = false,
    val clarificationQuestion: String = "",
    val engineUsed: String = "Gemini Prompt Intelligence"
)

/**
 * MODULE 3: Independent Smart Prompt Enhancement & Intent Intelligence Engine.
 *
 * Workflow:
 * User Prompt -> Intent Understanding -> Subject & Constraint Extraction ->
 * Faithful Prompt Enhancement -> Negative Prompt / Forbidden Element Locking ->
 * Contradiction Detection -> Ready for AI Router & Generation.
 *
 * Uses keyless Firebase AI Logic (`gemini-4-hydrogen` LOW + `gemini-3.5-flash-lite` MINIMAL)
 * with strict `Schema.obj(...)` structured JSON output and deterministic rule-based fallback
 * if offline so prompt safety and subject locks never break.
 */
class PromptIntelligenceEngine {

    private val planSchema = Schema.obj(
        properties = mapOf(
            "originalPrompt" to Schema.string(description = "Original user prompt"),
            "enhancedPrompt" to Schema.string(description = "Faithful enhanced English visual prompt preserving exact subject and intent"),
            "negativePrompt" to Schema.string(description = "Comma-separated unwanted elements to exclude"),
            "mainSubject" to Schema.string(description = "Exact primary subject requested by the user"),
            "environment" to Schema.string(description = "Setting, location, or background requested"),
            "objects" to Schema.array(
                items = Schema.string(),
                description = "Key objects explicitly requested or naturally belonging to the scene"
            ),
            "visualStyle" to Schema.string(description = "Artistic or photographic style"),
            "cameraAngle" to Schema.string(description = "Camera angle or shot framing"),
            "lighting" to Schema.string(description = "Lighting and weather mood"),
            "composition" to Schema.string(description = "Framing and composition"),
            "aspectRatio" to Schema.string(description = "Target aspect ratio e.g. 16:9, 1:1, 9:16"),
            "type" to Schema.enumeration(listOf("image", "video"), description = "Generation type"),
            "forbiddenElements" to Schema.array(
                items = Schema.string(),
                description = "Unwanted objects/humans/animals that must NOT appear"
            ),
            "hasContradiction" to Schema.boolean(description = "True only if the prompt has a genuine logical contradiction"),
            "clarificationQuestion" to Schema.string(description = "Short clarification question if hasContradiction is true, else empty string")
        ),
        optionalProperties = listOf(
            "environment",
            "objects",
            "cameraAngle",
            "lighting",
            "composition",
            "forbiddenElements",
            "clarificationQuestion"
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are a production AI Visual Prompt Intelligence Engine for Suyog AI Studio.
            Analyze the user's request (in English, Hindi, or Hinglish) and return strict JSON.

            ABSOLUTE NON-NEGOTIABLE RULES:
            1. Keep the user's original intent as the HIGHEST priority.
            2. Preserve the EXACT mainSubject requested by the user. NEVER replace or randomly alter it.
            3. If the user requests a forest, landscape, car, building, food, or product WITHOUT mentioning people,
               do NOT add humans, faces, portraits, bodies, or unrelated animals — explicitly put
               "human, person, face, portrait, people, unrelated animals" into negativePrompt and forbiddenElements!
            4. If the user asks for a variation (new camera angle, location, perspective, weather, lighting, composition, or style),
               apply that exact variation cleanly while keeping the requested subject faithful.
            5. Translate Hindi or Hinglish faithfully into natural, crystal-clear English visual descriptors.
            6. Add only genuinely helpful visual details (lighting, lens, composition, atmosphere) that match the user's request.
            7. Never invent details that contradict the user. If the user's prompt contains a direct contradiction
               (e.g. "bright sunny noon in pitch-black midnight sky" or "completely empty forest full of crowds"),
               set hasContradiction=true and write one short, helpful clarificationQuestion.
            8. Respect any explicit user exclusions ("no humans", "without text", "remove background clutter").
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = planSchema
        maxOutputTokens = 4096
        temperature = 0.25f
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    suspend fun analyzeAndEnhance(
        rawPrompt: String,
        target: PromptTarget,
        stylePreset: String,
        aspectRatio: AspectRatioOption,
        userNegativePrompt: String = "",
        previousContextPrompt: String? = null,
        isVariationRequest: Boolean = false
    ): StructuredPromptPlan {
        val cleanPrompt = rawPrompt.trim()
        if (cleanPrompt.length < 2) {
            return buildDeterministicPlan(
                rawPrompt = cleanPrompt,
                target = target,
                stylePreset = stylePreset,
                aspectRatio = aspectRatio,
                userNegativePrompt = userNegativePrompt
            )
        }

        val typeWire = if (target == PromptTarget.VIDEO) "video" else "image"
        val requestText = buildString {
            appendLine("USER REQUEST: $cleanPrompt")
            appendLine("TYPE: $typeWire")
            appendLine("STYLE: ${stylePreset.ifBlank { "As requested" }}")
            appendLine("ASPECT RATIO: ${aspectRatio.wireValue}")
            if (userNegativePrompt.isNotBlank()) {
                appendLine("USER NEGATIVE PROMPT (MUST EXCLUDE): ${userNegativePrompt.trim()}")
            }
            if (!previousContextPrompt.isNullOrBlank()) {
                appendLine("PRIOR SESSION VISUAL CONTEXT (merge ONLY if user request is a follow-up modification): ${previousContextPrompt.take(400)}")
            }
            if (isVariationRequest) {
                appendLine("VARIATION MODE: Create a fresh distinct angle/composition/lighting variation of the EXACT same subject.")
            }
        }

        return try {
            val rawJson = runWithFallback { model ->
                val sb = StringBuilder()
                model.generateContentStream(requestText).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            parsePlanJson(
                rawJson = rawJson,
                originalPrompt = cleanPrompt,
                target = target,
                stylePreset = stylePreset,
                aspectRatio = aspectRatio,
                userNegativePrompt = userNegativePrompt,
                engineUsed = "Gemini Prompt Intelligence"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud Prompt Intelligence unavailable (${e.javaClass.simpleName}); using deterministic guard", e)
            buildDeterministicPlan(
                rawPrompt = cleanPrompt,
                target = target,
                stylePreset = stylePreset,
                aspectRatio = aspectRatio,
                userNegativePrompt = userNegativePrompt
            )
        }
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary prompt intelligence timed out; switching to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary prompt intelligence transient error; switching to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in msg || Regex("\\b(?:400|401|403)\\b").containsMatchIn(msg)) return false
            return Regex("\\b(?:429|503|504)\\b").containsMatchIn(msg) ||
                listOf("unavailable", "overloaded", "quota", "rate limit", "deadline").any { it in msg }
        }
        return false
    }

    companion object {
        private val HUMAN_INTENT_KEYWORDS = listOf(
            "person", "people", "human", "man", "woman", "boy", "girl", "child", "kid", "baby",
            "face", "portrait", "selfie", "couple", "family", "friend", "hero", "warrior", "king",
            "queen", "doctor", "astronaut", "driver", "singer", "dancer", "crowd", "actor", "model",
            "ladka", "ladki", "aadmi", "aurat", "insaan", "bachcha", "log", "chehra", "character",
            "bride", "groom", "soldier", "farmer", "teacher", "student", "chef", "monk", "guru"
        )

        private val ANIMAL_INTENT_KEYWORDS = listOf(
            "dog", "cat", "lion", "tiger", "bird", "horse", "elephant", "wolf", "fox", "deer",
            "bear", "fish", "shark", "dragon", "butterfly", "cow", "monkey", "animal", "pet",
            "kutta", "billi", "sher", "hathi", "pakshi", "ghoda", "wildlife"
        )

        private val NON_HUMAN_SUBJECT_KEYWORDS = listOf(
            "forest", "jungle", "tree", "mountain", "river", "ocean", "sea", "beach", "waterfall",
            "landscape", "sunset", "sunrise", "sky", "garden", "flower", "desert", "valley", "lake",
            "car", "bike", "motorcycle", "truck", "train", "plane", "ship", "spaceship", "vehicle",
            "house", "building", "castle", "temple", "city", "street", "bridge", "room", "interior",
            "product", "bottle", "watch", "phone", "laptop", "food", "pizza", "coffee", "cake", "logo"
        )

        /**
         * Determines whether the user's prompt explicitly asks for humans/people.
         * If false and the prompt asks for a non-human scene (forest, car, landscape, etc.),
         * we strictly add human/face exclusions to the negative prompt.
         */
        fun promptMentionsHuman(prompt: String): Boolean {
            val lower = prompt.lowercase(Locale.US)
            return HUMAN_INTENT_KEYWORDS.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(lower) }
        }

        fun promptMentionsAnimal(prompt: String): Boolean {
            val lower = prompt.lowercase(Locale.US)
            return ANIMAL_INTENT_KEYWORDS.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(lower) }
        }

        fun promptFocusesOnNonHumanScene(prompt: String): Boolean {
            val lower = prompt.lowercase(Locale.US)
            return !promptMentionsHuman(lower) &&
                NON_HUMAN_SUBJECT_KEYWORDS.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(lower) }
        }

        /**
         * Detects clear contradictions in a prompt so the UI can warn/clarify honestly.
         */
        fun detectPromptContradiction(prompt: String): Pair<Boolean, String> {
            val lower = prompt.lowercase(Locale.US)
            val hasBrightDay = listOf("bright sunny", "broad daylight", "noon sunlight", "sunny afternoon").any { it in lower }
            val hasPitchNight = listOf("pitch black night", "midnight darkness", "starry midnight", "total darkness").any { it in lower }
            if (hasBrightDay && hasPitchNight) {
                return true to "Your prompt requests both bright daytime sunlight and pitch-black midnight. Should this scene be daytime or nighttime?"
            }

            val hasEmptyNoPeople = listOf("completely empty", "no people", "no humans", "deserted", "uninhabited").any { it in lower }
            val hasCrowd = listOf("crowded with", "full of people", "busy crowd", "hundreds of people").any { it in lower }
            if (hasEmptyNoPeople && hasCrowd) {
                return true to "Your prompt asks for both a completely empty scene and a crowd of people. Should people be included or excluded?"
            }

            return false to ""
        }

        /**
         * Builds strict subject-preserving negative prompts so e.g. a forest or car prompt
         * NEVER hallucinates random human faces, bodies, or watermarks.
         */
        fun buildStrictNegativePrompt(
            originalPrompt: String,
            modelNegativePrompt: String = "",
            userNegativePrompt: String = ""
        ): String {
            val parts = linkedSetOf<String>()
            userNegativePrompt.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { parts += it }
            modelNegativePrompt.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { parts += it }

            if (promptFocusesOnNonHumanScene(originalPrompt)) {
                parts += "human"
                parts += "person"
                parts += "face"
                parts += "portrait"
                parts += "human body"
                parts += "people"
                if (!promptMentionsAnimal(originalPrompt)) {
                    parts += "unrelated animals"
                }
            }
            parts += "watermark"
            parts += "random text"
            parts += "distorted anatomy"
            parts += "blurry artifacts"
            return parts.joinToString(", ")
        }

        fun parsePlanJson(
            rawJson: String,
            originalPrompt: String,
            target: PromptTarget,
            stylePreset: String,
            aspectRatio: AspectRatioOption,
            userNegativePrompt: String = "",
            engineUsed: String = "Gemini Prompt Intelligence"
        ): StructuredPromptPlan {
            val root = JSONObject(rawJson)
            val enhanced = root.optString("enhancedPrompt").trim().ifBlank { originalPrompt }
            val mainSubject = root.optString("mainSubject").trim().ifBlank {
                originalPrompt.take(72)
            }
            val modelNeg = root.optString("negativePrompt").trim()
            val mergedNeg = buildStrictNegativePrompt(
                originalPrompt = "$originalPrompt $mainSubject",
                modelNegativePrompt = modelNeg,
                userNegativePrompt = userNegativePrompt
            )
            val objectsArr = root.optJSONArray("objects")
            val objects = buildList {
                if (objectsArr != null) {
                    for (i in 0 until objectsArr.length()) {
                        val v = objectsArr.optString(i).trim()
                        if (v.isNotBlank()) add(v)
                    }
                }
            }
            val forbiddenArr = root.optJSONArray("forbiddenElements")
            val forbidden = linkedSetOf<String>()
            if (forbiddenArr != null) {
                for (i in 0 until forbiddenArr.length()) {
                    val v = forbiddenArr.optString(i).trim()
                    if (v.isNotBlank()) forbidden += v
                }
            }
            if (promptFocusesOnNonHumanScene("$originalPrompt $mainSubject")) {
                forbidden += "humans"
                forbidden += "human faces"
            }

            val (detContradiction, detQuestion) = detectPromptContradiction(originalPrompt)
            val hasContradiction = root.optBoolean("hasContradiction", false) || detContradiction
            val clarification = root.optString("clarificationQuestion").trim().ifBlank { detQuestion }

            return StructuredPromptPlan(
                originalPrompt = originalPrompt,
                enhancedPrompt = enhanced,
                negativePrompt = mergedNeg,
                mainSubject = mainSubject,
                environment = root.optString("environment").trim(),
                objects = objects,
                visualStyle = root.optString("visualStyle").trim().ifBlank { stylePreset },
                cameraAngle = root.optString("cameraAngle").trim(),
                lighting = root.optString("lighting").trim(),
                composition = root.optString("composition").trim(),
                aspectRatio = root.optString("aspectRatio").trim().ifBlank { aspectRatio.wireValue },
                targetType = target,
                forbiddenElements = forbidden.toList(),
                hasContradiction = hasContradiction,
                clarificationQuestion = clarification,
                engineUsed = engineUsed
            )
        }

        fun buildDeterministicPlan(
            rawPrompt: String,
            target: PromptTarget,
            stylePreset: String,
            aspectRatio: AspectRatioOption,
            userNegativePrompt: String = ""
        ): StructuredPromptPlan {
            val clean = rawPrompt.trim()
            val (hasContradiction, clarification) = detectPromptContradiction(clean)
            val neg = buildStrictNegativePrompt(
                originalPrompt = clean,
                userNegativePrompt = userNegativePrompt
            )
            val forbidden = if (promptFocusesOnNonHumanScene(clean)) {
                listOf("humans", "human faces", "unrelated people")
            } else {
                listOf("watermarks", "unwanted artifacts")
            }
            val enhanced = buildString {
                append(clean)
                if (stylePreset.isNotBlank() && !clean.contains(stylePreset, ignoreCase = true)) {
                    append(", ").append(stylePreset).append(" style")
                }
                append(", crisp focus, balanced composition, aspect ratio ").append(aspectRatio.wireValue)
                if (promptFocusesOnNonHumanScene(clean)) {
                    append(", strictly no humans or faces in frame")
                }
            }
            return StructuredPromptPlan(
                originalPrompt = clean,
                enhancedPrompt = enhanced,
                negativePrompt = neg,
                mainSubject = clean.take(72),
                visualStyle = stylePreset.ifBlank { "Photorealistic" },
                aspectRatio = aspectRatio.wireValue,
                targetType = target,
                forbiddenElements = forbidden,
                hasContradiction = hasContradiction,
                clarificationQuestion = clarification,
                engineUsed = "Local Subject-Lock Guard"
            )
        }

        /**
         * Composes the final generation prompt combining the enhanced visual prompt with
         * explicit subject-lock and exclusion constraints.
         */
        fun composeGenerationPrompt(
            plan: StructuredPromptPlan,
            isVariation: Boolean = false
        ): String = buildString {
            append(plan.enhancedPrompt.trim())
            if (isVariation) {
                append(". Fresh distinct camera perspective, framing, and lighting variation of the exact same subject.")
            }
            if (plan.negativePrompt.isNotBlank()) {
                append(". Strictly avoid: ").append(plan.negativePrompt.trim().take(240))
            }
            append(". Keep main subject exact: ").append(plan.mainSubject.trim().take(100))
        }.trim()
    }
}
