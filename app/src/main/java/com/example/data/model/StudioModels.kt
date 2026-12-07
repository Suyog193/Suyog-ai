package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StudioTab(val route: String, val label: String) {
    CHAT("chat", "Chat"),
    IMAGE("image", "Image"),
    VIDEO("video", "Video"),
    VAULT("vault", "Vault")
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
    ULTRA_SMOOTH("ULTRA_SMOOTH", "Ultra Smooth", "अल्ट्रा स्मूथ"),
    BALANCED("BALANCED", "Balanced", "बैलेंस्ड"),
    REDUCED_MOTION("REDUCED_MOTION", "Reduced Motion", "कम एनिमेशन");

    companion object {
        fun fromWire(raw: String?): AppSmoothnessMode =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: ULTRA_SMOOTH
    }
}

enum class AppThemePreset(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val swatchHex: Long
) {
    EMERALD_AMOLED("EMERALD_AMOLED", "Emerald AMOLED", "एमराल्ड AMOLED", 0xFF35E06C),
    CLASSIC_CYAN("CLASSIC_CYAN", "Electric Cyan", "इलेक्ट्रिक सियान", 0xFF28D7F4),
    ROYAL_GOLD_AMOLED("ROYAL_GOLD_AMOLED", "Royal Gold", "रॉयल गोल्ड", 0xFFF5B942),
    CRIMSON_AMOLED("CRIMSON_AMOLED", "Crimson Neon", "क्रिमसन नियॉन", 0xFFFF4D6D);

    companion object {
        fun fromWire(raw: String?): AppThemePreset =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: EMERALD_AMOLED
    }
}

data class AppliedReleaseBundle(
    val versionName: String = "",
    val versionCode: Int = 0,
    val themePreset: AppThemePreset = AppThemePreset.EMERALD_AMOLED,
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
        labelEn = "Auto All-AI",
        labelHi = "ऑटो ऑल-AI",
        subtitleEn = "Smart router across Gemini, ChatGPT, Claude, Blackbox & 3P AI",
        subtitleHi = "Gemini, ChatGPT, Claude, Blackbox व थर्ड-पार्टी AI स्मार्ट राउटर"
    ),
    GEMINI(
        wireValue = "GEMINI",
        labelEn = "Gemini",
        labelHi = "Gemini",
        subtitleEn = "Google Gemini fast multimodal AI",
        subtitleHi = "Google Gemini तेज़ मल्टीमोडल AI"
    ),
    CHATGPT(
        wireValue = "CHATGPT",
        labelEn = "ChatGPT",
        labelHi = "ChatGPT",
        subtitleEn = "OpenAI GPT / OpenAI-compatible AI engine",
        subtitleHi = "OpenAI GPT / चैटजीपीटी इंजन"
    ),
    CLAUDE(
        wireValue = "CLAUDE",
        labelEn = "Claude",
        labelHi = "Claude",
        subtitleEn = "Anthropic Claude reasoning & writing AI",
        subtitleHi = "Anthropic Claude स्मार्ट लेखन व लॉजिक AI"
    ),
    BLACKBOX(
        wireValue = "BLACKBOX",
        labelEn = "Blackbox",
        labelHi = "Blackbox",
        subtitleEn = "Blackbox AI coding, debugging & instant answers",
        subtitleHi = "Blackbox AI कोडिंग, टेक व तेज़ जवाब"
    ),
    THIRD_PARTY(
        wireValue = "THIRD_PARTY",
        labelEn = "3P Open AI",
        labelHi = "थर्ड-पार्टी AI",
        subtitleEn = "Free unlimited open third-party AI gateway",
        subtitleHi = "फ्री अनलिमिटेड थर्ड-पार्टी ओपन AI"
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
    AUTO_UNLIMITED(
        wireValue = "AUTO_UNLIMITED",
        labelEn = "Auto Unlimited 3P",
        labelHi = "ऑटो अनलिमिटेड 3P",
        modelTag = "3p-auto-flux-horde"
    ),
    POLLINATIONS_FLUX(
        wireValue = "POLLINATIONS_FLUX",
        labelEn = "FLUX Pro 3P",
        labelHi = "FLUX प्रो 3P",
        modelTag = "pollinations-flux"
    ),
    POLLINATIONS_TURBO(
        wireValue = "POLLINATIONS_TURBO",
        labelEn = "Turbo Fast 3P",
        labelHi = "टर्बो फ़ास्ट 3P",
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
            fileSizeBytes >= 1_048_576L -> String.format("%.1f MB", fileSizeBytes / 1_048_576.0)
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
    val localFramePath: String? = null
)

data class VideoStoryboard(
    val title: String,
    val styleSummary: String,
    val scenes: List<StoryboardScene>,
    val characterBible: String = "",
    val visualStyleGuide: String = ""
) {
    val totalDurationSeconds: Int
        get() = scenes.sumOf { it.durationSeconds }
}
