package com.example.data.ai.intelligence

import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.ImageResolutionOption
import com.example.data.model.VideoDurationTarget
import com.example.data.model.VideoQualityOption
import java.util.Locale

data class ImagePromptDirectives(
    val cleanedPrompt: String,
    val aspectRatio: AspectRatioOption,
    val resolution: ImageResolutionOption,
    val stylePreset: String,
    val negativePrompt: String
)

data class VideoPromptDirectives(
    val cleanedConcept: String,
    val aspectRatio: AspectRatioOption,
    val videoQuality: VideoQualityOption,
    val durationTarget: VideoDurationTarget,
    val stylePreset: String,
    val includeCaptions: Boolean,
    val includeVoiceover: Boolean,
    val includeBgm: Boolean,
    val preferredLanguage: AppLanguage,
    val negativePrompt: String
)

data class VoicePromptDirectives(
    val spokenText: String,
    val language: AppLanguage,
    val toneLabelEn: String,
    val toneLabelHi: String,
    val pitch: Float,
    val speed: Float,
    val preferMale: Boolean
)

/**
 * Pure Kotlin prompt parser that reads ratio, quality/resolution, duration, style,
 * exclusions ("no X", "without X", "bina X"), audio/music/captions cues, and voice
 * language/tone directly from a SINGLE user prompt box.
 *
 * All defaults are crisp smart HD settings so users never need option chip walls.
 */
object PromptDirectiveParser {

    private val DEVANAGARI_REGEX = Regex("[\\u0900-\\u097F]")
    private val HINGLISH_MARKERS = setOf(
        "ek", "hai", "hain", "mein", "me", "banao", "banado", "bana", "karo", "kardo",
        "chahiye", "mera", "meri", "mere", "uska", "uski", "apna", "apni", "aur", "nahi",
        "bina", "saath", "sath", "ladka", "ladki", "kutta", "billi", "gaadi", "ghar",
        "raat", "subah", "shaam", "suraj", "chand", "barish", "baarish", "kahani",
        "awaz", "awaaz", "aawaz", "dheere", "tez", "hindi", "hinglish", "namaste",
        "doston", "dosto", "pyar", "pyara", "khush", "dukhi", "shant", "piche", "peeche",
        "hatao", "hata", "badlo", "badal", "safed", "kala", "sundar", "video", "photo",
        "gana", "gaana", "sangeet", "kaisa", "kaise", "kya", "bahut", "thoda"
    )

    private val ASPECT_PATTERNS: List<Pair<Regex, AspectRatioOption>> = listOf(
        Regex("(?i)\\b(9\\s*[:x/]\\s*16|vertical|reel|reels|short|shorts|tiktok|story|stories|portrait\\s+ratio|tall)\\b") to AspectRatioOption.PORTRAIT_9_16,
        Regex("(?i)\\b(16\\s*[:x/]\\s*9|widescreen|wide\\s+screen|horizontal|landscape|youtube\\s+ratio|cinema\\s+wide|banner)\\b") to AspectRatioOption.LANDSCAPE_16_9,
        Regex("(?i)\\b(4\\s*[:x/]\\s*3|classic\\s+ratio|standard\\s+tv)\\b") to AspectRatioOption.CLASSIC_4_3,
        Regex("(?i)\\b(1\\s*[:x/]\\s*1|square|profile\\s+pic|avatar|dp|insta\\s+post)\\b") to AspectRatioOption.SQUARE_1_1
    )

    private val RESOLUTION_4K_REGEX = Regex("(?i)\\b(4k|uhd|ultra\\s*hd|3840\\s*x\\s*2160|2160p|8k)\\b")
    private val RESOLUTION_2K_REGEX = Regex("(?i)\\b(2k|qhd|1440p|2560\\s*x\\s*1440)\\b")
    private val RESOLUTION_1K_REGEX = Regex("(?i)\\b(1k|1080p|720p|full\\s*hd|fhd|hd)\\b")

    private val DURATION_MIN_REGEX = Regex("(?i)\\b(\\d{1,2})\\s*(?:min|mins|minute|minutes|मिनट)\\b")
    private val DURATION_SEC_REGEX = Regex("(?i)\\b(\\d{1,3})\\s*(?:s|sec|secs|second|seconds|सेकंड)\\b")

    private val NO_AUDIO_REGEX = Regex("(?i)\\b(no\\s+audio|no\\s+sound|silent|muted|mute|without\\s+audio|without\\s+sound|bina\\s+awaz|bina\\s+aawaz|bina\\s+sound)\\b")
    private val NO_VOICE_REGEX = Regex("(?i)\\b(no\\s+voice|no\\s+voiceover|no\\s+dialogue|no\\s+narration|without\\s+voice|bina\\s+voice|only\\s+music)\\b")
    private val NO_BGM_REGEX = Regex("(?i)\\b(no\\s+music|no\\s+bgm|no\\s+background\\s+music|without\\s+music|bina\\s+music|bina\\s+gaane|bina\\s+gane)\\b")
    private val NO_CAPTIONS_REGEX = Regex("(?i)\\b(no\\s+caption|no\\s+captions|no\\s+subtitle|no\\s+subtitles|without\\s+captions|without\\s+text|bina\\s+text|bina\\s+caption)\\b")

    private val NEGATIVE_CLAUSE_REGEX = Regex(
        "(?i)(?:,\\s*|\\s+)(?:no|without|avoid|exclude|bina)\\s+([a-zA-Z0-9\\u0900-\\u097F][a-zA-Z0-9\\u0900-\\u097F\\s-]{1,34})(?=,|\\.|;|$)"
    )

    private val CLEANUP_META_TOKENS = listOf(
        Regex("(?i)\\b(?:9\\s*[:x/]\\s*16|16\\s*[:x/]\\s*9|4\\s*[:x/]\\s*3|1\\s*[:x/]\\s*1)\\b"),
        Regex("(?i)\\b(?:4k|2k|1k|8k|uhd|qhd|fhd|full\\s*hd|ultra\\s*hd|2160p|1440p|1080p|720p)\\b"),
        Regex("(?i)\\b\\d{1,2}\\s*(?:min|mins|minute|minutes|मिनट)\\b"),
        Regex("(?i)\\b\\d{1,3}\\s*(?:s|sec|secs|second|seconds|सेकंड)\\b"),
        Regex("(?i)\\b(?:aspect\\s+ratio|ratio|frame|resolution|duration|length)\\s*[:=]?\\s*"),
        NO_AUDIO_REGEX,
        NO_VOICE_REGEX,
        NO_BGM_REGEX,
        NO_CAPTIONS_REGEX
    )

    fun detectLanguage(text: String, fallback: AppLanguage = AppLanguage.ENGLISH): AppLanguage {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return fallback
        if (DEVANAGARI_REGEX.containsMatchIn(trimmed)) return AppLanguage.HINDI
        if (Regex("(?i)\\b(hindi|hinglish)\\b").containsMatchIn(trimmed)) return AppLanguage.HINDI
        val tokens = trimmed.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        val hindiHits = tokens.count { it in HINGLISH_MARKERS }
        return if (hindiHits >= 2 || (tokens.size <= 4 && hindiHits >= 1)) {
            AppLanguage.HINDI
        } else {
            AppLanguage.ENGLISH
        }
    }

    fun detectAspectRatio(prompt: String, defaultRatio: AspectRatioOption): AspectRatioOption {
        for ((pattern, ratio) in ASPECT_PATTERNS) {
            if (pattern.containsMatchIn(prompt)) return ratio
        }
        return defaultRatio
    }

    fun detectImageResolution(prompt: String): ImageResolutionOption = when {
        RESOLUTION_4K_REGEX.containsMatchIn(prompt) -> ImageResolutionOption.SIZE_4K
        RESOLUTION_2K_REGEX.containsMatchIn(prompt) -> ImageResolutionOption.SIZE_2K
        RESOLUTION_1K_REGEX.containsMatchIn(prompt) -> ImageResolutionOption.SIZE_1K
        else -> ImageResolutionOption.SIZE_1K
    }

    fun detectVideoQuality(prompt: String): VideoQualityOption = when {
        RESOLUTION_4K_REGEX.containsMatchIn(prompt) -> VideoQualityOption.RES_4K
        RESOLUTION_2K_REGEX.containsMatchIn(prompt) -> VideoQualityOption.RES_2K
        else -> VideoQualityOption.RES_1K
    }

    fun detectVideoDurationTarget(prompt: String): VideoDurationTarget {
        val minMatch = DURATION_MIN_REGEX.find(prompt)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val secMatch = DURATION_SEC_REGEX.find(prompt)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val totalSeconds = when {
            minMatch != null -> (minMatch * 60) + (secMatch ?: 0)
            secMatch != null -> secMatch
            else -> return VideoDurationTarget.FAST_9S
        }
        return when {
            totalSeconds <= 7 -> VideoDurationTarget.TURBO_6S
            totalSeconds <= 12 -> VideoDurationTarget.FAST_9S
            totalSeconds <= 23 -> VideoDurationTarget.QUICK_16S
            totalSeconds <= 38 -> VideoDurationTarget.STANDARD_32S
            totalSeconds <= 52 -> VideoDurationTarget.EXTENDED_45S
            else -> VideoDurationTarget.CINEMA_60S
        }
    }

    fun detectStylePreset(prompt: String, defaultStyle: String = "Cinematic"): String {
        val lower = prompt.lowercase(Locale.ROOT)
        return when {
            Regex("\\b(anime|manga|ghibli|chibi)\\b").containsMatchIn(lower) -> "Anime"
            Regex("\\b(3d|pixar|disney|blender|cgi|unreal)\\b").containsMatchIn(lower) -> "3D Render"
            Regex("\\b(cartoon|comic|illustration|vector|flat art)\\b").containsMatchIn(lower) -> "Digital Art"
            Regex("\\b(cyberpunk|neon|synthwave|futuristic|sci[- ]?fi)\\b").containsMatchIn(lower) -> "Cyberpunk"
            Regex("\\b(watercolor|watercolour|painting|oil paint|canvas|gouache)\\b").containsMatchIn(lower) -> "Oil Painting"
            Regex("\\b(sketch|pencil|charcoal|line art|drawing)\\b").containsMatchIn(lower) -> "Pencil Sketch"
            Regex("\\b(vintage|retro|film grain|sepia|90s|80s)\\b").containsMatchIn(lower) -> "Vintage Film"
            Regex("\\b(photorealistic|realistic|dslr|real photo|portrait|photography|natural)\\b").containsMatchIn(lower) -> "Photorealistic"
            Regex("\\b(cinematic|movie|film|epic|trailer|dramatic)\\b").containsMatchIn(lower) -> "Cinematic"
            else -> defaultStyle
        }
    }

    fun extractNegativePrompt(prompt: String): String {
        val ignoredAudioMeta = setOf(
            "audio", "sound", "voice", "voiceover", "dialogue", "narration",
            "music", "bgm", "background music", "caption", "captions", "subtitle", "subtitles"
        )
        val extracted = NEGATIVE_CLAUSE_REGEX.findAll(prompt)
            .map { it.groupValues[1].trim() }
            .filter { item ->
                val lower = item.lowercase(Locale.ROOT)
                lower.isNotBlank() && ignoredAudioMeta.none { meta -> lower == meta }
            }
            .distinct()
            .toList()
        return extracted.joinToString(", ")
    }

    fun cleanVisualCorePrompt(rawPrompt: String): String {
        var cleaned = rawPrompt.trim()
        for (regex in CLEANUP_META_TOKENS) {
            cleaned = cleaned.replace(regex, " ")
        }
        cleaned = cleaned
            .replace(Regex("\\s{2,}"), " ")
            .replace(Regex("\\s+([,.!?;:])"), "$1")
            .replace(Regex(",\\s*,"), ",")
            .trim()
            .trim(',', '-', ' ')
        return cleaned.ifBlank { rawPrompt.trim() }
    }

    fun parseImagePrompt(rawPrompt: String): ImagePromptDirectives {
        val trimmed = rawPrompt.trim()
        return ImagePromptDirectives(
            cleanedPrompt = cleanVisualCorePrompt(trimmed),
            aspectRatio = detectAspectRatio(trimmed, AspectRatioOption.SQUARE_1_1),
            resolution = detectImageResolution(trimmed),
            stylePreset = detectStylePreset(trimmed, defaultStyle = "Photorealistic"),
            negativePrompt = extractNegativePrompt(trimmed)
        )
    }

    fun parseVideoPrompt(
        rawPrompt: String,
        fallbackLanguage: AppLanguage = AppLanguage.ENGLISH
    ): VideoPromptDirectives {
        val trimmed = rawPrompt.trim()
        val silent = NO_AUDIO_REGEX.containsMatchIn(trimmed)
        return VideoPromptDirectives(
            cleanedConcept = cleanVisualCorePrompt(trimmed),
            aspectRatio = detectAspectRatio(trimmed, AspectRatioOption.LANDSCAPE_16_9),
            videoQuality = detectVideoQuality(trimmed),
            durationTarget = detectVideoDurationTarget(trimmed),
            stylePreset = detectStylePreset(trimmed, defaultStyle = "Cinematic"),
            includeCaptions = !NO_CAPTIONS_REGEX.containsMatchIn(trimmed),
            includeVoiceover = !silent && !NO_VOICE_REGEX.containsMatchIn(trimmed),
            includeBgm = !silent && !NO_BGM_REGEX.containsMatchIn(trimmed),
            preferredLanguage = detectLanguage(trimmed, fallbackLanguage),
            negativePrompt = extractNegativePrompt(trimmed)
        )
    }

    fun parseVoicePrompt(
        rawPrompt: String,
        fallbackLanguage: AppLanguage = AppLanguage.ENGLISH
    ): VoicePromptDirectives {
        val trimmed = rawPrompt.trim()
        // If user prefixes tone instructions like "deep slow voice: Hello friends", strip only the prefix for speech.
        var spoken = trimmed
        var directiveSource = trimmed
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx in 3..42) {
            val prefix = trimmed.substring(0, colonIdx).trim()
            val body = trimmed.substring(colonIdx + 1).trim()
            if (body.isNotEmpty() && Regex("(?i)\\b(voice|tone|male|female|kid|robot|slow|fast|deep|soft|calm|story|sad|happy|excited|hindi|english|awaz|awaaz)\\b").containsMatchIn(prefix)) {
                directiveSource = prefix
                spoken = body
            }
        }

        val lower = directiveSource.lowercase(Locale.ROOT)
        val language = detectLanguage(spoken, detectLanguage(directiveSource, fallbackLanguage))

        var pitch = 0.94f
        var speed = 0.97f
        var preferMale = true
        var toneEn = "Natural"
        var toneHi = "नेचुरल"

        when {
            Regex("\\b(robot|robotic|ai bot|रोबोट)\\b").containsMatchIn(lower) -> {
                pitch = 1.24f; speed = 1.04f; preferMale = false
                toneEn = "Robot"; toneHi = "रोबोट"
            }
            Regex("\\b(kid|child|cartoon|cute|baby|बच्चा|बच्ची|क्यूट)\\b").containsMatchIn(lower) -> {
                pitch = 1.32f; speed = 1.03f; preferMale = false
                toneEn = "Cheerful"; toneHi = "खुशमिज़ाज"
            }
            Regex("\\b(female|woman|girl|lady|महिला|लड़की|फीमेल)\\b").containsMatchIn(lower) -> {
                pitch = 1.12f; speed = 0.98f; preferMale = false
                toneEn = "Warm Female"; toneHi = "सॉफ्ट फीमेल"
            }
            Regex("\\b(deep|cinema|trailer|epic|dramatic|heavy|गहरी|दमदार|सिनेमा)\\b").containsMatchIn(lower) -> {
                pitch = 0.80f; speed = 0.90f; preferMale = true
                toneEn = "Deep Cinema"; toneHi = "दमदार सिनेमा"
            }
            Regex("\\b(story|storyteller|bedtime|narration|narrator|कहानी|कहानीकार)\\b").containsMatchIn(lower) -> {
                pitch = 0.96f; speed = 0.92f; preferMale = true
                toneEn = "Storyteller"; toneHi = "कहानीकार"
            }
            Regex("\\b(calm|soft|teacher|gentle|sad|emotional|शांत|धीमी|इमोशनल)\\b").containsMatchIn(lower) -> {
                pitch = 0.92f; speed = 0.86f; preferMale = true
                toneEn = "Calm & Soft"; toneHi = "शांत आवाज़"
            }
            Regex("\\b(excited|happy|energetic|promo|loud|fast|जोश|तेज़|एनर्जी)\\b").containsMatchIn(lower) -> {
                pitch = 1.04f; speed = 1.14f; preferMale = true
                toneEn = "Energetic"; toneHi = "एनर्जेटिक"
            }
        }

        // Fine speed overrides when combined with another tone
        if (Regex("\\b(slow|slowly|dheere|dheema|धीरे)\\b").containsMatchIn(lower)) {
            speed = speed.coerceAtMost(0.84f)
        } else if (Regex("\\b(fast|quickly|tez|तेज़)\\b").containsMatchIn(lower)) {
            speed = speed.coerceAtLeast(1.16f)
        }

        return VoicePromptDirectives(
            spokenText = spoken,
            language = language,
            toneLabelEn = toneEn,
            toneLabelHi = toneHi,
            pitch = pitch.coerceIn(0.65f, 1.50f),
            speed = speed.coerceIn(0.65f, 1.45f),
            preferMale = preferMale
        )
    }
}
