package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.FirestoreErrorHandler
import com.example.data.ai.ThirdPartyMediaAiService
import com.example.data.local.GuestFeatureType
import com.example.data.local.GuestQuotaManager
import com.example.data.local.WorkspaceStateStorage
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.CameraMotion
import com.example.data.model.CreationStatus
import com.example.data.model.CreationType
import com.example.data.model.CreativeFreedomLevel
import com.example.data.model.ImageResolutionOption
import com.example.data.model.PromptTarget
import com.example.data.model.SmartReferenceAnalysis
import com.example.data.model.StoryboardScene
import com.example.data.model.StudioStylePresets
import com.example.data.model.ThirdPartyImageEngine
import com.example.data.model.ValidatedMediaInfo
import com.example.data.model.VideoDurationTarget
import com.example.data.model.VideoQualityOption
import com.example.data.model.VideoStoryboard
import com.example.data.model.VisualReferenceItem
import com.example.data.repository.StudioRepository
import com.example.data.research.ReferenceSearchResult
import com.example.data.research.VisualReferenceSearchService
import com.example.media.Mp4VideoEncoder
import com.example.media.RenderSceneInput
import com.example.media.StudioMediaExporter
import com.example.media.VoiceoverTrackMuxer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "MediaStudioVM"

sealed interface ReferenceResearchUiState {
    data object Idle : ReferenceResearchUiState
    data class Searching(val statusMessage: String) : ReferenceResearchUiState
    data class Ready(
        val queryUsed: String,
        val promptSignature: String,
        val references: List<VisualReferenceItem>,
        val thumbnailsById: Map<String, Bitmap>,
        val analysis: SmartReferenceAnalysis? = null
    ) : ReferenceResearchUiState

    data class Unavailable(val message: String) : ReferenceResearchUiState
}

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data class Loading(val statusMessage: String = "Creating original artwork…") : ImageGenUiState
    data class Success(
        val bitmap: Bitmap,
        val localFilePath: String,
        val usedPrompt: String,
        val resolution: ImageResolutionOption,
        val validatedInfo: ValidatedMediaInfo? = null,
        val engineLabel: String = "3P Unlimited"
    ) : ImageGenUiState

    data class Error(
        val message: String,
        val isQuotaError: Boolean = false
    ) : ImageGenUiState
}

sealed interface VideoPipelineUiState {
    data object Idle : VideoPipelineUiState
    data class DirectingStoryboard(val message: String) : VideoPipelineUiState
    data class GeneratingFrames(val currentScene: Int, val totalScenes: Int) : VideoPipelineUiState
    data class RenderingMp4(val progress: Float) : VideoPipelineUiState
    data class Rendered(
        val mp4FilePath: String,
        val durationSeconds: Int,
        val validatedInfo: ValidatedMediaInfo? = null
    ) : VideoPipelineUiState

    data class Error(
        val message: String,
        val isQuotaError: Boolean = false
    ) : VideoPipelineUiState
}

data class ImageStudioUiModel(
    val prompt: String = "",
    val selectedAspectRatio: AspectRatioOption = AspectRatioOption.SQUARE_1_1,
    val selectedResolution: ImageResolutionOption = ImageResolutionOption.SIZE_1K,
    val selectedStyle: String = StudioStylePresets.imagePresets.first(),
    val selectedEngine: ThirdPartyImageEngine = ThirdPartyImageEngine.AUTO_UNLIMITED,
    val smartResearchEnabled: Boolean = false,
    val referenceCount: Int = 4,
    val creativeFreedom: CreativeFreedomLevel = CreativeFreedomLevel.MEDIUM,
    val researchState: ReferenceResearchUiState = ReferenceResearchUiState.Idle,
    val referenceBitmap: Bitmap? = null,
    val enhancingPrompt: Boolean = false,
    val genState: ImageGenUiState = ImageGenUiState.Idle
)

data class VideoStudioUiModel(
    val concept: String = "",
    val selectedAspectRatio: AspectRatioOption = AspectRatioOption.LANDSCAPE_16_9,
    val selectedStyle: String = StudioStylePresets.videoPresets.first(),
    val selectedEngine: ThirdPartyImageEngine = ThirdPartyImageEngine.AUTO_UNLIMITED,
    val videoQuality: VideoQualityOption = VideoQualityOption.RES_1K,
    val durationTarget: VideoDurationTarget = VideoDurationTarget.FAST_9S,
    val sceneCount: Int = VideoDurationTarget.FAST_9S.sceneCount,
    val includeCaptions: Boolean = true,
    val includeVoiceover: Boolean = false,
    val smartResearchEnabled: Boolean = false,
    val referenceCount: Int = 4,
    val creativeFreedom: CreativeFreedomLevel = CreativeFreedomLevel.MEDIUM,
    val researchState: ReferenceResearchUiState = ReferenceResearchUiState.Idle,
    val storyboard: VideoStoryboard? = null,
    val sceneBitmaps: Map<Int, Bitmap> = emptyMap(),
    val failedSceneErrors: Map<Int, String> = emptyMap(),
    val pipelineState: VideoPipelineUiState = VideoPipelineUiState.Idle,
    val lastRenderedMp4Path: String? = null,
    val lastValidatedVideoInfo: ValidatedMediaInfo? = null
)

class MediaStudioViewModel(
    private val repository: StudioRepository,
    private val thirdPartyMediaAi: ThirdPartyMediaAiService,
    private val workspaceStore: WorkspaceStateStorage,
    private val isGuestMode: Boolean = false,
    private val guestQuotaManager: GuestQuotaManager? = null,
    private val referenceSearchService: VisualReferenceSearchService = VisualReferenceSearchService()
) : ViewModel() {

    private val _imageState = MutableStateFlow(
        ImageStudioUiModel(prompt = workspaceStore.getImagePromptDraft())
    )
    val imageState: StateFlow<ImageStudioUiModel> = _imageState.asStateFlow()

    private val _videoState = MutableStateFlow(
        VideoStudioUiModel(concept = workspaceStore.getVideoConceptDraft())
    )
    val videoState: StateFlow<VideoStudioUiModel> = _videoState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _guestLimitPromptFeature = MutableStateFlow<GuestFeatureType?>(null)
    val guestLimitPromptFeature: StateFlow<GuestFeatureType?> = _guestLimitPromptFeature.asStateFlow()

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    private var saveImageDraftJob: Job? = null
    private var saveVideoDraftJob: Job? = null

    fun clearGuestLimitPrompt() {
        _guestLimitPromptFeature.value = null
    }

    private fun checkGuestGate(@Suppress("UNUSED_PARAMETER") feature: GuestFeatureType): Boolean = true

    private fun recordGuestFeatureUse(feature: GuestFeatureType) {
        if (!isGuestMode || guestQuotaManager == null) return
        guestQuotaManager.recordUsage(feature)
    }

    private fun buildSignature(
        prompt: String,
        style: String,
        freedom: CreativeFreedomLevel,
        refCount: Int
    ): String = "${prompt.trim().lowercase()}|$style|${freedom.wireValue}|$refCount"

    /**
     * Runs legitimate Creative Commons / Public Domain visual reference research
     * followed by Gemini multimodal smart relevance filtering & creative synthesis.
     */
    private suspend fun executeSmartReferenceResearch(
        userPrompt: String,
        stylePreset: String,
        aspectRatio: AspectRatioOption,
        creativeFreedom: CreativeFreedomLevel,
        referenceCount: Int,
        isVideo: Boolean,
        onStateUpdate: (ReferenceResearchUiState) -> Unit
    ): SmartReferenceAnalysis? {
        val signature = buildSignature(userPrompt, stylePreset, creativeFreedom, referenceCount)
        onStateUpdate(ReferenceResearchUiState.Searching("Finding licensed visual references…"))

        val searchKeywords = thirdPartyMediaAi.extractVisualSearchKeywords(
            rawPrompt = userPrompt,
            stylePreset = stylePreset
        )
        when (val searchResult = referenceSearchService.searchReferences(searchKeywords, referenceCount)) {
            is ReferenceSearchResult.Unavailable -> {
                onStateUpdate(ReferenceResearchUiState.Unavailable(searchResult.message))
                return null
            }

            is ReferenceSearchResult.NoResults -> {
                onStateUpdate(ReferenceResearchUiState.Unavailable(searchResult.message))
                return null
            }

            is ReferenceSearchResult.Success -> {
                onStateUpdate(
                    ReferenceResearchUiState.Searching(
                        "Synthesizing ${searchResult.references.size} visual references via 3P engine…"
                    )
                )
                return try {
                    val analysis = thirdPartyMediaAi.synthesizeReferenceDirection(
                        userPrompt = userPrompt,
                        stylePreset = stylePreset,
                        aspectRatio = aspectRatio,
                        creativeFreedom = creativeFreedom,
                        references = searchResult.references,
                        thumbnailsById = searchResult.thumbnailsById,
                        searchKeywords = searchResult.queryUsed
                    )
                    val selectedSet = analysis.relevantIndices.toSet()
                    val annotatedRefs = searchResult.references.mapIndexed { idx, ref ->
                        ref.copy(isSelectedByAi = selectedSet.isEmpty() || idx in selectedSet)
                    }
                    onStateUpdate(
                        ReferenceResearchUiState.Ready(
                            queryUsed = searchResult.queryUsed,
                            promptSignature = signature,
                            references = annotatedRefs,
                            thumbnailsById = searchResult.thumbnailsById,
                            analysis = analysis
                        )
                    )
                    analysis
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Smart reference analysis failed; showing found references without synthesis", e)
                    onStateUpdate(
                        ReferenceResearchUiState.Ready(
                            queryUsed = searchResult.queryUsed,
                            promptSignature = signature,
                            references = searchResult.references,
                            thumbnailsById = searchResult.thumbnailsById,
                            analysis = null
                        )
                    )
                    null
                }
            }
        }
    }

    // --- IMAGE STUDIO ---

    fun updateImagePrompt(value: String) {
        _imageState.update { it.copy(prompt = value) }
        saveImageDraftJob?.cancel()
        if (value.isEmpty()) {
            workspaceStore.saveImagePromptDraft("")
        } else {
            saveImageDraftJob = viewModelScope.launch {
                delay(400L)
                workspaceStore.saveImagePromptDraft(value)
            }
        }
    }

    fun updateImageAspectRatio(option: AspectRatioOption) {
        _imageState.update { it.copy(selectedAspectRatio = option) }
    }

    fun updateImageResolution(option: ImageResolutionOption) {
        _imageState.update { it.copy(selectedResolution = option) }
    }

    fun updateImageStyle(style: String) {
        _imageState.update { it.copy(selectedStyle = style) }
    }

    fun updateImageEngine(engine: ThirdPartyImageEngine) {
        _imageState.update { it.copy(selectedEngine = engine) }
    }

    fun togglePhotoSmartResearch(enabled: Boolean) {
        _imageState.update {
            it.copy(
                smartResearchEnabled = enabled,
                researchState = if (!enabled) ReferenceResearchUiState.Idle else it.researchState
            )
        }
    }

    fun updatePhotoReferenceCount(count: Int) {
        _imageState.update { it.copy(referenceCount = count.coerceIn(3, 5)) }
    }

    fun updatePhotoCreativeFreedom(level: CreativeFreedomLevel) {
        _imageState.update { it.copy(creativeFreedom = level) }
    }

    fun researchPhotoReferences() {
        val current = _imageState.value
        val trimmed = current.prompt.trim()
        if (trimmed.isEmpty()) {
            _feedbackMessage.value = "Enter a photo prompt first to research references."
            return
        }
        viewModelScope.launch {
            val analysis = executeSmartReferenceResearch(
                userPrompt = trimmed,
                stylePreset = current.selectedStyle,
                aspectRatio = current.selectedAspectRatio,
                creativeFreedom = current.creativeFreedom,
                referenceCount = current.referenceCount,
                isVideo = false,
                onStateUpdate = { next -> _imageState.update { it.copy(researchState = next) } }
            )
            if (analysis != null) {
                _feedbackMessage.value = "Smart reference research ready (${analysis.relevantIndices.size} relevant refs analyzed)."
            }
        }
    }

    fun loadReferenceImageFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val bitmap = StudioMediaExporter.decodeScaledBitmapFromUri(context, uri, 1024)
            if (bitmap != null) {
                _imageState.update { it.copy(referenceBitmap = bitmap) }
                _feedbackMessage.value = "Reference photo loaded for AI editing."
            } else {
                _feedbackMessage.value = "Could not decode selected image."
            }
        }
    }

    fun clearReferenceImage() {
        _imageState.update { it.copy(referenceBitmap = null) }
    }

    fun loadCreationForEditingInPhotoStudio(prompt: String, localFilePath: String?) {
        updateImagePrompt(prompt)
        if (localFilePath.isNullOrBlank()) {
            clearReferenceImage()
            return
        }
        viewModelScope.launch {
            val bitmap = StudioMediaExporter.decodeBitmapFromPath(localFilePath, maxDimension = 1024)
            if (bitmap != null) {
                _imageState.update { it.copy(referenceBitmap = bitmap) }
                _feedbackMessage.value = "Loaded photo & prompt for editing in Photo Studio."
            } else {
                clearReferenceImage()
            }
        }
    }

    fun enhanceImagePrompt() {
        if (!checkGuestGate(GuestFeatureType.PHOTO)) return
        val current = _imageState.value
        if (current.prompt.isBlank() || current.enhancingPrompt) return
        viewModelScope.launch {
            _imageState.update { it.copy(enhancingPrompt = true) }
            try {
                val result = thirdPartyMediaAi.enhanceVisualPrompt(
                    rawPrompt = current.prompt,
                    stylePreset = current.selectedStyle,
                    aspectRatio = current.selectedAspectRatio,
                    target = PromptTarget.PHOTO
                )
                _imageState.update { it.copy(prompt = result.text, enhancingPrompt = false) }
                workspaceStore.saveImagePromptDraft(result.text)
                _feedbackMessage.value = "Prompt enhanced via 3P engine."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Prompt enhancement failed", e)
                _imageState.update { it.copy(enhancingPrompt = false) }
                _feedbackMessage.value = e.localizedMessage ?: "Prompt enhancement failed."
            }
        }
    }

    fun generateImage(
        context: Context,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH,
        isRegenerate: Boolean = false
    ) {
        if (!checkGuestGate(GuestFeatureType.PHOTO)) return
        val current = _imageState.value
        val trimmed = current.prompt.trim()
        if (trimmed.isEmpty()) {
            _imageState.update { it.copy(genState = ImageGenUiState.Error("Enter a visual prompt first.")) }
            return
        }

        viewModelScope.launch {
            _imageState.update {
                it.copy(
                    genState = ImageGenUiState.Loading(
                        if (current.smartResearchEnabled && current.referenceBitmap == null) {
                            "Researching visual references & planning original artwork…"
                        } else {
                            "Generating original artwork…"
                        }
                    )
                )
            }
            try {
                var analysis: SmartReferenceAnalysis? = null
                if (current.smartResearchEnabled && current.referenceBitmap == null) {
                    val expectedSig = buildSignature(
                        trimmed,
                        current.selectedStyle,
                        current.creativeFreedom,
                        current.referenceCount
                    )
                    val existingReady = current.researchState as? ReferenceResearchUiState.Ready
                    analysis = if (existingReady != null && existingReady.promptSignature == expectedSig && existingReady.analysis != null) {
                        existingReady.analysis
                    } else {
                        executeSmartReferenceResearch(
                            userPrompt = trimmed,
                            stylePreset = current.selectedStyle,
                            aspectRatio = current.selectedAspectRatio,
                            creativeFreedom = current.creativeFreedom,
                            referenceCount = current.referenceCount,
                            isVideo = false,
                            onStateUpdate = { next -> _imageState.update { it.copy(researchState = next) } }
                        )
                    }
                }

                _imageState.update {
                    it.copy(
                        genState = ImageGenUiState.Loading(
                            if (isRegenerate) "Regenerating a fresh original variation…"
                            else "Creating original ${current.selectedStyle} artwork…"
                        )
                    )
                }

                val variationSuffix = if (isRegenerate) {
                    " Create a distinct fresh original composition and camera angle variation while preserving the user's exact request."
                } else {
                    ""
                }

                val fullPrompt = if (analysis != null) {
                    buildString {
                        append(analysis.synthesizedOriginalPrompt)
                        append(" Requested style: ${current.selectedStyle}.")
                        append(" Priority user vision: $trimmed.")
                        append(" Create an original, sharp, distortion-free composition without copying any reference directly.")
                        append(variationSuffix)
                    }
                } else {
                    "$trimmed. Visual style: ${current.selectedStyle}. Creative freedom: ${current.creativeFreedom.wireValue}. High clarity, balanced lighting, crisp detail, zero distortion.$variationSuffix"
                }

                val generatedResult = thirdPartyMediaAi.generateImage(
                    prompt = fullPrompt,
                    aspectRatio = current.selectedAspectRatio,
                    resolution = current.selectedResolution,
                    engine = current.selectedEngine,
                    referenceBitmap = current.referenceBitmap
                )
                val bitmap = generatedResult.bitmap
                val cachedFile = StudioMediaExporter.saveBitmapToAppStorage(
                    context = context,
                    bitmap = bitmap,
                    prefix = "suyog_img"
                )
                val validated = StudioMediaExporter.validateImageFile(cachedFile)
                    ?: throw IllegalStateException("Generated image file failed validation. Please retry.")

                _imageState.update {
                    it.copy(
                        genState = ImageGenUiState.Success(
                            bitmap = bitmap,
                            localFilePath = cachedFile.absolutePath,
                            usedPrompt = fullPrompt,
                            resolution = current.selectedResolution,
                            validatedInfo = validated,
                            engineLabel = generatedResult.engineLabel
                        )
                    )
                }

                repository.saveCreation(
                    type = CreationType.IMAGE,
                    title = trimmed.take(64),
                    prompt = trimmed,
                    enhancedPrompt = fullPrompt,
                    aspectRatio = current.selectedAspectRatio,
                    stylePreset = "${current.selectedStyle} · ${validated.resolutionLabel}",
                    status = CreationStatus.READY,
                    localFilePath = cachedFile.absolutePath,
                    modelUsed = generatedResult.engineLabel
                ).onFailure { err ->
                    _feedbackMessage.value = FirestoreErrorHandler.toUserMessage(err, "saving creation record")
                }
                recordGuestFeatureUse(GuestFeatureType.PHOTO)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Third-party image generation failed", e)
                val cleanMessage = ThirdPartyMediaAiService.formatThirdPartyMediaError(e, preferredLanguage)
                _imageState.update {
                    it.copy(
                        genState = ImageGenUiState.Error(
                            message = cleanMessage,
                            isQuotaError = false
                        )
                    )
                }
            }
        }
    }

    fun exportCurrentImageToGallery(context: Context) {
        val success = _imageState.value.genState as? ImageGenUiState.Success ?: return
        if (success.validatedInfo == null) {
            _feedbackMessage.value = "Photo validation is incomplete. Please regenerate before downloading."
            return
        }
        viewModelScope.launch {
            StudioMediaExporter.exportPngToGallery(
                context = context,
                bitmap = success.bitmap,
                displayTitle = _imageState.value.prompt.ifBlank { "suyog_artwork" }
            ).onSuccess {
                _feedbackMessage.value = "Saved ${success.validatedInfo.resolutionLabel} PNG to Gallery → Pictures/SuyogAiStudio"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save PNG to gallery."
            }
        }
    }

    fun downloadImageFileToGallery(context: Context, filePath: String, title: String) {
        viewModelScope.launch {
            val file = File(filePath)
            val validated = StudioMediaExporter.validateImageFile(file)
            if (validated == null) {
                _feedbackMessage.value = "Image file could not be validated on this device."
                return@launch
            }
            StudioMediaExporter.exportImageFileToGallery(
                context = context,
                sourceFile = file,
                displayTitle = title
            ).onSuccess {
                _feedbackMessage.value = "Photo (${validated.resolutionLabel}) downloaded to Gallery → Pictures/SuyogAiStudio"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to download photo to gallery."
            }
        }
    }

    fun exportBitmapToGallery(context: Context, bitmap: Bitmap, title: String) {
        viewModelScope.launch {
            StudioMediaExporter.exportPngToGallery(
                context = context,
                bitmap = bitmap,
                displayTitle = title
            ).onSuccess {
                _feedbackMessage.value = "Photo downloaded to Gallery → Pictures/SuyogAiStudio"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to download photo to gallery."
            }
        }
    }

    fun sendGeneratedImageToVideoStudio() {
        val success = _imageState.value.genState as? ImageGenUiState.Success ?: return
        val basePrompt = _imageState.value.prompt.trim()
        _videoState.update { current ->
            val nextScenes = current.storyboard?.scenes ?: emptyList()
            val updatedBitmaps = current.sceneBitmaps.toMutableMap().apply {
                put(0, success.bitmap)
            }
            current.copy(
                concept = current.concept.ifBlank { basePrompt },
                sceneBitmaps = updatedBitmaps,
                failedSceneErrors = current.failedSceneErrors - 0,
                storyboard = if (nextScenes.isEmpty()) null else current.storyboard
            )
        }
        _feedbackMessage.value = "Artwork staged as Shot 01 in Video Studio."
    }

    // --- VIDEO STUDIO & NATIVE MP4 ENGINE ---

    fun updateVideoConcept(value: String) {
        _videoState.update { it.copy(concept = value) }
        saveVideoDraftJob?.cancel()
        if (value.isEmpty()) {
            workspaceStore.saveVideoConceptDraft("")
        } else {
            saveVideoDraftJob = viewModelScope.launch {
                delay(400L)
                workspaceStore.saveVideoConceptDraft(value)
            }
        }
    }

    fun updateVideoAspectRatio(option: AspectRatioOption) {
        _videoState.update { it.copy(selectedAspectRatio = option) }
    }

    fun updateVideoStyle(style: String) {
        _videoState.update { it.copy(selectedStyle = style) }
    }

    fun updateVideoEngine(engine: ThirdPartyImageEngine) {
        _videoState.update { it.copy(selectedEngine = engine) }
    }

    fun updateVideoQuality(quality: VideoQualityOption) {
        _videoState.update { it.copy(videoQuality = quality) }
    }

    fun updateVideoDurationTarget(target: VideoDurationTarget) {
        _videoState.update {
            it.copy(
                durationTarget = target,
                sceneCount = target.sceneCount
            )
        }
    }

    fun updateVideoSceneCount(count: Int) {
        _videoState.update { it.copy(sceneCount = count.coerceIn(3, 12)) }
    }

    fun toggleVideoCaptions(enabled: Boolean) {
        _videoState.update { it.copy(includeCaptions = enabled) }
    }

    fun toggleVideoVoiceover(enabled: Boolean) {
        _videoState.update { it.copy(includeVoiceover = enabled) }
    }

    fun toggleVideoSmartResearch(enabled: Boolean) {
        _videoState.update {
            it.copy(
                smartResearchEnabled = enabled,
                researchState = if (!enabled) ReferenceResearchUiState.Idle else it.researchState
            )
        }
    }

    fun updateVideoReferenceCount(count: Int) {
        _videoState.update { it.copy(referenceCount = count.coerceIn(3, 5)) }
    }

    fun updateVideoCreativeFreedom(level: CreativeFreedomLevel) {
        _videoState.update { it.copy(creativeFreedom = level) }
    }

    fun researchVideoReferences() {
        val current = _videoState.value
        val trimmed = current.concept.trim()
        if (trimmed.isEmpty()) {
            _feedbackMessage.value = "Enter a video prompt first to research references."
            return
        }
        viewModelScope.launch {
            val analysis = executeSmartReferenceResearch(
                userPrompt = trimmed,
                stylePreset = current.selectedStyle,
                aspectRatio = current.selectedAspectRatio,
                creativeFreedom = current.creativeFreedom,
                referenceCount = current.referenceCount,
                isVideo = true,
                onStateUpdate = { next -> _videoState.update { it.copy(researchState = next) } }
            )
            if (analysis != null) {
                _feedbackMessage.value = "Video visual research ready (${analysis.relevantIndices.size} relevant refs analyzed)."
            }
        }
    }

    fun updateSceneCaption(sceneIndex: Int, caption: String) {
        _videoState.update { current ->
            val board = current.storyboard ?: return@update current
            val updated = board.scenes.mapIndexed { idx, scene ->
                if (idx == sceneIndex) scene.copy(caption = caption) else scene
            }
            current.copy(storyboard = board.copy(scenes = updated))
        }
    }

    fun cycleSceneMotion(sceneIndex: Int) {
        _videoState.update { current ->
            val board = current.storyboard ?: return@update current
            val motions = CameraMotion.entries
            val updated = board.scenes.mapIndexed { idx, scene ->
                if (idx == sceneIndex) {
                    val next = motions[(motions.indexOf(scene.cameraMotion) + 1) % motions.size]
                    scene.copy(cameraMotion = next)
                } else scene
            }
            current.copy(storyboard = board.copy(scenes = updated))
        }
    }

    private fun composeConsistentScenePrompt(
        board: VideoStoryboard,
        scene: StoryboardScene,
        stylePreset: String,
        analysis: SmartReferenceAnalysis?
    ): String = buildString {
        append(scene.visualPrompt)
        append(" Style: $stylePreset.")
        if (board.characterBible.isNotBlank()) {
            append(" Strict character & wardrobe consistency: ${board.characterBible}.")
        }
        if (board.visualStyleGuide.isNotBlank()) {
            append(" World & lighting consistency: ${board.visualStyleGuide}.")
        }
        if (analysis != null && analysis.consistencyGuide.isNotBlank()) {
            append(" Visual continuity: ${analysis.consistencyGuide}.")
        }
        append(" Crisp cinematic detail, anatomically accurate, original artwork.")
    }

    private suspend fun resolveVideoReferenceAnalysis(current: VideoStudioUiModel, trimmedConcept: String): SmartReferenceAnalysis? {
        if (!current.smartResearchEnabled) return null
        val expectedSig = buildSignature(
            trimmedConcept,
            current.selectedStyle,
            current.creativeFreedom,
            current.referenceCount
        )
        val existingReady = current.researchState as? ReferenceResearchUiState.Ready
        if (existingReady != null && existingReady.promptSignature == expectedSig && existingReady.analysis != null) {
            return existingReady.analysis
        }
        return executeSmartReferenceResearch(
            userPrompt = trimmedConcept,
            stylePreset = current.selectedStyle,
            aspectRatio = current.selectedAspectRatio,
            creativeFreedom = current.creativeFreedom,
            referenceCount = current.referenceCount,
            isVideo = true,
            onStateUpdate = { next -> _videoState.update { it.copy(researchState = next) } }
        )
    }

    fun directStoryboard(preferredLanguage: AppLanguage = AppLanguage.ENGLISH) {
        if (!checkGuestGate(GuestFeatureType.VIDEO)) return
        val current = _videoState.value
        val trimmed = current.concept.trim()
        if (trimmed.isEmpty()) {
            _videoState.update {
                it.copy(pipelineState = VideoPipelineUiState.Error("Enter a video concept to direct a storyboard."))
            }
            return
        }

        viewModelScope.launch {
            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.DirectingStoryboard(
                        if (current.smartResearchEnabled) {
                            "Researching visual references & directing ${current.durationTarget.sceneCount} scenes…"
                        } else {
                            "Directing ${current.durationTarget.sceneCount}-scene storyboard (~${current.durationTarget.targetSeconds}s)…"
                        }
                    ),
                    failedSceneErrors = emptyMap()
                )
            }
            try {
                val analysis = resolveVideoReferenceAnalysis(current, trimmed)
                _videoState.update {
                    it.copy(
                        pipelineState = VideoPipelineUiState.DirectingStoryboard(
                            "Building character-consistent ${current.durationTarget.sceneCount}-scene storyboard…"
                        )
                    )
                }
                val (storyboard, _) = thirdPartyMediaAi.generateVideoStoryboard(
                    concept = trimmed,
                    stylePreset = current.selectedStyle,
                    sceneCount = current.durationTarget.sceneCount,
                    aspectRatio = current.selectedAspectRatio,
                    preferredLanguage = preferredLanguage,
                    secondsPerScene = current.durationTarget.secondsPerScene,
                    creativeFreedom = current.creativeFreedom,
                    referenceAnalysis = analysis
                )
                _videoState.update {
                    it.copy(
                        storyboard = storyboard,
                        failedSceneErrors = emptyMap(),
                        pipelineState = VideoPipelineUiState.Idle
                    )
                }
                _feedbackMessage.value = "Storyboard ready (${storyboard.scenes.size} scenes, ~${storyboard.totalDurationSeconds}s)."
            } catch (e: TimeoutCancellationException) {
                _videoState.update {
                    it.copy(pipelineState = VideoPipelineUiState.Error("Storyboard generation timed out. Please retry."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Storyboard direction failed", e)
                _videoState.update {
                    it.copy(
                        pipelineState = VideoPipelineUiState.Error(
                            e.localizedMessage ?: "Failed to generate storyboard."
                        )
                    )
                }
            }
        }
    }

    /**
     * One-tap automated Smart Reference video pipeline:
     * 1. Researches licensed references & computes Smart AI Decision (when enabled)
     * 2. Generates character-consistent storyline & storyboard (up to 60s / 12 shots)
     * 3. Generates consistent original frames using Scene 1 continuity guidance
     * 4. Renders H.264 MP4 at chosen quality + optional voiceover narration + validates output file
     */
    fun autoCreateVideoReel(
        context: Context,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH
    ) {
        if (!checkGuestGate(GuestFeatureType.VIDEO)) return
        val current = _videoState.value
        val trimmed = current.concept.trim()
        if (trimmed.isEmpty()) {
            _videoState.update {
                it.copy(pipelineState = VideoPipelineUiState.Error("Enter a video concept to auto-generate your reel."))
            }
            return
        }

        viewModelScope.launch {
            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.DirectingStoryboard(
                        if (current.smartResearchEnabled) {
                            "Researching visual references & planning storyline…"
                        } else {
                            "Creating ${current.durationTarget.sceneCount}-scene storyboard (~${current.durationTarget.targetSeconds}s)…"
                        }
                    ),
                    failedSceneErrors = emptyMap()
                )
            }
            val analysis = try {
                resolveVideoReferenceAnalysis(current, trimmed)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.DirectingStoryboard(
                        "Directing consistent ${current.durationTarget.sceneCount}-scene storyline…"
                    )
                )
            }

            val storyboard = try {
                val board = if (!current.smartResearchEnabled && analysis == null) {
                    // Instant zero-latency storyboard (<5ms) so full AI video generation finishes in <=10s
                    ThirdPartyMediaAiService.buildDeterministicStoryboard(
                        concept = trimmed,
                        stylePreset = current.selectedStyle,
                        sceneCount = current.durationTarget.sceneCount,
                        secondsPerScene = current.durationTarget.secondsPerScene,
                        preferredLanguage = preferredLanguage
                    )
                } else {
                    thirdPartyMediaAi.generateVideoStoryboard(
                        concept = trimmed,
                        stylePreset = current.selectedStyle,
                        sceneCount = current.durationTarget.sceneCount,
                        aspectRatio = current.selectedAspectRatio,
                        preferredLanguage = preferredLanguage,
                        secondsPerScene = current.durationTarget.secondsPerScene,
                        creativeFreedom = current.creativeFreedom,
                        referenceAnalysis = analysis
                    ).first
                }
                _videoState.update {
                    it.copy(
                        storyboard = board,
                        sceneBitmaps = emptyMap(),
                        failedSceneErrors = emptyMap()
                    )
                }
                board
            } catch (e: TimeoutCancellationException) {
                _videoState.update {
                    it.copy(pipelineState = VideoPipelineUiState.Error("Storyboard generation timed out. Please retry."))
                }
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto video storyboard failed", e)
                _videoState.update {
                    it.copy(
                        pipelineState = VideoPipelineUiState.Error(
                            e.localizedMessage ?: "Failed to create video script."
                        )
                    )
                }
                return@launch
            }

            val generatedBitmaps = ConcurrentHashMap<Int, Bitmap>()
            val failures = ConcurrentHashMap<Int, String>()
            val completedCount = AtomicInteger(0)
            val totalScenes = storyboard.scenes.size
            val reelBaseSeed = (trimmed.hashCode().and(0x7FFFFFFF) % 800_000) + 10_000
            val concurrencyGate = Semaphore(permits = 4)

            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.GeneratingFrames(1, totalScenes),
                    failedSceneErrors = emptyMap()
                )
            }

            // Generate up to 4 consistent 3P cinematic scene frames IN PARALLEL (~5–9s total!)
            coroutineScope {
                storyboard.scenes.mapIndexed { index, scene ->
                    async {
                        concurrencyGate.withPermit {
                            try {
                                val scenePrompt = composeConsistentScenePrompt(
                                    board = storyboard,
                                    scene = scene,
                                    stylePreset = current.selectedStyle,
                                    analysis = analysis
                                )
                                val frameResult = thirdPartyMediaAi.generateImage(
                                    prompt = scenePrompt,
                                    aspectRatio = current.selectedAspectRatio,
                                    resolution = ImageResolutionOption.SIZE_1K,
                                    engine = current.selectedEngine,
                                    continuitySeed = reelBaseSeed + index * 13,
                                    fastVideoMode = true
                                )
                                val bitmap = frameResult.bitmap
                                generatedBitmaps[index] = bitmap
                                val done = completedCount.incrementAndGet()
                                _videoState.update {
                                    it.copy(
                                        sceneBitmaps = it.sceneBitmaps + (index to bitmap),
                                        failedSceneErrors = it.failedSceneErrors - index,
                                        pipelineState = VideoPipelineUiState.GeneratingFrames(
                                            done.coerceAtMost(totalScenes),
                                            totalScenes
                                        )
                                    )
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.e(TAG, "Auto video 3P scene ${index + 1} failed", e)
                                val cleanReason = ThirdPartyMediaAiService.formatThirdPartyMediaError(e, preferredLanguage)
                                failures[index] = cleanReason
                                val done = completedCount.incrementAndGet()
                                _videoState.update {
                                    it.copy(
                                        failedSceneErrors = it.failedSceneErrors + (index to cleanReason),
                                        pipelineState = VideoPipelineUiState.GeneratingFrames(
                                            done.coerceAtMost(totalScenes),
                                            totalScenes
                                        )
                                    )
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            val readyInputs = storyboard.scenes.mapIndexedNotNull { idx, scene ->
                generatedBitmaps[idx]?.let { RenderSceneInput(scene = scene, bitmap = it) }
            }
            if (readyInputs.isEmpty()) {
                _videoState.update {
                    it.copy(
                        pipelineState = VideoPipelineUiState.Error(
                            message = failures.values.firstOrNull()
                                ?: "Could not generate scene frames. Tap Retry or pick gallery photos.",
                            isQuotaError = false
                        )
                    )
                }
                return@launch
            }

            encodeAndValidateMp4(
                context = context,
                board = storyboard,
                readyInputs = readyInputs,
                current = _videoState.value,
                preferredLanguage = preferredLanguage,
                partialFailureCount = failures.size
            )
        }
    }

    fun attachScenePhotoFromUri(context: Context, sceneIndex: Int, uri: Uri) {
        viewModelScope.launch {
            val bitmap = StudioMediaExporter.decodeScaledBitmapFromUri(context, uri, 1280)
            if (bitmap != null) {
                _videoState.update { current ->
                    current.copy(
                        sceneBitmaps = current.sceneBitmaps + (sceneIndex to bitmap),
                        failedSceneErrors = current.failedSceneErrors - sceneIndex,
                        pipelineState = if (current.pipelineState is VideoPipelineUiState.Error) {
                            VideoPipelineUiState.Idle
                        } else current.pipelineState
                    )
                }
                _feedbackMessage.value = "Photo attached to Shot ${sceneIndex + 1}."
            } else {
                _feedbackMessage.value = "Could not load selected photo."
            }
        }
    }

    /**
     * Imports 1–12 user-selected photos from the zero-permission Android Photo Picker,
     * attaches them across storyboard scenes (auto-building a multi-scene storyboard if needed),
     * and optionally renders the animated MP4 reel immediately.
     */
    fun importMultiPhotosForReel(
        context: Context,
        uris: List<Uri>,
        autoRenderMp4: Boolean = true,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH
    ) {
        if (uris.isEmpty()) return
        if (!checkGuestGate(GuestFeatureType.VIDEO)) return
        viewModelScope.launch {
            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.DirectingStoryboard(
                        "Preparing ${uris.size} photo(s) for your MP4 reel…"
                    ),
                    failedSceneErrors = emptyMap()
                )
            }
            val decodedBitmaps = mutableListOf<Bitmap>()
            for (uri in uris.take(12)) {
                val bmp = StudioMediaExporter.decodeScaledBitmapFromUri(context, uri, 1280)
                if (bmp != null) decodedBitmaps.add(bmp)
            }
            if (decodedBitmaps.isEmpty()) {
                _videoState.update {
                    it.copy(pipelineState = VideoPipelineUiState.Error("Could not decode the selected photos."))
                }
                return@launch
            }

            val current = _videoState.value
            val motions = CameraMotion.entries
            val existingBoard = current.storyboard
            val baseConcept = current.concept.trim()
            val secPerScene = current.durationTarget.secondsPerScene

            val updatedBoard = if (existingBoard != null && existingBoard.scenes.isNotEmpty()) {
                val baseScenes = existingBoard.scenes.toMutableList()
                while (baseScenes.size < decodedBitmaps.size) {
                    val idx = baseScenes.size
                    baseScenes.add(
                        StoryboardScene(
                            sceneNumber = idx + 1,
                            title = "Scene ${idx + 1}",
                            visualPrompt = baseConcept.ifBlank { "Photo reel scene ${idx + 1}" },
                            caption = "",
                            cameraMotion = motions[idx % motions.size],
                            durationSeconds = secPerScene
                        )
                    )
                }
                existingBoard.copy(scenes = baseScenes)
            } else {
                val scenes = decodedBitmaps.indices.map { idx ->
                    StoryboardScene(
                        sceneNumber = idx + 1,
                        title = "Scene ${idx + 1}",
                        visualPrompt = baseConcept.ifBlank { "Custom photo scene ${idx + 1}" },
                        caption = if (idx == 0 && baseConcept.isNotBlank()) baseConcept.take(64) else "",
                        cameraMotion = motions[idx % motions.size],
                        durationSeconds = secPerScene
                    )
                }
                VideoStoryboard(
                    title = baseConcept.ifBlank { "My Photo Reel" }.take(64),
                    styleSummary = "${decodedBitmaps.size} photos · ${current.selectedStyle}",
                    scenes = scenes
                )
            }

            val updatedBitmaps = current.sceneBitmaps.toMutableMap()
            decodedBitmaps.forEachIndexed { idx, bmp ->
                updatedBitmaps[idx] = bmp
            }

            _videoState.update {
                it.copy(
                    storyboard = updatedBoard,
                    sceneBitmaps = updatedBitmaps,
                    failedSceneErrors = emptyMap(),
                    pipelineState = VideoPipelineUiState.Idle
                )
            }

            if (autoRenderMp4) {
                renderStoryboardToMp4(context, preferredLanguage)
            } else {
                _feedbackMessage.value = "Loaded ${decodedBitmaps.size} photo(s) into storyboard."
            }
        }
    }

    fun generateAiFrameForScene(
        sceneIndex: Int,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH
    ) {
        if (!checkGuestGate(GuestFeatureType.VIDEO)) return
        val current = _videoState.value
        val board = current.storyboard ?: return
        val scene = board.scenes.getOrNull(sceneIndex) ?: return
        val analysis = (current.researchState as? ReferenceResearchUiState.Ready)?.analysis

        viewModelScope.launch {
            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.GeneratingFrames(sceneIndex + 1, board.scenes.size),
                    failedSceneErrors = it.failedSceneErrors - sceneIndex
                )
            }
            try {
                val prompt = composeConsistentScenePrompt(
                    board = board,
                    scene = scene,
                    stylePreset = current.selectedStyle,
                    analysis = analysis
                )
                val seed = (board.title.hashCode().and(0x7FFFFFFF) % 800_000) + 10_000 + sceneIndex * 13
                val result = thirdPartyMediaAi.generateImage(
                    prompt = prompt,
                    aspectRatio = current.selectedAspectRatio,
                    resolution = ImageResolutionOption.SIZE_1K,
                    engine = current.selectedEngine,
                    continuitySeed = seed
                )
                _videoState.update {
                    it.copy(
                        sceneBitmaps = it.sceneBitmaps + (sceneIndex to result.bitmap),
                        failedSceneErrors = it.failedSceneErrors - sceneIndex,
                        pipelineState = VideoPipelineUiState.Idle
                    )
                }
                _feedbackMessage.value = "Generated Shot ${sceneIndex + 1} via ${result.engineLabel}."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "3P AI scene frame generation failed", e)
                val cleanErr = ThirdPartyMediaAiService.formatThirdPartyMediaError(e, preferredLanguage)
                _videoState.update {
                    it.copy(
                        failedSceneErrors = it.failedSceneErrors + (sceneIndex to cleanErr),
                        pipelineState = VideoPipelineUiState.Error(
                            message = cleanErr,
                            isQuotaError = false
                        )
                    )
                }
            }
        }
    }

    /**
     * Generates AI frames ONLY for missing scenes (or only failed scenes when [onlyFailed] is true),
     * preserving already-succeeded scene frames so successful work is never regenerated unnecessarily.
     */
    fun generateAllMissingAiFrames(
        onlyFailed: Boolean = false,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH
    ) {
        if (!checkGuestGate(GuestFeatureType.VIDEO)) return
        val current = _videoState.value
        val board = current.storyboard ?: return
        val analysis = (current.researchState as? ReferenceResearchUiState.Ready)?.analysis
        val targetIndices = board.scenes.indices.filter { index ->
            val alreadySucceeded = current.sceneBitmaps.containsKey(index)
            if (alreadySucceeded) false
            else if (onlyFailed) current.failedSceneErrors.containsKey(index)
            else true
        }
        if (targetIndices.isEmpty()) {
            _feedbackMessage.value = "All scenes already have frames ready."
            return
        }

        viewModelScope.launch {
            val succeededCount = AtomicInteger(0)
            val completedCount = AtomicInteger(0)
            val failures = ConcurrentHashMap<Int, String>()
            val baseSeed = (board.title.hashCode().and(0x7FFFFFFF) % 800_000) + 10_000
            val concurrencyGate = Semaphore(permits = 4)

            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.GeneratingFrames(1, targetIndices.size)
                )
            }

            coroutineScope {
                targetIndices.map { index ->
                    async {
                        concurrencyGate.withPermit {
                            val scene = board.scenes[index]
                            try {
                                val prompt = composeConsistentScenePrompt(
                                    board = board,
                                    scene = scene,
                                    stylePreset = current.selectedStyle,
                                    analysis = analysis
                                )
                                val frameResult = thirdPartyMediaAi.generateImage(
                                    prompt = prompt,
                                    aspectRatio = current.selectedAspectRatio,
                                    resolution = ImageResolutionOption.SIZE_1K,
                                    engine = current.selectedEngine,
                                    continuitySeed = baseSeed + index * 13,
                                    fastVideoMode = true
                                )
                                succeededCount.incrementAndGet()
                                val done = completedCount.incrementAndGet()
                                _videoState.update {
                                    it.copy(
                                        sceneBitmaps = it.sceneBitmaps + (index to frameResult.bitmap),
                                        failedSceneErrors = it.failedSceneErrors - index,
                                        pipelineState = VideoPipelineUiState.GeneratingFrames(
                                            done.coerceAtMost(targetIndices.size),
                                            targetIndices.size
                                        )
                                    )
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.e(TAG, "Scene ${index + 1} 3P AI frame failed", e)
                                val cleanReason = ThirdPartyMediaAiService.formatThirdPartyMediaError(e, preferredLanguage)
                                failures[index] = cleanReason
                                val done = completedCount.incrementAndGet()
                                _videoState.update {
                                    it.copy(
                                        failedSceneErrors = it.failedSceneErrors + (index to cleanReason),
                                        pipelineState = VideoPipelineUiState.GeneratingFrames(
                                            done.coerceAtMost(targetIndices.size),
                                            targetIndices.size
                                        )
                                    )
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            val totalSucceeded = succeededCount.get()
            if (failures.isEmpty()) {
                _videoState.update { it.copy(pipelineState = VideoPipelineUiState.Idle) }
                _feedbackMessage.value = "Generated $totalSucceeded consistent 3P scene frame(s). Ready to combine MP4."
            } else {
                _videoState.update {
                    it.copy(
                        pipelineState = VideoPipelineUiState.Error(
                            message = "${failures.size} shot(s) failed while $totalSucceeded succeeded. Tap Retry Failed Scenes or switch 3P engine.",
                            isQuotaError = false
                        )
                    )
                }
            }
        }
    }

    fun renderStoryboardToMp4(
        context: Context,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH
    ) {
        if (!checkGuestGate(GuestFeatureType.VIDEO)) return
        val current = _videoState.value
        val board = current.storyboard
        if (board == null) {
            _videoState.update {
                it.copy(pipelineState = VideoPipelineUiState.Error("Generate a storyboard first before rendering MP4."))
            }
            return
        }

        val readyInputs = board.scenes.mapIndexedNotNull { idx, scene ->
            val bmp = current.sceneBitmaps[idx]
            if (bmp != null) RenderSceneInput(scene = scene, bitmap = bmp) else null
        }

        if (readyInputs.isEmpty()) {
            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.Error(
                        "Attach or generate at least one scene frame before rendering your MP4."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            encodeAndValidateMp4(
                context = context,
                board = board,
                readyInputs = readyInputs,
                current = current,
                preferredLanguage = preferredLanguage,
                partialFailureCount = 0
            )
        }
    }

    private suspend fun encodeAndValidateMp4(
        context: Context,
        board: VideoStoryboard,
        readyInputs: List<RenderSceneInput>,
        current: VideoStudioUiModel,
        preferredLanguage: AppLanguage,
        partialFailureCount: Int
    ) {
        _videoState.update { it.copy(pipelineState = VideoPipelineUiState.RenderingMp4(0.02f)) }
        try {
            val outFile = StudioMediaExporter.createAppVideoFile(context, "suyog_reel")
            Mp4VideoEncoder.encodeStoryboardToMp4(
                scenes = readyInputs,
                aspectRatio = current.selectedAspectRatio,
                outputFile = outFile,
                includeCaptions = current.includeCaptions,
                videoQuality = current.videoQuality,
                onProgress = { pct ->
                    val scaled = if (current.includeVoiceover) pct * 0.88f else pct * 0.96f
                    _videoState.update { it.copy(pipelineState = VideoPipelineUiState.RenderingMp4(scaled)) }
                }
            )

            // Optional on-device voiceover synthesis & AAC track muxing
            var voiceoverAttached = false
            if (current.includeVoiceover) {
                val narrationScript = readyInputs
                    .mapNotNull { it.scene.caption.trim().takeIf(String::isNotBlank) }
                    .joinToString(". ")
                if (narrationScript.isNotBlank()) {
                    _videoState.update { it.copy(pipelineState = VideoPipelineUiState.RenderingMp4(0.92f)) }
                    voiceoverAttached = VoiceoverTrackMuxer.attachVoiceoverToMp4(
                        context = context,
                        videoOnlyFile = outFile,
                        narrationScript = narrationScript,
                        language = preferredLanguage
                    )
                }
            }

            val validated = StudioMediaExporter.validateVideoFile(outFile)
                ?: throw IllegalStateException("Rendered MP4 failed integrity verification. Please retry.")

            val durationSec = ((validated.durationMs + 500L) / 1000L).toInt()
                .coerceAtLeast(readyInputs.sumOf { it.scene.durationSeconds })

            _videoState.update {
                it.copy(
                    lastRenderedMp4Path = outFile.absolutePath,
                    lastValidatedVideoInfo = validated,
                    pipelineState = VideoPipelineUiState.Rendered(
                        mp4FilePath = outFile.absolutePath,
                        durationSeconds = durationSec,
                        validatedInfo = validated
                    )
                )
            }

            repository.saveCreation(
                type = CreationType.VIDEO,
                title = board.title,
                prompt = current.concept.ifBlank { board.title },
                enhancedPrompt = board.styleSummary,
                aspectRatio = current.selectedAspectRatio,
                stylePreset = "${current.selectedStyle} · ${validated.resolutionLabel}",
                status = CreationStatus.READY,
                localFilePath = outFile.absolutePath,
                durationSeconds = durationSec,
                sceneCount = readyInputs.size,
                sceneSummaries = readyInputs.map { "${it.scene.title}: ${it.scene.caption}" },
                modelUsed = "3P Unlimited (${current.selectedEngine.labelEn}) + Native MP4"
            ).onFailure { err ->
                _feedbackMessage.value = FirestoreErrorHandler.toUserMessage(err, "saving video record")
            }

            val audioNote = when {
                current.includeVoiceover && voiceoverAttached -> " with voiceover audio"
                current.includeVoiceover && !voiceoverAttached -> " (voiceover unavailable on device)"
                else -> ""
            }
            _feedbackMessage.value = if (partialFailureCount == 0) {
                "Verified ${validated.resolutionLabel} MP4 ready (${durationSec}s)$audioNote."
            } else {
                "MP4 rendered (${validated.resolutionLabel}) with ${readyInputs.size}/${board.scenes.size} scenes. Tap Retry Failed Scenes to fill missing shots."
            }
            recordGuestFeatureUse(GuestFeatureType.VIDEO)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "MP4 rendering failed", e)
            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.Error(
                        "MP4 encoder error: ${e.localizedMessage ?: "Device encoder failed."}"
                    )
                )
            }
        }
    }

    fun downloadRenderedMp4(context: Context, mp4Path: String? = null, title: String? = null) {
        val path = mp4Path ?: _videoState.value.lastRenderedMp4Path ?: return
        val file = File(path)
        viewModelScope.launch {
            val validated = StudioMediaExporter.validateVideoFile(file)
            if (validated == null) {
                _feedbackMessage.value = "Rendered MP4 could not be verified on this device. Please render again."
                return@launch
            }
            StudioMediaExporter.exportMp4ToGallery(
                context = context,
                sourceFile = file,
                displayTitle = title ?: _videoState.value.storyboard?.title ?: "suyog_ai_reel"
            ).onSuccess {
                _feedbackMessage.value = "Video (${validated.resolutionLabel} · ${validated.fileSizeLabel}) downloaded to Gallery → Movies/SuyogAiStudio"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to download MP4."
            }
        }
    }

    companion object {
        fun provideFactory(
            repository: StudioRepository,
            thirdPartyMediaAi: ThirdPartyMediaAiService,
            workspaceStore: WorkspaceStateStorage,
            isGuestMode: Boolean = false,
            guestQuotaManager: GuestQuotaManager? = null,
            referenceSearchService: VisualReferenceSearchService = VisualReferenceSearchService()
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MediaStudioViewModel(
                    repository = repository,
                    thirdPartyMediaAi = thirdPartyMediaAi,
                    workspaceStore = workspaceStore,
                    isGuestMode = isGuestMode,
                    guestQuotaManager = guestQuotaManager,
                    referenceSearchService = referenceSearchService
                )
            }
        }
    }
}
