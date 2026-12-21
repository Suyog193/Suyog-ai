package com.example.ui.screens

import androidx.compose.ui.graphics.Color
import com.example.data.model.CreateToolMode
import com.example.ui.theme.PastelMintAccent
import com.example.ui.theme.PastelMintBg
import com.example.ui.theme.PastelMintBorder
import com.example.ui.theme.PastelPeachAccent
import com.example.ui.theme.PastelPeachBg
import com.example.ui.theme.PastelPeachBorder
import com.example.ui.theme.PastelPinkAccent
import com.example.ui.theme.PastelPinkBg
import com.example.ui.theme.PastelPinkBorder
import com.example.ui.theme.PastelPurpleAccent
import com.example.ui.theme.PastelPurpleBg
import com.example.ui.theme.PastelPurpleBorder
import com.example.ui.theme.PastelSkyAccent
import com.example.ui.theme.PastelSkyBg
import com.example.ui.theme.PastelSkyBorder

enum class TemplateCategory(val labelEn: String, val labelHi: String) {
    ALL("All", "सभी"),
    IMAGE("Images", "फ़ोटो"),
    VIDEO("Videos", "वीडियो"),
    CHAT("Chat Ideas", "चैट आइडिया"),
    VOICE("Voice", "वॉइस"),
    FAMILY("Kids & Family", "बच्चे और परिवार")
}

enum class PastelStyleToken(
    val bg: Color,
    val border: Color,
    val accent: Color
) {
    SKY(PastelSkyBg, PastelSkyBorder, PastelSkyAccent),
    PURPLE(PastelPurpleBg, PastelPurpleBorder, PastelPurpleAccent),
    MINT(PastelMintBg, PastelMintBorder, PastelMintAccent),
    PEACH(PastelPeachBg, PastelPeachBorder, PastelPeachAccent),
    PINK(PastelPinkBg, PastelPinkBorder, PastelPinkAccent)
}

data class FamilyTemplateItem(
    val id: String,
    val titleEn: String,
    val titleHi: String,
    val subtitleEn: String,
    val subtitleHi: String,
    val promptEn: String,
    val promptHi: String,
    val targetTool: CreateToolMode,
    val category: TemplateCategory,
    val isFamilyFriendlyFeatured: Boolean = false,
    val pastel: PastelStyleToken
)

object FamilyTemplatesCatalog {
    val templates: List<FamilyTemplateItem> = listOf(
        FamilyTemplateItem(
            id = "cartoon_robot_garden",
            titleEn = "3D Cartoon Robot Buddy",
            titleHi = "3D कार्टून रोबोट दोस्त",
            subtitleEn = "Cute smiling robot watering glowing flowers",
            subtitleHi = "चमकते फूलों को पानी देता प्यारा रोबोट",
            promptEn = "Cute 3D Pixar-style friendly blue and white robot watering colorful blooming flowers in a sunny pastel garden, soft warm daylight, ultra crisp",
            promptHi = "धूप वाले पेस्टल बगीचे में रंगीन फूलों को पानी देता प्यारा 3D कार्टून नीला-सफ़ेद रोबोट, सॉफ्ट रोशनी, बेहद साफ़",
            targetTool = CreateToolMode.IMAGE,
            category = TemplateCategory.IMAGE,
            isFamilyFriendlyFeatured = true,
            pastel = PastelStyleToken.SKY
        ),
        FamilyTemplateItem(
            id = "magical_castle_video",
            titleEn = "Magical Cloud Castle Reel",
            titleHi = "बादलों का जादुई महल वीडियो",
            subtitleEn = "Floating rainbow castle with flying lanterns",
            subtitleHi = "आसमान में उड़ते लालटेन और इंद्रधनुषी महल",
            promptEn = "A joyful animated fantasy journey flying gently past a glowing white and purple castle floating on fluffy clouds with rainbow waterfalls and floating lanterns",
            promptHi = "रूई जैसे बादलों पर तैरते सफ़ेद और पर्पल जादुई महल की प्यारी एनिमेटेड यात्रा, इंद्रधनुषी झरने और चमकते लालटेन",
            targetTool = CreateToolMode.VIDEO,
            category = TemplateCategory.VIDEO,
            isFamilyFriendlyFeatured = true,
            pastel = PastelStyleToken.PURPLE
        ),
        FamilyTemplateItem(
            id = "bedtime_story_chat",
            titleEn = "Bedtime Story Helper",
            titleHi = "सोने से पहले की प्यारी कहानी",
            subtitleEn = "Ask AI to write a fun moral story for kids",
            subtitleHi = "बच्चों के लिए मज़ेदार नैतिक कहानी बनवाएं",
            promptEn = "Tell me a short, cheerful bedtime story for kids about a brave little squirrel who learns the power of kindness and sharing.",
            promptHi = "बच्चों के लिए एक प्यारी छोटी कहानी सुनाओ जिसमें एक नन्हीं बहादुर गिलहरी दया और दोस्ती की ताकत सीखती है।",
            targetTool = CreateToolMode.CHAT,
            category = TemplateCategory.CHAT,
            isFamilyFriendlyFeatured = true,
            pastel = PastelStyleToken.MINT
        ),
        FamilyTemplateItem(
            id = "birthday_voice_wish",
            titleEn = "Birthday Voice Greeting",
            titleHi = "जन्मदिन की प्यारी वॉइस विश",
            subtitleEn = "Create a cheerful spoken birthday message",
            subtitleHi = "खुशमिज़ाज AI आवाज़ में जन्मदिन की बधाई बनाएं",
            promptEn = "Happy Birthday! Wishing you a super bright day full of laughter, cake, and amazing adventures with your family and friends!",
            promptHi = "जन्मदिन की ढेर सारी शुभकामनाएँ! आपका यह दिन खुशियों, केक और परिवार के साथ यादगार पलों से भरा रहे!",
            targetTool = CreateToolMode.VOICE,
            category = TemplateCategory.VOICE,
            isFamilyFriendlyFeatured = true,
            pastel = PastelStyleToken.PEACH
        ),
        FamilyTemplateItem(
            id = "space_puppy_image",
            titleEn = "Astronaut Puppy in Space",
            titleHi = "अंतरिक्ष यात्री प्यारा पपी",
            subtitleEn = "Playful puppy floating near pastel planets",
            subtitleHi = "तारों और ग्रहों के बीच तैरता प्यारा पपी",
            promptEn = "Adorable golden retriever puppy wearing a sleek white and blue space helmet floating happily near pastel Saturn rings and sparkling stars, 3D cartoon style",
            promptHi = "नीले-सफ़ेद स्पेस हेलमेट में चमकते तारों और ग्रहों के पास खुश तैरता प्यारा गोल्डन पपी, 3D कार्टून स्टाइल",
            targetTool = CreateToolMode.IMAGE,
            category = TemplateCategory.IMAGE,
            isFamilyFriendlyFeatured = true,
            pastel = PastelStyleToken.PINK
        ),
        FamilyTemplateItem(
            id = "homework_helper_chat",
            titleEn = "Easy Science Explainer",
            titleHi = "आसान विज्ञान शिक्षक",
            subtitleEn = "Explain how rainbows form in simple words",
            subtitleHi = "इंद्रधनुष कैसे बनता है सरल शब्दों में जानें",
            promptEn = "Explain how a rainbow forms in the sky using super simple, fun words that both a 8-year-old and an adult can enjoy.",
            promptHi = "आसमान में इंद्रधनुष कैसे बनता है, इसे इतने सरल और मज़ेदार शब्दों में समझाओ कि बच्चे और बड़े दोनों आसानी से समझ सकें।",
            targetTool = CreateToolMode.CHAT,
            category = TemplateCategory.CHAT,
            isFamilyFriendlyFeatured = true,
            pastel = PastelStyleToken.SKY
        ),
        FamilyTemplateItem(
            id = "nature_butterfly_video",
            titleEn = "Sunny Meadow Butterflies",
            titleHi = "तितलियों का धूप भरा बगीचा",
            subtitleEn = "Peaceful slow-motion flowers and butterflies",
            subtitleHi = "खिलते फूलों पर उड़ती रंग-बिरंगी तितलियाँ",
            promptEn = "Peaceful cinematic video of colorful blue and gold butterflies gliding across a sunlit meadow filled with lavender and daisies, gentle breeze, bright morning light",
            promptHi = "सुबह की सुनहरी धूप में लैवेंडर और डेज़ी के फूलों पर उड़ती नीली और सुनहरी तितलियों का शांत और खूबसूरत वीडियो",
            targetTool = CreateToolMode.VIDEO,
            category = TemplateCategory.VIDEO,
            isFamilyFriendlyFeatured = false,
            pastel = PastelStyleToken.MINT
        ),
        FamilyTemplateItem(
            id = "morning_motivation_voice",
            titleEn = "Sunny Morning Boost",
            titleHi = "सुबह का पॉजिटिव संदेश",
            subtitleEn = "Warm daily encouragement voice clip",
            subtitleHi = "दिन की शानदार शुरुआत के लिए प्यारी आवाज़",
            promptEn = "Good morning! Take a deep breath, smile big, and remember that today is a fresh start to create something wonderful.",
            promptHi = "सुप्रभात! मुस्कुराइए और याद रखिए कि आज का दिन कुछ नया और शानदार बनाने की एक खूबसूरत शुरुआत है।",
            targetTool = CreateToolMode.VOICE,
            category = TemplateCategory.VOICE,
            isFamilyFriendlyFeatured = false,
            pastel = PastelStyleToken.PEACH
        ),
        FamilyTemplateItem(
            id = "watercolor_treehouse",
            titleEn = "Dreamy Treehouse Art",
            titleHi = "सपनों का ट्रीहाउस आर्ट",
            subtitleEn = "Cozy storybook treehouse with fairy lights",
            subtitleHi = "फेयरी लाइट्स से सजा कहानी जैसा ट्रीहाउस",
            promptEn = "Whimsical storybook watercolor painting of a cozy wooden treehouse wrapped in warm fairy lights, swings, and blooming cherry blossoms, crisp pastel palette",
            promptHi = "चेरी ब्लॉसम और प्यारी फेयरी लाइट्स से सजे लकड़ी के ट्रीहाउस की खूबसूरत स्टोरीबुक वॉटरकलर पेंटिंग",
            targetTool = CreateToolMode.IMAGE,
            category = TemplateCategory.IMAGE,
            isFamilyFriendlyFeatured = true,
            pastel = PastelStyleToken.PURPLE
        ),
        FamilyTemplateItem(
            id = "family_quiz_chat",
            titleEn = "Family Trivia Game",
            titleHi = "परिवार क्विज़ गेम",
            subtitleEn = "5 fun animal & space riddles to play together",
            subtitleHi = "जानवरों और अंतरिक्ष की 5 मज़ेदार पहेलियाँ",
            promptEn = "Let's play a fun family trivia game! Give me 5 easy and cheerful riddles about animals and space, one at a time, and wait for my guess.",
            promptHi = "चलो परिवार के साथ मज़ेदार क्विज़ खेलते हैं! जानवरों और अंतरिक्ष के बारे में 5 आसान पहेलियाँ एक-एक करके पूछो।",
            targetTool = CreateToolMode.CHAT,
            category = TemplateCategory.FAMILY,
            isFamilyFriendlyFeatured = true,
            pastel = PastelStyleToken.PINK
        )
    )
}
