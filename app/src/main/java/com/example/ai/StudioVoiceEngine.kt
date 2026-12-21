package com.example.ai

import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.example.data.model.AppLanguage
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Google Assistant / Gemini Live-inspired natural studio voice profiles.
 */
enum class StudioVoiceProfile(
    val id: String,
    val displayNameEn: String,
    val displayNameHi: String,
    val subtitleEn: String,
    val subtitleHi: String,
    val preferMale: Boolean,
    val preferIndianAccent: Boolean,
    val pitch: Float,
    val speechRate: Float,
    val cloudVoiceName: String
) {
    ORION_GOOGLE_MALE(
        id = "orion_male",
        displayNameEn = "Orion",
        displayNameHi = "ओरियन",
        subtitleEn = "Google Natural Male",
        subtitleHi = "गूगल नेचुरल मेल",
        preferMale = true,
        preferIndianAccent = true,
        pitch = 0.96f,
        speechRate = 1.04f,
        cloudVoiceName = "male"
    ),
    ARIA_GOOGLE_FEMALE(
        id = "aria_female",
        displayNameEn = "Aria",
        displayNameHi = "आर्या",
        subtitleEn = "Google Assistant Female",
        subtitleHi = "गूगल असिस्टेंट फीमेल",
        preferMale = false,
        preferIndianAccent = true,
        pitch = 1.04f,
        speechRate = 1.03f,
        cloudVoiceName = "friendly"
    ),
    AARAV_WARM_STUDIO(
        id = "aarav_warm",
        displayNameEn = "Aarav",
        displayNameHi = "आरव",
        subtitleEn = "Warm Hindi & EN",
        subtitleHi = "वॉर्म हिंदी और इंग्लिश",
        preferMale = true,
        preferIndianAccent = true,
        pitch = 0.93f,
        speechRate = 1.01f,
        cloudVoiceName = "warm_male"
    ),
    VEGA_DEEP_STUDIO(
        id = "vega_deep",
        displayNameEn = "Vega",
        displayNameHi = "वेगा",
        subtitleEn = "Calm Deep Studio",
        subtitleHi = "डीप स्टूडियो वॉइस",
        preferMale = true,
        preferIndianAccent = false,
        pitch = 0.87f,
        speechRate = 0.99f,
        cloudVoiceName = "male"
    );

    companion object {
        fun fromId(raw: String?): StudioVoiceProfile =
            entries.firstOrNull { it.id == raw } ?: ORION_GOOGLE_MALE
    }
}

/**
 * Pure, zero-allocation-friendly sentence splitter for **talk-while-thinking** streaming TTS
 * (ChatGPT Voice & Gemini Live style).
 *
 * Feed accumulated streamed text on each token chunk via [push]; it returns any newly completed
 * speakable clauses/sentences immediately so TTS begins speaking within <1 second instead of
 * waiting for the full AI reply to finish!
 */
class StreamingSpeechBuffer {
    private var emittedCursor = 0

    fun reset() {
        emittedCursor = 0
    }

    /**
     * Extracts newly completed sentences from [accumulatedText].
     */
    fun push(accumulatedText: String): List<String> {
        val clean = sanitizeForSpeech(accumulatedText)
        if (clean.length <= emittedCursor) return emptyList()

        val ready = mutableListOf<String>()
        var scanStart = emittedCursor

        while (scanStart < clean.length) {
            val remaining = clean.substring(scanStart)
            val breakIdx = findSentenceBreakIndex(remaining)
            if (breakIdx < 0) break

            val chunk = remaining.substring(0, breakIdx + 1).trim()
            scanStart += (breakIdx + 1)
            if (chunk.length >= 2) {
                ready.add(chunk)
            }
        }

        emittedCursor = scanStart
        return ready
    }

    /**
     * Flushes any trailing partial text once the AI stream finishes.
     */
    fun flush(accumulatedText: String): String? {
        val clean = sanitizeForSpeech(accumulatedText)
        if (clean.length <= emittedCursor) return null
        val tail = clean.substring(emittedCursor).trim()
        emittedCursor = clean.length
        return tail.takeIf { it.length >= 2 }
    }

    private fun findSentenceBreakIndex(text: String): Int {
        for (i in text.indices) {
            val ch = text[i]
            val isHardPunctuation = ch == '.' || ch == '!' || ch == '?' || ch == '।' || ch == '\n'
            if (isHardPunctuation) {
                // Avoid splitting inside decimals like "3.5" or abbreviations like "v1.2"
                val prevIsDigit = i > 0 && text[i - 1].isDigit()
                val nextIsDigit = i + 1 < text.length && text[i + 1].isDigit()
                if (ch == '.' && prevIsDigit && nextIsDigit) continue

                val atEndOrFollowedBySpace = i + 1 == text.length || text[i + 1].isWhitespace()
                if (atEndOrFollowedBySpace && i >= 6) {
                    return i
                }
            }
        }
        // Soft break on comma/colon for fast voice onset if first clause is already substantial (~55+ chars)
        if (text.length >= 65) {
            for (i in 32 until text.length) {
                val ch = text[i]
                if ((ch == ',' || ch == ';' || ch == ':' || ch == '—') &&
                    (i + 1 == text.length || text[i + 1].isWhitespace())
                ) {
                    return i
                }
            }
        }
        return -1
    }

    companion object {
        fun sanitizeForSpeech(raw: String): String = raw
            .replace(Regex("[*_`#~\\[\\]]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

/**
 * Selects and caches the highest-quality Google Speech Services voice matching each
 * [StudioVoiceProfile] and [Locale] without ever stalling the Compose UI thread.
 */
object StudioVoiceSelector {

    private val MALE_VOICE_TOKENS = listOf(
        "male", "hie", "hid", "ene", "end", "iom", "iob", "iol", "tpd", "sfg",
        "gbb", "gbd", "rjs", "wavenet-b", "wavenet-d", "neural2-b", "neural2-d", "studio-b", "studio-d"
    )

    private val FEMALE_VOICE_TOKENS = listOf(
        "female", "hia", "hic", "hif", "ioa", "ioc", "tpc", "sfb", "sfa",
        "gba", "gbc", "wavenet-a", "wavenet-c", "neural2-a", "neural2-c", "studio-a", "studio-c"
    )

    private val voiceCache = ConcurrentHashMap<String, Voice>()

    fun clearCache() {
        voiceCache.clear()
    }

    fun targetLocaleFor(language: AppLanguage, profile: StudioVoiceProfile): Locale {
        return when {
            language == AppLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
            profile.preferIndianAccent -> Locale.forLanguageTag("en-IN")
            else -> Locale.US
        }
    }

    /**
     * Resolves the best natural Google-style [Voice] from [TextToSpeech] and caches it.
     * Safe to run on a background thread (`Dispatchers.Default`).
     */
    fun resolveVoice(
        tts: TextToSpeech,
        language: AppLanguage,
        profile: StudioVoiceProfile
    ): Voice? {
        val locale = targetLocaleFor(language, profile)
        val cacheKey = "${profile.id}:${locale.toLanguageTag()}"
        voiceCache[cacheKey]?.let { return it }

        val voices = runCatching { tts.voices }.getOrNull().orEmpty()
        if (voices.isEmpty()) return null

        val targetLang = locale.language.lowercase(Locale.ROOT)
        val installedForLang = voices.filter { v ->
            v.locale?.language?.lowercase(Locale.ROOT) == targetLang &&
                !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }
        val pool = installedForLang.ifEmpty {
            voices.filter { !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
        }
        if (pool.isEmpty()) return null

        val best = pool.maxByOrNull { voice ->
            scoreVoice(
                name = voice.name,
                country = voice.locale?.country.orEmpty(),
                targetCountry = locale.country,
                quality = voice.quality,
                isNetworkRequired = voice.isNetworkConnectionRequired,
                profile = profile
            )
        }
        if (best != null) {
            voiceCache[cacheKey] = best
        }
        return best
    }

    /**
     * Pure scoring helper (unit-testable) ranking Google Neural/HD local voices highest.
     */
    fun scoreVoice(
        name: String,
        country: String,
        targetCountry: String,
        quality: Int,
        isNetworkRequired: Boolean,
        profile: StudioVoiceProfile
    ): Int {
        var score = 0
        val lower = name.lowercase(Locale.ROOT)
        val wantedTokens = if (profile.preferMale) MALE_VOICE_TOKENS else FEMALE_VOICE_TOKENS
        val oppositeTokens = if (profile.preferMale) FEMALE_VOICE_TOKENS else MALE_VOICE_TOKENS

        if (wantedTokens.any { lower.contains(it) }) score += 120
        if (oppositeTokens.any { lower.contains(it) }) score -= 70
        if (lower.contains("neural") || lower.contains("wavenet") || lower.contains("studio")) score += 45
        if (lower.contains("local")) score += 18
        if (country.equals(targetCountry, ignoreCase = true)) score += 35
        if (quality >= Voice.QUALITY_VERY_HIGH) score += 35
        else if (quality >= Voice.QUALITY_HIGH) score += 25
        else if (quality >= Voice.QUALITY_NORMAL) score += 10
        // Prefer low-latency local voices so speech begins instantly with zero network stall
        if (!isNetworkRequired) score += 22
        return score
    }
}

/**
 * Ultra-lightweight Google-Assistant-style start/stop audio chime helper.
 * Always wrapped in `runCatching` so it can never crash on muted or audio-less devices.
 */
object AssistantSoundCues {
    fun playListenStartCue() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 38)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
            // Release shortly after tone completes without blocking caller
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                { runCatching { tg.release() } },
                180L
            )
        }
    }

    fun playListenStopCue() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 32)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 70)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                { runCatching { tg.release() } },
                160L
            )
        }
    }
}
