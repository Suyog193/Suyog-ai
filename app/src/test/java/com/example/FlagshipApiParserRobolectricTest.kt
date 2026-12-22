package com.example

import com.example.data.ai.OpenAiImageApiService
import com.example.data.model.AspectRatioOption
import com.example.data.research.LiveWebSearchService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FlagshipApiParserRobolectricTest {

    @Test
    fun openAiImageAndGoogleSearchParsersWorkWithAndroidJson() {
        val b64Json = """{"data":[{"b64_json":"iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB"}]}"""
        val parsedB64 = OpenAiImageApiService.parseImageResponse(b64Json)
        assertTrue(parsedB64 is OpenAiImageApiService.ParsedImagePayload.Base64Data)

        val validUrlJson = """{"data":[{"url":"https://oaidalleapiprodscus.blob.core.windows.net/image.png"}]}"""
        val parsedUrl = OpenAiImageApiService.parseImageResponse(validUrlJson)
        assertEquals(
            "https://oaidalleapiprodscus.blob.core.windows.net/image.png",
            (parsedUrl as? OpenAiImageApiService.ParsedImagePayload.RemoteUrl)?.url
        )

        val unsafeUrlJson = """{"data":[{"url":"http://127.0.0.1/bad.png"}]}"""
        assertEquals(null, OpenAiImageApiService.parseImageResponse(unsafeUrlJson))

        assertEquals("1024x1024", OpenAiImageApiService.sizeForAspectRatio(AspectRatioOption.SQUARE_1_1))
        assertEquals("1536x1024", OpenAiImageApiService.sizeForAspectRatio(AspectRatioOption.LANDSCAPE_16_9))
        assertEquals("1024x1536", OpenAiImageApiService.sizeForAspectRatio(AspectRatioOption.PORTRAIT_9_16))

        val googleSearchJson = """{"items":[{"title":"ISRO Mission","snippet":"Latest Indian space launch update from Sriharikota.","displayLink":"isro.gov.in"}]}"""
        val snippets = LiveWebSearchService.parseGoogleCustomSearchJson(googleSearchJson)
        assertEquals(1, snippets.size)
        assertEquals("Google · isro.gov.in", snippets.first().source)
    }

    @Test
    fun veo3QueueAndRichDirectorStoryboardParsersWorkWithAndroidJson() {
        val queueJson = """
            {
              "request_id": "req_veo3_999",
              "status_url": "https://queue.fal.run/fal-ai/veo3.1/requests/req_veo3_999/status",
              "response_url": "https://queue.fal.run/fal-ai/veo3.1/requests/req_veo3_999"
            }
        """.trimIndent()
        val parsedQueue = com.example.data.ai.Veo3VideoApiService.parseQueueSubmission(queueJson)
        assertEquals("req_veo3_999", parsedQueue?.requestId)
        assertEquals(
            "https://queue.fal.run/fal-ai/veo3.1/requests/req_veo3_999/status",
            parsedQueue?.statusUrl
        )

        val evilQueueJson = """
            {
              "request_id": "bad",
              "status_url": "https://evil.example.com/status",
              "response_url": "http://127.0.0.1/resp"
            }
        """.trimIndent()
        assertEquals(null, com.example.data.ai.Veo3VideoApiService.parseQueueSubmission(evilQueueJson))

        val veoResultJson = """{"video":{"url":"https://v3.fal.media/files/veo3_ultra_audio.mp4"}}"""
        assertEquals(
            "https://v3.fal.media/files/veo3_ultra_audio.mp4",
            com.example.data.ai.Veo3VideoApiService.extractSafeVideoUrl(veoResultJson)
        )
        val veoPrivateIpJson = """{"video":{"url":"https://192.168.1.10/private.mp4"}}"""
        assertEquals(null, com.example.data.ai.Veo3VideoApiService.extractSafeVideoUrl(veoPrivateIpJson))

        val richStoryboardJson = """
            {
              "title": "Midnight Rescue",
              "videoCategory": "Action Thriller",
              "storySummary": "Rohan and Kabir race across a stormy bridge to stop a runaway train.",
              "musicTheme": "Tense pulsing synth bass building into epic cinematic drums",
              "styleSummary": "High contrast moody rain lighting",
              "characterBible": "Rohan in dark jacket, Kabir in yellow raincoat",
              "visualStyleGuide": "Anamorphic 35mm wet reflections",
              "scenes": [
                {
                  "sceneNumber": 1,
                  "title": "Bridge Arrival",
                  "visualPrompt": "Rohan and Kabir stand on a rain-soaked steel bridge at midnight",
                  "sceneAction": "Rohan points toward the glowing train headlight while Kabir checks the switch",
                  "caption": "Rohan spots the incoming express.",
                  "cameraMotion": "ZOOM_IN",
                  "durationSeconds": 4,
                  "bgmMood": "SUSPENSE_THRILLER",
                  "bgmCue": "Low rumbling suspense bass with ticking percussion",
                  "dialogueLines": [
                    {
                      "speaker": "Rohan",
                      "spokenTo": "Kabir",
                      "line": "Hurry Kabir, the train is thirty seconds away!",
                      "voiceTone": "DRAMATIC"
                    },
                    {
                      "speaker": "Kabir",
                      "spokenTo": "Rohan",
                      "line": "Cover me, I am pulling the emergency lever now!",
                      "voiceTone": "DEEP_MALE"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val board = com.example.data.ai.GeminiAiService.parseStoryboardJson(richStoryboardJson)
        assertEquals("Action Thriller", board.videoCategory)
        assertEquals(
            "Rohan and Kabir race across a stormy bridge to stop a runaway train.",
            board.storySummary
        )
        assertEquals("Tense pulsing synth bass building into epic cinematic drums", board.musicTheme)
        assertEquals(1, board.scenes.size)
        val s1 = board.scenes.first()
        assertEquals(com.example.data.model.BgmMood.SUSPENSE_THRILLER, s1.bgmMood)
        assertEquals(2, s1.dialogueLines.size)
        assertEquals("Rohan", s1.dialogueLines[0].speaker)
        assertEquals("Kabir", s1.dialogueLines[0].spokenTo)
        assertEquals(com.example.data.model.VoiceTone.DRAMATIC, s1.dialogueLines[0].voiceTone)
        assertEquals("Kabir", s1.dialogueLines[1].speaker)
    }

    @Test
    fun promptIntelligenceAndVisionQualityControlParsersWorkWithAndroidJson() {
        val planJson = """
            {
              "mainSubject": "Emerald pine forest",
              "environment": "Misty mountain valley at dawn",
              "objects": ["tall pine trees", "mossy rocks", "morning fog"],
              "style": "Photorealistic",
              "cameraAngle": "Wide-angle low perspective",
              "lighting": "Golden sunrise shafts through canopy",
              "composition": "Leading forest path into mist",
              "enhancedPrompt": "Photorealistic wide-angle low perspective view of an emerald pine forest in a misty mountain valley at dawn, golden sunrise shafts piercing through tall pine trees and mossy rocks",
              "negativePrompt": "text, watermark, blurry",
              "forbiddenElements": ["cars", "buildings"],
              "hasContradiction": false,
              "clarificationQuestion": ""
            }
        """.trimIndent()

        val plan = com.example.data.ai.intelligence.PromptIntelligenceEngine.parsePlanJson(
            rawJson = planJson,
            originalPrompt = "Generate a misty pine forest at dawn",
            target = com.example.data.model.PromptTarget.PHOTO,
            stylePreset = "Photorealistic",
            aspectRatio = com.example.data.model.AspectRatioOption.LANDSCAPE_16_9,
            userNegativePrompt = "extra artifacts",
            engineUsed = "Gemini Prompt Intelligence"
        )
        assertEquals("Emerald pine forest", plan.mainSubject)
        assertEquals(true, plan.negativePrompt.contains("human"))
        assertEquals(true, plan.negativePrompt.contains("extra artifacts"))
        assertEquals(false, plan.hasContradiction)

        val qcPassJson = """
            {
              "matchesPrompt": true,
              "mainSubjectCorrect": true,
              "requestedObjectsPresent": true,
              "forbiddenObjectsAbsent": true,
              "styleFollowed": true,
              "technicallyValid": true,
              "hasMajorVisualErrors": false,
              "score": 92,
              "mismatchSummary": "",
              "improvedPromptSuggestion": "",
              "improvedNegativePrompt": ""
            }
        """.trimIndent()
        val passReport = com.example.data.ai.intelligence.AiQualityControlEngine.parseQualityJson(qcPassJson)
        assertEquals(true, passReport.passed)
        assertEquals(92, passReport.score)
        assertEquals(true, passReport.visionEvaluated)

        val qcFailJson = """
            {
              "matchesPrompt": false,
              "mainSubjectCorrect": false,
              "requestedObjectsPresent": false,
              "forbiddenObjectsAbsent": false,
              "styleFollowed": true,
              "technicallyValid": true,
              "hasMajorVisualErrors": false,
              "score": 28,
              "mismatchSummary": "Generated a human face instead of an empty forest",
              "improvedPromptSuggestion": "Empty misty pine forest landscape with zero people",
              "improvedNegativePrompt": "human, person, face, portrait, body"
            }
        """.trimIndent()
        val failReport = com.example.data.ai.intelligence.AiQualityControlEngine.parseQualityJson(qcFailJson)
        assertEquals(false, failReport.passed)
        assertEquals(false, failReport.mainSubjectCorrect)
        assertEquals(false, failReport.forbiddenObjectsAbsent)
        assertEquals("Generated a human face instead of an empty forest", failReport.mismatchSummary)
    }
}

