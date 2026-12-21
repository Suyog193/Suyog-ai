package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import com.example.data.ai.intelligence.ImageIntelligenceEngine
import com.example.data.ai.intelligence.ImageIntelligenceRequest
import com.example.data.model.AspectRatioOption
import com.example.data.model.ImageResolutionOption
import com.example.data.model.ImageSpeedMode
import com.example.data.model.StudioStylePresets
import com.example.data.model.ThirdPartyImageEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Production Image AI Provider backed by ImageIntelligenceEngine.
 * Generates a real image and saves it to the app's cache directory, returning the PNG path.
 */
class ImageEngine(
    private val context: Context,
    private val imageIntelligenceEngine: ImageIntelligenceEngine
) : AIProvider {

    override suspend fun generate(request: AIRequest): AIResult {
        val prompt = request.prompt.trim()
        if (prompt.isEmpty()) {
            return AIResult(success = false, error = "Image prompt cannot be empty")
        }
        return try {
            val aspectRatio = AspectRatioOption.fromWire(request.metadata["aspectRatio"])
            val stylePreset = request.metadata["style"]?.takeIf { it.isNotBlank() }
                ?: StudioStylePresets.imagePresets.first()
            val userId = request.metadata["userId"]?.takeIf { it.isNotBlank() } ?: "orchestrator"

            val intelResult = imageIntelligenceEngine.generateWithIntelligence(
                request = ImageIntelligenceRequest(
                    userId = userId,
                    rawPrompt = prompt,
                    stylePreset = stylePreset,
                    aspectRatio = aspectRatio,
                    resolution = ImageResolutionOption.SIZE_1K,
                    preferredEngine = ThirdPartyImageEngine.AUTO_UNLIMITED,
                    speedMode = ImageSpeedMode.BALANCED,
                    enableQualityControl = true
                )
            )

            val savedPath = withContext(Dispatchers.IO) {
                val outDir = File(context.cacheDir, "ai_orchestrator_images").apply { mkdirs() }
                val outFile = File(outDir, "img_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { fos ->
                    intelResult.bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                outFile.absolutePath
            }
            AIResult(success = true, output = savedPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AIResult(success = false, error = e.localizedMessage ?: "Image generation failed")
        }
    }
}
