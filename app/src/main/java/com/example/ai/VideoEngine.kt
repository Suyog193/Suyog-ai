package com.example.ai

import com.example.data.ai.GeminiAiService
import com.example.data.ai.intelligence.VideoIntelligenceEngine
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.StudioStylePresets
import kotlinx.coroutines.CancellationException

/**
 * Production Video AI Provider backed by VideoIntelligenceEngine and GeminiAiService.
 * Enhances the video concept with strict subject preservation and directs a structured scene plan.
 */
class VideoEngine(
    private val geminiAiService: GeminiAiService,
    private val videoIntelligenceEngine: VideoIntelligenceEngine
) : AIProvider {

    override suspend fun generate(request: AIRequest): AIResult {
        val concept = request.prompt.trim()
        if (concept.isEmpty()) {
            return AIResult(success = false, error = "Video prompt cannot be empty")
        }
        return try {
            val stylePreset = request.metadata["style"]?.takeIf { it.isNotBlank() }
                ?: StudioStylePresets.videoPresets.first()
            val aspectRatio = AspectRatioOption.fromWire(request.metadata["aspectRatio"])
            val language = AppLanguage.fromWire(request.metadata["language"])
            val sceneCount = request.metadata["sceneCount"]?.toIntOrNull()?.coerceIn(3, 6) ?: 3

            val plan = videoIntelligenceEngine.previewEnhancedVideoPlan(
                rawConcept = concept,
                stylePreset = stylePreset,
                aspectRatio = aspectRatio
            )
            val (storyboard, _) = geminiAiService.generateVideoStoryboard(
                concept = plan.enhancedPrompt.ifBlank { concept },
                stylePreset = stylePreset,
                sceneCount = sceneCount,
                aspectRatio = aspectRatio,
                preferredLanguage = language
            )
            val summary = buildString {
                append(storyboard.title)
                if (storyboard.storySummary.isNotBlank()) {
                    append("\n").append(storyboard.storySummary)
                }
                append("\nScenes: ").append(storyboard.scenes.size)
            }
            AIResult(success = true, output = summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AIResult(success = false, error = e.localizedMessage ?: "Video planning failed")
        }
    }
}
