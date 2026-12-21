package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.AspectRatioOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val TAG = "AdobeFireflyService"
private const val IMS_TOKEN_URL = "https://ims-na1.adobelogin.com/ims/token/v3"
private const val FIREFLY_GENERATE_V3_URL = "https://firefly-api.adobe.io/v3/images/generate"
private const val FIREFLY_SCOPES = "openid,AdobeID,session,additional_info,read_organizations,firefly_api,ff_apis"
private const val CONNECT_TIMEOUT_MS = 10_000
private const val READ_TIMEOUT_MS = 35_000
private const val MAX_IMAGE_BYTES = 24 * 1024 * 1024 // 24 MB safety limit

/**
 * Official Adobe Firefly Services API v3 Ultra client.
 * Uses Server-to-Server OAuth (`client_credentials`) against Adobe IMS and calls
 * `POST https://firefly-api.adobe.io/v3/images/generate` with maximum Firefly v3
 * resolution dimensions matched to the selected aspect ratio.
 *
 * Credentials (`ADOBE_FIREFLY_CLIENT_ID`, `ADOBE_FIREFLY_CLIENT_SECRET`) are read from
 * `BuildConfig` (configured via AI Studio Secrets panel) and access tokens are cached
 * strictly in memory with automatic refresh before expiration.
 */
object AdobeFireflyService {

    private val tokenMutex = Mutex()
    @Volatile
    private var cachedToken: String? = null
    @Volatile
    private var cachedTokenExpiresAtMs: Long = 0L

    private fun configuredSecret(raw: String): String? {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty() || trimmed.endsWith("_DEFAULT_VALUE")) null else trimmed
    }

    val isConfigured: Boolean
        get() = configuredSecret(BuildConfig.ADOBE_FIREFLY_CLIENT_ID) != null &&
            configuredSecret(BuildConfig.ADOBE_FIREFLY_CLIENT_SECRET) != null

    /**
     * Generates a high-resolution Firefly Image 3 Ultra photo via Adobe Firefly Services API v3.
     * Returns null when Adobe Firefly credentials are not configured yet so callers can cleanly
     * fall back to keyless image generation.
     */
    suspend fun generateImageOrNull(
        prompt: String,
        aspectRatio: AspectRatioOption
    ): ThirdPartyImageResult? = withContext(Dispatchers.IO) {
        val clientId = configuredSecret(BuildConfig.ADOBE_FIREFLY_CLIENT_ID) ?: return@withContext null
        val clientSecret = configuredSecret(BuildConfig.ADOBE_FIREFLY_CLIENT_SECRET) ?: return@withContext null

        withTimeout(45_000L) {
            val accessToken = getOrRefreshAccessToken(clientId, clientSecret)
            val (width, height) = fireflyUltraDimensions(aspectRatio)

            val payload = JSONObject()
                .put("prompt", prompt.trim().take(1024))
                .put("numVariations", 1)
                .put("contentClass", "photo")
                .put(
                    "size",
                    JSONObject()
                        .put("width", width)
                        .put("height", height)
                )

            val responseJson = postJson(
                endpoint = FIREFLY_GENERATE_V3_URL,
                body = payload.toString(),
                headers = mapOf(
                    "Content-Type" to "application/json",
                    "Accept" to "application/json",
                    "x-api-key" to clientId,
                    "Authorization" to "Bearer $accessToken",
                    "User-Agent" to "SuyogAIStudio/${BuildConfig.VERSION_NAME}"
                )
            )

            val imageUrl = extractFirstOutputImageUrl(responseJson)
                ?: throw IllegalStateException("Adobe Firefly v3 returned no output image URL.")

            val bytes = downloadImageBytes(imageUrl)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("Adobe Firefly v3 image could not be decoded.")

            ThirdPartyImageResult(
                bitmap = bitmap,
                engineLabel = "Adobe Firefly v3 Ultra (${width}×${height})"
            )
        }
    }

    internal fun fireflyUltraDimensions(aspectRatio: AspectRatioOption): Pair<Int, Int> = when (aspectRatio) {
        AspectRatioOption.SQUARE_1_1 -> 2048 to 2048
        AspectRatioOption.LANDSCAPE_16_9 -> 2688 to 1536
        AspectRatioOption.PORTRAIT_9_16 -> 1536 to 2688
        AspectRatioOption.CLASSIC_4_3 -> 2304 to 1792
    }

    internal fun extractFirstOutputImageUrl(rawJson: String): String? {
        return runCatching {
            val root = JSONObject(rawJson)
            val outputs = root.optJSONArray("outputs") ?: return null
            if (outputs.length() == 0) return null
            val first = outputs.optJSONObject(0) ?: return null
            val imageObj = first.optJSONObject("image") ?: return null
            val url = imageObj.optString("url").trim()
            if (url.startsWith("https://", ignoreCase = true)) url else null
        }.getOrNull()
    }

    private suspend fun getOrRefreshAccessToken(
        clientId: String,
        clientSecret: String
    ): String = tokenMutex.withLock {
        val now = System.currentTimeMillis()
        val existing = cachedToken
        if (!existing.isNullOrBlank() && now < cachedTokenExpiresAtMs - 60_000L) {
            return@withLock existing
        }

        val formBody = buildString {
            append("grant_type=client_credentials")
            append("&client_id=").append(URLEncoder.encode(clientId, "UTF-8"))
            append("&client_secret=").append(URLEncoder.encode(clientSecret, "UTF-8"))
            append("&scope=").append(URLEncoder.encode(FIREFLY_SCOPES, "UTF-8"))
        }

        val raw = postForm(IMS_TOKEN_URL, formBody)
        val root = JSONObject(raw)
        val token = root.optString("access_token").trim()
        if (token.isEmpty()) {
            throw IllegalStateException("Adobe IMS did not return an access_token.")
        }
        val expiresInSec = root.optLong("expires_in", 3600L).coerceIn(120L, 86_400L)
        cachedToken = token
        cachedTokenExpiresAtMs = now + expiresInSec * 1000L
        token
    }

    private fun postForm(endpoint: String, formBody: String): String {
        require(endpoint.startsWith("https://")) { "HTTPS required." }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                setRequestProperty("Accept", "application/json")
            }
            conn.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                Log.w(TAG, "Adobe IMS token request failed with HTTP $code")
                throw IllegalStateException("Adobe IMS authentication failed (HTTP $code).")
            }
            body
        } finally {
            conn?.disconnect()
        }
    }

    private fun postJson(endpoint: String, body: String, headers: Map<String, String>): String {
        require(endpoint.startsWith("https://")) { "HTTPS required." }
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
                Log.w(TAG, "Adobe Firefly v3 generate failed with HTTP $code")
                throw IllegalStateException("Adobe Firefly API error (HTTP $code).")
            }
            text
        } finally {
            conn?.disconnect()
        }
    }

    private fun downloadImageBytes(urlString: String): ByteArray {
        require(urlString.startsWith("https://", ignoreCase = true)) { "HTTPS required." }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Adobe Firefly image download failed (HTTP $code).")
            }
            readBoundedBytes(conn.inputStream, MAX_IMAGE_BYTES)
        } finally {
            conn?.disconnect()
        }
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        input.use { stream ->
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    throw IllegalStateException("Image exceeded safety limit.")
                }
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }
}
