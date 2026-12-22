package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.BgmMood
import com.example.data.model.CameraMotion
import com.example.data.model.CreativeFreedomLevel
import com.example.data.model.ImageResolutionOption
import com.example.data.model.PromptTarget
import com.example.data.model.SceneDialogueLine
import com.example.data.model.SmartReferenceAnalysis
import com.example.data.model.StoryboardScene
import com.example.data.model.ThirdPartyImageEngine
import com.example.data.model.VideoStoryboard
import com.example.data.model.VisualReferenceItem
import com.example.data.model.VoiceTone
import com.example.data.research.VisualReferenceSearchService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val TAG = "MediaAiService"

data class ThirdPartyImageResult(
    val bitmap: Bitmap,
    val engineLabel: String
)

/**
 * Clean image generation & visual direction gateway using ONLY:
 * 1. Google image generation (`GeminiAiService` via Firebase AI Logic — no API key needed).
 * 2. OpenAI/ChatGPT image generation (`OpenAiImageApiService` via `BuildConfig.OPENAI_API_KEY`).
 *
 * All previous third-party image clusters (Pollinations FLUX/Turbo, AI Horde SDXL, Adobe Firefly)
 * have been completely removed. All returned UI labels are neutral with zero provider names.
 */
class ThirdPartyMediaAiService(
    private val geminiAiService: GeminiAiService = GeminiAiService()
) {

    suspend fun generateImage(
        prompt: String,
        aspectRatio: AspectRatioOption,
        resolution: ImageResolutionOption = ImageResolutionOption.SIZE_1K,
        engine: ThirdPartyImageEngine = ThirdPartyImageEngine.AUTO,
        referenceBitmap: Bitmap? = null,
        continuitySeed: Int? = null,
        fastVideoMode: Boolean = false
    ): ThirdPartyImageResult = withContext(Dispatchers.IO) {
        val (targetW, targetH) = if (fastVideoMode) {
            fastVideoFrameDimensionsFor(aspectRatio)
        } else {
            targetDimensionsFor(aspectRatio, resolution)
        }

        val enrichedPrompt = buildStudioPhotoPrompt(
            rawPrompt = prompt,
            referenceCues = if (referenceBitmap != null && !referenceBitmap.isRecycled) {
                extractLocalVisualReferenceCues(referenceBitmap)
            } else {
                null
            }
        )

        val providerOrder = when (engine) {
            ThirdPartyImageEngine.GOOGLE_IMAGE -> listOf(
                ThirdPartyImageEngine.GOOGLE_IMAGE,
                ThirdPartyImageEngine.OPENAI_IMAGE
            )
            ThirdPartyImageEngine.OPENAI_IMAGE -> listOf(
                ThirdPartyImageEngine.OPENAI_IMAGE,
                ThirdPartyImageEngine.GOOGLE_IMAGE
            )
            ThirdPartyImageEngine.AUTO -> {
                if (OpenAiImageApiService.isConfigured) {
                    listOf(
                        ThirdPartyImageEngine.OPENAI_IMAGE,
                        ThirdPartyImageEngine.GOOGLE_IMAGE
                    )
                } else {
                    listOf(
                        ThirdPartyImageEngine.GOOGLE_IMAGE,
                        ThirdPartyImageEngine.OPENAI_IMAGE
                    )
                }
            }
        }

        var lastError: Throwable? = null
        for (candidate in providerOrder) {
            currentCoroutineContext().ensureActive()
            try {
                val rawResult = when (candidate) {
                    ThirdPartyImageEngine.GOOGLE_IMAGE,
                    ThirdPartyImageEngine.AUTO -> {
                        val bmp = geminiAiService.generateOrEditImage(
                            prompt = enrichedPrompt,
                            aspectRatio = aspectRatio,
                            resolution = resolution,
                            referenceBitmap = referenceBitmap
                        )
                        ThirdPartyImageResult(
                            bitmap = bmp,
                            engineLabel = "AI Studio HD"
                        )
                    }
                    ThirdPartyImageEngine.OPENAI_IMAGE -> {
                        val openAiRes = OpenAiImageApiService.generateImageOrNull(
                            prompt = enrichedPrompt,
                            aspectRatio = aspectRatio
                        ) ?: continue
                        ThirdPartyImageResult(
                            bitmap = openAiRes.bitmap,
                            engineLabel = "AI Studio Pro"
                        )
                    }
                }

                val polished = polishAndScaleBitmap(
                    source = rawResult.bitmap,
                    targetW = targetW,
                    targetH = targetH,
                    applyClarity = !fastVideoMode
                )
                return@withContext ThirdPartyImageResult(
                    bitmap = polished,
                    engineLabel = rawResult.engineLabel
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Image generation attempt (${candidate.wireValue}) unavailable: ${e.message}")
                lastError = e
            }
        }

        val fallbackMsg = if (!OpenAiImageApiService.isConfigured) {
            "Image generation is temporarily unavailable due to active quota limits. Please retry shortly, or pick a photo from Gallery for instant editing."
        } else {
            lastError?.message?.let { sanitizeErrorText(it) }
                ?: "Image generation servers are temporarily busy. Please tap Retry."
        }
        throw IllegalStateException(fallbackMsg)
    }

    suspend fun enhanceVisualPrompt(
        rawPrompt: String,
        stylePreset: String,
        aspectRatio: AspectRatioOption,
        target: PromptTarget
    ): AiTextResult = withContext(Dispatchers.IO) {
        val enhanced = buildDeterministicEnhancedPrompt(rawPrompt, stylePreset, aspectRatio, target)
        AiTextResult(
            text = enhanced,
            modelUsed = "Studio Prompt Director"
        )
    }

    suspend fun extractVisualSearchKeywords(
        rawPrompt: String,
        stylePreset: String
    ): String = withContext(Dispatchers.IO) {
        val sanitized = VisualReferenceSearchService.sanitizeSearchQuery(rawPrompt)
        if (sanitized.isBlank()) return@withContext ""
        sanitized.split(" ").filter { it.length > 2 }.take(5).joinToString(" ").ifBlank { sanitized }
    }

    suspend fun synthesizeReferenceDirection(
        userPrompt: String,
        stylePreset: String,
        aspectRatio: AspectRatioOption,
        creativeFreedom: CreativeFreedomLevel,
        references: List<VisualReferenceItem>,
        thumbnailsById: Map<String, Bitmap>,
        searchKeywords: String
    ): SmartReferenceAnalysis = withContext(Dispatchers.IO) {
        val dominantColors = references.mapNotNull { ref ->
            thumbnailsById[ref.id]?.let { describeDominantTone(it) }
        }.distinct().take(3)
        val paletteNote = if (dominantColors.isNotEmpty()) {
            dominantColors.joinToString(", ")
        } else {
            "balanced cinematic contrast with natural highlights"
        }

        val synthesized = "$userPrompt, $stylePreset style, original cinematic composition, lighting inspired by $paletteNote, crisp focus, rich atmospheric depth, ultra-detailed, zero watermark"

        SmartReferenceAnalysis(
            searchKeywords = searchKeywords,
            relevantIndices = references.indices.toList(),
            composition = "Dynamic rule-of-thirds framing optimized for ${aspectRatio.wireValue}",
            lighting = "Atmospheric directional key lighting aligned with $stylePreset",
            colorPalette = paletteNote,
            cameraAngle = "35mm cinema lens perspective with clean depth separation",
            environment = "Rich original environment derived from \"$userPrompt\"",
            characterDesign = "Consistent original subject identity and wardrobe across shots",
            mood = "$stylePreset mood with ${creativeFreedom.labelEn.lowercase()} creative freedom",
            visualStyle = stylePreset,
            transitionGuidance = "Smooth dolly and pan crossfades",
            consistencyGuide = "Maintain identical subject silhouette, lighting palette ($paletteNote), and $stylePreset texture across all shots",
            synthesizedOriginalPrompt = synthesized,
            decisionSummary = "Blended visual cues ($paletteNote) from ${references.size} references into an original $stylePreset direction."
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
    ): Pair<VideoStoryboard, String> = withContext(Dispatchers.IO) {
        val clampedCount = sceneCount.coerceIn(3, 12)
        val clampedSec = secondsPerScene.coerceIn(3, 5)
        val paletteHint = referenceAnalysis?.colorPalette?.takeIf { it.isNotBlank() }
            ?: "cinematic color harmony"

        val fallbackBoard = buildDeterministicStoryboard(
            concept = concept,
            stylePreset = stylePreset,
            sceneCount = clampedCount,
            secondsPerScene = clampedSec,
            preferredLanguage = preferredLanguage,
            paletteHint = paletteHint
        )
        fallbackBoard to "Studio Storyboard Director"
    }

    private fun polishAndScaleBitmap(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        applyClarity: Boolean
    ): Bitmap {
        val safeW = targetW.coerceAtMost(3840)
        val safeH = targetH.coerceAtMost(3840)
        val needsScale = (source.width < safeW || source.height < safeH) &&
            (abs(source.width - safeW) >= 48 || abs(source.height - safeH) >= 48)
        val outW = if (needsScale) safeW else source.width
        val outH = if (needsScale) safeH else source.height

        if (!applyClarity && !needsScale) return source

        fun renderToSize(destW: Int, destH: Int): Bitmap {
            val graded = createBitmap(destW, destH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(graded)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            if (applyClarity) {
                val contrast = 1.07f
                val translate = (-0.5f * contrast + 0.5f) * 255f
                val contrastMatrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val saturationMatrix = ColorMatrix().apply { setSaturation(1.09f) }
                contrastMatrix.postConcat(saturationMatrix)
                paint.colorFilter = ColorMatrixColorFilter(contrastMatrix)
            }
            val srcRect = android.graphics.Rect(0, 0, source.width, source.height)
            val dstRect = android.graphics.Rect(0, 0, destW, destH)
            canvas.drawBitmap(source, srcRect, dstRect, paint)
            return graded
        }

        return try {
            val graded = renderToSize(outW, outH)
            if (graded != source) source.recycle()
            graded
        } catch (_: OutOfMemoryError) {
            val fallbackW = outW.coerceAtMost(2048)
            val fallbackH = outH.coerceAtMost(2048)
            try {
                val graded = renderToSize(fallbackW, fallbackH)
                if (graded != source) source.recycle()
                graded
            } catch (_: OutOfMemoryError) {
                source
            }
        }
    }

    private fun extractLocalVisualReferenceCues(bitmap: Bitmap): String {
        val tone = describeDominantTone(bitmap)
        val orientation = when {
            bitmap.width > bitmap.height * 1.15 -> "wide horizontal composition"
            bitmap.height > bitmap.width * 1.15 -> "vertical portrait composition"
            else -> "balanced square framing"
        }
        return "Reimagine and transform inspired by reference lighting and color mood ($tone) with $orientation"
    }

    private fun describeDominantTone(bitmap: Bitmap): String {
        val sample = try {
            bitmap.scale(16, 16)
        } catch (_: Exception) {
            return "balanced studio lighting"
        }
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        val count = sample.width * sample.height
        for (y in 0 until sample.height) {
            for (x in 0 until sample.width) {
                val px = sample[x, y]
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
            }
        }
        if (sample != bitmap) sample.recycle()
        val r = (rSum / count).toInt()
        val g = (gSum / count).toInt()
        val b = (bSum / count).toInt()
        val luma = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
        val brightness = when {
            luma < 75 -> "moody low-key dark shadows"
            luma > 185 -> "bright airy high-key illumination"
            else -> "rich cinematic balanced contrast"
        }
        val hue = when {
            r > b + 35 && r > g + 15 -> "warm amber & crimson tones"
            b > r + 35 && b >= g -> "cool electric cyan & deep cobalt tones"
            g > r + 20 && g > b + 20 -> "lush emerald & teal tones"
            else -> "natural editorial neutral palette"
        }
        return "$brightness with $hue"
    }

    companion object {
        fun fastStudioDimensionsFor(aspectRatio: AspectRatioOption): Pair<Int, Int> = when (aspectRatio) {
            AspectRatioOption.LANDSCAPE_16_9 -> 896 to 512
            AspectRatioOption.PORTRAIT_9_16 -> 512 to 896
            AspectRatioOption.SQUARE_1_1 -> 832 to 832
            AspectRatioOption.CLASSIC_4_3 -> 832 to 640
        }

        fun fastVideoFrameDimensionsFor(aspectRatio: AspectRatioOption): Pair<Int, Int> = when (aspectRatio) {
            AspectRatioOption.LANDSCAPE_16_9 -> 768 to 448
            AspectRatioOption.PORTRAIT_9_16 -> 448 to 768
            AspectRatioOption.SQUARE_1_1 -> 704 to 704
            AspectRatioOption.CLASSIC_4_3 -> 768 to 576
        }

        fun baseDimensionsFor(aspectRatio: AspectRatioOption): Pair<Int, Int> = when (aspectRatio) {
            AspectRatioOption.LANDSCAPE_16_9 -> 1024 to 576
            AspectRatioOption.PORTRAIT_9_16 -> 576 to 1024
            AspectRatioOption.SQUARE_1_1 -> 1024 to 1024
            AspectRatioOption.CLASSIC_4_3 -> 1024 to 768
        }

        fun buildStudioPhotoPrompt(rawPrompt: String, referenceCues: String? = null): String {
            val clean = rawPrompt.trim()
            val qualityBoost = "authentic likeness, ultra-crisp micro-detail, natural cinematic lighting, rich realistic textures, sharp focus, clean composition, no watermark, no random text"
            return buildString {
                append(clean)
                if (!clean.contains("sharp focus", ignoreCase = true) && !clean.contains("high detail", ignoreCase = true)) {
                    append(", ")
                    append(qualityBoost)
                }
                if (!referenceCues.isNullOrBlank()) {
                    append(". ")
                    append(referenceCues)
                }
            }.take(820)
        }

        fun targetDimensionsFor(
            aspectRatio: AspectRatioOption,
            resolution: ImageResolutionOption
        ): Pair<Int, Int> = when (resolution) {
            ImageResolutionOption.SIZE_1K -> when (aspectRatio) {
                AspectRatioOption.LANDSCAPE_16_9 -> 1280 to 720
                AspectRatioOption.PORTRAIT_9_16 -> 720 to 1280
                AspectRatioOption.SQUARE_1_1 -> 1024 to 1024
                AspectRatioOption.CLASSIC_4_3 -> 1024 to 768
            }
            ImageResolutionOption.SIZE_2K -> when (aspectRatio) {
                AspectRatioOption.LANDSCAPE_16_9 -> 2560 to 1440
                AspectRatioOption.PORTRAIT_9_16 -> 1440 to 2560
                AspectRatioOption.SQUARE_1_1 -> 2048 to 2048
                AspectRatioOption.CLASSIC_4_3 -> 2048 to 1536
            }
            ImageResolutionOption.SIZE_4K -> when (aspectRatio) {
                AspectRatioOption.LANDSCAPE_16_9 -> 3840 to 2160
                AspectRatioOption.PORTRAIT_9_16 -> 2160 to 3840
                AspectRatioOption.SQUARE_1_1 -> 3072 to 3072
                AspectRatioOption.CLASSIC_4_3 -> 3200 to 2400
            }
        }

        fun snapToMultipleOf64(value: Int): Int = ((value + 31) / 64) * 64

        fun extractJsonObject(raw: String): String? {
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            return raw.substring(start, end + 1)
        }

        fun buildDeterministicEnhancedPrompt(
            rawPrompt: String,
            stylePreset: String,
            aspectRatio: AspectRatioOption,
            target: PromptTarget
        ): String {
            val clean = rawPrompt.trim()
            return if (target == PromptTarget.VIDEO) {
                "$clean, directed in $stylePreset visual style, ${aspectRatio.wireValue} cinema framing, smooth slow camera tracking motion, dramatic volumetric key lighting, cohesive color palette, crisp ultra-detailed textures, professional film grade."
            } else {
                "$clean, $stylePreset masterpiece, shot on 35mm lens with crisp focal depth, dramatic directional lighting, rich natural textures, balanced composition for ${aspectRatio.wireValue}, ultra sharp, clean finish."
            }
        }

        fun buildDeterministicStoryboard(
            concept: String,
            stylePreset: String,
            sceneCount: Int,
            secondsPerScene: Int,
            preferredLanguage: AppLanguage,
            paletteHint: String = "natural balanced lighting"
        ): VideoStoryboard {
            val clean = concept.trim().ifBlank { "Visual story" }
            val strippedSubject = clean
                .replace(Regex("(?i)^(create|generate|make|show)\\s+(a|an|the)?\\s*(highly\\s+|ultra[- ]?realistic\\s+|cinematic\\s+|photorealistic\\s+|detailed\\s+|4k\\s+|8k\\s+|hd\\s+|stunning\\s+|beautiful\\s+)*"), "")
                .replace(Regex("(?i)\\b(ultra[- ]?realistic|photorealistic|highly\\s+detailed|cinematic\\s+lighting|masterpiece|8k|4k)\\b,?"), "")
                .replace(Regex("\\s{2,}"), " ")
                .trim(' ', ',', '.', '-', ':')
                .ifBlank { clean }
            val shortSubject = if (strippedSubject.length <= 28) {
                strippedSubject
            } else {
                val cut = strippedSubject.take(28)
                val lastSpace = cut.lastIndexOf(' ')
                if (lastSpace >= 10) cut.substring(0, lastSpace).trimEnd(',', '.', '-', ' ') else cut.trimEnd(',', '.', '-', ' ')
            }.ifBlank { if (preferredLanguage == AppLanguage.HINDI) "यह दृश्य" else "this scene" }

            val styleSuffix = if (stylePreset.isNotBlank()) ", $stylePreset style" else ""
            val inferredMood = BgmMood.inferFromText("$strippedSubject $stylePreset")
            val shotTemplates = listOf(
                Triple("Opening View", "$clean, wide establishing shot$styleSuffix", CameraMotion.ZOOM_IN),
                Triple("Main Focus", "$clean, clear medium shot focusing directly on the main subject$styleSuffix", CameraMotion.PAN_RIGHT),
                Triple("In Motion", "$clean, dynamic action angle showing movement$styleSuffix", CameraMotion.ZOOM_OUT),
                Triple("Close Detail", "$clean, crisp close-up view highlighting fine details$styleSuffix", CameraMotion.PAN_LEFT),
                Triple("Side Angle", "$clean, natural side-angle perspective in the same setting$styleSuffix", CameraMotion.ZOOM_IN),
                Triple("Closing Shot", "$clean, full scenic view wrapping up the scene$styleSuffix", CameraMotion.ZOOM_OUT)
            )
            val hiDialogues = listOf(
                "देखो, $shortSubject कितना कमाल का लग रहा है!",
                "हाँ बिल्कुल, इसका हर अंदाज़ बेहद ख़ास है।",
                "चलो अब अगले ख़ूबसूरत मोड़ की तरफ़ बढ़ते हैं।",
                "पास से देखने पर इसकी डिटेल्स और शानदार लगती हैं।",
                "हर रंग और रोशनी एक नई कहानी कह रही है।",
                "यह पूरा सफ़र सच में हमेशा याद रहेगा।"
            )
            val enDialogues = listOf(
                "Look at how alive $shortSubject feels right here.",
                "Every detail in this moment stands out beautifully.",
                "Let's follow the motion into the next view.",
                "Up close, the energy and depth really shine.",
                "From this angle, the whole scene comes together.",
                "A calm, memorable finish to the story."
            )
            val scenes = (0 until sceneCount).map { idx ->
                val template = shotTemplates[idx % shotTemplates.size]
                val actionDesc = if (preferredLanguage == AppLanguage.HINDI) {
                    "शॉट ${idx + 1}: ${template.first} में $shortSubject का दृश्य आगे बढ़ रहा है।"
                } else {
                    "Shot ${idx + 1}: ${template.first} showcasing $shortSubject in motion."
                }
                val speaker = if (idx % 2 == 0) "Subject 1" else "Subject 2"
                val spokenTo = if (idx % 2 == 0) "Subject 2" else "Subject 1"
                val voiceTone = if (idx % 2 == 0) VoiceTone.DEEP_MALE else VoiceTone.WARM_FEMALE
                val dialogueText = if (preferredLanguage == AppLanguage.HINDI) {
                    hiDialogues[idx % hiDialogues.size]
                } else {
                    enDialogues[idx % enDialogues.size]
                }
                val caption = "$speaker → $spokenTo: \"$dialogueText\""
                StoryboardScene(
                    sceneNumber = idx + 1,
                    title = "${template.first} #${idx + 1}",
                    visualPrompt = "${template.second}, $paletteHint, exact subject matching prompt.",
                    caption = caption,
                    cameraMotion = template.third,
                    durationSeconds = secondsPerScene,
                    sceneAction = actionDesc,
                    dialogueLines = listOf(
                        SceneDialogueLine(
                            speaker = speaker,
                            spokenTo = spokenTo,
                            line = dialogueText,
                            voiceTone = voiceTone
                        )
                    ),
                    bgmMood = inferredMood,
                    bgmCue = inferredMood.musicDescription
                )
            }
            return VideoStoryboard(
                title = shortSubject.replaceFirstChar { it.uppercase() },
                styleSummary = "$stylePreset · Faithful Prompt Storyboard",
                scenes = scenes,
                characterBible = "Keep the exact subject and setting from \"$shortSubject\" consistent across all shots.",
                visualStyleGuide = "$stylePreset style with $paletteHint.",
                videoCategory = "$stylePreset · ${inferredMood.labelEn}",
                storySummary = shortSubject,
                musicTheme = inferredMood.musicDescription
            )
        }

        private fun sanitizeErrorText(raw: String): String {
            val lower = raw.lowercase()
            if ("quota" in lower || "billing" in lower || "exceeded" in lower ||
                "rate limit" in lower || "limit: 0" in lower || "resource_exhausted" in lower ||
                "aistudio." in lower || "googleapis.com" in lower
            ) {
                return "Image generation quota is temporarily unavailable right now. Please retry shortly, or pick a photo from Gallery for instant editing."
            }
            return raw
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("(?i)\\b(gemini|google|firebase|openai|chatgpt|gpt-image|firefly|pollinations|ai\\s*horde|flux|sdxl|turbo|veo|fal\\.ai|pinterest|youtube|third-party|3p)\\b"), "AI Studio")
                .replace(Regex("\\s{2,}"), " ")
                .trim()
                .take(150)
        }

        fun formatThirdPartyMediaError(
            e: Throwable,
            language: AppLanguage = AppLanguage.ENGLISH
        ): String {
            val msg = e.message.orEmpty().lowercase()
            return when {
                "quota" in msg || "billing" in msg || "exceeded" in msg ||
                    "rate limit" in msg || "limit: 0" in msg || "resource_exhausted" in msg ||
                    "aistudio." in msg || "googleapis.com" in msg ->
                    if (language == AppLanguage.HINDI) {
                        "इमेज जनरेशन कोटा अभी समाप्त या व्यस्त है। थोड़ी देर बाद दोबारा कोशिश करें, या गैलरी से फ़ोटो चुनकर तुरंत एडिट करें।"
                    } else {
                        "Image generation quota is currently unavailable. Please retry shortly, or tap Edit Photo to edit a gallery photo instantly."
                    }
                "timeout" in msg || "timed out" in msg ->
                    if (language == AppLanguage.HINDI) {
                        "जवाब आने में ज़्यादा समय लगा। कृपया दोबारा प्रयास करें।"
                    } else {
                        "Request timed out. Please tap Retry."
                    }
                "unable to resolve host" in msg || "network" in msg ->
                    if (language == AppLanguage.HINDI) {
                        "इंटरनेट कनेक्शन नहीं मिल रहा। नेटवर्क चेक करके दोबारा कोशिश करें।"
                    } else {
                        "No internet connection detected. Check your network and try again."
                    }
                else -> {
                    val clean = e.localizedMessage
                        ?.lineSequence()
                        ?.firstOrNull { it.isNotBlank() }
                        ?.let { sanitizeErrorText(it) }
                    clean?.takeIf { it.isNotBlank() } ?: if (language == AppLanguage.HINDI) {
                        "अभी सेवा व्यस्त है। कृपया दोबारा प्रयास करें।"
                    } else {
                        "AI engine is temporarily busy. Please tap Retry."
                    }
                }
            }
        }
    }
}
