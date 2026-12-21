package com.example.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.ai.GeminiAiService
import com.example.data.model.AppLanguage
import com.example.data.model.ChatWorkspaceMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Production Voice AI Provider supporting:
 * - `mode = "script"`: Real Gemini AI voiceover script generation (English / Hindi)
 * - `mode = "audio"` (default): Cloud TTS (natural human-like male voice) with automatic fallback
 *   to Android native TextToSpeech configured with the best available male voice.
 */
class VoiceEngine(
    private val context: Context,
    private val geminiAiService: GeminiAiService,
    private val cloudTtsProvider: CloudTtsProvider = DefaultCloudTtsProvider()
) : AIProvider {

    override suspend fun generate(request: AIRequest): AIResult {
        val input = request.prompt.trim()
        if (input.isEmpty()) {
            return AIResult(success = false, error = "Voice prompt cannot be empty")
        }
        val language = AppLanguage.fromWire(request.metadata["language"])
        val mode = request.metadata["mode"]?.lowercase(Locale.ROOT) ?: "audio"

        return try {
            if (mode == "script") {
                val promptForAi = if (language == AppLanguage.HINDI) {
                    "इस विषय पर 2 से 3 सरल, प्यारी और बोलने लायक हिंदी पंक्तियाँ लिखें (बिना स्टार या इमोजी के): $input"
                } else {
                    "Write a warm, friendly 2-3 sentence voiceover script (plain text only, no markdown or emojis) about: $input"
                }
                val result = geminiAiService.streamChatTurn(
                    mode = ChatWorkspaceMode.CHAT,
                    historyMessages = emptyList(),
                    userPrompt = promptForAi,
                    attachedImage = null,
                    preferredLanguage = language,
                    onChunk = {}
                )
                val cleanScript = result.text.trim()
                if (cleanScript.isEmpty()) {
                    AIResult(success = false, error = "AI returned an empty voice script")
                } else {
                    AIResult(success = true, output = cleanScript, providerUsed = result.modelUsed)
                }
            } else {
                val pitch = request.metadata["pitch"]?.toFloatOrNull()?.coerceIn(0.65f, 1.5f) ?: 0.92f
                val speed = request.metadata["speed"]?.toFloatOrNull()?.coerceIn(0.65f, 1.45f) ?: 0.97f
                val preferMale = request.metadata["preferMale"]?.toBooleanStrictOrNull() ?: true

                // 1. Prefer Cloud TTS when configured for consistent natural human-like male voice
                val cloudResult = cloudTtsProvider.synthesize(
                    context = context,
                    request = CloudTtsRequest(
                        text = input,
                        language = language,
                        preferMaleVoice = preferMale,
                        speed = speed,
                        pitch = pitch
                    )
                )
                if (cloudResult != null && cloudResult.audioFile.exists() && cloudResult.audioFile.length() > 128L) {
                    return AIResult(
                        success = true,
                        output = cloudResult.audioFile.absolutePath,
                        providerUsed = cloudResult.providerName
                    )
                }

                // 2. Reliable Android native TTS fallback with preferred natural male voice selection
                val wavFile = synthesizeWavWithAndroidTts(
                    text = input,
                    language = language,
                    pitch = pitch,
                    speed = speed,
                    preferMale = preferMale
                )
                if (wavFile != null && wavFile.exists() && wavFile.length() > 64L) {
                    AIResult(
                        success = true,
                        output = wavFile.absolutePath,
                        providerUsed = if (preferMale) "Android Natural Male TTS" else "Android TTS"
                    )
                } else {
                    AIResult(success = false, error = "Voice audio synthesis failed")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AIResult(success = false, error = e.localizedMessage ?: "Voice generation failed")
        }
    }

    private suspend fun synthesizeWavWithAndroidTts(
        text: String,
        language: AppLanguage,
        pitch: Float,
        speed: Float,
        preferMale: Boolean
    ): File? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val outDir = File(context.cacheDir, "ai_voice_outputs").apply { mkdirs() }
            val outFile = File(outDir, "suyog_voice_${System.currentTimeMillis()}.wav")
            val utteranceId = "voice_engine_${System.currentTimeMillis()}"
            var ttsRef: TextToSpeech? = null
            var completed = false

            fun finish(file: File?) {
                if (completed) return
                completed = true
                runCatching { ttsRef?.stop() }
                runCatching { ttsRef?.shutdown() }
                ttsRef = null
                if (cont.isActive) cont.resume(file)
            }

            cont.invokeOnCancellation {
                completed = true
                runCatching { ttsRef?.stop() }
                runCatching { ttsRef?.shutdown() }
                ttsRef = null
            }

            ttsRef = TextToSpeech(context.applicationContext) { status ->
                val tts = ttsRef
                if (status != TextToSpeech.SUCCESS || tts == null) {
                    finish(null)
                    return@TextToSpeech
                }
                val locale = if (language == AppLanguage.HINDI) Locale.forLanguageTag("hi-IN") else Locale.US
                val langSupport = tts.setLanguage(locale)
                if (langSupport == TextToSpeech.LANG_MISSING_DATA || langSupport == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.US)
                }
                if (preferMale) {
                    DefaultCloudTtsProvider.selectPreferredMaleVoice(tts, locale)?.let { maleVoice ->
                        runCatching { tts.voice = maleVoice }
                    }
                }
                tts.setPitch(pitch)
                tts.setSpeechRate(speed)
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        if (id == utteranceId) finish(outFile)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) finish(null)
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId) finish(null)
                    }
                })
                val queued = tts.synthesizeToFile(text, null, outFile, utteranceId)
                if (queued != TextToSpeech.SUCCESS) {
                    finish(null)
                }
            }
        }
    }
}
