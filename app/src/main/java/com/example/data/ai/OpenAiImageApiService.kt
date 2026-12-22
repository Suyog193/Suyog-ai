package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.AspectRatioOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "OpenAiImageApiService"
private const val OPENAI_IMAGES_ENDPOINT = "https://api.openai.com/v1/images/generations"
private const val CONNECT_TIMEOUT_MS = 12_000
private const val READ_TIMEOUT_MS = 45_000
private const val MAX_IMAGE_BYTES = 20 * 1024 * 1024
private const val MAX_TEXT_BYTES = 10 * 1024 * 1024

data class OpenAiImageResult(
    val bitmap: Bitmap,
    val engineLabel: String
)

/**
 * Official OpenAI Images REST API client (`https://api.openai.com/v1/images/generations`)
 * backed by `BuildConfig.OPENAI_API_KEY` (configured via AI Studio's Secrets panel).
 * Returns `null` when the API key is not configured so routing cleanly falls back.
 * All returned UI labels are intentionally neutral with no provider names.
 */
object OpenAiImageApiService {

    private fun configuredSecret(raw: String): String? {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty() || trimmed.endsWith("_DEFAULT_VALUE")) null else trimmed
    }

    val isConfigured: Boolean
        get() = configuredSecret(BuildConfig.OPENAI_API_KEY) != null

    internal fun sizeForAspectRatio(aspectRatio: AspectRatioOption): String = when (aspectRatio) {
        AspectRatioOption.LANDSCAPE_16_9,
        AspectRatioOption.CLASSIC_4_3 -> "1536x1024"
        AspectRatioOption.PORTRAIT_9_16 -> "1024x1536"
        AspectRatioOption.SQUARE_1_1 -> "1024x1024"
    }

    internal sealed class ParsedImagePayload {
        data class Base64Data(val base64: String) : ParsedImagePayload()
        data class RemoteUrl(val url: String) : ParsedImagePayload()
    }

    internal fun parseImageResponse(rawJson: String): ParsedImagePayload? {
        return runCatching {
            val data = JSONObject(rawJson).optJSONArray("data") ?: return null
            if (data.length() == 0) return null
            val first = data.optJSONObject(0) ?: return null
            val b64 = first.optString("b64_json").trim()
            if (b64.isNotEmpty()) {
                return ParsedImagePayload.Base64Data(b64)
            }
            val url = first.optString("url").trim()
            if (isSafeHttpsImageUrl(url)) {
                return ParsedImagePayload.RemoteUrl(url)
            }
            null
        }.getOrNull()
    }

    internal fun isSafeHttpsImageUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        return runCatching {
            val host = URL(trimmed).host.lowercase()
            host.isNotBlank() &&
                host != "localhost" &&
                !host.startsWith("127.") &&
                !host.startsWith("10.") &&
                !host.startsWith("192.168.") &&
                !host.startsWith("169.254.")
        }.getOrDefault(false)
    }

    suspend fun generateImageOrNull(
        prompt: String,
        aspectRatio: AspectRatioOption
    ): OpenAiImageResult? = withContext(Dispatchers.IO) {
        val apiKey = configuredSecret(BuildConfig.OPENAI_API_KEY) ?: return@withContext null

        val requestBody = JSONObject()
            .put("model", "gpt-image-1")
            .put("prompt", prompt.trim().take(3800))
            .put("n", 1)
            .put("size", sizeForAspectRatio(aspectRatio))
            .put("quality", "high")
            .toString()

        withTimeout(65_000L) {
            val responseJson = postJson(
                endpoint = OPENAI_IMAGES_ENDPOINT,
                jsonBody = requestBody,
                apiKey = apiKey
            )
            val parsed = parseImageResponse(responseJson)
                ?: throw IllegalStateException("Image server did not return a valid image payload.")

            val imageBytes = when (parsed) {
                is ParsedImagePayload.Base64Data -> Base64.decode(parsed.base64, Base64.DEFAULT)
                is ParsedImagePayload.RemoteUrl -> downloadImageBytes(parsed.url)
            }

            val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                ?: throw IllegalStateException("Failed to decode generated image.")
            if (bitmap.width < 64 || bitmap.height < 64) {
                bitmap.recycle()
                throw IllegalStateException("Generated image failed size validation.")
            }

            OpenAiImageResult(
                bitmap = bitmap,
                engineLabel = "AI Studio Pro"
            )
        }
    }

    private fun postJson(endpoint: String, jsonBody: String, apiKey: String): String {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SuyogAIStudio/${BuildConfig.VERSION_NAME}")
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "Image generation endpoint returned HTTP $code")
                throw IllegalStateException("AI image service unavailable (HTTP $code).")
            }
            String(readBoundedBytes(conn.inputStream, MAX_TEXT_BYTES), Charsets.UTF_8)
        } catch (e: CancellationException) {
            throw e
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadImageBytes(urlString: String): ByteArray {
        require(isSafeHttpsImageUrl(urlString)) { "Blocked unsafe image URL." }
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "image/*")
            setRequestProperty("User-Agent", "SuyogAIStudio/${BuildConfig.VERSION_NAME}")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Image download failed (HTTP $code).")
            }
            readBoundedBytes(conn.inputStream, MAX_IMAGE_BYTES)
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
                    throw IllegalStateException("Image response exceeded safe memory limit.")
                }
                out.write(buf, 0, read)
            }
        }
        return out.toByteArray()
    }
}
