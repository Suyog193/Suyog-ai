package com.example

import com.example.data.ai.intelligence.PromptDirectiveParser
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.ImageResolutionOption
import com.example.data.model.VideoDurationTarget
import com.example.data.model.VideoQualityOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptDirectiveParserTest {

    @Test
    fun parseImagePrompt_defaultsToSquare1KPhotorealistic() {
        val d = PromptDirectiveParser.parseImagePrompt("mountain sunrise over misty lake")
        assertEquals(AspectRatioOption.SQUARE_1_1, d.aspectRatio)
        assertEquals(ImageResolutionOption.SIZE_1K, d.resolution)
        assertEquals("Photorealistic", d.stylePreset)
        assertEquals("", d.negativePrompt)
        assertEquals("mountain sunrise over misty lake", d.cleanedPrompt)
    }

    @Test
    fun parseImagePrompt_extractsRatioResolutionStyleAndNegative() {
        val d = PromptDirectiveParser.parseImagePrompt(
            "9:16 4K anime warrior standing in neon rain, no watermark, without text"
        )
        assertEquals(AspectRatioOption.PORTRAIT_9_16, d.aspectRatio)
        assertEquals(ImageResolutionOption.SIZE_4K, d.resolution)
        assertEquals("Anime", d.stylePreset)
        assertTrue(d.negativePrompt.contains("watermark"))
        assertTrue(d.negativePrompt.contains("text"))
        assertFalse(d.cleanedPrompt.contains("9:16"))
        assertFalse(d.cleanedPrompt.contains("4K"))
    }

    @Test
    fun parseImagePrompt_supportsHinglishExclusions() {
        val d = PromptDirectiveParser.parseImagePrompt(
            "16:9 sunset beach photo bina log aur 2k cinematic"
        )
        assertEquals(AspectRatioOption.LANDSCAPE_16_9, d.aspectRatio)
        assertEquals(ImageResolutionOption.SIZE_2K, d.resolution)
        assertEquals("Cinematic", d.stylePreset)
        assertTrue(d.negativePrompt.contains("log", ignoreCase = true))
    }

    @Test
    fun parseVideoPrompt_defaultsToLandscape1K9sWithAudioAndCaptions() {
        val d = PromptDirectiveParser.parseVideoPrompt("golden retriever running on beach")
        assertEquals(AspectRatioOption.LANDSCAPE_16_9, d.aspectRatio)
        assertEquals(VideoQualityOption.RES_1K, d.videoQuality)
        assertEquals(VideoDurationTarget.FAST_9S, d.durationTarget)
        assertTrue(d.includeCaptions)
        assertTrue(d.includeVoiceover)
        assertTrue(d.includeBgm)
        assertEquals(AppLanguage.ENGLISH, d.preferredLanguage)
    }

    @Test
    fun parseVideoPrompt_respectsDurationAudioAndSilentFlags() {
        val reel = PromptDirectiveParser.parseVideoPrompt(
            "9:16 30s 4k cyberpunk bike chase, no captions, no music"
        )
        assertEquals(AspectRatioOption.PORTRAIT_9_16, reel.aspectRatio)
        assertEquals(VideoQualityOption.RES_4K, reel.videoQuality)
        assertEquals(VideoDurationTarget.STANDARD_32S, reel.durationTarget)
        assertEquals("Cyberpunk", reel.stylePreset)
        assertFalse(reel.includeCaptions)
        assertTrue(reel.includeVoiceover)
        assertFalse(reel.includeBgm)

        val silent = PromptDirectiveParser.parseVideoPrompt("1 minute ocean waves silent no audio")
        assertEquals(VideoDurationTarget.CINEMA_60S, silent.durationTarget)
        assertFalse(silent.includeVoiceover)
        assertFalse(silent.includeBgm)
    }

    @Test
    fun parseVideoPrompt_detectsHindiAndHinglish() {
        val dev = PromptDirectiveParser.parseVideoPrompt("बारिश में एक सुंदर पहाड़ का वीडियो")
        assertEquals(AppLanguage.HINDI, dev.preferredLanguage)

        val hinglish = PromptDirectiveParser.parseVideoPrompt(
            "ek pyara kutta barish mein khel raha hai bina music"
        )
        assertEquals(AppLanguage.HINDI, hinglish.preferredLanguage)
        assertFalse(hinglish.includeBgm)
    }

    @Test
    fun parseVoicePrompt_stripsDirectivePrefixAndDetectsTone() {
        val d = PromptDirectiveParser.parseVoicePrompt("deep slow voice: Welcome to our midnight story")
        assertEquals("Welcome to our midnight story", d.spokenText)
        assertEquals("Deep Cinema", d.toneLabelEn)
        assertEquals(AppLanguage.ENGLISH, d.language)
        assertTrue(d.pitch < 0.85f)
        assertTrue(d.speed <= 0.84f)
        assertTrue(d.preferMale)
    }

    @Test
    fun parseVoicePrompt_detectsHindiAndRobotTone() {
        val hi = PromptDirectiveParser.parseVoicePrompt("नमस्ते दोस्तों! आज हम एक कहानी सुनेंगे।")
        assertEquals(AppLanguage.HINDI, hi.language)

        val robot = PromptDirectiveParser.parseVoicePrompt("cute robot voice: Beep boop hello friend")
        assertEquals("Beep boop hello friend", robot.spokenText)
        assertEquals("Robot", robot.toneLabelEn)
        assertFalse(robot.preferMale)
    }

    @Test
    fun formatThirdPartyMediaError_blocksRawQuotaBillingUrls() {
        val raw = IllegalStateException(
            "You exceeded your current quota, please check your plan and billing details. For more information on this error, head to: https://aistudio.google.com/docs/rate-limits"
        )
        val enMsg = com.example.data.ai.ThirdPartyMediaAiService.formatThirdPartyMediaError(raw, AppLanguage.ENGLISH)
        val hiMsg = com.example.data.ai.ThirdPartyMediaAiService.formatThirdPartyMediaError(raw, AppLanguage.HINDI)

        assertFalse(enMsg.contains("https://"))
        assertFalse(enMsg.contains("aistudio", ignoreCase = true))
        assertFalse(enMsg.contains("AI Studio.com", ignoreCase = true))
        assertFalse(hiMsg.contains("https://"))
        assertTrue(enMsg.contains("quota", ignoreCase = true))
        assertTrue(hiMsg.contains("कोटा"))
    }

    @Test
    fun buildDeterministicStoryboard_stripsBoilerplateAndAvoidsMidWordSlices() {
        val board = com.example.data.ai.ThirdPartyMediaAiService.buildDeterministicStoryboard(
            concept = "Create a highly cinematic, ultra-realistic mountain sunrise over misty valley",
            stylePreset = "Cinematic",
            sceneCount = 6,
            secondsPerScene = 4,
            preferredLanguage = AppLanguage.HINDI
        )
        assertFalse(board.title.contains("Create a highly cinematic", ignoreCase = true))
        assertFalse(board.scenes.first().caption.contains("ultra-rea", ignoreCase = true))
        assertEquals(6, board.scenes.map { it.dialogueLines.first().line }.toSet().size)
    }
}
