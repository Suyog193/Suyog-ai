package com.example.data.ai.intelligence

import android.graphics.Bitmap
import com.example.data.model.AspectRatioOption
import com.example.data.model.PromptTarget
import com.example.data.model.StoryboardScene
import com.example.data.model.VideoGenerationEngine
import com.example.data.model.VideoStoryboard
import com.example.data.research.GoogleImageReferenceResearcher
import com.example.data.research.GoogleSubjectReference

/**
 * MODULE 2: Independent AI Video Intelligence Engine.
 *
 * Responsibilities:
 * 1. Understands and enhances the complete video prompt before storyboard creation (supporting
 *    English, Hindi, Hinglish, cartoon, 2D/3D animation, realistic, and cinematic styles).
 * 2. Extracts strict subject locks and scene-level negative prompts so unrelated humans/faces/objects
 *    never intrude across scenes.
 * 3. Coordinates health-aware routing across Veo 3.1 Ultra, Kixy.ai Ultra, and Unlimited Multi-Scene Studio
 *    via [AiGenerationRouter] with dedicated Video Job Queue tracking.
 * 4. Runs visual Quality Control checks on generated scene keyframes so failed or off-subject scenes
 *    can be retried individually without regenerating the entire video.
 */
class VideoIntelligenceEngine(
    private val promptEngine: PromptIntelligenceEngine = PromptIntelligenceEngine(),
    private val qualityControl: AiQualityControlEngine = AiQualityControlEngine()
) {

    suspend fun previewEnhancedVideoPlan(
        rawConcept: String,
        stylePreset: String,
        aspectRatio: AspectRatioOption,
        userNegativePrompt: String = ""
    ): StructuredPromptPlan {
        return promptEngine.analyzeAndEnhance(
            rawPrompt = rawConcept,
            target = PromptTarget.VIDEO,
            stylePreset = stylePreset,
            aspectRatio = aspectRatio,
            userNegativePrompt = userNegativePrompt
        )
    }

    fun selectVideoProviders(preferred: VideoGenerationEngine): List<VideoGenerationEngine> =
        AiGenerationRouter.selectVideoProviderChain(preferred)

    /**
     * Grounds a video concept with live Google/Wikipedia real-world subject identity details
     * so Veo 3.1, Kixy.ai, storyboard direction, and multi-scene frames maintain accurate likeness & details.
     */
    fun buildGroundedVideoConcept(
        baseConcept: String,
        stylePreset: String,
        googleReference: GoogleSubjectReference?
    ): String = GoogleImageReferenceResearcher.buildGroundedVisualPrompt(
        baseEnhancedPrompt = baseConcept,
        stylePreset = stylePreset,
        reference = googleReference
    )

    /**
     * Composes a scene-level prompt that preserves character/subject consistency,
     * verified Google/Wikipedia real-world identity details, and scene-level negative exclusions.
     */
    fun buildSceneGenerationPrompt(
        scene: StoryboardScene,
        storyboard: VideoStoryboard,
        videoPlan: StructuredPromptPlan?,
        stylePreset: String,
        googleReference: GoogleSubjectReference? = null
    ): String = buildString {
        append(scene.visualPrompt.trim())
        if (scene.sceneAction.isNotBlank() && !scene.visualPrompt.contains(scene.sceneAction.take(24), ignoreCase = true)) {
            append(". Action: ").append(scene.sceneAction.trim().take(120))
        }
        if (googleReference != null && googleReference.visualContextSummary.isNotBlank() &&
            !scene.visualPrompt.contains("Authentic real-world reference", ignoreCase = true)
        ) {
            append(". Authentic real-world reference for accurate likeness & iconic details: ")
            append(googleReference.visualContextSummary.take(210))
        }
        if (storyboard.characterBible.isNotBlank()) {
            append(". Keep exact continuity: ").append(storyboard.characterBible.trim().take(150))
        }
        if (storyboard.visualStyleGuide.isNotBlank()) {
            append(". Style: ").append(storyboard.visualStyleGuide.trim().take(110))
        } else if (stylePreset.isNotBlank()) {
            append(". Style: ").append(stylePreset)
        }
        val negative = videoPlan?.negativePrompt?.takeIf { it.isNotBlank() }
            ?: PromptIntelligenceEngine.buildStrictNegativePrompt(storyboard.title + " " + scene.visualPrompt)
        if (negative.isNotBlank()) {
            append(". Strictly avoid: ").append(negative.take(180))
        }
    }.trim().take(800)

    /**
     * Runs automated Vision Quality Control on a rendered scene keyframe so off-subject scenes
     * can be automatically refined and retried individually (bounded to 1 quick retry per scene).
     */
    suspend fun evaluateSceneKeyframe(
        bitmap: Bitmap,
        scene: StoryboardScene,
        videoPlan: StructuredPromptPlan?,
        stylePreset: String,
        aspectRatio: AspectRatioOption
    ): QualityCheckReport {
        val scenePlan = StructuredPromptPlan(
            originalPrompt = scene.visualPrompt,
            enhancedPrompt = scene.visualPrompt,
            negativePrompt = videoPlan?.negativePrompt
                ?: PromptIntelligenceEngine.buildStrictNegativePrompt(scene.visualPrompt),
            mainSubject = videoPlan?.mainSubject?.ifBlank { scene.title } ?: scene.title,
            environment = videoPlan?.environment.orEmpty(),
            objects = videoPlan?.objects.orEmpty(),
            visualStyle = stylePreset,
            aspectRatio = aspectRatio.wireValue,
            targetType = PromptTarget.VIDEO,
            forbiddenElements = videoPlan?.forbiddenElements.orEmpty()
        )
        return qualityControl.evaluateImage(bitmap, scenePlan)
    }
}
