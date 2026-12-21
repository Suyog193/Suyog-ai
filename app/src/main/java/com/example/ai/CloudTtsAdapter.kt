package com.example.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.example.BuildConfig
import com.example.data.model.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class CloudTtsRequest(
    val text: String,
    val language: AppLanguage,
    val preferMaleVoice: Boolean = true,
    val speed: Float = 1.0f,
    val pitch: Float = 0.94f
)

data class CloudTtsResult(
    val audioFile: File,
    val providerName: String
)

interface CloudTtsProvider {
    suspend fun synthesize(context: Context, request: CloudTtsRequest): CloudTtsResult?
}

/**
 * Cloud TTS adapter with automatic fallback chain:
 * 1) Configured HTTPS Vercel backend (`/api/voice/tts`) authenticated with Firebase ID Token
 * 2) Direct OpenAI Speech (`tts-1`, natural male voice `"onyx"`) when `OPENAI_API_KEY` is configured
 * 3) Returns `null` cleanly when no cloud TTS backend/key is configured so callers fall back to
 *    Android's built-in TTS with preferred natural male voice selection.
 */
class DefaultCloudTtsProvider : CloudTtsProvider {

    private fun configuredValue(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.endsWith("_DEFAULT_VALUE")) return null
        return trimmed
    }

    private fun isSafePublicHttpsUrl(rawUrl: String): Boolean = runCatching {
        val u = URL(rawUrl)
        if (!u.protocol.equals("https", ignoreCase = true)) return false
        val host = u.host.lowercase(Locale.ROOT)
        host.isNotBlank() &&
            host != "localhost" &&
            !host.endsWith(".local") &&
            !host.startsWith("127.") &&
            !host.startsWith("10.") &&
            !host.startsWith("192.168.")
    }.getOrDefault(false)

    override suspend fun synthesize(context: Context, request: CloudTtsRequest): CloudTtsResult? {
        val cleanText = request.text.trim().take(2400)
        if (cleanText.isEmpty()) return null

        // 1. Try configured Vercel AI Studio backend `/api/voice/tts`
        val backendBase = configuredValue(BuildConfig.AI_BACKEND_BASE_URL)
            ?.takeIf { isSafePublicHttpsUrl(it) }
        if (backendBase != null) {
            val endpoint = "${backendBase.trimEnd('/')}/api/voice/tts"
            val idToken = runCatching {
                Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
            }.getOrNull()
            val file = callTtsEndpoint(
                context = context,
                endpointUrl = endpoint,
                bearerToken = idToken,
                payload = JSONObject().apply {
                    put("text", cleanText)
                    put("language", request.language.wireValue)
                    put("voice", if (request.preferMaleVoice) "male" else "neutral")
                    put("speed", request.speed.coerceIn(0.65f, 1.45f).toDouble())
                }
            )
            if (file != null) {
                return CloudTtsResult(audioFile = file, providerName = "AI Studio Cloud TTS")
            }
        }

        // 2. Try OpenAI Speech API (`tts-1`, natural human-like male voice `"onyx"`) if key is present
        val openAiKey = configuredValue(BuildConfig.OPENAI_API_KEY)
        if (openAiKey != null) {
            val file = callTtsEndpoint(
                context = context,
                endpointUrl = "https://api.openai.com/v1/audio/speech",
                bearerToken = openAiKey,
                payload = JSONObject().apply {
                    put("model", "tts-1")
                    put("voice", if (request.preferMaleVoice) "onyx" else "alloy")
                    put("input", cleanText)
                    put("speed", request.speed.coerceIn(0.65f, 1.45f).toDouble())
                    put("response_format", "mp3")
                }
            )
            if (file != null) {
                return CloudTtsResult(audioFile = file, providerName = "Cloud Neural Male Voice")
            }
        }

        return null
    }

    private suspend fun callTtsEndpoint(
        context: Context,
        endpointUrl: String,
        bearerToken: String?,
        payload: JSONObject
    ): File? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "audio/mpeg, audio/wav, application/octet-stream")
                if (!bearerToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $bearerToken")
                }
            }
            conn.outputStream.use { out ->
                out.write(payload.toString().toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) return@withContext null

            val contentType = conn.contentType.orEmpty().lowercase(Locale.ROOT)
            val ext = if (contentType.contains("wav")) "wav" else "mp3"
            val outDir = File(context.cacheDir, "ai_voice_outputs").apply { mkdirs() }
            val outFile = File(outDir, "suyog_cloud_voice_${System.currentTimeMillis()}.$ext")
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { fos ->
                    input.copyTo(fos)
                    fos.flush()
                }
            }
            if (outFile.exists() && outFile.length() > 256L) outFile else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        // Known natural human-like male voice identifiers across Google Speech Services on Android
        private val PREFERRED_MALE_HINTS = listOf(
            "male", "hie", "hid", "ene", "end", "iom", "iob", "iol", "tpd", "sfg",
            "gba", "gbb", "gbd", "rjs", "wavenet-b", "wavenet-d", "neural2-b", "neural2-d", "onyx", "echo"
        )

        /**
         * Selects the best available natural human-like male [Voice] from Android's [TextToSpeech]
         * catalog for the requested [locale], prioritizing high-quality voices and male timbres.
         */
        fun selectPreferredMaleVoice(tts: TextToSpeech, locale: Locale): Voice? {
            val voices = runCatching { tts.voices }.getOrNull().orEmpty()
            if (voices.isEmpty()) return null
            val targetLang = locale.language.lowercase(Locale.ROOT)
            val matching = voices.filter { v ->
                v.locale?.language?.lowercase(Locale.ROOT) == targetLang &&
                    !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }
            if (matching.isEmpty()) return null
            return matching.maxByOrNull { voice ->
                var score = 0
                val lowerName = voice.name.lowercase(Locale.ROOT)
                if (PREFERRED_MALE_HINTS.any { hint -> lowerName.contains(hint) }) score += 100
                if (lowerName.contains("female")) score -= 60
                if (voice.locale?.country.equals(locale.country, ignoreCase = true)) score += 25
                if (voice.quality >= Voice.QUALITY_HIGH) score += 20
                else if (voice.quality >= Voice.QUALITY_NORMAL) score += 10
                if (!voice.isNetworkConnectionRequired) score += 5
                score
            }
        }
    }
}
