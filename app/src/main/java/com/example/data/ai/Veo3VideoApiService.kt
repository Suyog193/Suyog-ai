package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.AspectRatioOption
import com.example.data.model.BgmMood
import com.example.data.model.VideoQualityOption
import com.example.data.model.VideoStoryboard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "Veo3VideoApiService"
private const val VEO3_QUEUE_ENDPOINT = "https://queue.fal.run/fal-ai/veo3.1"
private const val CONNECT_TIMEOUT_MS = 12_000
private const val READ_TIMEOUT_MS = 35_000
private const val MAX_VIDEO_BYTES = 100L * 1024L * 1024L // 100 MB safety cap

data class Veo3VideoResult(
    val mp4File: File,
    val engineLabel: String
)

/**
 * Google Flow (powered by Google Veo 3.1) native smooth video + synchronized dialogue +
 * scene-matched stereo audio client via fal.ai's asynchronous queue REST API
 * (`https://queue.fal.run/fal-ai/veo3.1`).
 *
 * Uses `BuildConfig.FAL_API_KEY` (configured securely in AI Studio's Secrets panel).
 * Returns `null` when `FAL_API_KEY` is not yet configured so Suyog AI Studio cleanly
 * informs the user or renders with the on-device YouTube Studio 30 FPS Engine.
 */
object Veo3VideoApiService {

    private fun configuredSecret(raw: String): String? {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty() || trimmed.endsWith("_DEFAULT_VALUE")) null else trimmed
    }

    val isConfigured: Boolean
        get() = configuredSecret(BuildConfig.FAL_API_KEY) != null

    /**
     * Composes a rich cinema director prompt combining:
     * 1. What kind of video it is (`videoCategory`) & visual style
     * 2. Exact scene-by-scene action (`sceneAction` / `visualPrompt`)
     * 3. Explicit multi-subject spoken dialogue (`Speaker A says to Speaker B: "..."`)
     * 4. Scene-matched background music & ambient audio cues (`bgmMood` + `bgmCue`)
     */
    fun buildRichDirectorPrompt(
        englishConcept: String,
        storyboard: VideoStoryboard?,
        stylePreset: String,
        includeDialogue: Boolean,
        includeBgm: Boolean
    ): String = buildString {
        val category = storyboard?.videoCategory?.takeIf { it.isNotBlank() } ?: stylePreset
        append("[$category Video] ")
        append(englishConcept.trim())
        if (storyboard != null) {
            if (storyboard.characterBible.isNotBlank()) {
                append(". Characters: ").append(storyboard.characterBible.trim().take(180))
            }
            val leadScenes = storyboard.scenes.take(3)
            if (leadScenes.isNotEmpty()) {
                append(". Scene progression: ")
                leadScenes.forEachIndexed { idx, scene ->
                    val action = scene.sceneAction.ifBlank { scene.visualPrompt }.trim().take(140)
                    append("Shot ${idx + 1}: $action. ")
                    if (includeDialogue && scene.dialogueLines.isNotEmpty()) {
                        scene.dialogueLines.take(2).forEach { dl ->
                            val target = if (dl.spokenTo.isNotBlank()) " to ${dl.spokenTo}" else ""
                            append("${dl.speaker} says$target: \"${dl.line.trim()}\". ")
                        }
                    }
                }
            }
            if (includeBgm) {
                val primaryMood = storyboard.scenes.firstOrNull()?.bgmMood ?: BgmMood.inferFromText(englishConcept)
                val cue = storyboard.musicTheme.ifBlank {
                    storyboard.scenes.firstOrNull()?.bgmCue.orEmpty().ifBlank { primaryMood.musicDescription }
                }
                append("Background Music & Soundscape: $cue, smoothly matched to the scene mood with clear spoken dialogue.")
            } else {
                append("Natural ambient sound with clear spoken dialogue and no background music.")
            }
        } else if (includeBgm) {
            val mood = BgmMood.inferFromText(englishConcept)
            append(". Background Music: ${mood.musicDescription}.")
        }
    }.trim().take(1800)

    suspend fun generateVideoOrNull(
        context: Context,
        prompt: String,
        aspectRatio: AspectRatioOption,
        videoQuality: VideoQualityOption,
        durationSeconds: Int = 8,
        generateAudio: Boolean = true,
        onStatusUpdate: (String) -> Unit = {}
    ): Veo3VideoResult? = withContext(Dispatchers.IO) {
        val apiKey = configuredSecret(BuildConfig.FAL_API_KEY) ?: return@withContext null

        val veoAspect = when (aspectRatio) {
            AspectRatioOption.PORTRAIT_9_16 -> "9:16"
            else -> "16:9"
        }
        val veoDuration = when {
            durationSeconds <= 5 -> "4s"
            durationSeconds <= 7 -> "6s"
            else -> "8s"
        }
        val veoResolution = when (videoQuality) {
            VideoQualityOption.RES_4K, VideoQualityOption.RES_2K -> "1080p"
            VideoQualityOption.RES_1K -> "720p"
        }

        val headers = mapOf(
            "Authorization" to "Key $apiKey",
            "Content-Type" to "application/json",
            "Accept" to "application/json",
            "User-Agent" to "SuyogAIStudio/${BuildConfig.VERSION_NAME}"
        )

        withTimeout(180_000L) {
            val payload = JSONObject()
                .put("prompt", prompt.trim().take(1800))
                .put("aspect_ratio", veoAspect)
                .put("duration", veoDuration)
                .put("resolution", veoResolution)
                .put("generate_audio", generateAudio)

            onStatusUpdate("Submitting Google Flow (Veo 3.1) smooth video + clear audio job…")
            val queueRaw = httpPostJson(VEO3_QUEUE_ENDPOINT, payload.toString(), headers)
            val queueInfo = parseQueueSubmission(queueRaw)
                ?: throw IllegalStateException("Google Flow (Veo 3.1) queue did not return status/response URLs.")

            // Poll queue status until COMPLETED
            var polls = 0
            while (polls < 55) {
                delay(2_800L)
                polls++
                val statusRaw = httpGetJson(queueInfo.statusUrl, headers)
                val status = parseQueueStatus(statusRaw)
                when (status) {
                    "COMPLETED" -> break
                    "FAILED", "CANCELLED" -> throw IllegalStateException("Google Flow (Veo 3.1) generation failed ($status).")
                    else -> onStatusUpdate("Google Flow rendering smooth video + clear audio ($status)…")
                }
            }

            onStatusUpdate("Downloading Google Flow (Veo 3.1) HD MP4 with studio audio…")
            val resultRaw = httpGetJson(queueInfo.responseUrl, headers)
            val videoUrl = extractSafeVideoUrl(resultRaw)
                ?: throw IllegalStateException("Google Flow (Veo 3.1) did not return a downloadable HTTPS video URL.")

            val outDir = File(context.cacheDir, "studio_exports").apply { mkdirs() }
            val outFile = File(outDir, "suyog_flow_veo3_${System.currentTimeMillis()}.mp4")
            downloadVideoFile(videoUrl, outFile)

            Veo3VideoResult(
                mp4File = outFile,
                engineLabel = "Google Flow · Veo 3.1 ($veoResolution · Smooth Motion + Native Audio)"
            )
        }
    }

    internal data class QueueEndpoints(
        val requestId: String,
        val statusUrl: String,
        val responseUrl: String
    )

    internal fun parseQueueSubmission(rawJson: String): QueueEndpoints? {
        return runCatching {
            val root = JSONObject(rawJson)
            val requestId = root.optString("request_id").trim()
            val statusUrl = root.optString("status_url").trim()
            val responseUrl = root.optString("response_url").trim()
            if (isSafeFalQueueUrl(statusUrl) && isSafeFalQueueUrl(responseUrl)) {
                QueueEndpoints(requestId, statusUrl, responseUrl)
            } else {
                null
            }
        }.getOrNull()
    }

    internal fun parseQueueStatus(rawJson: String): String {
        return runCatching {
            JSONObject(rawJson).optString("status").trim().uppercase()
        }.getOrDefault("IN_PROGRESS")
    }

    internal fun extractSafeVideoUrl(rawJson: String): String? {
        return runCatching {
            val root = JSONObject(rawJson)
            val candidate = root.optJSONObject("video")?.optString("url")?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: root.optJSONObject("data")?.optJSONObject("video")?.optString("url")?.trim()
                    ?.takeIf { it.isNotBlank() }
                ?: root.optString("video_url").trim().takeIf { it.isNotBlank() }
            candidate?.takeIf { isSafePublicHttpsUrl(it) }
        }.getOrNull()
    }

    private fun isSafeFalQueueUrl(rawUrl: String): Boolean {
        return runCatching {
            val parsed = URL(rawUrl)
            parsed.protocol.equals("https", ignoreCase = true) &&
                (parsed.host.equals("queue.fal.run", ignoreCase = true) ||
                    parsed.host.endsWith(".fal.run", ignoreCase = true))
        }.getOrDefault(false)
    }

    internal fun isSafePublicHttpsUrl(rawUrl: String): Boolean {
        return runCatching {
            val parsed = URL(rawUrl)
            if (!parsed.protocol.equals("https", ignoreCase = true)) return false
            val host = parsed.host.lowercase()
            host.isNotBlank() &&
                host != "localhost" &&
                !host.endsWith(".local") &&
                host != "127.0.0.1" &&
                host != "0.0.0.0" &&
                host != "::1" &&
                !host.startsWith("10.") &&
                !host.startsWith("192.168.") &&
                !host.startsWith("169.254.") &&
                !Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\.").containsMatchIn(host)
        }.getOrDefault(false)
    }

    private fun httpPostJson(endpoint: String, body: String, headers: Map<String, String>): String {
        require(isSafeFalQueueUrl(endpoint)) { "Invalid Veo 3.1 queue endpoint." }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                Log.w(TAG, "Veo 3.1 POST failed with HTTP $code")
                throw IllegalStateException("Veo 3.1 API returned HTTP $code.")
            }
            text
        } finally {
            conn?.disconnect()
        }
    }

    private fun httpGetJson(endpoint: String, headers: Map<String, String>): String {
        require(isSafeFalQueueUrl(endpoint)) { "Invalid Veo 3.1 poll URL." }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                Log.w(TAG, "Veo 3.1 GET failed with HTTP $code")
                throw IllegalStateException("Veo 3.1 poll returned HTTP $code.")
            }
            text
        } finally {
            conn?.disconnect()
        }
    }

    private fun downloadVideoFile(urlString: String, targetFile: File) {
        require(isSafePublicHttpsUrl(urlString)) { "Unsafe video URL." }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Veo 3.1 video download failed (HTTP $code).")
            }
            var total = 0L
            val buf = ByteArray(16 * 1024)
            conn.inputStream.use { input ->
                FileOutputStream(targetFile).use { out ->
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_VIDEO_BYTES) {
                            targetFile.delete()
                            throw IllegalStateException("Video exceeded 100MB safety limit.")
                        }
                        out.write(buf, 0, n)
                    }
                }
            }
        } catch (e: CancellationException) {
            targetFile.delete()
            throw e
        } catch (e: Exception) {
            targetFile.delete()
            throw e
        } finally {
            conn?.disconnect()
        }
    }
}

typealias GoogleFlowVideoService = Veo3VideoApiService
