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
import com.example.ai.AIOrchestrator
import com.example.ai.AIType
import com.example.core.FirestoreErrorHandler
import com.example.data.ai.GeminiAiService
import com.example.data.ai.ThirdPartyMediaAiService
import com.example.data.ai.Veo3VideoApiService
import com.example.data.ai.intelligence.AiGenerationRouter
import com.example.data.ai.intelligence.ChatPerformanceOptimizer
import com.example.data.ai.intelligence.GenerationJobRecord
import com.example.data.ai.intelligence.GenerationJobStatus
import com.example.data.ai.intelligence.GenerationJobType
import com.example.data.ai.intelligence.ImageIntelligenceEngine
import com.example.data.ai.intelligence.ImageIntelligenceRequest
import com.example.data.ai.intelligence.PerformanceTelemetryTracker
import com.example.data.ai.intelligence.PromptDirectiveParser
import com.example.data.ai.intelligence.PromptIntelligenceEngine
import com.example.data.ai.intelligence.QualityCheckReport
import com.example.data.ai.intelligence.StructuredPromptPlan
import com.example.data.ai.intelligence.VideoIntelligenceEngine
import com.example.data.model.ImageSpeedMode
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
import com.example.data.model.VideoGenerationEngine
import com.example.data.model.VideoQualityOption
import com.example.data.model.VideoStoryboard
import com.example.data.model.VisualReferenceItem
import com.example.data.repository.StudioRepository
import com.example.data.research.ReferenceSearchResult
import com.example.data.research.VisualReferenceSearchService
import com.example.media.LocalGalleryPhotoEditor
import com.example.media.MoodSceneRenderer
import com.example.media.Mp4VideoEncoder
import com.example.media.RenderSceneInput
import com.example.media.StudioMediaExporter
import com.example.media.VoiceoverTrackMuxer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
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
        val engineLabel: String = "AI Studio HD",
        val qualityReport: QualityCheckReport? = null,
        val jobRecord: GenerationJobRecord? = null,
        val generationTimeMs: Long = 0L,
        val googleReferenceTitle: String? = null,
        val googleReferenceSummary: String? = null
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
    val negativePrompt: String = "",
    val enhancedPlanPreview: StructuredPromptPlan? = null,
    val qualityControlEnabled: Boolean = true,
    val speedMode: ImageSpeedMode = ImageSpeedMode.BALANCED,
    val selectedAspectRatio: AspectRatioOption = AspectRatioOption.SQUARE_1_1,
    val selectedResolution: ImageResolutionOption = ImageResolutionOption.SIZE_1K,
    val selectedStyle: String = StudioStylePresets.imagePresets.first(),
    val selectedEngine: ThirdPartyImageEngine = ThirdPartyImageEngine.AUTO,
    val googleReferenceSearchEnabled: Boolean = true,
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
    val negativePrompt: String = "",
    val enhancedPlanPreview: StructuredPromptPlan? = null,
    val enhancingConcept: Boolean = false,
    val activeVideoJob: GenerationJobRecord? = null,
    val selectedAspectRatio: AspectRatioOption = AspectRatioOption.LANDSCAPE_16_9,
    val selectedStyle: String = StudioStylePresets.videoPresets.first(),
    val selectedVideoEngine: VideoGenerationEngine = VideoGenerationEngine.GOOGLE_FLOW,
    val selectedEngine: ThirdPartyImageEngine = ThirdPartyImageEngine.AUTO,
    val videoQuality: VideoQualityOption = VideoQualityOption.RES_1K,
    val durationTarget: VideoDurationTarget = VideoDurationTarget.FAST_9S,
    val sceneCount: Int = VideoDurationTarget.FAST_9S.sceneCount,
    val includeCaptions: Boolean = true,
    val includeVoiceover: Boolean = true,
    val includeBgm: Boolean = true,
    val googleReferenceSearchEnabled: Boolean = true,
    val googleReferenceTitle: String? = null,
    val googleReferenceSummary: String? = null,
    val activeGoogleReference: com.example.data.research.GoogleSubjectReference? = null,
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
    private val geminiAiService: GeminiAiService = GeminiAiService(),
    private val isGuestMode: Boolean = false,
    private val guestQuotaManager: GuestQuotaManager? = null,
    private val referenceSearchService: VisualReferenceSearchService = VisualReferenceSearchService(),
    private val promptIntelligenceEngine: PromptIntelligenceEngine = PromptIntelligenceEngine(),
    private val imageIntelligenceEngine: ImageIntelligenceEngine = ImageIntelligenceEngine(
        promptEngine = promptIntelligenceEngine,
        mediaProvider = thirdPartyMediaAi
    ),
    private val videoIntelligenceEngine: VideoIntelligenceEngine = VideoIntelligenceEngine(
        promptEngine = promptIntelligenceEngine
    ),
    private val aiOrchestrator: AIOrchestrator? = null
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
    private var activeImageJob: Job? = null
    private var activeAsyncQcJob: Job? = null
    private var activeVideoJobCoroutine: Job? = null
    private var inFlightVideoConcept: String? = null

    fun updateImageSpeedMode(mode: ImageSpeedMode) {
        _imageState.update { it.copy(speedMode = mode) }
    }

    fun clearGuestLimitPrompt() {
        _guestLimitPromptFeature.value = null
    }

    private fun checkGuestGate(feature: GuestFeatureType): Boolean {
        if (!isGuestMode || guestQuotaManager == null) return true
        if (!guestQuotaManager.canUseFeatureInGuestMode()) {
            _guestLimitPromptFeature.value = feature
            return false
        }
        return true
    }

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
                        "Synthesizing ${searchResult.references.size} visual references…"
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

    fun toggleGoogleReferenceSearch(enabled: Boolean) {
        _imageState.update { it.copy(googleReferenceSearchEnabled = enabled) }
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

    fun updateImageNegativePrompt(text: String) {
        _imageState.update { it.copy(negativePrompt = text) }
    }

    fun updateVideoNegativePrompt(text: String) {
        _videoState.update { it.copy(negativePrompt = text) }
    }

    fun toggleImageQualityControl(enabled: Boolean) {
        _imageState.update { it.copy(qualityControlEnabled = enabled) }
    }

    fun applyStructuredChatImageSuggestion(
        enhancedPrompt: String,
        negativePrompt: String,
        stylePreset: String
    ) {
        updateImagePrompt(enhancedPrompt)
        _imageState.update {
            it.copy(
                negativePrompt = negativePrompt,
                selectedStyle = stylePreset.takeIf { s -> s.isNotBlank() } ?: it.selectedStyle,
                enhancedPlanPreview = null
            )
        }
    }

    fun applyStructuredChatVideoSuggestion(
        enhancedPrompt: String,
        negativePrompt: String,
        stylePreset: String
    ) {
        updateVideoConcept(enhancedPrompt)
        _videoState.update {
            it.copy(
                negativePrompt = negativePrompt,
                selectedStyle = stylePreset.takeIf { s -> s.isNotBlank() } ?: it.selectedStyle,
                enhancedPlanPreview = null
            )
        }
    }

    fun dismissImageEnhancedPreview() {
        _imageState.update { it.copy(enhancedPlanPreview = null) }
    }

    fun dismissVideoEnhancedPreview() {
        _videoState.update { it.copy(enhancedPlanPreview = null) }
    }

    fun applyImageEnhancedPreviewToPrompt() {
        val plan = _imageState.value.enhancedPlanPreview ?: return
        updateImagePrompt(plan.enhancedPrompt)
        _imageState.update {
            it.copy(
                negativePrompt = plan.negativePrompt,
                enhancedPlanPreview = plan
            )
        }
        _feedbackMessage.value = "Enhanced prompt & negative exclusions applied."
    }

    fun enhanceImagePrompt() {
        if (!checkGuestGate(GuestFeatureType.PHOTO)) return
        val current = _imageState.value
        if (current.prompt.isBlank() || current.enhancingPrompt) return
        viewModelScope.launch {
            _imageState.update { it.copy(enhancingPrompt = true) }
            try {
                val plan = imageIntelligenceEngine.previewEnhancedPlan(
                    rawPrompt = current.prompt,
                    stylePreset = current.selectedStyle,
                    aspectRatio = current.selectedAspectRatio,
                    userNegativePrompt = current.negativePrompt
                )
                _imageState.update {
                    it.copy(
                        enhancedPlanPreview = plan,
                        negativePrompt = if (it.negativePrompt.isBlank()) plan.negativePrompt else it.negativePrompt,
                        enhancingPrompt = false
                    )
                }
                _feedbackMessage.value = if (plan.hasContradiction) {
                    "Clarification suggested: ${plan.clarificationQuestion}"
                } else {
                    "Smart Enhanced Prompt ready to preview (${plan.engineUsed})."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Prompt intelligence preview failed", e)
                _imageState.update { it.copy(enhancingPrompt = false) }
                _feedbackMessage.value = e.localizedMessage ?: "Prompt enhancement failed."
            }
        }
    }

    fun enhanceVideoConceptPreview() {
        if (!checkGuestGate(GuestFeatureType.VIDEO)) return
        val current = _videoState.value
        if (current.concept.isBlank() || current.enhancingConcept) return
        viewModelScope.launch {
            _videoState.update { it.copy(enhancingConcept = true) }
            try {
                val plan = videoIntelligenceEngine.previewEnhancedVideoPlan(
                    rawConcept = current.concept,
                    stylePreset = current.selectedStyle,
                    aspectRatio = current.selectedAspectRatio,
                    userNegativePrompt = current.negativePrompt
                )
                _videoState.update {
                    it.copy(
                        enhancedPlanPreview = plan,
                        negativePrompt = if (it.negativePrompt.isBlank()) plan.negativePrompt else it.negativePrompt,
                        enhancingConcept = false
                    )
                }
                _feedbackMessage.value = if (plan.hasContradiction) {
                    "Clarification suggested: ${plan.clarificationQuestion}"
                } else {
                    "Video Prompt Intelligence preview ready (${plan.engineUsed})."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video prompt intelligence preview failed", e)
                _videoState.update { it.copy(enhancingConcept = false) }
                _feedbackMessage.value = e.localizedMessage ?: "Video prompt enhancement failed."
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
        if (!isRegenerate && !ChatPerformanceOptimizer.tryAcquireDedupToken("image", "$trimmed:${current.selectedEngine.wireValue}:${current.speedMode.wireValue}")) {
            return
        }

        activeAsyncQcJob?.cancel()
        activeImageJob?.cancel()
        activeImageJob = viewModelScope.launch {
            val selectedRefBitmap = current.referenceBitmap
            val isHindi = preferredLanguage == AppLanguage.HINDI

            // PATH A: EXACT GALLERY PHOTO EDITING (NEVER replace the user's photo with a random generated image!)
            if (selectedRefBitmap != null && !selectedRefBitmap.isRecycled) {
                _imageState.update {
                    it.copy(
                        genState = ImageGenUiState.Loading(
                            if (isHindi) "आपकी गैलरी फ़ोटो को सटीक एडिट किया जा रहा है…"
                            else "Editing your exact gallery photo…"
                        )
                    )
                }
                try {
                    val (editedBitmap, engineLabel) = try {
                        geminiAiService.editGalleryPhotoStrictly(
                            referenceBitmap = selectedRefBitmap,
                            editInstruction = trimmed,
                            aspectRatio = current.selectedAspectRatio,
                            resolution = current.selectedResolution
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (cloudErr: Exception) {
                        Log.w(TAG, "Gemini photo edit failed (${cloudErr.javaClass.simpleName}); checking pixel-preserving local edit", cloudErr)
                        val localFallback = withContext(Dispatchers.Default) {
                            LocalGalleryPhotoEditor.tryLocalEdit(selectedRefBitmap, trimmed)
                                ?: LocalGalleryPhotoEditor.trySmartMoodBackdrop(selectedRefBitmap, trimmed)
                        }
                        if (localFallback != null) {
                            localFallback.bitmap to localFallback.label
                        } else {
                            throw cloudErr
                        }
                    }

                    val cachedFile = StudioMediaExporter.saveBitmapToAppStorage(
                        context = context,
                        bitmap = editedBitmap,
                        prefix = "suyog_edit"
                    )
                    val validated = StudioMediaExporter.validateImageFile(cachedFile)
                        ?: throw IllegalStateException("Edited image file failed validation. Please retry.")

                    _imageState.update {
                        it.copy(
                            genState = ImageGenUiState.Success(
                                bitmap = editedBitmap,
                                localFilePath = cachedFile.absolutePath,
                                usedPrompt = trimmed,
                                resolution = current.selectedResolution,
                                validatedInfo = validated,
                                engineLabel = engineLabel
                            )
                        )
                    }

                    repository.saveCreation(
                        type = CreationType.IMAGE,
                        title = trimmed.take(64),
                        prompt = trimmed,
                        enhancedPrompt = trimmed,
                        aspectRatio = current.selectedAspectRatio,
                        stylePreset = "Photo Edit · ${validated.resolutionLabel}",
                        status = CreationStatus.READY,
                        localFilePath = cachedFile.absolutePath,
                        modelUsed = engineLabel
                    ).onFailure { err ->
                        _feedbackMessage.value = FirestoreErrorHandler.toUserMessage(err, "saving edited photo")
                    }
                    recordGuestFeatureUse(GuestFeatureType.PHOTO)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Gallery photo edit failed", e)
                    val (cleanMsg, isQuota) = GeminiAiService.formatImageGenerationError(e, preferredLanguage)
                    val editGuidance = if (isQuota) {
                        if (isHindi) {
                            "यह बदलाव अभी उपलब्ध नहीं है। आप 'white background', 'blur background', 'sunset background' या 'enhance hd' तुरंत कर सकते हैं।"
                        } else {
                            "This specific photo edit isn't available right now. Try 'white background', 'blur background', 'sunset background', or 'enhance hd' — those work instantly on-device!"
                        }
                    } else {
                        cleanMsg
                    }
                    _imageState.update {
                        it.copy(
                            genState = ImageGenUiState.Error(
                                message = editGuidance,
                                isQuotaError = isQuota
                            )
                        )
                    }
                }
                return@launch
            }

            // PATH B: NEW AI PHOTO GENERATION — auto-detect ratio, resolution, style & exclusions directly from the single prompt
            val imgDirectives = PromptDirectiveParser.parseImagePrompt(trimmed)
            val effectiveImgLang = PromptDirectiveParser.detectLanguage(trimmed, preferredLanguage)
            val isEffectiveImgHindi = effectiveImgLang == AppLanguage.HINDI
            _imageState.update {
                it.copy(
                    selectedAspectRatio = imgDirectives.aspectRatio,
                    selectedResolution = imgDirectives.resolution,
                    selectedStyle = imgDirectives.stylePreset,
                    negativePrompt = imgDirectives.negativePrompt,
                    genState = ImageGenUiState.Loading(
                        if (isEffectiveImgHindi) "प्रॉम्प्ट के हिसाब से HD फ़ोटो बन रही है…"
                        else "Creating ${imgDirectives.resolution.wireValue} ${imgDirectives.aspectRatio.wireValue} photo from your prompt…"
                    )
                )
            }
            try {
                val runImage: suspend () -> com.example.data.ai.intelligence.ImageIntelligenceResult = {
                    imageIntelligenceEngine.generateWithIntelligence(
                        request = ImageIntelligenceRequest(
                            userId = if (isGuestMode) "guest" else "signed_in_user",
                            rawPrompt = imgDirectives.cleanedPrompt,
                            stylePreset = imgDirectives.stylePreset,
                            aspectRatio = imgDirectives.aspectRatio,
                            resolution = imgDirectives.resolution,
                            preferredEngine = ThirdPartyImageEngine.AUTO,
                            speedMode = ImageSpeedMode.BALANCED,
                            userNegativePrompt = imgDirectives.negativePrompt,
                            prebuiltPlan = null,
                            isVariation = isRegenerate,
                            enableQualityControl = current.qualityControlEnabled,
                            enableGoogleReferenceSearch = current.googleReferenceSearchEnabled
                        ),
                        onStatusUpdate = { statusMsg ->
                            _imageState.update {
                                it.copy(genState = ImageGenUiState.Loading(statusMsg))
                            }
                        }
                    )
                }
                val intelligenceResult = aiOrchestrator?.runManaged(AIType.IMAGE) { runImage() } ?: runImage()

                val bitmap = intelligenceResult.bitmap
                val cachedFile = StudioMediaExporter.saveBitmapToAppStorage(
                    context = context,
                    bitmap = bitmap,
                    prefix = "suyog_img"
                )
                val validated = StudioMediaExporter.validateImageFile(cachedFile)
                    ?: throw IllegalStateException("Generated image file failed validation. Please retry.")

                _imageState.update {
                    it.copy(
                        enhancedPlanPreview = intelligenceResult.promptPlan,
                        negativePrompt = imgDirectives.negativePrompt,
                        genState = ImageGenUiState.Success(
                            bitmap = bitmap,
                            localFilePath = cachedFile.absolutePath,
                            usedPrompt = intelligenceResult.finalPromptUsed,
                            resolution = imgDirectives.resolution,
                            validatedInfo = validated,
                            engineLabel = "HD Studio",
                            qualityReport = intelligenceResult.qualityReport,
                            jobRecord = intelligenceResult.jobRecord,
                            generationTimeMs = intelligenceResult.generationTimeMs,
                            googleReferenceTitle = intelligenceResult.googleReferenceUsed?.canonicalTitle,
                            googleReferenceSummary = intelligenceResult.googleReferenceUsed?.shortIdentity
                        )
                    )
                }

                // Non-blocking background Vision QC for Fast / Balanced speed modes (zero display delay!)
                if (intelligenceResult.needsAsyncVisionCheck) {
                    val savedPathSnapshot = cachedFile.absolutePath
                    activeAsyncQcJob = viewModelScope.launch {
                        val asyncReport = runCatching {
                            imageIntelligenceEngine.runAsyncVisionCheck(bitmap, intelligenceResult.promptPlan)
                        }.getOrNull() ?: return@launch
                        _imageState.update { state ->
                            val currentSuccess = state.genState as? ImageGenUiState.Success
                            if (currentSuccess != null && currentSuccess.localFilePath == savedPathSnapshot) {
                                state.copy(genState = currentSuccess.copy(qualityReport = asyncReport))
                            } else {
                                state
                            }
                        }
                    }
                }

                repository.saveCreation(
                    type = CreationType.IMAGE,
                    title = trimmed.take(64),
                    prompt = trimmed,
                    enhancedPrompt = intelligenceResult.finalPromptUsed,
                    aspectRatio = current.selectedAspectRatio,
                    stylePreset = "${current.selectedStyle} · ${validated.resolutionLabel}",
                    status = CreationStatus.READY,
                    localFilePath = cachedFile.absolutePath,
                    modelUsed = intelligenceResult.engineLabel
                ).onFailure { err ->
                    _feedbackMessage.value = FirestoreErrorHandler.toUserMessage(err, "saving creation record")
                }
                recordGuestFeatureUse(GuestFeatureType.PHOTO)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image Intelligence Engine failed", e)
                val cleanMessage = ThirdPartyMediaAiService.formatThirdPartyMediaError(e, effectiveImgLang)
                val isQuotaErr = com.example.data.ai.GeminiAiService.isBlazeQuotaLimitError(e) ||
                    cleanMessage.contains("quota", ignoreCase = true) ||
                    cleanMessage.contains("कोटा")
                _imageState.update {
                    it.copy(
                        genState = ImageGenUiState.Error(
                            message = cleanMessage,
                            isQuotaError = isQuotaErr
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

    fun updateVideoGenerationEngine(engine: VideoGenerationEngine) {
        _videoState.update { it.copy(selectedVideoEngine = engine) }
    }

    fun toggleVideoCaptions(enabled: Boolean) {
        _videoState.update { it.copy(includeCaptions = enabled) }
    }

    fun toggleVideoVoiceover(enabled: Boolean) {
        _videoState.update { it.copy(includeVoiceover = enabled) }
    }

    fun toggleVideoBgm(enabled: Boolean) {
        _videoState.update { it.copy(includeBgm = enabled) }
    }

    fun toggleVideoGoogleReferenceSearch(enabled: Boolean) {
        _videoState.update {
            it.copy(
                googleReferenceSearchEnabled = enabled,
                googleReferenceTitle = if (!enabled) null else it.googleReferenceTitle,
                googleReferenceSummary = if (!enabled) null else it.googleReferenceSummary,
                activeGoogleReference = if (!enabled) null else it.activeGoogleReference
            )
        }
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
        analysis: SmartReferenceAnalysis?,
        googleReference: com.example.data.research.GoogleSubjectReference? = null
    ): String = buildString {
        append(scene.visualPrompt.trim())
        if (stylePreset.isNotBlank() && !scene.visualPrompt.contains(stylePreset, ignoreCase = true)) {
            append(", $stylePreset style")
        }
        if (googleReference != null && googleReference.visualContextSummary.isNotBlank() &&
            !scene.visualPrompt.contains("Authentic real-world reference", ignoreCase = true)
        ) {
            append(". Authentic real-world reference for accurate likeness & iconic details: ")
            append(googleReference.visualContextSummary.take(210))
        }
        val bibleShort = board.characterBible.trim().take(130)
        if (bibleShort.isNotBlank() && !scene.visualPrompt.contains(bibleShort.take(24), ignoreCase = true)) {
            append(". ")
            append(bibleShort)
        }
        if (analysis != null && analysis.consistencyGuide.isNotBlank()) {
            append(". ")
            append(analysis.consistencyGuide.trim().take(90))
        }
        append(", sharp detail, faithful to prompt.")
    }.take(760)

    private suspend fun resolveVideoGoogleReference(
        current: VideoStudioUiModel,
        rawConcept: String,
        isHindi: Boolean
    ): com.example.data.research.GoogleSubjectReference? {
        if (!current.googleReferenceSearchEnabled) {
            _videoState.update {
                it.copy(
                    googleReferenceTitle = null,
                    googleReferenceSummary = null,
                    activeGoogleReference = null
                )
            }
            return null
        }
        val subjectHint = com.example.data.research.GoogleImageReferenceResearcher.extractPrimarySubjectQuery(rawConcept)
        if (subjectHint.isBlank()) {
            _videoState.update {
                it.copy(
                    googleReferenceTitle = null,
                    googleReferenceSummary = null,
                    activeGoogleReference = null
                )
            }
            return null
        }
        _videoState.update {
            it.copy(
                pipelineState = VideoPipelineUiState.DirectingStoryboard(
                    if (isHindi) {
                        "Google पर \"$subjectHint\" का रेफ़रेंस सर्च हो रहा है…"
                    } else {
                        "Searching Google references for \"$subjectHint\"…"
                    }
                )
            )
        }
        val discovered = runCatching {
            com.example.data.research.GoogleImageReferenceResearcher.researchSubjectOnGoogle(rawConcept)
        }.getOrNull()

        _videoState.update {
            it.copy(
                googleReferenceTitle = discovered?.canonicalTitle,
                googleReferenceSummary = discovered?.shortIdentity,
                activeGoogleReference = discovered
            )
        }
        if (discovered != null) {
            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.DirectingStoryboard(
                        if (isHindi) {
                            "रेफ़रेंस मिला: ${discovered.canonicalTitle} · वीडियो डायरेक्ट हो रहा है…"
                        } else {
                            "Reference matched: ${discovered.canonicalTitle} · Directing video…"
                        }
                    )
                )
            }
        }
        return discovered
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
                val googleRef = resolveVideoGoogleReference(
                    current = current,
                    rawConcept = trimmed,
                    isHindi = preferredLanguage == AppLanguage.HINDI
                )
                val baseEnglishConcept = geminiAiService.translateAndLockVisualPromptToEnglish(trimmed)
                val englishLockedConcept = videoIntelligenceEngine.buildGroundedVideoConcept(
                    baseConcept = baseEnglishConcept,
                    stylePreset = current.selectedStyle,
                    googleReference = googleRef
                )
                val analysis = resolveVideoReferenceAnalysis(current, englishLockedConcept)
                _videoState.update {
                    it.copy(
                        pipelineState = VideoPipelineUiState.DirectingStoryboard(
                            "Building prompt-faithful ${current.durationTarget.sceneCount}-scene storyboard…"
                        )
                    )
                }
                val storyboard = try {
                    geminiAiService.generateFastFaithfulStoryboard(
                        concept = trimmed,
                        englishLockedConcept = englishLockedConcept,
                        stylePreset = current.selectedStyle,
                        sceneCount = current.durationTarget.sceneCount,
                        aspectRatio = current.selectedAspectRatio,
                        preferredLanguage = preferredLanguage,
                        secondsPerScene = current.durationTarget.secondsPerScene
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Fast Gemini storyboard fell back to deterministic literal storyboard: ${e.message}")
                    if (analysis != null) {
                        thirdPartyMediaAi.generateVideoStoryboard(
                            concept = englishLockedConcept,
                            stylePreset = current.selectedStyle,
                            sceneCount = current.durationTarget.sceneCount,
                            aspectRatio = current.selectedAspectRatio,
                            preferredLanguage = preferredLanguage,
                            secondsPerScene = current.durationTarget.secondsPerScene,
                            creativeFreedom = current.creativeFreedom,
                            referenceAnalysis = analysis
                        ).first
                    } else {
                        ThirdPartyMediaAiService.buildDeterministicStoryboard(
                            concept = englishLockedConcept,
                            stylePreset = current.selectedStyle,
                            sceneCount = current.durationTarget.sceneCount,
                            secondsPerScene = current.durationTarget.secondsPerScene,
                            preferredLanguage = preferredLanguage
                        )
                    }
                }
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
        // Prevent duplicate in-flight video jobs on the same concept
        if (activeVideoJobCoroutine?.isActive == true &&
            inFlightVideoConcept.equals(trimmed, ignoreCase = true)
        ) {
            _feedbackMessage.value = "This video is already generating in the background."
            return
        }
        if (!ChatPerformanceOptimizer.tryAcquireDedupToken("video", "$trimmed:${current.selectedVideoEngine.wireValue}")) {
            return
        }

        inFlightVideoConcept = trimmed
        activeVideoJobCoroutine = viewModelScope.launch {
            val videoStartMs = System.currentTimeMillis()
            try {
            if (!AiGenerationRouter.tryAcquireRateLimitSlot(if (isGuestMode) "guest" else "signed_in_user")) {
                _videoState.update {
                    it.copy(pipelineState = VideoPipelineUiState.Error("Too many rapid requests. Please wait a few seconds before starting another video."))
                }
                return@launch
            }

            // Auto-detect ratio, quality, duration, style, captions, voiceover, music & language from the single prompt
            val videoDirectives = PromptDirectiveParser.parseVideoPrompt(trimmed, preferredLanguage)
            val effectiveVideoLang = videoDirectives.preferredLanguage
            val coreConcept = videoDirectives.cleanedConcept

            val videoJob = AiGenerationRouter.enqueueJob(
                userId = if (isGuestMode) "guest" else "signed_in_user",
                jobType = GenerationJobType.VIDEO,
                prompt = coreConcept
            )
            val videoQueueWaitMs = (System.currentTimeMillis() - videoStartMs).coerceAtLeast(0L)
            _videoState.update {
                it.copy(
                    selectedAspectRatio = videoDirectives.aspectRatio,
                    videoQuality = videoDirectives.videoQuality,
                    durationTarget = videoDirectives.durationTarget,
                    selectedStyle = videoDirectives.stylePreset,
                    includeCaptions = videoDirectives.includeCaptions,
                    includeVoiceover = videoDirectives.includeVoiceover,
                    includeBgm = videoDirectives.includeBgm,
                    negativePrompt = videoDirectives.negativePrompt,
                    activeVideoJob = videoJob,
                    pipelineState = VideoPipelineUiState.DirectingStoryboard(
                        if (effectiveVideoLang == AppLanguage.HINDI) {
                            "प्रॉम्प्ट के हिसाब से सीन, आवाज़ और म्यूज़िक तैयार हो रहा है…"
                        } else {
                            "Planning ${videoDirectives.aspectRatio.wireValue} ~${videoDirectives.durationTarget.targetSeconds}s video from your prompt…"
                        }
                    ),
                    failedSceneErrors = emptyMap()
                )
            }
            val effectiveCurrent = _videoState.value

            val videoPlan = videoIntelligenceEngine.previewEnhancedVideoPlan(
                rawConcept = coreConcept,
                stylePreset = videoDirectives.stylePreset,
                aspectRatio = videoDirectives.aspectRatio,
                userNegativePrompt = videoDirectives.negativePrompt
            )
            AiGenerationRouter.updateJob(videoJob.jobId, GenerationJobType.VIDEO) {
                it.copy(status = GenerationJobStatus.ANALYZING_PROMPT)
            }
            _videoState.update {
                it.copy(
                    enhancedPlanPreview = videoPlan,
                    negativePrompt = videoDirectives.negativePrompt
                )
            }

            val googleRef = resolveVideoGoogleReference(
                current = effectiveCurrent,
                rawConcept = coreConcept,
                isHindi = effectiveVideoLang == AppLanguage.HINDI
            )

            val baseEnglishLockedConcept = videoPlan.enhancedPrompt.ifBlank {
                geminiAiService.translateAndLockVisualPromptToEnglish(coreConcept)
            }
            val englishLockedConcept = videoIntelligenceEngine.buildGroundedVideoConcept(
                baseConcept = baseEnglishLockedConcept,
                stylePreset = videoDirectives.stylePreset,
                googleReference = googleRef
            )

            val analysis = try {
                resolveVideoReferenceAnalysis(effectiveCurrent, englishLockedConcept)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

            val storyboard = try {
                val board = try {
                    geminiAiService.generateFastFaithfulStoryboard(
                        concept = coreConcept,
                        englishLockedConcept = englishLockedConcept,
                        stylePreset = videoDirectives.stylePreset,
                        sceneCount = videoDirectives.durationTarget.sceneCount,
                        aspectRatio = videoDirectives.aspectRatio,
                        preferredLanguage = effectiveVideoLang,
                        secondsPerScene = videoDirectives.durationTarget.secondsPerScene
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Auto reel fast storyboard fell back to literal storyboard: ${e.message}")
                    if (!effectiveCurrent.smartResearchEnabled && analysis == null) {
                        ThirdPartyMediaAiService.buildDeterministicStoryboard(
                            concept = coreConcept,
                            stylePreset = videoDirectives.stylePreset,
                            sceneCount = videoDirectives.durationTarget.sceneCount,
                            secondsPerScene = videoDirectives.durationTarget.secondsPerScene,
                            preferredLanguage = effectiveVideoLang
                        )
                    } else {
                        thirdPartyMediaAi.generateVideoStoryboard(
                            concept = coreConcept,
                            stylePreset = videoDirectives.stylePreset,
                            sceneCount = videoDirectives.durationTarget.sceneCount,
                            aspectRatio = videoDirectives.aspectRatio,
                            preferredLanguage = effectiveVideoLang,
                            secondsPerScene = videoDirectives.durationTarget.secondsPerScene,
                            creativeFreedom = effectiveCurrent.creativeFreedom,
                            referenceAnalysis = analysis
                        ).first
                    }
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

            val richDirectorPrompt = Veo3VideoApiService.buildRichDirectorPrompt(
                englishConcept = englishLockedConcept,
                storyboard = storyboard,
                stylePreset = videoDirectives.stylePreset,
                includeDialogue = videoDirectives.includeVoiceover,
                includeBgm = videoDirectives.includeBgm
            )

            // 2. Studio Mode 1 — Smooth 1080p HD video + synchronized natural audio
            val wantGoogleFlow = effectiveCurrent.selectedVideoEngine == VideoGenerationEngine.GOOGLE_FLOW
            if (wantGoogleFlow && Veo3VideoApiService.isConfigured) {
                _videoState.update {
                    it.copy(
                        pipelineState = VideoPipelineUiState.DirectingStoryboard(
                            if (effectiveVideoLang == AppLanguage.HINDI) {
                                "स्मूथ HD वीडियो + साफ़ ऑडियो बन रहा है (${storyboard.videoCategory})…"
                            } else {
                                "Generating smooth HD video + clear audio (${storyboard.videoCategory})…"
                            }
                        )
                    )
                }
                try {
                    val flowResult = Veo3VideoApiService.generateVideoOrNull(
                        context = context,
                        prompt = richDirectorPrompt,
                        aspectRatio = videoDirectives.aspectRatio,
                        videoQuality = videoDirectives.videoQuality,
                        durationSeconds = videoDirectives.durationTarget.targetSeconds.coerceAtMost(8),
                        generateAudio = videoDirectives.includeVoiceover || videoDirectives.includeBgm,
                        onStatusUpdate = { statusMsg ->
                            _videoState.update {
                                it.copy(pipelineState = VideoPipelineUiState.DirectingStoryboard(statusMsg))
                            }
                        }
                    )
                    if (flowResult != null) {
                        val validated = StudioMediaExporter.validateVideoFile(flowResult.mp4File)
                        if (validated != null) {
                            val durationSec = ((validated.durationMs + 500L) / 1000L).toInt().coerceAtLeast(4)
                            _videoState.update {
                                it.copy(
                                    lastRenderedMp4Path = flowResult.mp4File.absolutePath,
                                    lastValidatedVideoInfo = validated,
                                    pipelineState = VideoPipelineUiState.Rendered(
                                        mp4FilePath = flowResult.mp4File.absolutePath,
                                        durationSeconds = durationSec,
                                        validatedInfo = validated
                                    )
                                )
                            }
                            repository.saveCreation(
                                type = CreationType.VIDEO,
                                title = storyboard.title,
                                prompt = trimmed,
                                enhancedPrompt = richDirectorPrompt,
                                aspectRatio = videoDirectives.aspectRatio,
                                stylePreset = "${storyboard.videoCategory} · HD Studio",
                                status = CreationStatus.READY,
                                localFilePath = flowResult.mp4File.absolutePath,
                                durationSeconds = durationSec,
                                sceneCount = storyboard.scenes.size,
                                sceneSummaries = storyboard.scenes.map { "${it.title}: ${it.caption}" },
                                modelUsed = flowResult.engineLabel
                            )
                            recordGuestFeatureUse(GuestFeatureType.VIDEO)
                            _feedbackMessage.value = "Smooth HD video ready with clear studio audio!"
                            return@launch
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Cloud video mode unavailable (${e.message}); falling back to 30 FPS renderer", e)
                }
            } else if (wantGoogleFlow && !Veo3VideoApiService.isConfigured) {
                _videoState.update {
                    it.copy(
                        pipelineState = VideoPipelineUiState.DirectingStoryboard(
                            if (effectiveVideoLang == AppLanguage.HINDI) {
                                "स्मूथ 30 FPS HD MP4 + साफ़ ऑडियो रेंडर हो रहा है…"
                            } else {
                                "Rendering smooth 30 FPS HD MP4 + clear audio…"
                            }
                        )
                    )
                }
            }

            // 3. Engine #2: 30 FPS smooth HD MP4 + crisp multi-voice dialogue + auto-ducked stereo BGM
            val generatedBitmaps = ConcurrentHashMap<Int, Bitmap>()
            val failures = ConcurrentHashMap<Int, String>()
            val completedCount = AtomicInteger(0)
            val totalScenes = storyboard.scenes.size
            val reelBaseSeed = (coreConcept.hashCode().and(0x7FFFFFFF) % 800_000) + 10_000
            val concurrencyGate = Semaphore(permits = 4)

            _videoState.update {
                it.copy(
                    pipelineState = VideoPipelineUiState.GeneratingFrames(1, totalScenes),
                    failedSceneErrors = emptyMap()
                )
            }

            coroutineScope {
                storyboard.scenes.mapIndexed { index, scene ->
                    async {
                        concurrencyGate.withPermit {
                            try {
                                val scenePrompt = videoIntelligenceEngine.buildSceneGenerationPrompt(
                                    scene = scene,
                                    storyboard = storyboard,
                                    videoPlan = videoPlan,
                                    stylePreset = videoDirectives.stylePreset,
                                    googleReference = googleRef
                                )
                                var frameResult = thirdPartyMediaAi.generateImage(
                                    prompt = scenePrompt,
                                    aspectRatio = videoDirectives.aspectRatio,
                                    resolution = ImageResolutionOption.SIZE_1K,
                                    engine = ThirdPartyImageEngine.AUTO,
                                    continuitySeed = reelBaseSeed + index * 13,
                                    fastVideoMode = true
                                )
                                if (index == 0) {
                                    val qc = videoIntelligenceEngine.evaluateSceneKeyframe(
                                        bitmap = frameResult.bitmap,
                                        scene = scene,
                                        videoPlan = videoPlan,
                                        stylePreset = videoDirectives.stylePreset,
                                        aspectRatio = videoDirectives.aspectRatio
                                    )
                                    if (!qc.passed && qc.visionEvaluated) {
                                        val refinedPrompt = buildString {
                                            append(qc.improvedPromptSuggestion.ifBlank { scenePrompt })
                                            if (qc.improvedNegativePrompt.isNotBlank()) {
                                                append(". Strictly avoid: ").append(qc.improvedNegativePrompt)
                                            }
                                        }
                                        runCatching {
                                            frameResult = thirdPartyMediaAi.generateImage(
                                                prompt = refinedPrompt,
                                                aspectRatio = videoDirectives.aspectRatio,
                                                resolution = ImageResolutionOption.SIZE_1K,
                                                engine = ThirdPartyImageEngine.AUTO,
                                                continuitySeed = reelBaseSeed + 997,
                                                fastVideoMode = true
                                            )
                                        }
                                    }
                                }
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
            var usedMoodFallback = false
            val finalInputs = if (readyInputs.isNotEmpty()) {
                readyInputs
            } else {
                usedMoodFallback = true
                Log.w(TAG, "Cloud video frames unavailable; generating atmospheric 30 FPS motion-reel fallback scenes.")
                val fallbackBitmaps = withContext(Dispatchers.Default) {
                    storyboard.scenes.mapIndexed { idx, scene ->
                        idx to MoodSceneRenderer.renderSceneCard(
                            scene = scene,
                            sceneIndex = idx,
                            totalScenes = storyboard.scenes.size,
                            aspectRatio = videoDirectives.aspectRatio
                        )
                    }
                }.toMap()
                _videoState.update {
                    it.copy(
                        sceneBitmaps = fallbackBitmaps,
                        failedSceneErrors = emptyMap()
                    )
                }
                storyboard.scenes.mapIndexedNotNull { idx, scene ->
                    fallbackBitmaps[idx]?.let { RenderSceneInput(scene = scene, bitmap = it) }
                }
            }

            encodeAndValidateMp4(
                context = context,
                board = storyboard,
                readyInputs = finalInputs,
                current = _videoState.value,
                preferredLanguage = effectiveVideoLang,
                partialFailureCount = if (usedMoodFallback) 0 else failures.size
            )
            if (usedMoodFallback && _videoState.value.pipelineState is VideoPipelineUiState.Rendered) {
                _feedbackMessage.value = if (effectiveVideoLang == AppLanguage.HINDI) {
                    "स्मूथ HD मोशन वीडियो आवाज़ और म्यूज़िक के साथ तैयार है!"
                } else {
                    "Smooth HD motion video ready with voice & music!"
                }
            }
            val finalState = _videoState.value.pipelineState
            val succeeded = finalState is VideoPipelineUiState.Rendered
            AiGenerationRouter.updateJob(videoJob.jobId, GenerationJobType.VIDEO) {
                it.copy(
                    status = if (succeeded) GenerationJobStatus.COMPLETED else GenerationJobStatus.FAILED,
                    providerUsed = if (usedMoodFallback) "Motion Reel Studio" else "HD Video Studio"
                )
            }
            PerformanceTelemetryTracker.recordVideoGeneration(
                providerName = if (usedMoodFallback) "Motion Reel Studio" else "HD Video Studio",
                durationMs = (System.currentTimeMillis() - videoStartMs).coerceAtLeast(1L),
                queueWaitMs = videoQueueWaitMs,
                retryCount = failures.size,
                usedFallback = usedMoodFallback,
                succeeded = succeeded
            )
            } finally {
                inFlightVideoConcept = null
            }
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
                    analysis = analysis,
                    googleReference = current.activeGoogleReference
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
                                    analysis = analysis,
                                    googleReference = current.activeGoogleReference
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
                _feedbackMessage.value = "Generated $totalSucceeded consistent scene frame(s). Ready to combine MP4."
            } else {
                _videoState.update {
                    it.copy(
                        pipelineState = VideoPipelineUiState.Error(
                            message = "${failures.size} shot(s) failed while $totalSucceeded succeeded. Tap Retry Failed Scenes or try alternate mode.",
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

            // 100% Unlimited Multi-Speaker Dialogue + Scene-Adaptive BGM AAC Audio Mix
            var audioMixResult = com.example.media.RichAudioMixResult(false, 0, false)
            if (current.includeVoiceover || current.includeBgm) {
                _videoState.update { it.copy(pipelineState = VideoPipelineUiState.RenderingMp4(0.92f)) }
                audioMixResult = VoiceoverTrackMuxer.attachRichAudioToMp4(
                    context = context,
                    videoOnlyFile = outFile,
                    scenes = readyInputs.map { it.scene },
                    language = preferredLanguage,
                    includeDialogue = current.includeVoiceover,
                    includeBgm = current.includeBgm
                )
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
                enhancedPrompt = board.storySummary.ifBlank { board.styleSummary },
                aspectRatio = current.selectedAspectRatio,
                stylePreset = "${board.videoCategory.ifBlank { current.selectedStyle }} · ${validated.resolutionLabel}",
                status = CreationStatus.READY,
                localFilePath = outFile.absolutePath,
                durationSeconds = durationSec,
                sceneCount = readyInputs.size,
                sceneSummaries = readyInputs.map { "${it.scene.title}: ${it.scene.caption}" },
                modelUsed = "AI Video Studio (30fps · Clear Stereo Audio)"
            ).onFailure { err ->
                _feedbackMessage.value = FirestoreErrorHandler.toUserMessage(err, "saving video record")
            }

            val audioNote = when {
                audioMixResult.attached && audioMixResult.dialogueSynthesizedCount > 0 && audioMixResult.bgmAttached ->
                    " with multi-subject dialogue & scene-matched BGM"
                audioMixResult.attached && audioMixResult.bgmAttached ->
                    " with scene-matched BGM"
                audioMixResult.attached && audioMixResult.dialogueSynthesizedCount > 0 ->
                    " with multi-subject dialogue audio"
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
        /**
         * Builds a clean, user-first generation prompt that keeps the user's exact subject,
         * objects, action, and setting at the very front without noisy meta-tokens.
         */
        fun buildFaithfulPhotoPrompt(
            englishUserPrompt: String,
            selectedStyle: String,
            analysis: SmartReferenceAnalysis? = null,
            isRegenerate: Boolean = false
        ): String {
            val cleanUser = englishUserPrompt.trim()
            val variation = if (isRegenerate) ", fresh camera angle variation, exact same subject" else ""
            return if (analysis != null) {
                buildString {
                    append(cleanUser)
                    append(". ")
                    append(analysis.synthesizedOriginalPrompt.trim().take(200))
                    if (selectedStyle.isNotBlank()) {
                        append(", $selectedStyle style")
                    }
                    append(variation)
                }.take(420)
            } else {
                buildString {
                    append(cleanUser)
                    if (selectedStyle.isNotBlank() && !cleanUser.contains(selectedStyle, ignoreCase = true)) {
                        append(", $selectedStyle style")
                    }
                    append(variation)
                }.take(380)
            }
        }

        fun provideFactory(
            repository: StudioRepository,
            thirdPartyMediaAi: ThirdPartyMediaAiService,
            workspaceStore: WorkspaceStateStorage,
            geminiAiService: GeminiAiService = GeminiAiService(),
            isGuestMode: Boolean = false,
            guestQuotaManager: GuestQuotaManager? = null,
            referenceSearchService: VisualReferenceSearchService = VisualReferenceSearchService(),
            aiOrchestrator: AIOrchestrator? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MediaStudioViewModel(
                    repository = repository,
                    thirdPartyMediaAi = thirdPartyMediaAi,
                    workspaceStore = workspaceStore,
                    geminiAiService = geminiAiService,
                    isGuestMode = isGuestMode,
                    guestQuotaManager = guestQuotaManager,
                    referenceSearchService = referenceSearchService,
                    aiOrchestrator = aiOrchestrator
                )
            }
        }
    }
}
