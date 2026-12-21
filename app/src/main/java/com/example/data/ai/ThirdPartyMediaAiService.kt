package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.util.Base64
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import com.example.BuildConfig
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
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.random.Random

private const val TAG = "ThirdPartyMediaAi"
private const val CONNECT_TIMEOUT_MS = 8_000
private const val READ_TIMEOUT_MS = 22_000
private const val MAX_IMAGE_BYTES = 16 * 1024 * 1024 // 16 MB safety cap
private const val MAX_TEXT_BYTES = 1 * 1024 * 1024 // 1 MB safety cap

data class ThirdPartyImageResult(
    val bitmap: Bitmap,
    val engineLabel: String
)

/**
 * 100% Third-Party Unlimited AI Photo & Video Generation Engine.
 * Uses ZERO Gemini, ZERO ChatGPT/OpenAI, and ZERO Firebase AI Logic calls for image/video creation.
 *
 * Image Generation Backends:
 * 1. Pollinations FLUX (`https://image.pollinations.ai/prompt/...`, model=flux)
 * 2. Pollinations Turbo (`https://image.pollinations.ai/prompt/...`, model=turbo)
 * 3. AI Horde Open Crowdsourced Cluster (`https://aihorde.net/api/v2/generate/async`, Stable Diffusion XL / FLUX)
 *
 * Storyboard & Prompt Direction:
 * - Pollinations Open Text Gateway (`https://text.pollinations.ai/openai`) with deterministic cinematic fallback.
 */
class ThirdPartyMediaAiService {

    private val pollinationsKey: String?
        get() {
            val raw = BuildConfig.POLLINATIONS_API_KEY.trim()
            return if (raw.isEmpty() || raw.endsWith("_DEFAULT_VALUE")) null else raw
        }

    /**
     * Generates a studio-grade original AI photo using ONLY unlimited third-party image clusters.
     * In AUTO_UNLIMITED mode, races Pollinations FLUX vs Pollinations Turbo in parallel with zero-latency
     * local studio prompt crafting (no slow remote LLM rewrite) so sharp photos return in ~3–5 seconds!
     */
    suspend fun generateImage(
        prompt: String,
        aspectRatio: AspectRatioOption,
        resolution: ImageResolutionOption = ImageResolutionOption.SIZE_1K,
        engine: ThirdPartyImageEngine = ThirdPartyImageEngine.AUTO_UNLIMITED,
        referenceBitmap: Bitmap? = null,
        continuitySeed: Int? = null,
        fastVideoMode: Boolean = false
    ): ThirdPartyImageResult = withContext(Dispatchers.IO) {
        val (baseW, baseH) = if (fastVideoMode) {
            fastVideoFrameDimensionsFor(aspectRatio)
        } else {
            baseDimensionsFor(aspectRatio)
        }
        val (targetW, targetH) = if (fastVideoMode) {
            baseW to baseH
        } else {
            targetDimensionsFor(aspectRatio, resolution)
        }
        val seed = continuitySeed ?: Random.nextInt(10_000, 9_999_999)

        val enrichedPrompt = buildStudioPhotoPrompt(
            rawPrompt = prompt,
            referenceCues = if (referenceBitmap != null && !referenceBitmap.isRecycled) {
                extractLocalVisualReferenceCues(referenceBitmap)
            } else {
                null
            }
        )

        // 1. Prioritize Adobe Firefly Services API v3 Ultra whenever configured for ADOBE_FIREFLY_ULTRA or AUTO_UNLIMITED
        if (engine == ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA ||
            (engine == ThirdPartyImageEngine.AUTO_UNLIMITED && !fastVideoMode)
        ) {
            try {
                val firefly = AdobeFireflyService.generateImageOrNull(
                    prompt = enrichedPrompt,
                    aspectRatio = aspectRatio
                )
                if (firefly != null) {
                    val polished = polishAndScaleBitmap(firefly.bitmap, targetW, targetH, applyClarity = false)
                    return@withContext ThirdPartyImageResult(
                        bitmap = polished,
                        engineLabel = firefly.engineLabel
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Adobe Firefly v3 Ultra unavailable (${e.message}); falling back to FLUX/Turbo", e)
            }
        }

        // Fast quality-aware parallel race when AUTO_UNLIMITED or ADOBE_FIREFLY_ULTRA fallback runs (~3-5s turnaround)
        if (engine == ThirdPartyImageEngine.AUTO_UNLIMITED ||
            engine == ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA
        ) {
            val raced = racePollinationsFluxAndTurbo(
                prompt = enrichedPrompt,
                width = baseW,
                height = baseH,
                seed = seed,
                preferSpeedForVideo = fastVideoMode
            )
            if (raced != null) {
                val polished = polishAndScaleBitmap(raced.bitmap, targetW, targetH, applyClarity = !fastVideoMode)
                val label = if (engine == ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA && !AdobeFireflyService.isConfigured) {
                    "${raced.engineLabel} · Firefly Fallback"
                } else {
                    raced.engineLabel
                }
                return@withContext ThirdPartyImageResult(
                    bitmap = polished,
                    engineLabel = label
                )
            }
            // Fallback to AI Horde if both Pollinations endpoints are temporarily busy
            val horde = fetchAiHordeImage(
                prompt = enrichedPrompt,
                width = snapToMultipleOf64(baseW.coerceIn(512, 768)),
                height = snapToMultipleOf64(baseH.coerceIn(512, 768)),
                seed = seed
            )
            val polished = polishAndScaleBitmap(horde.bitmap, targetW, targetH, applyClarity = !fastVideoMode)
            return@withContext ThirdPartyImageResult(bitmap = polished, engineLabel = horde.engineLabel)
        }

        val providerOrder = when (engine) {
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
                ThirdPartyImageEngine.POLLINATIONS_TURBO,
                ThirdPartyImageEngine.POLLINATIONS_FLUX
            )
            ThirdPartyImageEngine.AUTO_UNLIMITED -> listOf(
                ThirdPartyImageEngine.POLLINATIONS_TURBO,
                ThirdPartyImageEngine.POLLINATIONS_FLUX,
                ThirdPartyImageEngine.AI_HORDE_SDXL
            )
        }

        var lastError: Throwable? = null
        for (candidate in providerOrder) {
            currentCoroutineContext().ensureActive()
            try {
                val rawResult = when (candidate) {
                    ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA ->
                        AdobeFireflyService.generateImageOrNull(
                            prompt = enrichedPrompt,
                            aspectRatio = aspectRatio
                        ) ?: throw IllegalStateException("Adobe Firefly credentials not configured.")
                    ThirdPartyImageEngine.POLLINATIONS_FLUX ->
                        fetchPollinationsImage(
                            prompt = enrichedPrompt,
                            model = "flux",
                            width = baseW,
                            height = baseH,
                            seed = seed,
                            label = "Pollinations FLUX Pro",
                            timeoutMs = if (fastVideoMode) 7_500L else 9_500L
                        )
                    ThirdPartyImageEngine.POLLINATIONS_TURBO ->
                        fetchPollinationsImage(
                            prompt = enrichedPrompt,
                            model = "turbo",
                            width = baseW,
                            height = baseH,
                            seed = seed,
                            label = "Pollinations Turbo HD",
                            timeoutMs = if (fastVideoMode) 6_800L else 8_500L
                        )
                    ThirdPartyImageEngine.AI_HORDE_SDXL,
                    ThirdPartyImageEngine.AUTO_UNLIMITED ->
                        fetchAiHordeImage(
                            prompt = enrichedPrompt,
                            width = snapToMultipleOf64(baseW.coerceIn(512, 768)),
                            height = snapToMultipleOf64(baseH.coerceIn(512, 768)),
                            seed = seed
                        )
                }

                val polished = polishAndScaleBitmap(rawResult.bitmap, targetW, targetH, applyClarity = !fastVideoMode)
                return@withContext ThirdPartyImageResult(
                    bitmap = polished,
                    engineLabel = rawResult.engineLabel
                )
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Third-party provider ${candidate.wireValue} timed out: ${e.message}")
                lastError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Third-party provider ${candidate.wireValue} failed: ${e.message}")
                lastError = e
            }
        }

        throw IllegalStateException(
            lastError?.message ?: "All third-party image servers are temporarily busy. Please retry."
        )
    }

    /**
     * Races Pollinations FLUX and Pollinations Turbo in parallel:
     * - If FLUX wins first -> returns FLUX immediately & cancels Turbo.
     * - If Turbo wins first -> gives FLUX a brief grace window (1.1s for photos, 0.25s for video)
     *   to finish for maximum quality, otherwise returns Turbo immediately & cancels FLUX.
     */
    private suspend fun racePollinationsFluxAndTurbo(
        prompt: String,
        width: Int,
        height: Int,
        seed: Int,
        preferSpeedForVideo: Boolean
    ): ThirdPartyImageResult? = coroutineScope {
        val resultChannel = Channel<Pair<String, ThirdPartyImageResult?>>(capacity = 2)
        val timeoutMs = if (preferSpeedForVideo) 6_500L else 8_000L

        val fluxJob = launch {
            val res = try {
                fetchPollinationsImage(
                    prompt = prompt,
                    model = "flux",
                    width = width,
                    height = height,
                    seed = seed,
                    label = "Pollinations FLUX Pro (3P)",
                    timeoutMs = timeoutMs
                )
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Parallel FLUX timed out: ${e.message}")
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Parallel FLUX skipped: ${e.message}")
                null
            }
            resultChannel.trySend("flux" to res)
        }

        val turboJob = launch {
            val res = try {
                fetchPollinationsImage(
                    prompt = prompt,
                    model = "turbo",
                    width = width,
                    height = height,
                    seed = seed,
                    label = "Pollinations Turbo HD (3P)",
                    timeoutMs = timeoutMs
                )
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Parallel Turbo timed out: ${e.message}")
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Parallel Turbo skipped: ${e.message}")
                null
            }
            resultChannel.trySend("turbo" to res)
        }

        var winner: ThirdPartyImageResult? = null
        try {
            val first = resultChannel.receive()
            if (first.second != null) {
                if (first.first == "flux") {
                    winner = first.second
                } else {
                    // Turbo finished first (~2-3s): brief grace window so FLUX wins only if nearly done
                    val graceMs = if (preferSpeedForVideo) 80L else 250L
                    val second = withTimeoutOrNull(graceMs) { resultChannel.receive() }
                    if (second?.second != null && second.first == "flux") {
                        first.second?.bitmap?.recycle()
                        winner = second.second
                    } else {
                        winner = first.second
                    }
                }
            } else {
                // First failed -> wait for the remaining engine
                val second = resultChannel.receive()
                winner = second.second
            }
        } finally {
            fluxJob.cancel()
            turboJob.cancel()
            resultChannel.close()
        }
        winner
    }

    private suspend fun fetchPollinationsImage(
        prompt: String,
        model: String,
        width: Int,
        height: Int,
        seed: Int,
        label: String,
        timeoutMs: Long = 20_000L
    ): ThirdPartyImageResult = withTimeout(timeoutMs) {
        val encoded = URLEncoder.encode(prompt, "UTF-8").replace("+", "%20")
        // enhance=false skips Pollinations' slow server-side LLM rewrite (saves 4–8s!) because we craft crisp prompts locally
        val query = "model=$model&width=$width&height=$height&seed=$seed&nologo=true&safe=true&enhance=false"
        val candidateUrls = buildList {
            if (pollinationsKey != null) {
                add("https://gen.pollinations.ai/image/$encoded?$query")
            }
            add("https://image.pollinations.ai/prompt/$encoded?$query")
        }

        var lastEx: Throwable? = null
        for (urlStr in candidateUrls) {
            try {
                val bytes = downloadImageBytes(urlStr, authBearer = pollinationsKey)
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Could not decode image from $label")
                if (decoded.width < 128 || decoded.height < 128) {
                    decoded.recycle()
                    throw IllegalStateException("Image returned by $label was too small.")
                }
                return@withTimeout ThirdPartyImageResult(bitmap = decoded, engineLabel = label)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastEx = e
            }
        }
        throw IllegalStateException(lastEx?.message ?: "Pollinations $model failed.")
    }

    private suspend fun fetchAiHordeImage(
        prompt: String,
        width: Int,
        height: Int,
        seed: Int
    ): ThirdPartyImageResult = withTimeout(75_000L) {
        val params = JSONObject()
            .put("width", width)
            .put("height", height)
            .put("steps", 22)
            .put("n", 1)
            .put("seed", seed.toString())
            .put("sampler_name", "k_euler_a")
            .put("cfg_scale", 7.0)

        val requestJson = JSONObject()
            .put("prompt", "$prompt ### blurry, distorted, watermark, lowres, text")
            .put("params", params)
            .put("nsfw", false)
            .put("censor_nsfw", true)
            .put("trusted_workers", false)
            .put("r2", true)
            .put("models", JSONArray().put("SDXL 1.0").put("AlbedoBase XL (SDXL)").put("Deliberate"))

        val submitHeaders = mapOf(
            "Content-Type" to "application/json",
            "Accept" to "application/json",
            "apikey" to "0000000000",
            "Client-Agent" to "SuyogAIStudio:${BuildConfig.VERSION_NAME}:android"
        )
        val submitResponse = postJson(
            endpoint = "https://aihorde.net/api/v2/generate/async",
            jsonBody = requestJson.toString(),
            headers = submitHeaders
        )
        val jobId = JSONObject(submitResponse).optString("id").trim()
        if (jobId.isEmpty()) {
            throw IllegalStateException("AI Horde queue did not return a request ID.")
        }

        // Poll AI Horde status until complete
        val pollHeaders = mapOf(
            "Accept" to "application/json",
            "apikey" to "0000000000",
            "Client-Agent" to "SuyogAIStudio:${BuildConfig.VERSION_NAME}:android"
        )

        repeat(28) {
            currentCoroutineContext().ensureActive()
            delay(2_200L)
            val checkRaw = getString("https://aihorde.net/api/v2/generate/check/$jobId", pollHeaders)
            val checkJson = JSONObject(checkRaw)
            if (checkJson.optBoolean("faulted", false) || !checkJson.optBoolean("is_possible", true)) {
                throw IllegalStateException("AI Horde worker could not complete this prompt.")
            }
            if (checkJson.optBoolean("done", false)) {
                val statusRaw = getString("https://aihorde.net/api/v2/generate/status/$jobId", pollHeaders)
                val statusJson = JSONObject(statusRaw)
                val generations = statusJson.optJSONArray("generations")
                val first = generations?.optJSONObject(0)
                val imgField = first?.optString("img")?.trim().orEmpty()
                val modelUsed = first?.optString("model")?.trim().orEmpty().ifBlank { "SDXL" }
                if (imgField.isEmpty()) {
                    throw IllegalStateException("AI Horde returned no image payload.")
                }

                val imageBytes = if (imgField.startsWith("https://", ignoreCase = true)) {
                    downloadImageBytes(imgField, authBearer = null)
                } else {
                    Base64.decode(imgField, Base64.DEFAULT)
                }
                val decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                    ?: throw IllegalStateException("Failed to decode AI Horde image.")
                return@withTimeout ThirdPartyImageResult(
                    bitmap = decoded,
                    engineLabel = "AI Horde · $modelUsed (3P)"
                )
            }
        }
        throw IllegalStateException("AI Horde cluster timed out while waiting for an open worker.")
    }

    /**
     * 100% Third-Party Prompt Enhancer for Photo & Video Studios (zero Gemini/ChatGPT/Firebase).
     */
    suspend fun enhanceVisualPrompt(
        rawPrompt: String,
        stylePreset: String,
        aspectRatio: AspectRatioOption,
        target: PromptTarget
    ): AiTextResult = withContext(Dispatchers.IO) {
        val mediumText = if (target == PromptTarget.VIDEO) {
            "cinematic multi-shot video concept with smooth camera movement and atmospheric lighting"
        } else {
            "ultra-detailed still AI photograph/artwork with subject detail, lens focal length, lighting, and color grading"
        }

        val remoteEnhanced = tryPollinationsOpenText(
            systemPrompt = "You are a visual prompt director. Rewrite the user's idea into ONE rich English prompt paragraph optimized for $mediumText. Style: $stylePreset, Aspect Ratio: ${aspectRatio.wireValue}. Output ONLY the enhanced prompt paragraph with no markdown or quotes.",
            userPrompt = rawPrompt
        )

        val finalPrompt = remoteEnhanced?.takeIf { it.length >= 20 }
            ?: buildDeterministicEnhancedPrompt(rawPrompt, stylePreset, aspectRatio, target)

        AiTextResult(
            text = finalPrompt,
            modelUsed = if (remoteEnhanced != null) "3P Prompt Engine · Pollinations" else "3P Studio Prompt Director"
        )
    }

    /**
     * Extracts clean English keywords for Creative Commons visual reference search without Gemini/Firebase.
     */
    suspend fun extractVisualSearchKeywords(
        rawPrompt: String,
        stylePreset: String
    ): String = withContext(Dispatchers.IO) {
        val sanitized = VisualReferenceSearchService.sanitizeSearchQuery(rawPrompt)
        if (sanitized.isBlank()) return@withContext ""
        val remote = tryPollinationsOpenText(
            systemPrompt = "Extract 3 to 5 plain English visual search keywords for finding Creative Commons photography references. Return ONLY space-separated English words with no punctuation.",
            userPrompt = "Style: $stylePreset. Prompt: $rawPrompt"
        )
        VisualReferenceSearchService.sanitizeSearchQuery(remote.orEmpty()).ifBlank {
            sanitized.split(" ").filter { it.length > 2 }.take(5).joinToString(" ").ifBlank { sanitized }
        }
    }

    /**
     * Analyzes discovered open-license visual references locally + via third-party open text (zero Gemini/Firebase).
     */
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

        val titlesCue = references.take(4).joinToString("; ") { it.title }
        val synthesized = tryPollinationsOpenText(
            systemPrompt = "Synthesize ONE brand-new original visual generation prompt in English combining lighting, framing, and mood inspired by the reference notes WITHOUT copying any reference. Always prioritize the user's exact prompt. Output only the single prompt paragraph.",
            userPrompt = "User prompt: $userPrompt | Style: $stylePreset | Aspect: ${aspectRatio.wireValue} | Freedom: ${creativeFreedom.wireValue} | Palette cues: $paletteNote | Reference inspirations: $titlesCue"
        ) ?: "$userPrompt, $stylePreset style, original cinematic composition, lighting inspired by $paletteNote, crisp focus, rich atmospheric depth, ultra-detailed, zero watermark"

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
            transitionGuidance = "Smooth Ken Burns dolly and pan crossfades",
            consistencyGuide = "Maintain identical subject silhouette, lighting palette ($paletteNote), and $stylePreset texture across all shots",
            synthesizedOriginalPrompt = synthesized,
            decisionSummary = "Blended visual cues (${paletteNote}) from ${references.size} open-license references into an original $stylePreset direction."
        )
    }

    /**
     * Generates a multi-scene cinematic video storyboard using ONLY third-party open text + deterministic fallback.
     * Zero Gemini, Zero ChatGPT, Zero Firebase.
     */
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

        val remoteJson = tryPollinationsOpenText(
            systemPrompt = """
                Return ONLY valid raw JSON (no markdown code fences) with this exact schema:
                {"title":"string","styleSummary":"string","characterBible":"string","visualStyleGuide":"string","scenes":[{"sceneNumber":1,"title":"string","visualPrompt":"detailed English visual prompt","caption":"short subtitle 5-10 words","cameraMotion":"ZOOM_IN|ZOOM_OUT|PAN_LEFT|PAN_RIGHT","durationSeconds":$clampedSec}]}
                Create exactly $clampedCount distinct progressive scenes with consistent character/subject and setting.
                ${if (preferredLanguage == AppLanguage.HINDI) "Write captions in concise Hindi/Hinglish and visualPrompt in rich English." else "Write punchy English captions and rich English visualPrompt."}
            """.trimIndent(),
            userPrompt = "Concept: $concept | Style: $stylePreset | Aspect: ${aspectRatio.wireValue} | Palette: $paletteHint | Freedom: ${creativeFreedom.wireValue}"
        )

        if (remoteJson != null) {
            try {
                val cleanedJson = extractJsonObject(remoteJson)
                if (cleanedJson != null) {
                    val parsed = GeminiAiService.parseStoryboardJson(cleanedJson)
                    if (parsed.scenes.isNotEmpty()) {
                        return@withContext parsed to "3P Storyboard Engine (Pollinations)"
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Third-party storyboard JSON parse fell back to studio director: ${e.message}")
            }
        }

        val fallbackBoard = buildDeterministicStoryboard(
            concept = concept,
            stylePreset = stylePreset,
            sceneCount = clampedCount,
            secondsPerScene = clampedSec,
            preferredLanguage = preferredLanguage,
            paletteHint = paletteHint
        )
        fallbackBoard to "3P Studio Storyboard Director"
    }

    private suspend fun tryPollinationsOpenText(
        systemPrompt: String,
        userPrompt: String,
        timeoutMs: Long = 3_500L
    ): String? {
        return try {
            withTimeout(timeoutMs) {
                val messages = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userPrompt))
                val payload = JSONObject()
                    .put("model", "mistral")
                    .put("messages", messages)
                    .put("temperature", 0.7)

                val headers = buildMap {
                    put("Content-Type", "application/json")
                    put("Accept", "application/json")
                    put("User-Agent", "SuyogAIStudio/${BuildConfig.VERSION_NAME}")
                    pollinationsKey?.let { put("Authorization", "Bearer $it") }
                }
                val endpoint = if (pollinationsKey != null) {
                    "https://gen.pollinations.ai/v1/chat/completions"
                } else {
                    "https://text.pollinations.ai/openai"
                }
                val raw = postJson(endpoint, payload.toString(), headers)
                MultiEngineChatService.parseOpenAiCompatibleText(raw)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Pollinations open text skipped: ${e.message}")
            null
        }
    }

    private fun downloadImageBytes(urlString: String, authBearer: String?): ByteArray {
        require(urlString.startsWith("https://", ignoreCase = true)) {
            "Only HTTPS image URLs are allowed."
        }
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "image/*")
            setRequestProperty("User-Agent", "SuyogAIStudio/${BuildConfig.VERSION_NAME}")
            if (!authBearer.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $authBearer")
            }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Image server HTTP $code")
            }
            val contentType = conn.contentType.orEmpty().lowercase()
            if (contentType.startsWith("text/") || contentType.contains("json")) {
                throw IllegalStateException("Server returned non-image response ($contentType)")
            }
            readBoundedBytes(conn.inputStream, MAX_IMAGE_BYTES)
        } finally {
            conn.disconnect()
        }
    }

    private fun postJson(endpoint: String, jsonBody: String, headers: Map<String, String>): String {
        require(endpoint.startsWith("https://")) { "Only HTTPS endpoints allowed." }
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
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            String(readBoundedBytes(conn.inputStream, MAX_TEXT_BYTES), Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    private fun getString(endpoint: String, headers: Map<String, String>): String {
        require(endpoint.startsWith("https://")) { "Only HTTPS endpoints allowed." }
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            String(readBoundedBytes(conn.inputStream, MAX_TEXT_BYTES), Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        stream.use { input ->
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IllegalStateException("Media response exceeded safe memory limit.")
                }
                out.write(buf, 0, read)
            }
        }
        return out.toByteArray()
    }

    /**
     * Applies subtle studio micro-contrast & color vibrancy polish and bicubic upscaling
     * so 3P photos look crisp and studio-finished without risking OOM on 2–4GB RAM devices.
     */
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
            // Graceful step-down on low-RAM devices so 4K never crashes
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
        /**
         * Fast GPU-friendly studio base dimensions (multiple of 64) that render in ~3–5s
         * while retaining crisp detail when scaled to 1K/2K/4K output.
         */
        fun fastStudioDimensionsFor(aspectRatio: AspectRatioOption): Pair<Int, Int> = when (aspectRatio) {
            AspectRatioOption.LANDSCAPE_16_9 -> 896 to 512
            AspectRatioOption.PORTRAIT_9_16 -> 512 to 896
            AspectRatioOption.SQUARE_1_1 -> 832 to 832
            AspectRatioOption.CLASSIC_4_3 -> 832 to 640
        }

        /**
         * Codec-matched crisp frame dimensions for ultra-fast parallel video scene generation.
         */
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
            val styleSuffix = if (stylePreset.isNotBlank()) ", $stylePreset style" else ""
            val inferredMood = BgmMood.inferFromText("$clean $stylePreset")
            val shotTemplates = listOf(
                Triple("Opening View", "$clean, wide establishing shot$styleSuffix", CameraMotion.ZOOM_IN),
                Triple("Main Focus", "$clean, clear medium shot focusing directly on the main subject$styleSuffix", CameraMotion.PAN_RIGHT),
                Triple("In Motion", "$clean, dynamic action angle showing movement$styleSuffix", CameraMotion.ZOOM_OUT),
                Triple("Close Detail", "$clean, crisp close-up view highlighting fine details$styleSuffix", CameraMotion.PAN_LEFT),
                Triple("Side Angle", "$clean, natural side-angle perspective in the same setting$styleSuffix", CameraMotion.ZOOM_IN),
                Triple("Closing Shot", "$clean, full scenic view wrapping up the scene$styleSuffix", CameraMotion.ZOOM_OUT)
            )
            val scenes = (0 until sceneCount).map { idx ->
                val template = shotTemplates[idx % shotTemplates.size]
                val actionDesc = if (preferredLanguage == AppLanguage.HINDI) {
                    "शॉट ${idx + 1}: ${template.first} में ${clean.take(56)} का दृश्य आगे बढ़ रहा है।"
                } else {
                    "Shot ${idx + 1}: ${template.first} showcasing ${clean.take(56)} in motion."
                }
                val speaker = if (idx % 2 == 0) "Subject 1" else "Subject 2"
                val spokenTo = if (idx % 2 == 0) "Subject 2" else "Subject 1"
                val voiceTone = if (idx % 2 == 0) VoiceTone.DEEP_MALE else VoiceTone.WARM_FEMALE
                val dialogueText = if (preferredLanguage == AppLanguage.HINDI) {
                    when (idx % 3) {
                        0 -> "देखो, ${clean.take(36)} कितना कमाल का लग रहा है!"
                        1 -> "हाँ बिल्कुल, यह पल सच में यादगार है।"
                        else -> "चलो इस कहानी को आगे बढ़ाते हैं!"
                    }
                } else {
                    when (idx % 3) {
                        0 -> "Look closely — ${clean.take(36)} is coming alive right here!"
                        1 -> "Yes, every detail in this moment feels extraordinary."
                        else -> "Let's see how this story unfolds next."
                    }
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
                title = clean.take(54),
                styleSummary = "$stylePreset · Faithful Prompt Storyboard",
                scenes = scenes,
                characterBible = "Keep the exact subject and setting from \"$clean\" consistent across all shots.",
                visualStyleGuide = "$stylePreset style with $paletteHint.",
                videoCategory = "$stylePreset · ${inferredMood.labelEn}",
                storySummary = clean.take(140),
                musicTheme = inferredMood.musicDescription
            )
        }

        fun formatThirdPartyMediaError(
            e: Throwable,
            language: AppLanguage = AppLanguage.ENGLISH
        ): String {
            val msg = e.message.orEmpty().lowercase()
            return when {
                "timeout" in msg || "timed out" in msg ->
                    if (language == AppLanguage.HINDI) {
                        "थर्ड-पार्टी सर्वर से जवाब आने में ज़्यादा समय लगा। कृपया दूसरा इंजन चुनें या दोबारा प्रयास करें।"
                    } else {
                        "Third-party AI server timed out. Switch engine (Turbo / AI Horde) or tap Retry."
                    }
                "unable to resolve host" in msg || "network" in msg ->
                    if (language == AppLanguage.HINDI) {
                        "इंटरनेट कनेक्शन नहीं मिल रहा। नेटवर्क चेक करके दोबारा कोशिश करें।"
                    } else {
                        "No internet connection detected. Check your network and try again."
                    }
                else -> {
                    val clean = e.localizedMessage?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(160)
                    clean ?: if (language == AppLanguage.HINDI) {
                        "थर्ड-पार्टी AI इंजन अभी व्यस्त है। कृपया दोबारा प्रयास करें या दूसरा इंजन चुनें।"
                    } else {
                        "Third-party AI engine is temporarily busy. Please tap Retry or switch engine."
                    }
                }
            }
        }
    }
}
