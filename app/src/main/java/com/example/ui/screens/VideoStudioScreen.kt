package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.StudioStylePresets
import com.example.data.model.ThirdPartyImageEngine
import com.example.data.model.VideoDurationTarget
import com.example.data.model.VideoQualityOption
import com.example.media.StudioMediaExporter
import com.example.ui.components.FullScreenMediaContent
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.SmartReferenceResearchPanel
import com.example.ui.components.SuyogSymbolIcon
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KineticMagenta
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet
import com.example.ui.viewmodel.MediaStudioViewModel
import com.example.ui.viewmodel.VideoPipelineUiState
import java.io.File
import java.util.Locale

private sealed interface PendingVideoCostAction {
    data object FullAutoVideo : PendingVideoCostAction
    data class SingleScene(val sceneIndex: Int) : PendingVideoCostAction
    data class MissingScenes(val count: Int, val onlyFailed: Boolean) : PendingVideoCostAction
}

@Composable
fun VideoStudioScreen(
    viewModel: MediaStudioViewModel,
    currentLanguage: AppLanguage,
    autoConfirmGeneration: Boolean,
    onSetAutoConfirmGeneration: (Boolean) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    val strings = LocalStudioStrings.current
    val uiModel by viewModel.videoState.collectAsStateWithLifecycle()

    var pendingSceneIndex by remember { mutableIntStateOf(0) }
    var pendingCostAction by remember { mutableStateOf<PendingVideoCostAction?>(null) }
    var rememberConfirmationChecked by remember { mutableStateOf(false) }
    var fullScreenContent by remember { mutableStateOf<FullScreenMediaContent?>(null) }

    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    fun triggerVideoFrameAction(action: PendingVideoCostAction) {
        dismissKeyboard()
        if (autoConfirmGeneration) {
            when (action) {
                is PendingVideoCostAction.FullAutoVideo ->
                    viewModel.autoCreateVideoReel(context, currentLanguage)
                is PendingVideoCostAction.SingleScene ->
                    viewModel.generateAiFrameForScene(action.sceneIndex, currentLanguage)
                is PendingVideoCostAction.MissingScenes ->
                    viewModel.generateAllMissingAiFrames(onlyFailed = action.onlyFailed, preferredLanguage = currentLanguage)
            }
        } else {
            rememberConfirmationChecked = false
            pendingCostAction = action
        }
    }

    val scenePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachScenePhotoFromUri(context, pendingSceneIndex, uri)
        }
    }

    val multiPhotoReelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importMultiPhotosForReel(
                context = context,
                uris = uris,
                autoRenderMp4 = true,
                preferredLanguage = currentLanguage
            )
        }
    }

    val isBusy = uiModel.pipelineState is VideoPipelineUiState.DirectingStoryboard ||
        uiModel.pipelineState is VideoPipelineUiState.GeneratingFrames ||
        uiModel.pipelineState is VideoPipelineUiState.RenderingMp4

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.videoStudioTitle,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = if (currentLanguage == AppLanguage.HINDI) {
                            "अनलिमिटेड 3P AI वीडियो इंजन (FLUX · Turbo · AI Horde) → MP4 रील"
                        } else {
                            "Unlimited 3P AI Video Engine (FLUX · Turbo · AI Horde) → MP4"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                }
            }

            // Concept Input Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uiModel.concept,
                        onValueChange = { viewModel.updateVideoConcept(it) },
                        label = { Text(strings.videoConceptLabel) },
                        placeholder = {
                            Text("A cinematic cyberpunk trailer revealing a next-gen AI studio in neon rain…")
                        },
                        minLines = 2,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                dismissKeyboard()
                                if (uiModel.concept.isNotBlank() && !isBusy) {
                                    triggerVideoFrameAction(PendingVideoCostAction.FullAutoVideo)
                                }
                            },
                            onDone = { dismissKeyboard() }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_concept_input")
                    )

                    // Unlimited 3P Video Scene Engine Selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThirdPartyImageEngine.entries.forEach { engine ->
                            FilterChip(
                                selected = uiModel.selectedEngine == engine,
                                onClick = {
                                    dismissKeyboard()
                                    viewModel.updateVideoEngine(engine)
                                },
                                label = {
                                    Text(if (currentLanguage == AppLanguage.HINDI) engine.labelHi else engine.labelEn)
                                },
                                modifier = Modifier.testTag("video_engine_${engine.wireValue}")
                            )
                        }
                    }

                    // Aspect Ratio Row
                    Text(
                        text = if (currentLanguage == AppLanguage.HINDI) "आस्पेक्ट रेशियो" else "ASPECT RATIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AspectRatioOption.entries.forEach { ratio ->
                            FilterChip(
                                selected = uiModel.selectedAspectRatio == ratio,
                                onClick = { viewModel.updateVideoAspectRatio(ratio) },
                                label = { Text(ratio.label) },
                                modifier = Modifier.testTag("video_ratio_${ratio.wireValue}")
                            )
                        }
                    }

                    // Output Resolution Row (1K / 2K / 4K)
                    Text(
                        text = if (currentLanguage == AppLanguage.HINDI) "वीडियो क्वालिटी (1K / 2K / 4K)" else "OUTPUT RESOLUTION (1K / 2K / 4K)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoQualityOption.entries.forEach { quality ->
                            val (w, h) = quality.dimensionsFor(uiModel.selectedAspectRatio)
                            FilterChip(
                                selected = uiModel.videoQuality == quality,
                                onClick = { viewModel.updateVideoQuality(quality) },
                                label = {
                                    Text("${if (currentLanguage == AppLanguage.HINDI) quality.labelHi else quality.labelEn} · ${w}×${h}")
                                },
                                modifier = Modifier.testTag("video_quality_${quality.wireValue.lowercase()}")
                            )
                        }
                    }

                    // Duration Targets (9s Fast up to 60s)
                    Text(
                        text = if (currentLanguage == AppLanguage.HINDI) "वीडियो लंबाई" else "VIDEO DURATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoDurationTarget.entries.forEach { target ->
                            FilterChip(
                                selected = uiModel.durationTarget == target,
                                onClick = { viewModel.updateVideoDurationTarget(target) },
                                label = {
                                    Text(if (currentLanguage == AppLanguage.HINDI) target.labelHi else target.labelEn)
                                },
                                modifier = Modifier.testTag("video_duration_${target.wireValue.lowercase()}")
                            )
                        }
                    }

                    // Style Presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioStylePresets.videoPresets.forEach { preset ->
                            FilterChip(
                                selected = uiModel.selectedStyle == preset,
                                onClick = { viewModel.updateVideoStyle(preset) },
                                label = { Text(preset) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.burnInCaptions,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = uiModel.includeCaptions,
                            onCheckedChange = { viewModel.toggleVideoCaptions(it) },
                            modifier = Modifier.testTag("video_captions_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) "वॉइसओवर नैरेशन जोड़ें" else "Include Voiceover Narration",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) {
                                    "सपोर्टेड डिवाइस पर सीन कैप्शन को ऑडियो में बदलता है"
                                } else {
                                    "Synthesizes spoken narration audio into MP4 where supported"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiModel.includeVoiceover,
                            onCheckedChange = { viewModel.toggleVideoVoiceover(it) },
                            modifier = Modifier.testTag("video_voiceover_switch")
                        )
                    }

                    Button(
                        onClick = { triggerVideoFrameAction(PendingVideoCostAction.FullAutoVideo) },
                        enabled = uiModel.concept.isNotBlank() && !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("video_auto_generate_button")
                    ) {
                        SuyogSymbolIcon(size = 18.dp, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (currentLanguage == AppLanguage.HINDI) {
                                "ऑटो वीडियो बनाएं (~${uiModel.durationTarget.targetSeconds}s)"
                            } else {
                                "Generate Full Video (~${uiModel.durationTarget.targetSeconds}s)"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                dismissKeyboard()
                                multiPhotoReelPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("video_multi_photo_reel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) {
                                    "फ़ोटो से MP4 बनाएं"
                                } else {
                                    "Photos to MP4"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                dismissKeyboard()
                                viewModel.directStoryboard(currentLanguage)
                            },
                            enabled = uiModel.concept.isNotBlank() && !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("video_direct_storyboard_button")
                        ) {
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) "स्क्रिप्ट बनाएं" else "Script Only",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // Smart Internet Reference Research Panel for Video Studio
            SmartReferenceResearchPanel(
                tagPrefix = "video",
                currentLanguage = currentLanguage,
                enabled = uiModel.smartResearchEnabled,
                referenceCount = uiModel.referenceCount,
                creativeFreedom = uiModel.creativeFreedom,
                researchState = uiModel.researchState,
                canResearchNow = uiModel.concept.isNotBlank() && !isBusy,
                onToggleEnabled = { viewModel.toggleVideoSmartResearch(it) },
                onSelectReferenceCount = { viewModel.updateVideoReferenceCount(it) },
                onSelectCreativeFreedom = { viewModel.updateVideoCreativeFreedom(it) },
                onResearchNow = {
                    dismissKeyboard()
                    viewModel.researchVideoReferences()
                },
                onShowMessage = onShowSnackbar
            )

            // Pipeline Status / Progress
            when (val pState = uiModel.pipelineState) {
                is VideoPipelineUiState.DirectingStoryboard -> {
                    PipelineProgressBanner(title = pState.message, progress = null)
                }
                is VideoPipelineUiState.GeneratingFrames -> {
                    PipelineProgressBanner(
                        title = if (currentLanguage == AppLanguage.HINDI) {
                            "सीन ${pState.currentScene}/${pState.totalScenes} तैयार हो रहा है…"
                        } else {
                            "Creating Scene ${pState.currentScene} of ${pState.totalScenes}…"
                        },
                        progress = pState.currentScene.toFloat() / pState.totalScenes.coerceAtLeast(1)
                    )
                }
                is VideoPipelineUiState.RenderingMp4 -> {
                    PipelineProgressBanner(
                        title = if (currentLanguage == AppLanguage.HINDI) {
                            "MP4 वीडियो रेंडर हो रहा है (${(pState.progress * 100).toInt()}%)…"
                        } else {
                            "Rendering MP4 video (${(pState.progress * 100).toInt()}%)…"
                        },
                        progress = pState.progress
                    )
                }
                is VideoPipelineUiState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_error_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = pState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        dismissKeyboard()
                                        val nextEngine = when (uiModel.selectedEngine) {
                                            ThirdPartyImageEngine.AUTO_UNLIMITED -> ThirdPartyImageEngine.AI_HORDE_SDXL
                                            ThirdPartyImageEngine.POLLINATIONS_FLUX -> ThirdPartyImageEngine.POLLINATIONS_TURBO
                                            ThirdPartyImageEngine.POLLINATIONS_TURBO -> ThirdPartyImageEngine.AI_HORDE_SDXL
                                            ThirdPartyImageEngine.AI_HORDE_SDXL -> ThirdPartyImageEngine.AUTO_UNLIMITED
                                        }
                                        viewModel.updateVideoEngine(nextEngine)
                                        if (uiModel.storyboard != null) {
                                            viewModel.generateAllMissingAiFrames(
                                                onlyFailed = false,
                                                preferredLanguage = currentLanguage
                                            )
                                        } else {
                                            viewModel.autoCreateVideoReel(context, currentLanguage)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("video_switch_3p_engine_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (currentLanguage == AppLanguage.HINDI) "दूसरा 3P इंजन" else "Try Alt 3P"
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        dismissKeyboard()
                                        if (uiModel.storyboard != null) {
                                            viewModel.generateAllMissingAiFrames(
                                                onlyFailed = false,
                                                preferredLanguage = currentLanguage
                                            )
                                        } else {
                                            viewModel.autoCreateVideoReel(context, currentLanguage)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("video_retry_now_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (currentLanguage == AppLanguage.HINDI) "फिर से प्रयास" else "Retry Now"
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    dismissKeyboard()
                                    multiPhotoReelPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("video_error_pick_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (currentLanguage == AppLanguage.HINDI) {
                                        "फ़ोन की फ़ोटो से तुरंत MP4 वीडियो बनाएं"
                                    } else {
                                        "Pick Phone Photos → Instant MP4"
                                    }
                                )
                            }
                        }
                    }
                }
                else -> Unit
            }

            // Storyboard Editor & Frame Controls
            val storyboard = uiModel.storyboard
            if (storyboard != null) {
                val missingCount = storyboard.scenes.indices.count { !uiModel.sceneBitmaps.containsKey(it) }
                val failedCount = uiModel.failedSceneErrors.size

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, StudioViolet.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column {
                            Text(
                                text = storyboard.title,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${storyboard.scenes.size} scenes · ${storyboard.totalDurationSeconds}s · ${uiModel.sceneBitmaps.size}/${storyboard.scenes.size} ready · ${uiModel.selectedAspectRatio.wireValue}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                        }

                        Text(
                            text = storyboard.styleSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (storyboard.characterBible.isNotBlank()) {
                            Surface(
                                color = ElectricCyan.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Character & World Consistency: ${storyboard.characterBible}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (missingCount > 0) {
                                        triggerVideoFrameAction(
                                            PendingVideoCostAction.MissingScenes(
                                                count = missingCount,
                                                onlyFailed = false
                                            )
                                        )
                                    } else {
                                        onShowSnackbar("All scenes already have frames ready.")
                                    }
                                },
                                enabled = !isBusy && missingCount > 0,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("video_generate_all_frames_button")
                            ) {
                                SuyogSymbolIcon(size = 16.dp, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.generateMissingFramesCta)
                            }

                            Button(
                                onClick = { viewModel.renderStoryboardToMp4(context, currentLanguage) },
                                enabled = uiModel.sceneBitmaps.isNotEmpty() && !isBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = KineticMagenta,
                                    contentColor = MaterialTheme.colorScheme.onTertiary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("video_render_mp4_button")
                            ) {
                                Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.renderMp4Cta)
                            }
                        }

                        if (failedCount > 0) {
                            OutlinedButton(
                                onClick = {
                                    triggerVideoFrameAction(
                                        PendingVideoCostAction.MissingScenes(
                                            count = failedCount,
                                            onlyFailed = true
                                        )
                                    )
                                },
                                enabled = !isBusy,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("video_retry_failed_scenes_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${strings.retryFailedShotsCta} ($failedCount)",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        storyboard.scenes.forEachIndexed { index, scene ->
                            val frameBmp = uiModel.sceneBitmaps[index]
                            val sceneError = uiModel.failedSceneErrors[index]

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        sceneError != null -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                                        frameBmp != null -> StudioSuccess.copy(alpha = 0.55f)
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.background)
                                                .then(
                                                    if (frameBmp != null) {
                                                        Modifier.clickable {
                                                            fullScreenContent = FullScreenMediaContent.Photo(
                                                                title = "Shot 0${index + 1}: ${scene.title}",
                                                                subtitle = "${scene.durationSeconds}s · ${scene.cameraMotion.label}",
                                                                bitmap = frameBmp
                                                            )
                                                        }
                                                    } else Modifier
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (frameBmp != null) {
                                                Image(
                                                    bitmap = frameBmp.asImageBitmap(),
                                                    contentDescription = "Shot ${index + 1} keyframe — tap to view full screen",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = if (sceneError != null) Icons.Filled.ErrorOutline else Icons.Filled.Videocam,
                                                    contentDescription = null,
                                                    tint = if (sceneError != null) MaterialTheme.colorScheme.error
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "${String.format(Locale.US, "SHOT %02d", index + 1)} · ${scene.durationSeconds}s · ${scene.cameraMotion.label}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricCyan
                                                )
                                                if (frameBmp != null) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = "Ready",
                                                        tint = StudioSuccess,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = scene.title,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = scene.visualPrompt,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2
                                            )
                                        }
                                        if (frameBmp != null) {
                                            IconButton(
                                                onClick = {
                                                    viewModel.exportBitmapToGallery(
                                                        context = context,
                                                        bitmap = frameBmp,
                                                        title = "shot_${index + 1}_${scene.title}"
                                                    )
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Download,
                                                    contentDescription = "Download Shot ${index + 1} to gallery",
                                                    tint = ElectricCyan
                                                )
                                            }
                                        }
                                    }

                                    if (sceneError != null) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Failed: $sceneError",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = scene.caption,
                                        onValueChange = { viewModel.updateSceneCaption(index, it) },
                                        label = { Text("On-Screen Subtitle") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { dismissKeyboard() }),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        TextButton(
                                            onClick = {
                                                triggerVideoFrameAction(PendingVideoCostAction.SingleScene(index))
                                            },
                                            enabled = !isBusy
                                        ) {
                                            if (sceneError != null) {
                                                Icon(
                                                    imageVector = Icons.Filled.Refresh,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else {
                                                SuyogSymbolIcon(
                                                    size = 16.dp,
                                                    contentDescription = null
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (sceneError != null) "Retry Shot" else strings.aiFrameCta)
                                        }
                                        TextButton(
                                            onClick = {
                                                pendingSceneIndex = index
                                                scenePhotoPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            enabled = !isBusy
                                        ) {
                                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.pickPhotoCta)
                                        }
                                        TextButton(onClick = { viewModel.cycleSceneMotion(index) }) {
                                            Text(strings.motionCta)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Rendered MP4 Player & Verified Download Bar
            val renderedPath = uiModel.lastRenderedMp4Path
            val validatedVideo = uiModel.lastValidatedVideoInfo
            if (!renderedPath.isNullOrBlank() && File(renderedPath).exists() && validatedVideo != null) {
                val mp4File = File(renderedPath)
                val verifiedSpec = "${validatedVideo.resolutionLabel} · ${(validatedVideo.durationMs / 1000L).coerceAtLeast(1)}s · ${validatedVideo.fileSizeLabel}" +
                    if (validatedVideo.hasAudioTrack) " · Audio" else ""
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    fullScreenContent = FullScreenMediaContent.Video(
                                        title = uiModel.storyboard?.title ?: "Rendered Studio Reel",
                                        subtitle = verifiedSpec,
                                        mp4File = mp4File
                                    )
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayCircle,
                                    contentDescription = null,
                                    tint = StudioSuccess
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (currentLanguage == AppLanguage.HINDI) "MP4 वीडियो तैयार (टैप करके देखें)" else "Verified MP4 Ready (Tap to view)",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = verifiedSpec,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioSuccess
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        fullScreenContent = FullScreenMediaContent.Video(
                                            title = uiModel.storyboard?.title ?: "Rendered Studio Reel",
                                            subtitle = "${mp4File.name} · ${(mp4File.length() / 1024).coerceAtLeast(1)} KB",
                                            mp4File = mp4File
                                        )
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("video_fullscreen_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Fullscreen,
                                        contentDescription = "Watch video full screen",
                                        tint = ElectricCyan
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.downloadRenderedMp4(context) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("video_header_download_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = "Download MP4 to phone gallery",
                                        tint = StudioSuccess
                                    )
                                }
                            }
                        }

                        var inlineVideoError by remember(renderedPath) { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center
                        ) {
                            if (inlineVideoError) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Text(
                                        text = if (currentLanguage == AppLanguage.HINDI) {
                                            "प्रीव्यू लोड नहीं हो सका। फ़ुल स्क्रीन खोलें या डाउनलोड करें।"
                                        } else {
                                            "Preview unavailable inline. Open full screen or download."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(onClick = { inlineVideoError = false }) {
                                        Text(if (currentLanguage == AppLanguage.HINDI) "फिर से चलाएं" else "Retry")
                                    }
                                }
                            } else {
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            val controller = MediaController(ctx)
                                            controller.setAnchorView(this)
                                            setMediaController(controller)
                                            setOnErrorListener { _, _, _ ->
                                                inlineVideoError = true
                                                true
                                            }
                                            setOnPreparedListener { mp ->
                                                mp.isLooping = true
                                                start()
                                            }
                                            setVideoURI(Uri.fromFile(mp4File))
                                        }
                                    },
                                    update = { videoView ->
                                        val targetUri = Uri.fromFile(mp4File)
                                        if (videoView.tag != renderedPath) {
                                            videoView.tag = renderedPath
                                            videoView.setVideoURI(targetUri)
                                            videoView.start()
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.downloadRenderedMp4(context) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StudioSuccess,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("video_download_mp4_button")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.downloadMp4Cta)
                            }

                            OutlinedButton(
                                onClick = { triggerVideoFrameAction(PendingVideoCostAction.FullAutoVideo) },
                                enabled = !isBusy && uiModel.concept.isNotBlank(),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("video_regenerate_reel_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (currentLanguage == AppLanguage.HINDI) "फिर बनाएं" else "Regenerate")
                            }

                            IconButton(
                                onClick = {
                                    val ok = StudioMediaExporter.shareFile(
                                        context = context,
                                        file = mp4File,
                                        mimeType = "video/mp4",
                                        chooserTitle = "Share MP4 Reel"
                                    )
                                    if (!ok) onShowSnackbar("Could not open share chooser for MP4.")
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_share_mp4_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    pendingCostAction?.let { action ->
        val summaryLine = when (action) {
            is PendingVideoCostAction.FullAutoVideo ->
                "${uiModel.durationTarget.sceneCount} AI scene frame(s) (~${uiModel.durationTarget.targetSeconds}s) · ${uiModel.videoQuality.labelEn} · ${uiModel.selectedAspectRatio.wireValue}"
            is PendingVideoCostAction.SingleScene ->
                "1 AI image call (Shot ${String.format(Locale.US, "%02d", action.sceneIndex + 1)}) · 1K · ${uiModel.selectedAspectRatio.wireValue}"
            is PendingVideoCostAction.MissingScenes ->
                "${action.count} AI image call(s) (${if (action.onlyFailed) "failed shots only" else "missing shots only"}) · 1K · ${uiModel.selectedAspectRatio.wireValue}"
        }
        AlertDialog(
            onDismissRequest = { pendingCostAction = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(text = strings.costDialogTitle, style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = strings.costDialogVideoFramesBody, style = MaterialTheme.typography.bodyMedium)
                    Text(text = summaryLine, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = rememberConfirmationChecked,
                            onCheckedChange = { rememberConfirmationChecked = it }
                        )
                        Text(
                            text = "Auto-confirm future generations",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (rememberConfirmationChecked) {
                            onSetAutoConfirmGeneration(true)
                        }
                        val confirmed = action
                        pendingCostAction = null
                        when (confirmed) {
                            is PendingVideoCostAction.FullAutoVideo ->
                                viewModel.autoCreateVideoReel(context, currentLanguage)
                            is PendingVideoCostAction.SingleScene ->
                                viewModel.generateAiFrameForScene(confirmed.sceneIndex, currentLanguage)
                            is PendingVideoCostAction.MissingScenes ->
                                viewModel.generateAllMissingAiFrames(onlyFailed = confirmed.onlyFailed, preferredLanguage = currentLanguage)
                        }
                    },
                    modifier = Modifier.testTag("confirm_video_frames_cost_button")
                ) {
                    Text(strings.costDialogProceed)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCostAction = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    fullScreenContent?.let { content ->
        val downloadLabel = when (content) {
            is FullScreenMediaContent.Photo ->
                if (currentLanguage == AppLanguage.HINDI) "फ़ोटो गैलरी में सेव करें" else "Download Photo to Gallery"
            is FullScreenMediaContent.Video ->
                if (currentLanguage == AppLanguage.HINDI) "वीडियो गैलरी में डाउनलोड करें" else "Download MP4 to Gallery"
        }
        FullScreenMediaViewerDialog(
            content = content,
            downloadLabel = downloadLabel,
            shareLabel = stringResource(R.string.action_share),
            onDownload = {
                when (content) {
                    is FullScreenMediaContent.Photo ->
                        viewModel.exportBitmapToGallery(context, content.bitmap, content.title)
                    is FullScreenMediaContent.Video ->
                        viewModel.downloadRenderedMp4(context, content.mp4File.absolutePath, content.title)
                }
            },
            onShare = when (content) {
                is FullScreenMediaContent.Video -> {
                    {
                        val ok = StudioMediaExporter.shareFile(
                            context = context,
                            file = content.mp4File,
                            mimeType = "video/mp4",
                            chooserTitle = "Share MP4 Reel"
                        )
                        if (!ok) onShowSnackbar("Could not open share chooser for MP4.")
                    }
                }
                is FullScreenMediaContent.Photo -> content.localFile?.let { file ->
                    {
                        StudioMediaExporter.shareFile(context, file, "image/png", "Share Scene Frame")
                    }
                }
            },
            onDismiss = { fullScreenContent = null }
        )
    }
}

@Composable
private fun PipelineProgressBanner(
    title: String,
    progress: Float?
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = ElectricCyan
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = ElectricCyan
                )
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = ElectricCyan,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }
        }
    }
}
