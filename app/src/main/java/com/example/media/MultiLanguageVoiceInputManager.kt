package com.example.media

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Supported voice dictation language presets spanning automatic multi-language detection,
 * major Indian regional languages, and major world languages (BCP-47 locale tags).
 */
data class VoiceLanguageOption(
    val id: String,
    val displayLabel: String,
    val nativeHint: String,
    val bcp47Tag: String? // null = auto / device default with multi-language support
)

enum class VoiceInputPhase {
    IDLE,
    LISTENING,
    PROCESSING
}

data class VoiceInputUiState(
    val phase: VoiceInputPhase = VoiceInputPhase.IDLE,
    val selectedLanguage: VoiceLanguageOption = MultiLanguageVoiceCatalog.AUTO_ALL,
    val partialTranscript: String = "",
    val rmsLevel: Float = 0f,
    val errorMessage: String? = null
) {
    val isListening: Boolean get() = phase == VoiceInputPhase.LISTENING || phase == VoiceInputPhase.PROCESSING
}

object MultiLanguageVoiceCatalog {
    val AUTO_ALL = VoiceLanguageOption(
        id = "auto_all",
        displayLabel = "Auto (All Languages)",
        nativeHint = "Any language · सभी भाषाएँ",
        bcp47Tag = null
    )

    val allOptions: List<VoiceLanguageOption> = listOf(
        AUTO_ALL,
        VoiceLanguageOption("en_in", "English (India)", "English / Hinglish", "en-IN"),
        VoiceLanguageOption("hi_in", "Hindi", "हिन्दी", "hi-IN"),
        VoiceLanguageOption("mr_in", "Marathi", "मराठी", "mr-IN"),
        VoiceLanguageOption("gu_in", "Gujarati", "ગુજરાતી", "gu-IN"),
        VoiceLanguageOption("ta_in", "Tamil", "தமிழ்", "ta-IN"),
        VoiceLanguageOption("te_in", "Telugu", "తెలుగు", "te-IN"),
        VoiceLanguageOption("bn_in", "Bengali", "বাংলা", "bn-IN"),
        VoiceLanguageOption("kn_in", "Kannada", "ಕನ್ನಡ", "kn-IN"),
        VoiceLanguageOption("ml_in", "Malayalam", "മലയാളം", "ml-IN"),
        VoiceLanguageOption("pa_in", "Punjabi", "ਪੰਜਾਬੀ", "pa-IN"),
        VoiceLanguageOption("ur_in", "Urdu", "اردو", "ur-IN"),
        VoiceLanguageOption("en_us", "English (US)", "English", "en-US"),
        VoiceLanguageOption("es_es", "Spanish", "Español", "es-ES"),
        VoiceLanguageOption("fr_fr", "French", "Français", "fr-FR"),
        VoiceLanguageOption("de_de", "German", "Deutsch", "de-DE"),
        VoiceLanguageOption("ar_sa", "Arabic", "العربية", "ar-SA"),
        VoiceLanguageOption("ja_jp", "Japanese", "日本語", "ja-JP"),
        VoiceLanguageOption("ko_kr", "Korean", "한국어", "ko-KR"),
        VoiceLanguageOption("zh_cn", "Chinese", "中文 (普通话)", "zh-CN"),
        VoiceLanguageOption("pt_br", "Portuguese", "Português", "pt-BR"),
        VoiceLanguageOption("ru_ru", "Russian", "Русский", "ru-RU"),
        VoiceLanguageOption("it_it", "Italian", "Italiano", "it-IT"),
        VoiceLanguageOption("tr_tr", "Turkish", "Türkçe", "tr-TR"),
        VoiceLanguageOption("id_id", "Indonesian", "Bahasa Indonesia", "id-ID")
    )

    fun findById(id: String?): VoiceLanguageOption {
        return allOptions.firstOrNull { it.id == id } ?: AUTO_ALL
    }
}

/**
 * Pure helper functions for building multi-language Android speech recognition intents,
 * merging dictated text with existing draft text, and mapping recognizer error codes.
 */
object VoiceInputHelpers {

    fun buildRecognitionIntent(
        language: VoiceLanguageOption,
        promptHint: String,
        fastEndpointer: Boolean = false
    ): Intent {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PROMPT, promptHint)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                if (fastEndpointer) 1_050L else 2_000L
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                if (fastEndpointer) 850L else 1_800L
            )
            if (fastEndpointer) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 450L)
            }
        }
        val tag = language.bcp47Tag
        if (!tag.isNullOrBlank()) {
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
            // Keep EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE false so bilingual/mixed speakers
            // (e.g., Hinglish or code-switched phrases) still transcribe accurately.
            intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
        } else {
            val deviceTag = Locale.getDefault().toLanguageTag().ifBlank { "en-IN" }
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, deviceTag)
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, deviceTag)
            intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
        }
        return intent
    }

    fun mergeDraftWithTranscript(baseDraft: String, transcript: String): String {
        val cleanBase = baseDraft.trimEnd(' ', '\t')
        val cleanTranscript = transcript.trim()
        if (cleanTranscript.isEmpty()) return baseDraft
        if (cleanBase.isBlank()) return cleanTranscript
        val separator = if (cleanBase.endsWith("\n")) "" else " "
        return "$cleanBase$separator$cleanTranscript"
    }

    fun normalizeRmsDb(rmsdB: Float): Float {
        // Android SpeechRecognizer typically reports RMS in roughly [-2, 10] dB
        return ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1f)
    }

    fun friendlyErrorMessage(errorCode: Int, isHindi: Boolean): String {
        return when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO ->
                if (isHindi) "माइक्रोफ़ोन ऑडियो कैप्चर नहीं हो सका। फिर से प्रयास करें।"
                else "Microphone audio error. Please try again."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                if (isHindi) "माइक्रोफ़ोन की अनुमति आवश्यक है।"
                else "Microphone permission is required."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                if (isHindi) "वॉइस पहचान के लिए इंटरनेट कनेक्शन चेक करें।"
                else "Check your internet connection for multi-language speech recognition."
            SpeechRecognizer.ERROR_NO_MATCH ->
                if (isHindi) "आवाज़ साफ सुनाई नहीं दी — कृपया फिर से बोलें।"
                else "Didn't catch that — tap the mic and speak clearly."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                if (isHindi) "कोई आवाज़ नहीं मिली। माइक दबाकर बोलें।"
                else "No speech detected. Tap the mic and speak."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                if (isHindi) "वॉइस इंजन अभी व्यस्त है, एक सेकंड में फिर कोशिश करें।"
                else "Voice recognizer is busy. Please try again in a moment."
            else ->
                if (isHindi) "वॉइस इनपुट उपलब्ध नहीं हो सका। फिर प्रयास करें।"
                else "Voice input could not start. Please try again."
        }
    }
}

/**
 * Lifecycle-safe wrapper around Android's native [SpeechRecognizer] that streams live
 * partial transcripts and audio levels into Jetpack Compose UI state on the main thread.
 */
class ChatVoiceRecognizerController(
    private val context: Context,
    private val onStateChange: (VoiceInputUiState) -> Unit,
    private val onTranscriptUpdate: (String) -> Unit = {},
    private val onErrorMessage: (String) -> Unit,
    private val onFinalResult: ((String) -> Unit)? = null
) {
    private var recognizer: SpeechRecognizer? = null
    private var currentState = VoiceInputUiState()
    private var baseDraftBeforeListening: String = ""
    private var lastHindiFlag: Boolean = false
    private var lastRmsDispatchMs: Long = 0L

    fun isInlineRecognizerAvailable(): Boolean {
        return runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    }

    fun selectLanguage(option: VoiceLanguageOption) {
        currentState = currentState.copy(selectedLanguage = option, errorMessage = null)
        onStateChange(currentState)
    }

    fun startListening(
        existingDraft: String,
        promptHint: String,
        isHindi: Boolean,
        fastEndpointer: Boolean = false
    ): Boolean {
        lastHindiFlag = isHindi
        baseDraftBeforeListening = existingDraft

        if (!isInlineRecognizerAvailable()) {
            return false
        }

        val activeRecognizer = ensureRecognizer() ?: return false
        runCatching { activeRecognizer.cancel() }
        currentState = currentState.copy(
            phase = VoiceInputPhase.LISTENING,
            partialTranscript = "",
            rmsLevel = 0.15f,
            errorMessage = null
        )
        onStateChange(currentState)

        return try {
            val intent = VoiceInputHelpers.buildRecognitionIntent(
                language = currentState.selectedLanguage,
                promptHint = promptHint,
                fastEndpointer = fastEndpointer
            )
            activeRecognizer.startListening(intent)
            true
        } catch (_: Exception) {
            resetToIdle()
            false
        }
    }

    fun stopListening() {
        runCatching { recognizer?.stopListening() }
        if (currentState.phase == VoiceInputPhase.LISTENING) {
            currentState = currentState.copy(phase = VoiceInputPhase.PROCESSING, rmsLevel = 0f)
            onStateChange(currentState)
        }
    }

    fun cancel() {
        runCatching { recognizer?.cancel() }
        resetToIdle()
    }

    fun destroy() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        resetToIdle()
    }

    private fun resetToIdle(error: String? = null) {
        currentState = currentState.copy(
            phase = VoiceInputPhase.IDLE,
            partialTranscript = "",
            rmsLevel = 0f,
            errorMessage = error
        )
        onStateChange(currentState)
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        return try {
            SpeechRecognizer.createSpeechRecognizer(context.applicationContext).also { instance ->
                instance.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        currentState = currentState.copy(
                            phase = VoiceInputPhase.LISTENING,
                            errorMessage = null
                        )
                        onStateChange(currentState)
                    }

                    override fun onBeginningOfSpeech() {
                        currentState = currentState.copy(phase = VoiceInputPhase.LISTENING)
                        onStateChange(currentState)
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        if (currentState.phase == VoiceInputPhase.LISTENING) {
                            val now = System.currentTimeMillis()
                            if (now - lastRmsDispatchMs >= 45L) {
                                lastRmsDispatchMs = now
                                currentState = currentState.copy(rmsLevel = VoiceInputHelpers.normalizeRmsDb(rmsdB))
                                onStateChange(currentState)
                            }
                        }
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        currentState = currentState.copy(
                            phase = VoiceInputPhase.PROCESSING,
                            rmsLevel = 0f
                        )
                        onStateChange(currentState)
                    }

                    override fun onError(error: Int) {
                        // Ignore benign client-cancel callbacks when user manually stopped/interrupted
                        if (error == SpeechRecognizer.ERROR_CLIENT && currentState.phase == VoiceInputPhase.IDLE) {
                            return
                        }
                        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                            runCatching { recognizer?.cancel() }
                        }
                        val msg = VoiceInputHelpers.friendlyErrorMessage(error, lastHindiFlag)
                        resetToIdle(error = msg)
                        onErrorMessage(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull { it.isNotBlank() }.orEmpty()
                        resetToIdle()
                        if (best.isNotBlank()) {
                            val merged = VoiceInputHelpers.mergeDraftWithTranscript(baseDraftBeforeListening, best)
                            if (onFinalResult != null) {
                                onFinalResult.invoke(merged)
                            } else {
                                onTranscriptUpdate(merged)
                            }
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull { it.isNotBlank() }.orEmpty()
                        if (partial.isNotBlank()) {
                            currentState = currentState.copy(partialTranscript = partial)
                            onStateChange(currentState)
                            // Only push partial updates to draft-style dictation callers;
                            // voice assistants use onFinalResult to avoid spamming AI requests!
                            if (onFinalResult == null) {
                                val merged = VoiceInputHelpers.mergeDraftWithTranscript(baseDraftBeforeListening, partial)
                                onTranscriptUpdate(merged)
                            }
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                recognizer = instance
            }
        } catch (_: Exception) {
            null
        }
    }
}
