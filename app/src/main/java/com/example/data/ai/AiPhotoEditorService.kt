package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.example.BuildConfig
import com.example.data.model.AspectRatioOption
import com.example.media.LocalGalleryPhotoEditor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private const val TAG = "AiPhotoEditorSvc"
private const val MAX_RESULT_BYTES = 20 * 1024 * 1024 // 20 MB safety cap

enum class AiPhotoEditorTool(
    val endpointPath: String,
    val titleEn: String,
    val titleHi: String,
    val subtitleEn: String,
    val subtitleHi: String,
    val promptPlaceholderEn: String,
    val promptPlaceholderHi: String,
    val needsPromptInput: Boolean
) {
    REMOVE_BACKGROUND(
        endpointPath = "/remove-background",
        titleEn = "Remove BG",
        titleHi = "बैकग्राउंड हटाएं",
        subtitleEn = "Cut out the subject as a clean transparent PNG",
        subtitleHi = "फ़ोटो का बैकग्राउंड हटाकर साफ़ PNG बनाएं",
        promptPlaceholderEn = "",
        promptPlaceholderHi = "",
        needsPromptInput = false
    ),
    REPLACE_BACKGROUND(
        endpointPath = "/replace-background",
        titleEn = "Replace BG",
        titleHi = "बैकग्राउंड बदलें",
        subtitleEn = "Put the subject in any new place while keeping them the same",
        subtitleHi = "व्यक्ति को वही रखकर नया बैकग्राउंड लगाएं",
        promptPlaceholderEn = "e.g. Sunny beach at sunset, flower garden, or space",
        promptPlaceholderHi = "जैसे: सूर्यास्त का बीच, फूलों का बगीचा या स्पेस",
        needsPromptInput = true
    ),
    ADD_OBJECT(
        endpointPath = "/add-object",
        titleEn = "Add Object",
        titleHi = "कुछ जोड़ें",
        subtitleEn = "Add fun items realistically to your photo",
        subtitleHi = "अपनी फ़ोटो में कोई नई चीज़ असली जैसी जोड़ें",
        promptPlaceholderEn = "e.g. Cute golden puppy, birthday balloons, sunglasses",
        promptPlaceholderHi = "जैसे: प्यारा पपी, जन्मदिन के गुब्बारे, चश्मा",
        needsPromptInput = true
    ),
    REMOVE_OBJECT(
        endpointPath = "/remove-object",
        titleEn = "Remove Object",
        titleHi = "चीज़ हटाएं",
        subtitleEn = "Erase unwanted items and fill the background naturally",
        subtitleHi = "फ़ोटो से अनचाही चीज़ हटाएं और बैकग्राउंड ठीक करें",
        promptPlaceholderEn = "e.g. Trash bin on the left, power lines, photo bomb",
        promptPlaceholderHi = "जैसे: बाईं तरफ का डस्टबिन, बिजली के तार",
        needsPromptInput = true
    ),
    ENHANCE_PHOTO(
        endpointPath = "/enhance-photo",
        titleEn = "Enhance HD",
        titleHi = "HD साफ़ करें",
        subtitleEn = "Make blurry or dark photos sharper, brighter & clearer",
        subtitleHi = "धुंधली फ़ोटो को साफ़, तेज़ और चमकदार बनाएं",
        promptPlaceholderEn = "Improve sharpness, details, clarity and reduce noise.",
        promptPlaceholderHi = "शार्पनेस, क्लैरिटी और डिटेल्स बेहतर करें।",
        needsPromptInput = false
    )
}

data class AiPhotoEditResult(
    val bitmap: Bitmap,
    val engineUsed: String,
    val isTransparentCutout: Boolean = false
)

/**
 * Unified 5-Tool AI Photo Editor service:
 * 1. If the user configured `AI_PHOTO_EDITOR_SERVER_URL` in AI Studio Secrets, calls their deployed
 *    FastAPI AI Photo Editor endpoints (`/remove-background`, `/replace-background`, `/add-object`,
 *    `/remove-object`, `/enhance-photo`) via secure HTTPS multipart upload.
 * 2. Otherwise seamlessly runs natively on Android using Firebase AI Logic (Gemini multimodal editing)
 *    plus our real on-device transparent cutout & HD clarity engine so every tool works out-of-the-box!
 */
class AiPhotoEditorService(
    private val geminiService: GeminiAiService = GeminiAiService()
) {

    private val customServerUrl: String?
        get() = readSecretValue("AI_PHOTO_EDITOR_SERVER_URL")
            ?.trimEnd('/')
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }

    private val customApiKey: String?
        get() = readSecretValue("AI_EDIT_API_KEY")

    private fun readSecretValue(fieldName: String): String? {
        return try {
            val field = BuildConfig::class.java.getField(fieldName)
            val raw = (field.get(null) as? String)?.trim().orEmpty()
            if (raw.isBlank() || raw.endsWith("_DEFAULT_VALUE")) null else raw
        } catch (_: Exception) {
            null
        }
    }

    suspend fun runPhotoEdit(
        sourceBitmap: Bitmap,
        tool: AiPhotoEditorTool,
        userInput: String
    ): AiPhotoEditResult = withContext(Dispatchers.IO) {
        require(!sourceBitmap.isRecycled) { "Please pick a photo first." }
        val cleanInput = userInput.trim()
        if (tool.needsPromptInput) {
            require(cleanInput.isNotBlank()) {
                "Please describe what you want to change first."
            }
        }

        // 1. Try user's custom FastAPI AI Photo Editor backend if configured via HTTPS in Secrets
        val serverBase = customServerUrl
        if (serverBase != null) {
            try {
                val formFields = when (tool) {
                    AiPhotoEditorTool.REMOVE_BACKGROUND -> emptyMap()
                    AiPhotoEditorTool.REPLACE_BACKGROUND -> mapOf("background" to cleanInput)
                    AiPhotoEditorTool.ADD_OBJECT -> mapOf("prompt" to cleanInput)
                    AiPhotoEditorTool.REMOVE_OBJECT -> mapOf("prompt" to cleanInput)
                    AiPhotoEditorTool.ENHANCE_PHOTO -> mapOf(
                        "prompt" to cleanInput.ifBlank {
                            "Improve sharpness, details, clarity and reduce noise."
                        }
                    )
                }
                val bytes = callFastApiPhotoEditor(
                    endpointUrl = "$serverBase${tool.endpointPath}",
                    bitmap = sourceBitmap,
                    formFields = formFields,
                    apiKey = customApiKey
                )
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (decoded != null) {
                    return@withContext AiPhotoEditResult(
                        bitmap = decoded,
                        engineUsed = "HD Photo Studio (${tool.titleEn})",
                        isTransparentCutout = tool == AiPhotoEditorTool.REMOVE_BACKGROUND
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Custom photo editor unavailable, using native engine: ${e.message}")
            }
        }

        // 2. Native Android execution (works immediately with zero external server required)
        when (tool) {
            AiPhotoEditorTool.REMOVE_BACKGROUND -> {
                val cutout = removeBackgroundToTransparentPng(sourceBitmap)
                AiPhotoEditResult(
                    bitmap = cutout,
                    engineUsed = "Clean Cutout",
                    isTransparentCutout = true
                )
            }

            AiPhotoEditorTool.ENHANCE_PHOTO -> {
                val prompt = cleanInput.ifBlank {
                    "Improve sharpness, details, clarity, lighting balance, and reduce noise while keeping the exact same subject and photo composition."
                }
                try {
                    val (editedBmp, _) = geminiService.editGalleryPhotoStrictly(
                        referenceBitmap = sourceBitmap,
                        editInstruction = prompt,
                        aspectRatio = closestAspect(sourceBitmap)
                    )
                    AiPhotoEditResult(bitmap = editedBmp, engineUsed = "HD Photo Studio")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    val localEnhanced = LocalGalleryPhotoEditor.tryLocalEdit(sourceBitmap, "enhance hd")
                        ?: throw IllegalStateException("Photo enhancement failed. Please try again.")
                    AiPhotoEditResult(bitmap = localEnhanced.bitmap, engineUsed = "HD Clarity Studio")
                }
            }

            AiPhotoEditorTool.REPLACE_BACKGROUND -> {
                val editPrompt = "Replace the original background with: $cleanInput. " +
                    "Preserve the person's exact identity, face, pose, clothing, and appearance. " +
                    "Match realistic lighting, perspective, and natural shadows."
                try {
                    val (editedBmp, _) = geminiService.editGalleryPhotoStrictly(
                        referenceBitmap = sourceBitmap,
                        editInstruction = editPrompt,
                        aspectRatio = closestAspect(sourceBitmap)
                    )
                    AiPhotoEditResult(bitmap = editedBmp, engineUsed = "Background Studio")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    val localFallback = LocalGalleryPhotoEditor.tryLocalEdit(sourceBitmap, cleanInput)
                        ?: LocalGalleryPhotoEditor.trySmartMoodBackdrop(sourceBitmap, cleanInput)
                    if (localFallback != null) {
                        AiPhotoEditResult(bitmap = localFallback.bitmap, engineUsed = "Smart Backdrop Studio")
                    } else {
                        throw IllegalStateException(
                            "Could not replace background right now. Please try again."
                        )
                    }
                }
            }

            AiPhotoEditorTool.ADD_OBJECT -> {
                val editPrompt = "Add the following object realistically to the image: $cleanInput. " +
                    "Preserve all unrelated people, faces, background, and photo details naturally."
                try {
                    val (editedBmp, _) = geminiService.editGalleryPhotoStrictly(
                        referenceBitmap = sourceBitmap,
                        editInstruction = editPrompt,
                        aspectRatio = closestAspect(sourceBitmap)
                    )
                    AiPhotoEditResult(bitmap = editedBmp, engineUsed = "Photo Edit Studio")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    throw IllegalStateException(
                        "Adding new objects needs an active connection right now. Please try again shortly, or try Replace BG / Remove BG / Enhance HD."
                    )
                }
            }

            AiPhotoEditorTool.REMOVE_OBJECT -> {
                val editPrompt = "Remove this object from the image: $cleanInput. " +
                    "Naturally reconstruct the area behind it while keeping all other people and details unchanged."
                try {
                    val (editedBmp, _) = geminiService.editGalleryPhotoStrictly(
                        referenceBitmap = sourceBitmap,
                        editInstruction = editPrompt,
                        aspectRatio = closestAspect(sourceBitmap)
                    )
                    AiPhotoEditResult(bitmap = editedBmp, engineUsed = "Clean Background Studio")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    val localFallback = if (cleanInput.contains("background", ignoreCase = true) ||
                        cleanInput.contains("bg", ignoreCase = true) ||
                        cleanInput.contains("बैकग्राउंड")
                    ) {
                        LocalGalleryPhotoEditor.tryLocalEdit(sourceBitmap, "clean white background")
                    } else null
                    if (localFallback != null) {
                        AiPhotoEditResult(bitmap = localFallback.bitmap, engineUsed = "Clean Background Studio")
                    } else {
                        throw IllegalStateException(
                            "Erasing specific objects needs an active connection right now. Please try again shortly, or use Remove BG / Replace BG."
                        )
                    }
                }
            }
        }
    }

    private fun closestAspect(bitmap: Bitmap): AspectRatioOption {
        val ratio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()
        return when {
            ratio > 1.25f -> AspectRatioOption.LANDSCAPE_16_9
            ratio < 0.80f -> AspectRatioOption.PORTRAIT_9_16
            else -> AspectRatioOption.SQUARE_1_1
        }
    }

    /**
     * Multipart/form-data HTTPS client matching the user's FastAPI AI Photo Editor endpoints:
     * `/remove-background`, `/replace-background`, `/add-object`, `/remove-object`, `/enhance-photo`.
     */
    private fun callFastApiPhotoEditor(
        endpointUrl: String,
        bitmap: Bitmap,
        formFields: Map<String, String>,
        apiKey: String?
    ): ByteArray {
        require(endpointUrl.startsWith("https://", ignoreCase = true)) {
            "Only HTTPS photo editor endpoints are allowed."
        }
        val boundary = "----SuyogPhotoEdit${System.currentTimeMillis()}"
        val pngBytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            out.toByteArray()
        }

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 120_000
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Accept", "image/png, image/*")
                if (!apiKey.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
            }
            DataOutputStream(conn.outputStream).use { dos ->
                for ((key, value) in formFields) {
                    dos.writeBytes("--$boundary\r\n")
                    dos.writeBytes("Content-Disposition: form-data; name=\"$key\"\r\n\r\n")
                    dos.write(value.toByteArray(Charsets.UTF_8))
                    dos.writeBytes("\r\n")
                }
                dos.writeBytes("--$boundary\r\n")
                dos.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"photo.png\"\r\n")
                dos.writeBytes("Content-Type: image/png\r\n\r\n")
                dos.write(pngBytes)
                dos.writeBytes("\r\n--$boundary--\r\n")
                dos.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("AI Photo Editor server HTTP $code")
            }
            val contentType = conn.contentType.orEmpty().lowercase(Locale.ROOT)
            if (!contentType.contains("image/")) {
                throw IllegalStateException("Unexpected photo editor response type: $contentType")
            }
            readBounded(conn.inputStream)
        } finally {
            conn?.disconnect()
        }
    }

    private fun readBounded(stream: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        stream.use { input ->
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                total += n
                if (total > MAX_RESULT_BYTES) {
                    throw IllegalStateException("Edited photo exceeded 20 MB safety limit.")
                }
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }

    companion object {
        /**
         * Produces a true transparent-background RGBA PNG cutout on-device using border-seeded
         * foreground segmentation with smooth feathered alpha edges.
         */
        fun removeBackgroundToTransparentPng(source: Bitmap): Bitmap {
            val work = if (source.config == Bitmap.Config.ARGB_8888) {
                source
            } else {
                source.copy(Bitmap.Config.ARGB_8888, false)
            }
            val w = work.width
            val h = work.height
            val maxDim = 240
            val ratio = min(1f, maxDim.toFloat() / max(w, h).toFloat())
            val sw = max(32, (w * ratio).toInt())
            val sh = max(32, (h * ratio).toInt())
            val small = if (sw != w || sh != h) work.scale(sw, sh) else work

            val smallPixels = IntArray(sw * sh)
            small.getPixels(smallPixels, 0, sw, 0, 0, sw, sh)
            if (small !== work) small.recycle()

            val bgSeeds = mutableListOf<Int>()
            for (x in 0 until sw step max(1, sw / 24)) bgSeeds += smallPixels[x]
            for (y in 0 until (sh * 0.85f).toInt() step max(1, sh / 24)) {
                bgSeeds += smallPixels[y * sw]
                bgSeeds += smallPixels[y * sw + (sw - 1)]
            }

            fun dist(p1: Int, p2: Int): Float {
                val dr = Color.red(p1) - Color.red(p2)
                val dg = Color.green(p1) - Color.green(p2)
                val db = Color.blue(p1) - Color.blue(p2)
                return sqrt((dr * dr + dg * dg + db * db).toFloat())
            }

            fun matchesBg(px: Int): Boolean = bgSeeds.any { dist(px, it) <= 46f }

            val isBg = BooleanArray(sw * sh)
            val queue = java.util.ArrayDeque<Int>()
            for (x in 0 until sw) {
                if (matchesBg(smallPixels[x])) {
                    isBg[x] = true
                    queue.add(x)
                }
            }
            for (y in 0 until (sh * 0.88f).toInt()) {
                val l = y * sw
                val r = l + (sw - 1)
                if (!isBg[l] && matchesBg(smallPixels[l])) {
                    isBg[l] = true
                    queue.add(l)
                }
                if (!isBg[r] && matchesBg(smallPixels[r])) {
                    isBg[r] = true
                    queue.add(r)
                }
            }

            val dirs = intArrayOf(-1, 1, -sw, sw)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                val cx = cur % sw
                val cy = cur / sw
                val curPx = smallPixels[cur]
                for (d in dirs) {
                    val nxt = cur + d
                    if (nxt < 0 || nxt >= sw * sh || isBg[nxt]) continue
                    val nx = nxt % sw
                    val ny = nxt / sw
                    if (kotlin.math.abs(nx - cx) + kotlin.math.abs(ny - cy) != 1) continue
                    val np = smallPixels[nxt]
                    if (dist(curPx, np) <= 32f || matchesBg(np)) {
                        isBg[nxt] = true
                        queue.add(nxt)
                    }
                }
            }

            val smallAlpha = FloatArray(sw * sh)
            for (y in 0 until sh) {
                for (x in 0 until sw) {
                    var fg = 0f
                    var cnt = 0
                    for (dy in -1..1) {
                        val ny = y + dy
                        if (ny !in 0 until sh) continue
                        for (dx in -1..1) {
                            val nx = x + dx
                            if (nx !in 0 until sw) continue
                            if (!isBg[ny * sw + nx]) fg += 1f
                            cnt++
                        }
                    }
                    smallAlpha[y * sw + x] = fg / cnt.coerceAtLeast(1)
                }
            }

            val srcPixels = IntArray(w * h)
            work.getPixels(srcPixels, 0, w, 0, 0, w, h)
            if (work !== source) work.recycle()

            val outPixels = IntArray(w * h)
            for (y in 0 until h) {
                val sy = (y.toFloat() / h) * (sh - 1)
                val y0 = sy.toInt().coerceIn(0, sh - 1)
                val y1 = (y0 + 1).coerceIn(0, sh - 1)
                val fy = sy - y0
                for (x in 0 until w) {
                    val sx = (x.toFloat() / w) * (sw - 1)
                    val x0 = sx.toInt().coerceIn(0, sw - 1)
                    val x1 = (x0 + 1).coerceIn(0, sw - 1)
                    val fx = sx - x0
                    val top = smallAlpha[y0 * sw + x0] * (1f - fx) + smallAlpha[y0 * sw + x1] * fx
                    val bot = smallAlpha[y1 * sw + x0] * (1f - fx) + smallAlpha[y1 * sw + x1] * fx
                    val a = ((top * (1f - fy) + bot * fy).coerceIn(0f, 1f) * 255f).toInt()
                    val sp = srcPixels[y * w + x]
                    outPixels[y * w + x] = Color.argb(a, Color.red(sp), Color.green(sp), Color.blue(sp))
                }
            }

            val result = createBitmap(w, h, Bitmap.Config.ARGB_8888)
            result.setPixels(outPixels, 0, w, 0, 0, w, h)
            return result
        }
    }
}
