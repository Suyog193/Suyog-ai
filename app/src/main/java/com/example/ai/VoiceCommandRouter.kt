package com.example.ai

import com.example.data.model.AppLanguage
import com.example.data.model.AppTheme
import java.util.Locale

enum class SensitiveVoiceAction {
    SIGN_OUT,
    CLEAR_CHAT,
    PUBLISH_UPDATE
}

sealed interface VoiceCommandAction {
    data class GenerateImage(val prompt: String) : VoiceCommandAction
    data class GenerateVideo(val prompt: String) : VoiceCommandAction
    data class OpenPhotoEditor(val instruction: String?) : VoiceCommandAction
    data class GenerateVoice(val script: String?) : VoiceCommandAction
    data class ChangeTheme(val theme: AppTheme) : VoiceCommandAction
    data object OpenChatHistory : VoiceCommandAction
    data object OpenLibrary : VoiceCommandAction
    data object OpenProfile : VoiceCommandAction
    data object OpenSoftwareUpdates : VoiceCommandAction
    data object CloseAssistant : VoiceCommandAction
    data class ConfirmSensitiveAction(
        val actionType: SensitiveVoiceAction,
        val confirmationTitleEn: String,
        val confirmationTitleHi: String,
        val descriptionEn: String,
        val descriptionHi: String
    ) : VoiceCommandAction

    data class InstantReply(val replyEn: String, val replyHi: String) : VoiceCommandAction
    data class ConverseWithAi(val query: String) : VoiceCommandAction
}

data class RoutedVoiceCommand(
    val detectedLanguage: AppLanguage,
    val cleanedUtterance: String,
    val action: VoiceCommandAction,
    val spokenFeedbackEn: String,
    val spokenFeedbackHi: String
)

/**
 * Secure multilingual command router for **AI Studio Assistant**.
 *
 * Understands English, Hindi (Devanagari), and Hinglish commands, strips the wake phrase
 * ("AI Studio", "Suyog AI", "Hey AI Studio"), maps app actions safely, and gates destructive
 * or sensitive operations behind explicit confirmation.
 */
object VoiceCommandRouter {

    private val WAKE_PREFIX_REGEX = Regex(
        pattern = "^(?:hey\\s+|ok\\s+|okay\\s+|hello\\s+|hi\\s+)?(?:suyog\\s+)?ai\\s*studio(?:\\s+assistant)?[,:\\s-]*",
        option = RegexOption.IGNORE_CASE
    )

    private val HINGLISH_MARKERS = setOf(
        "karo", "banao", "dikhao", "band", "kholo", "lagao", "meri", "mera", "mere",
        "ek", "kya", "kaise", "hai", "hain", "chalu", "chalo", "sunao", "likho",
        "hatao", "badlo", "tasveer", "chitra", "hindi", "namaste", "mujhe"
    )

    fun detectLanguage(utterance: String): AppLanguage {
        val text = utterance.trim()
        if (text.isEmpty()) return AppLanguage.ENGLISH
        // Check Devanagari Unicode block (0900..097F)
        if (text.any { it in '\u0900'..'\u097F' }) {
            return AppLanguage.HINDI
        }
        val tokens = text.lowercase(Locale.ROOT)
            .split(Regex("[^a-z]+"))
            .filter { it.isNotBlank() }
        val hinglishHits = tokens.count { it in HINGLISH_MARKERS }
        return if (hinglishHits >= 1) AppLanguage.HINDI else AppLanguage.ENGLISH
    }

    fun route(rawUtterance: String): RoutedVoiceCommand {
        val detectedLang = detectLanguage(rawUtterance)
        val stripped = rawUtterance.trim()
            .replace(WAKE_PREFIX_REGEX, "")
            .trim()
            .ifBlank { rawUtterance.trim() }
        val lower = stripped.lowercase(Locale.ROOT)

        // 1. Close / dismiss voice assistant
        if (matchesAny(
                lower,
                "voice assistant band", "assistant band", "band karo", "band kar do",
                "close assistant", "close voice assistant", "stop assistant", "exit assistant",
                "वॉइस असिस्टेंट बंद", "असिस्टेंट बंद"
            )
        ) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.CloseAssistant,
                spokenFeedbackEn = "Closing Suyog AI Studio Assistant. Call me anytime!",
                spokenFeedbackHi = "Suyog AI Studio Assistant बंद किया जा रहा है। कभी भी बुलाएं!"
            )
        }

        // 1b. Instant 0ms auto-generated Suyog AI Studio replies for greetings, identity, help & thanks
        if (matchesAny(
                lower,
                "who are you", "what is your name", "your name", "introduce yourself",
                "tum kaun ho", "aap kaun ho", "tumhara naam", "aapka naam", "apna naam",
                "तुम कौन हो", "आप कौन हो", "आपका नाम", "तुम्हारा नाम"
            )
        ) {
            val en = "I'm Suyog AI Studio Assistant, your fast AI partner for chat, photos, videos, and voice!"
            val hi = "मैं Suyog AI Studio Assistant हूँ — चैट, फ़ोटो, वीडियो और वॉइस के लिए आपका सुपर-फास्ट AI साथी!"
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.InstantReply(replyEn = en, replyHi = hi),
                spokenFeedbackEn = en,
                spokenFeedbackHi = hi
            )
        }
        if (matchesAny(
                lower,
                "what can you do", "kya kar sakte ho", "kya kar sakta", "features batao", "क्या कर सकते हो"
            )
        ) {
            val en = "In Suyog AI Studio, I can answer questions instantly, generate photos and videos, edit backgrounds, create voice audio, or switch themes!"
            val hi = "Suyog AI Studio में मैं तुरंत जवाब दे सकता हूँ, फ़ोटो और वीडियो बना सकता हूँ, बैकग्राउंड एडिट कर सकता हूँ और डार्क या लाइट थीम बदल सकता हूँ!"
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.InstantReply(replyEn = en, replyHi = hi),
                spokenFeedbackEn = en,
                spokenFeedbackHi = hi
            )
        }
        if (Regex("^(hi+|hello+|hey+|namaste|namaskar|good\\s+(morning|afternoon|evening)|नमस्ते|नमस्कार|हेलो|हाय)[!.,\\s]*$", RegexOption.IGNORE_CASE).matches(lower)) {
            val en = "Hello! Welcome to Suyog AI Studio. How can I help you right now?"
            val hi = "नमस्ते! Suyog AI Studio में आपका स्वागत है। बताइए, आज मैं आपकी क्या मदद करूँ?"
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.InstantReply(replyEn = en, replyHi = hi),
                spokenFeedbackEn = en,
                spokenFeedbackHi = hi
            )
        }
        if (Regex("^(thanks|thank\\s+you|thx|shukriya|dhanyawad|धन्यवाद|शुक्रिया)[!.,\\s]*$", RegexOption.IGNORE_CASE).matches(lower)) {
            val en = "You're welcome! Suyog AI Studio is always ready to help."
            val hi = "आपका स्वागत है! Suyog AI Studio हमेशा आपकी मदद के लिए तैयार है।"
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.InstantReply(replyEn = en, replyHi = hi),
                spokenFeedbackEn = en,
                spokenFeedbackHi = hi
            )
        }

        // 2. Sensitive / destructive commands ALWAYS require confirmation
        if (matchesAny(lower, "sign out", "logout", "log out", "साइन आउट", "लॉगआउट")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.ConfirmSensitiveAction(
                    actionType = SensitiveVoiceAction.SIGN_OUT,
                    confirmationTitleEn = "Confirm Sign Out",
                    confirmationTitleHi = "साइन आउट की पुष्टि करें",
                    descriptionEn = "Are you sure you want to sign out of your AI Studio account?",
                    descriptionHi = "क्या आप वाकई अपने AI Studio खाते से साइन आउट करना चाहते हैं?"
                ),
                spokenFeedbackEn = "Please confirm if you want to sign out of your account.",
                spokenFeedbackHi = "कृपया पुष्टि करें कि क्या आप साइन आउट करना चाहते हैं।"
            )
        }
        if (matchesAny(lower, "delete chat", "clear chat", "delete history", "चैट डिलीट", "हिस्ट्री हटाओ")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.ConfirmSensitiveAction(
                    actionType = SensitiveVoiceAction.CLEAR_CHAT,
                    confirmationTitleEn = "Confirm New / Clear Chat",
                    confirmationTitleHi = "नई चैट की पुष्टि करें",
                    descriptionEn = "Start a fresh conversation and clear the current active chat view?",
                    descriptionHi = "क्या आप मौजूदा चैट को साफ करके नई चैट शुरू करना चाहते हैं?"
                ),
                spokenFeedbackEn = "Please confirm before starting a fresh chat.",
                spokenFeedbackHi = "नई चैट शुरू करने से पहले कृपया पुष्टि करें।"
            )
        }
        if (matchesAny(lower, "publish update", "push update", "अपडेट पब्लिश")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.ConfirmSensitiveAction(
                    actionType = SensitiveVoiceAction.PUBLISH_UPDATE,
                    confirmationTitleEn = "Confirm Open Release Console",
                    confirmationTitleHi = "रिलीज़ कंसोल खोलने की पुष्टि करें",
                    descriptionEn = "Publishing updates affects all users. Open the owner release console?",
                    descriptionHi = "अपडेट पब्लिश करने से सभी यूज़र्स पर असर पड़ता है। क्या ओनर कंसोल खोलें?"
                ),
                spokenFeedbackEn = "Please confirm before opening the update publishing console.",
                spokenFeedbackHi = "अपडेट पब्लिश कंसोल खोलने से पहले कृपया पुष्टि करें।"
            )
        }

        // 3. Theme switching (Dark / Light / System)
        if (matchesAny(lower, "dark theme", "dark mode", "डार्क थीम", "डार्क मोड")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.ChangeTheme(AppTheme.DARK),
                spokenFeedbackEn = "Suyog AI Studio Dark theme is now enabled.",
                spokenFeedbackHi = "Suyog AI Studio में डार्क थीम चालू कर दी गई है।"
            )
        }
        if (matchesAny(lower, "light theme", "light mode", "white theme", "लाइट थीम", "लाइट मोड")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.ChangeTheme(AppTheme.LIGHT),
                spokenFeedbackEn = "Suyog AI Studio Light theme is now enabled.",
                spokenFeedbackHi = "Suyog AI Studio में लाइट थीम चालू कर दी गई है।"
            )
        }
        if (matchesAny(lower, "system theme", "system default", "auto theme", "सिस्टम थीम")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.ChangeTheme(AppTheme.SYSTEM),
                spokenFeedbackEn = "Suyog AI Studio now follows your system theme.",
                spokenFeedbackHi = "Suyog AI Studio को सिस्टम थीम के अनुसार सेट कर दिया गया है।"
            )
        }

        // 4. Chat history / Library / Profile / Software Updates
        if (matchesAny(lower, "chat history", "mera chat", "meri chat", "चैट हिस्ट्री", "पिछली चैट")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.OpenChatHistory,
                spokenFeedbackEn = "Opening your Suyog AI Studio chat history now.",
                spokenFeedbackHi = "Suyog AI Studio में आपकी चैट हिस्ट्री खोली जा रही है।"
            )
        }
        if (matchesAny(lower, "my creations", "library", "downloads", "saved files", "गैलरी", "लाइब्रेरी")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.OpenLibrary,
                spokenFeedbackEn = "Opening your Suyog AI Studio Library and saved creations.",
                spokenFeedbackHi = "Suyog AI Studio की लाइब्रेरी और सेव की गई फाइलें खोली जा रही हैं।"
            )
        }
        if (matchesAny(lower, "check update", "software update", "app update", "अपडेट चेक", "सॉफ्टवेयर अपडेट")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.OpenSoftwareUpdates,
                spokenFeedbackEn = "Opening Suyog AI Studio Software Updates.",
                spokenFeedbackHi = "Suyog AI Studio का सॉफ़्टवेयर अपडेट खोला जा रहा है।"
            )
        }
        if (matchesAny(lower, "open settings", "open profile", "सेटिंग्स खोलो", "प्रोफ़ाइल खोलो")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.OpenProfile,
                spokenFeedbackEn = "Opening Suyog AI Studio Profile and Settings.",
                spokenFeedbackHi = "Suyog AI Studio की प्रोफ़ाइल और सेटिंग्स खोली जा रही हैं।"
            )
        }

        // 5. Video generation
        val hasVideoWord = matchesAny(lower, "video", "reel", "animation", "वीडियो", "रील")
        val hasCreateVerb = matchesAny(
            lower, "generate", "create", "make", "banao", "bana", "banaiye", "बनाओ", "बना", "जनरेट"
        )
        if (hasVideoWord && hasCreateVerb) {
            val cleanPrompt = extractMediaPrompt(stripped, isVideo = true)
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.GenerateVideo(cleanPrompt),
                spokenFeedbackEn = "Opening Suyog AI Studio Video Generator for your video.",
                spokenFeedbackHi = "Suyog AI Studio में आपका वीडियो बनाने के लिए वीडियो जनरेटर खोला जा रहा है।"
            )
        }

        // 6. Photo Editor (background removal / photo editing)
        if (matchesAny(
                lower,
                "remove background", "background hatao", "replace background",
                "edit photo", "photo edit", "फोटो एडिट", "बैकग्राउंड हटाओ"
            )
        ) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.OpenPhotoEditor(stripped),
                spokenFeedbackEn = "Opening Suyog AI Studio Photo Editor now.",
                spokenFeedbackHi = "Suyog AI Studio फ़ोटो एडिटर खोला जा रहा है।"
            )
        }

        // 7. Image generation
        val hasImageWord = matchesAny(
            lower, "photo", "image", "picture", "pic", "art", "drawing", "tasveer", "chitra", "फोटो", "तस्वीर", "इमेज"
        )
        if (hasImageWord && hasCreateVerb) {
            val cleanPrompt = extractMediaPrompt(stripped, isVideo = false)
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.GenerateImage(cleanPrompt),
                spokenFeedbackEn = "Opening Suyog AI Studio Image Generator with your prompt.",
                spokenFeedbackHi = "Suyog AI Studio में आपके प्रॉम्प्ट के साथ इमेज जनरेटर खोला जा रहा है।"
            )
        }

        // 8. Voice generator
        if (matchesAny(lower, "voice generator", "text to speech", "audio banao", "वॉइस जनरेटर", "आवाज़ बनाओ")) {
            return RoutedVoiceCommand(
                detectedLanguage = detectedLang,
                cleanedUtterance = stripped,
                action = VoiceCommandAction.GenerateVoice(null),
                spokenFeedbackEn = "Opening Suyog AI Studio Voice Generator.",
                spokenFeedbackHi = "Suyog AI Studio वॉइस जनरेटर खोला जा रहा है।"
            )
        }

        // 9. Default: natural multilingual AI conversation
        return RoutedVoiceCommand(
            detectedLanguage = detectedLang,
            cleanedUtterance = stripped,
            action = VoiceCommandAction.ConverseWithAi(stripped),
            spokenFeedbackEn = "",
            spokenFeedbackHi = ""
        )
    }

    private fun matchesAny(text: String, vararg phrases: String): Boolean =
        phrases.any { phrase -> text.contains(phrase, ignoreCase = true) }

    private fun extractMediaPrompt(utterance: String, isVideo: Boolean): String {
        val cleaned = utterance
            .replace(
                Regex(
                    "(?i)\\b(please|can you|meri|mera|ek|a|an|generate|create|make|banao|bana do|karo|kar do|kardo|for me)\\b"
                ),
                " "
            )
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', ',', '!', '?')
        if (cleaned.length >= 4) return cleaned
        return if (isVideo) "A vibrant colorful cartoon adventure video" else "A stunning vibrant artistic portrait"
    }
}
