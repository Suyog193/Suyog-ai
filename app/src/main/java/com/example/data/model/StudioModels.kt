package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

enum class StudioTab(val route: String, val label: String) {
    HOME("home", "Home"),
    EXPLORE("explore", "Explore"),
    CREATE("create", "Create"),
    LIBRARY("library", "Library"),
    PROFILE("profile", "Profile");

    companion object {
        /** Maps both current 5-tab routes and legacy 4-tab routes cleanly so upgrades never break. */
        fun fromSavedRoute(raw: String?): StudioTab = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "home" -> HOME
            "explore" -> EXPLORE
            "create", "chat", "image", "video" -> CREATE
            "library", "vault" -> LIBRARY
            "profile" -> PROFILE
            else -> HOME
        }
    }
}

enum class CreateToolMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    IMAGE("image", "Image", "फ़ोटो"),
    VIDEO("video", "Video", "वीडियो"),
    CHAT("chat", "Chat", "चैट"),
    VOICE("voice", "Voice", "वॉइस"),
    PHOTO_EDITOR("photo_editor", "Photo Editor", "फ़ोटो एडिट");

    companion object {
        fun fromWire(raw: String?): CreateToolMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: IMAGE
    }
}

enum class AppLanguage(val wireValue: String, val nativeLabel: String, val shortCode: String) {
    ENGLISH("en", "English", "EN"),
    HINDI("hi", "हिन्दी", "हि");

    companion object {
        fun fromWire(raw: String?): AppLanguage =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: ENGLISH
    }
}

enum class AppSmoothnessMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ULTRA_SMOOTH("ULTRA_SMOOTH", "Ultra Smooth (244Hz)", "अल्ट्रा स्मूथ (244Hz)"),
    BALANCED("BALANCED", "Balanced (90Hz)", "बैलेंस्ड (90Hz)"),
    REDUCED_MOTION("REDUCED_MOTION", "Reduced Motion", "कम एनिमेशन");

    companion object {
        fun fromWire(raw: String?): AppSmoothnessMode =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: ULTRA_SMOOTH
    }
}

enum class AppTheme(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    LIGHT("LIGHT", "Light", "लाइट"),
    DARK("DARK", "Dark", "डार्क"),
    SYSTEM("SYSTEM", "System", "सिस्टम");

    companion object {
        fun fromWire(raw: String?): AppTheme =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: LIGHT
    }
}

enum class AppThemePreset(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val swatchHex: Long
) {
    BRIGHT_SKY_FAMILY("BRIGHT_SKY_FAMILY", "Bright Blue & Purple", "ब्राइट ब्लू और पर्पल", 0xFF2563EB),
    FRESH_MINT_FAMILY("FRESH_MINT_FAMILY", "Fresh Mint Family", "फ्रेश मिंट फैमिली", 0xFF16A34A),
    EMERALD_AMOLED("EMERALD_AMOLED", "Emerald Dark", "एमराल्ड डार्क", 0xFF35E06C),
    CLASSIC_CYAN("CLASSIC_CYAN", "Electric Cyan Dark", "इलेक्ट्रिक सियान", 0xFF28D7F4),
    ROYAL_GOLD_AMOLED("ROYAL_GOLD_AMOLED", "Royal Gold Dark", "रॉयल गोल्ड", 0xFFF5B942),
    CRIMSON_AMOLED("CRIMSON_AMOLED", "Crimson Dark", "क्रिमसन नियॉन", 0xFFFF4D6D);

    companion object {
        fun fromWire(raw: String?): AppThemePreset =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: BRIGHT_SKY_FAMILY
    }
}

data class AppliedReleaseBundle(
    val versionName: String = "",
    val versionCode: Int = 0,
    val themePreset: AppThemePreset = AppThemePreset.BRIGHT_SKY_FAMILY,
    val smoothnessMode: AppSmoothnessMode = AppSmoothnessMode.ULTRA_SMOOTH,
    val enableUnlimitedAi: Boolean = true,
    val enableUltra4kMedia: Boolean = true,
    val enablePromptEnhancer: Boolean = true,
    val enableMultiAiChat: Boolean = true,
    val enableHaptics: Boolean = true
)

enum class ChatWorkspaceMode(val wireValue: String, val label: String) {
    CHAT("CHAT", "Studio Chat"),
    PROMPT_LAB("PROMPT_LAB", "Prompt Enhancer");

    companion object {
        fun fromWire(raw: String?): ChatWorkspaceMode =
            entries.firstOrNull { it.wireValue == raw } ?: CHAT
    }
}

enum class ChatAiEngine(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val subtitleEn: String,
    val subtitleHi: String
) {
    AUTO(
        wireValue = "AUTO",
        labelEn = "Auto Ultimate",
        labelHi = "ऑटो अल्टीमेट",
        subtitleEn = "Smart flagship router: Google, Google AI, ChatGPT, Claude, Blackbox & Emergent",
        subtitleHi = "Google, Google AI, ChatGPT, Claude, Blackbox व Emergent स्मार्ट राउटर"
    ),
    GOOGLE_SEARCH(
        wireValue = "GOOGLE_SEARCH",
        labelEn = "Google Search",
        labelHi = "Google सर्च",
        subtitleEn = "Real-time Google Search + live web synthesis",
        subtitleHi = "रियल-टाइम Google सर्च + लाइव वेब जवाब"
    ),
    GEMINI(
        wireValue = "GEMINI",
        labelEn = "Google AI Ultra",
        labelHi = "Google AI अल्ट्रा",
        subtitleEn = "Google Gemini 4 flagship multimodal AI",
        subtitleHi = "Google Gemini 4 फ्लैगशिप मल्टीमोडल AI"
    ),
    CHATGPT(
        wireValue = "CHATGPT",
        labelEn = "ChatGPT Ultra",
        labelHi = "ChatGPT अल्ट्रा",
        subtitleEn = "OpenAI GPT-5 / GPT-4.1 flagship engine",
        subtitleHi = "OpenAI GPT-5 / GPT-4.1 फ्लैगशिप इंजन"
    ),
    CLAUDE(
        wireValue = "CLAUDE",
        labelEn = "Claude Opus",
        labelHi = "Claude ओपस",
        subtitleEn = "Anthropic Claude Opus 4 / Sonnet 4 flagship AI",
        subtitleHi = "Anthropic Claude Opus 4 / Sonnet 4 फ्लैगशिप AI"
    ),
    BLACKBOX(
        wireValue = "BLACKBOX",
        labelEn = "Blackbox Pro",
        labelHi = "Blackbox प्रो",
        subtitleEn = "Blackbox AI Pro coding, debugging & deep research",
        subtitleHi = "Blackbox AI प्रो कोडिंग, टेक व तेज़ जवाब"
    ),
    EMERGENT(
        wireValue = "EMERGENT",
        labelEn = "Emergent AI",
        labelHi = "Emergent AI",
        subtitleEn = "Emergent flagship agentic chat & developer AI",
        subtitleHi = "Emergent फ्लैगशिप एजेंटिक और डेवलपर AI"
    ),
    THIRD_PARTY(
        wireValue = "THIRD_PARTY",
        labelEn = "3P Open AI",
        labelHi = "थर्ड-पार्टी AI",
        subtitleEn = "Unlimited open third-party AI gateway",
        subtitleHi = "अनलिमिटेड थर्ड-पार्टी ओपन AI"
    );

    companion object {
        fun fromWire(raw: String?): ChatAiEngine =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class ThirdPartyImageEngine(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val modelTag: String
) {
    ADOBE_FIREFLY_ULTRA(
        wireValue = "ADOBE_FIREFLY_ULTRA",
        labelEn = "Adobe Firefly Ultra",
        labelHi = "Adobe Firefly अल्ट्रा",
        modelTag = "adobe-firefly-v3-ultra"
    ),
    AUTO_UNLIMITED(
        wireValue = "AUTO_UNLIMITED",
        labelEn = "Auto Ultra (Firefly + FLUX)",
        labelHi = "ऑटो अल्ट्रा (Firefly + FLUX)",
        modelTag = "auto-firefly-flux-ultra"
    ),
    POLLINATIONS_FLUX(
        wireValue = "POLLINATIONS_FLUX",
        labelEn = "FLUX Pro",
        labelHi = "FLUX प्रो",
        modelTag = "pollinations-flux"
    ),
    POLLINATIONS_TURBO(
        wireValue = "POLLINATIONS_TURBO",
        labelEn = "Turbo Fast",
        labelHi = "टर्बो फ़ास्ट",
        modelTag = "pollinations-turbo"
    ),
    AI_HORDE_SDXL(
        wireValue = "AI_HORDE_SDXL",
        labelEn = "AI Horde SDXL",
        labelHi = "AI हॉर्डी SDXL",
        modelTag = "aihorde-sdxl"
    );

    companion object {
        fun fromWire(raw: String?): ThirdPartyImageEngine =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: AUTO_UNLIMITED
    }
}

enum class VideoGenerationEngine(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val subtitleEn: String,
    val subtitleHi: String
) {
    GOOGLE_FLOW(
        wireValue = "GOOGLE_FLOW",
        labelEn = "Google Flow (Veo 3.1)",
        labelHi = "गूगल फ्लो (Veo 3.1)",
        subtitleEn = "Smooth 1080p AI video with native dialogue, SFX & clear stereo audio via Google Flow / Veo 3.1 (requires FAL_API_KEY in Secrets; auto-falls back to YouTube Studio if missing).",
        subtitleHi = "गूगल फ्लो / Veo 3.1 से स्मूथ 1080p वीडियो + साफ़ डायलॉग और म्यूज़िक (Secrets में FAL_API_KEY ज़रूरी; न होने पर यूट्यूब स्टूडियो से ऑटो रेंडर)।"
    ),
    YOUTUBE_ENGINE(
        wireValue = "YOUTUBE_ENGINE",
        labelEn = "YouTube Studio Engine",
        labelHi = "यूट्यूब स्टूडियो इंजन",
        subtitleEn = "Note: YouTube has no public AI video-gen API. Renders ultra-smooth 30 FPS Shorts (9:16) / HD (16:9) MP4 on-device with crisp multi-voice dialogue & auto-ducked stereo BGM, plus 1-tap YouTube upload.",
        subtitleHi = "नोट: YouTube कोई पब्लिक AI वीडियो API नहीं देता। यह इंजन डिवाइस पर 30 FPS स्मूथ Shorts/HD MP4 + साफ़ डायलॉग व BGM बनाकर सीधे YouTube अपलोड खोलता है।"
    );

    companion object {
        fun fromWire(raw: String?): VideoGenerationEngine = when (raw?.trim()?.uppercase()) {
            "YOUTUBE", "YOUTUBE_ENGINE", "UNLIMITED_STUDIO" -> YOUTUBE_ENGINE
            "GOOGLE_FLOW", "FLOW", "VEO_3_ULTRA", "VEO3", "AUTO_ULTIMATE" -> GOOGLE_FLOW
            else -> GOOGLE_FLOW
        }
    }
}

enum class BgmMood(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val musicDescription: String
) {
    EPIC_CINEMATIC(
        wireValue = "EPIC_CINEMATIC",
        labelEn = "Epic Cinematic",
        labelHi = "एपिक सिनेमैटिक",
        musicDescription = "sweeping orchestral strings, deep cinematic horns, and rising heroic drums"
    ),
    ROMANTIC_ACOUSTIC(
        wireValue = "ROMANTIC_ACOUSTIC",
        labelEn = "Romantic Acoustic",
        labelHi = "रोमांटिक अकूस्टिक",
        musicDescription = "warm emotional piano chords, gentle acoustic guitar plucks, and soft strings"
    ),
    SUSPENSE_THRILLER(
        wireValue = "SUSPENSE_THRILLER",
        labelEn = "Suspense Thriller",
        labelHi = "सस्पेंस थ्रिलर",
        musicDescription = "tense low sub-bass pulse, eerie minor-key strings, and heartbeat percussion"
    ),
    UPBEAT_ACTION(
        wireValue = "UPBEAT_ACTION",
        labelEn = "Upbeat Action",
        labelHi = "एक्शन बीट्स",
        musicDescription = "high-energy driving synth bass, punchy percussion rhythm, and adrenaline risers"
    ),
    COMEDY_PLAYFUL(
        wireValue = "COMEDY_PLAYFUL",
        labelEn = "Playful Comedy",
        labelHi = "फनी कॉमेडी",
        musicDescription = "bouncy pizzicato plucks, lighthearted marimba melody, and cheerful groove"
    ),
    CYBERPUNK_SYNTH(
        wireValue = "CYBERPUNK_SYNTH",
        labelEn = "Cyberpunk Synth",
        labelHi = "साइबरपंक सिंथ",
        musicDescription = "futuristic neon synthwave arpeggios, shimmering pads, and crisp electronic pulse"
    ),
    DEVOTIONAL_PEACEFUL(
        wireValue = "DEVOTIONAL_PEACEFUL",
        labelEn = "Devotional & Spiritual",
        labelHi = "भक्ति व शांतिपूर्ण",
        musicDescription = "serene meditative tanpura drone, warm bansuri-inspired harmonic notes, and temple chimes"
    ),
    CALM_NATURE(
        wireValue = "CALM_NATURE",
        labelEn = "Calm Nature",
        labelHi = "शांत नेचर",
        musicDescription = "peaceful ambient acoustic chords, airy breeze harmonics, and gentle warm melody"
    );

    companion object {
        fun fromWire(raw: String?): BgmMood =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) }
                ?: inferFromText(raw.orEmpty())

        fun inferFromText(text: String): BgmMood {
            val lower = text.lowercase()
            return when {
                listOf("love", "romantic", "couple", "wedding", "pyar", "mohabbat", "heart", "date", "shaadi").any { it in lower } ->
                    ROMANTIC_ACOUSTIC
                listOf("horror", "ghost", "scary", "thriller", "mystery", "dark", "suspense", "bhoot", "darr", "detective", "crime").any { it in lower } ->
                    SUSPENSE_THRILLER
                listOf("cyberpunk", "neon", "sci-fi", "scifi", "robot", "futuristic", "space", "ai ", "tech", "matrix").any { it in lower } ->
                    CYBERPUNK_SYNTH
                listOf("funny", "comedy", "joke", "laugh", "cartoon", "prank", "masti", "hasna", "cute", "dog", "cat", "kid").any { it in lower } ->
                    COMEDY_PLAYFUL
                listOf("temple", "bhakti", "god", "shiva", "krishna", "ram", "mandir", "prayer", "spiritual", "yoga", "meditat", "devotional", "aarti").any { it in lower } ->
                    DEVOTIONAL_PEACEFUL
                listOf("fight", "chase", "battle", "race", "car", "action", "sports", "cricket", "football", "gym", "workout", "run").any { it in lower } ->
                    UPBEAT_ACTION
                listOf("nature", "forest", "mountain", "river", "ocean", "rain", "sunrise", "sunset", "garden", "village", "calm", "peace", "travel").any { it in lower } ->
                    CALM_NATURE
                else -> EPIC_CINEMATIC
            }
        }
    }
}

enum class VoiceTone(
    val wireValue: String,
    val pitch: Float,
    val speechRate: Float
) {
    DEEP_MALE("DEEP_MALE", 0.84f, 0.95f),
    WARM_FEMALE("WARM_FEMALE", 1.18f, 0.99f),
    YOUTHFUL("YOUTHFUL", 1.10f, 1.05f),
    DRAMATIC("DRAMATIC", 0.90f, 0.90f),
    NARRATOR("NARRATOR", 0.96f, 0.95f);

    companion object {
        fun fromWire(raw: String?): VoiceTone =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NARRATOR
    }
}

data class SceneDialogueLine(
    val speaker: String,
    val spokenTo: String = "",
    val line: String,
    val voiceTone: VoiceTone = VoiceTone.NARRATOR
) {
    fun formattedSubtitle(): String {
        val cleanLine = line.trim()
        val cleanSpeaker = speaker.trim()
        val cleanTarget = spokenTo.trim()
        return when {
            cleanSpeaker.isNotBlank() && cleanTarget.isNotBlank() && !cleanTarget.equals(cleanSpeaker, ignoreCase = true) ->
                "$cleanSpeaker → $cleanTarget: \"$cleanLine\""
            cleanSpeaker.isNotBlank() ->
                "$cleanSpeaker: \"$cleanLine\""
            else -> cleanLine
        }
    }
}

enum class PromptTarget(val wireValue: String, val labelEn: String, val labelHi: String) {
    PHOTO("PHOTO", "Photo Prompt", "फ़ोटो प्रॉम्प्ट"),
    VIDEO("VIDEO", "Video Prompt", "वीडियो प्रॉम्प्ट");

    companion object {
        fun fromWire(raw: String?): PromptTarget =
            entries.firstOrNull { it.wireValue == raw } ?: PHOTO
    }
}

enum class AspectRatioOption(
    val wireValue: String,
    val label: String,
    val videoWidth: Int,
    val videoHeight: Int
) {
    LANDSCAPE_16_9("16:9", "16:9 Cinema", 960, 544),
    PORTRAIT_9_16("9:16", "9:16 Vertical", 544, 960),
    SQUARE_1_1("1:1", "1:1 Square", 720, 720),
    CLASSIC_4_3("4:3", "4:3 Studio", 768, 576);

    companion object {
        fun fromWire(raw: String?): AspectRatioOption =
            entries.firstOrNull { it.wireValue == raw } ?: LANDSCAPE_16_9
    }
}

enum class ImageResolutionOption(
    val wireValue: String,
    val label: String,
    val detailHint: String
) {
    SIZE_1K("1K", "1K HD", "Ultra-Fast · ~3–5s · Crisp HD"),
    SIZE_2K("2K", "2K QHD", "Fast · ~4–6s · Ultra Sharp"),
    SIZE_4K("4K", "4K UHD", "Fast Master · ~5–8s · Maximum 4K Detail");

    companion object {
        fun fromWire(raw: String?): ImageResolutionOption =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: SIZE_1K
    }
}

enum class ImageSpeedMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val hintEn: String,
    val hintHi: String
) {
    FAST(
        wireValue = "FAST",
        labelEn = "Fast (~5s)",
        labelHi = "फ़ास्ट (~5s)",
        hintEn = "Lowest latency · Turbo engine · Instant display + async QC",
        hintHi = "सबसे तेज़ · टर्बो इंजन · तुरंत रिज़ल्ट + बैकग्राउंड QC"
    ),
    BALANCED(
        wireValue = "BALANCED",
        labelEn = "Balanced",
        labelHi = "बैलेंस्ड",
        hintEn = "Fast FLUX/Firefly speed + subject lock + async Vision QC",
        hintHi = "तेज़ FLUX/Firefly + सब्जेक्ट लॉक + स्मार्ट QC"
    ),
    HIGH_QUALITY(
        wireValue = "HIGH_QUALITY",
        labelEn = "High Quality",
        labelHi = "हाई क्वालिटी",
        hintEn = "Full Prompt Intelligence + synchronous Vision QC + auto-retry",
        hintHi = "फुल प्रॉम्प्ट इंटेलिजेंस + सिंक विज़न QC + ऑटो-रिट्राई"
    );

    companion object {
        fun fromWire(raw: String?): ImageSpeedMode =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

enum class CreationType(val wireValue: String, val label: String) {
    IMAGE("IMAGE", "Image"),
    VIDEO("VIDEO", "Video"),
    PROMPT("PROMPT", "Prompt");

    companion object {
        fun fromWire(raw: String?): CreationType =
            entries.firstOrNull { it.wireValue == raw } ?: IMAGE
    }
}

enum class CreationStatus(val wireValue: String) {
    DRAFT("DRAFT"),
    READY("READY");

    companion object {
        fun fromWire(raw: String?): CreationStatus =
            entries.firstOrNull { it.wireValue == raw } ?: READY
    }
}

enum class CameraMotion(val wireValue: String, val label: String) {
    ZOOM_IN("ZOOM_IN", "Slow Zoom In"),
    ZOOM_OUT("ZOOM_OUT", "Cinematic Pull Out"),
    PAN_LEFT("PAN_LEFT", "Pan Left"),
    PAN_RIGHT("PAN_RIGHT", "Pan Right");

    companion object {
        fun fromWire(raw: String?): CameraMotion =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: ZOOM_IN
    }
}

enum class CreativeFreedomLevel(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val aiGuidance: String
) {
    LOW(
        wireValue = "LOW",
        labelEn = "Low",
        labelHi = "कम",
        aiGuidance = "Closely adopt the lighting, palette, composition, and framing ideas from the relevant references while still generating a completely original new creation."
    ),
    MEDIUM(
        wireValue = "MEDIUM",
        labelEn = "Medium",
        labelHi = "संतुलित",
        aiGuidance = "Blend the strongest visual ideas across multiple relevant references with fresh, original composition and styling."
    ),
    HIGH(
        wireValue = "HIGH",
        labelEn = "High",
        labelHi = "अधिक",
        aiGuidance = "Use the relevant references only as subtle inspiration sparks; prioritize bold, imaginative, and highly original creative direction."
    );

    companion object {
        fun fromWire(raw: String?): CreativeFreedomLevel =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

enum class VideoQualityOption(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val bitrateBps: Int
) {
    RES_1K("1K", "1K HD", "1K HD", 5_500_000),
    RES_2K("2K", "2K QHD", "2K QHD", 10_500_000),
    RES_4K("4K", "4K UHD", "4K UHD", 18_000_000);

    /**
     * Returns encoder dimensions strictly divisible by 16 for universal MediaCodec compatibility.
     */
    fun dimensionsFor(aspectRatio: AspectRatioOption): Pair<Int, Int> = when (this) {
        RES_1K -> when (aspectRatio) {
            AspectRatioOption.LANDSCAPE_16_9 -> 1280 to 720
            AspectRatioOption.PORTRAIT_9_16 -> 720 to 1280
            AspectRatioOption.SQUARE_1_1 -> 1024 to 1024
            AspectRatioOption.CLASSIC_4_3 -> 1024 to 768
        }
        RES_2K -> when (aspectRatio) {
            AspectRatioOption.LANDSCAPE_16_9 -> 2560 to 1440
            AspectRatioOption.PORTRAIT_9_16 -> 1440 to 2560
            AspectRatioOption.SQUARE_1_1 -> 2048 to 2048
            AspectRatioOption.CLASSIC_4_3 -> 2048 to 1536
        }
        RES_4K -> when (aspectRatio) {
            AspectRatioOption.LANDSCAPE_16_9 -> 3840 to 2160
            AspectRatioOption.PORTRAIT_9_16 -> 2160 to 3840
            AspectRatioOption.SQUARE_1_1 -> 2160 to 2160
            AspectRatioOption.CLASSIC_4_3 -> 2880 to 2160
        }
    }

    companion object {
        fun fromWire(raw: String?): VideoQualityOption = when (raw?.trim()?.uppercase()) {
            "4K", "RES_4K", "UHD" -> RES_4K
            "2K", "RES_2K", "QHD", "HD_720P" -> RES_2K
            "1K", "RES_1K", "STANDARD" -> RES_1K
            else -> RES_1K
        }
    }
}

enum class VideoDurationTarget(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val sceneCount: Int,
    val secondsPerScene: Int
) {
    TURBO_6S("6S", "6s · Turbo", "6s · टर्बो", 2, 3),
    FAST_9S("9S", "9s · Fast", "9s · तेज़", 3, 3),
    QUICK_16S("16S", "16s · 4 shots", "16s · 4 सीन", 4, 4),
    STANDARD_32S("32S", "32s · 8 shots", "32s · 8 सीन", 8, 4),
    EXTENDED_45S("45S", "45s · 9 shots", "45s · 9 सीन", 9, 5),
    CINEMA_60S("60S", "60s · 12 shots", "60s · 12 सीन", 12, 5);

    val targetSeconds: Int
        get() = sceneCount * secondsPerScene

    companion object {
        fun fromWire(raw: String?): VideoDurationTarget =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: FAST_9S
    }
}

data class VisualReferenceItem(
    val id: String,
    val title: String,
    val thumbnailUrl: String,
    val sourcePageUrl: String,
    val licenseName: String,
    val author: String,
    val provider: String,
    val width: Int = 0,
    val height: Int = 0,
    val isSelectedByAi: Boolean = true,
    val relevanceNote: String = ""
)

data class SmartReferenceAnalysis(
    val searchKeywords: String,
    val relevantIndices: List<Int>,
    val composition: String,
    val lighting: String,
    val colorPalette: String,
    val cameraAngle: String,
    val environment: String,
    val characterDesign: String,
    val mood: String,
    val visualStyle: String,
    val transitionGuidance: String,
    val consistencyGuide: String,
    val synthesizedOriginalPrompt: String,
    val decisionSummary: String
)

data class ValidatedMediaInfo(
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val durationMs: Long = 0L,
    val hasAudioTrack: Boolean = false
) {
    val resolutionLabel: String
        get() = "${width}×${height}"

    val fileSizeLabel: String
        get() = when {
            fileSizeBytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", fileSizeBytes / 1_048_576.0)
            fileSizeBytes >= 1024L -> "${fileSizeBytes / 1024L} KB"
            else -> "$fileSizeBytes B"
        }
}

object StudioStylePresets {
    val imagePresets = listOf(
        "Realistic",
        "Cinematic",
        "Anime",
        "3D Cartoon",
        "Fantasy",
        "Artistic",
        "Cinematic Neon",
        "Photorealistic 35mm",
        "Studio Editorial",
        "Minimalist Product"
    )

    val videoPresets = listOf(
        "Cinematic",
        "Realistic",
        "Anime",
        "3D Cartoon",
        "Fantasy",
        "Artistic",
        "Cinematic Trailer",
        "Neon Cyberpunk",
        "Product Reveal",
        "Documentary Noir"
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Creator",
    val email: String? = null,
    val photoUrl: String? = null,
    val preferredAspectRatio: String = AspectRatioOption.LANDSCAPE_16_9.wireValue,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Studio Session",
    val mode: String = ChatWorkspaceMode.CHAT.wireValue,
    val modelUsed: String = "gemini-4-hydrogen",
    val messageCount: Long = 0L,
    val lastMessagePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val role: String = "user",
    val text: String = "",
    val hasImageAttachment: Boolean = false,
    val modelUsed: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudioCreation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = CreationType.IMAGE.wireValue,
    val title: String = "",
    val prompt: String = "",
    val enhancedPrompt: String? = null,
    val aspectRatio: String = AspectRatioOption.LANDSCAPE_16_9.wireValue,
    val stylePreset: String = "Realistic",
    val status: String = CreationStatus.READY.wireValue,
    val localFilePath: String? = null,
    val durationSeconds: Long = 0L,
    val sceneCount: Long = 0L,
    val sceneSummaries: List<String> = emptyList(),
    val modelUsed: String = "gemini-4-hydrogen",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class StoryboardScene(
    val sceneNumber: Int,
    val title: String,
    val visualPrompt: String,
    val caption: String,
    val cameraMotion: CameraMotion,
    val durationSeconds: Int,
    val localFramePath: String? = null,
    val sceneAction: String = "",
    val dialogueLines: List<SceneDialogueLine> = emptyList(),
    val bgmMood: BgmMood = BgmMood.EPIC_CINEMATIC,
    val bgmCue: String = ""
)

data class VideoStoryboard(
    val title: String,
    val styleSummary: String,
    val scenes: List<StoryboardScene>,
    val characterBible: String = "",
    val visualStyleGuide: String = "",
    val videoCategory: String = "",
    val storySummary: String = "",
    val musicTheme: String = ""
) {
    val totalDurationSeconds: Int
        get() = scenes.sumOf { it.durationSeconds }
}
