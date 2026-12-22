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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.ai.intelligence.PromptDirectiveParser
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.media.StudioMediaExporter
import com.example.ui.components.FullScreenMediaContent
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.SuyogSymbolIcon
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet
import com.example.ui.viewmodel.MediaStudioViewModel
import com.example.ui.viewmodel.VideoPipelineUiState
import java.io.File
import java.util.Locale

/**
 * Minimal single-prompt Video Studio:
 * Users describe ratio, quality, duration, style, voiceover, music & captions right in ONE prompt box.
 * Smart HD defaults apply automatically, plus Photos to MP4 gallery upload.
 */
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
    val isHindi = currentLanguage == AppLanguage.HINDI

    val parsedDirectives = remember(uiModel.concept, currentLanguage) {
        PromptDirectiveParser.parseVideoPrompt(uiModel.concept, currentLanguage)
    }

    var showConfirmDialog by remember { mutableStateOf(false) }
    var rememberConfirmationChecked by remember { mutableStateOf(false) }
    var fullScreenContent by remember { mutableStateOf<FullScreenMediaContent?>(null) }

    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    fun triggerGenerateVideo() {
        dismissKeyboard()
        if (autoConfirmGeneration) {
            viewModel.autoCreateVideoReel(context, currentLanguage)
        } else {
            rememberConfirmationChecked = false
            showConfirmDialog = true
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
            // Minimal Header
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = strings.videoStudioTitle,
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = if (isHindi) {
                        "बस प्रॉम्प्ट लिखें — रेशियो, समय, क्वालिटी और ऑडियो अपने-आप सेट होगा"
                    } else {
                        "Describe everything in one prompt — smooth 30 FPS HD + audio"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )
            }

            // Single Prompt Box + Generate + Photos to MP4
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = uiModel.concept,
                        onValueChange = { viewModel.updateVideoConcept(it) },
                        label = { Text(strings.videoConceptLabel) },
                        placeholder = {
                            Text(
                                if (isHindi) {
                                    "जैसे: 9:16 15s बारिश में शहर का सिनेमैटिक वीडियो, बिना म्यूज़िक या हिंदी वॉइस के साथ…"
                                } else {
                                    "e.g. 9:16 15s cinematic rain over neon city with voiceover and soft music…"
                                }
                            )
                        },
                        minLines = 3,
                        maxLines = 6,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                dismissKeyboard()
                                if (uiModel.concept.isNotBlank() && !isBusy) {
                                    triggerGenerateVideo()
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

                    // Read-only auto-detected summary line (no chip walls)
                    Text(
                        text = buildString {
                            append(if (isHindi) "ऑटो सेटिंग: " else "Auto: ")
                            append(parsedDirectives.aspectRatio.wireValue)
                            append(" · ")
                            append(parsedDirectives.videoQuality.wireValue)
                            append(" · ~")
                            append(parsedDirectives.durationTarget.targetSeconds)
                            append("s")
                            val audioParts = mutableListOf<String>()
                            if (parsedDirectives.includeVoiceover) audioParts += if (isHindi) "आवाज़" else "Voice"
                            if (parsedDirectives.includeBgm) audioParts += if (isHindi) "म्यूज़िक" else "Music"
                            if (parsedDirectives.includeCaptions) audioParts += if (isHindi) "कैप्शन" else "Captions"
                            if (audioParts.isNotEmpty()) {
                                append(" · ").append(audioParts.joinToString(" + "))
                            } else {
                                append(" · ").append(if (isHindi) "साइलेंट" else "Silent")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Button(
                        onClick = { triggerGenerateVideo() },
                        enabled = uiModel.concept.isNotBlank() && !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("video_auto_generate_button")
                    ) {
                        SuyogSymbolIcon(size = 18.dp, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "वीडियो बनाएं" else "Generate Video",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            dismissKeyboard()
                            multiPhotoReelPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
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
                            text = if (isHindi) "गैलरी फ़ोटो से MP4 वीडियो बनाएं" else "Photos to MP4",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Pipeline Status / Progress
            when (val pState = uiModel.pipelineState) {
                is VideoPipelineUiState.DirectingStoryboard -> {
                    PipelineProgressBanner(title = pState.message, progress = null)
                }
                is VideoPipelineUiState.GeneratingFrames -> {
                    PipelineProgressBanner(
                        title = if (isHindi) {
                            "सीन ${pState.currentScene}/${pState.totalScenes} तैयार हो रहा है…"
                        } else {
                            "Creating Scene ${pState.currentScene} of ${pState.totalScenes}…"
                        },
                        progress = pState.currentScene.toFloat() / pState.totalScenes.coerceAtLeast(1)
                    )
                }
                is VideoPipelineUiState.RenderingMp4 -> {
                    PipelineProgressBanner(
                        title = if (isHindi) {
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
                                        viewModel.autoCreateVideoReel(context, currentLanguage)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("video_retry_now_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isHindi) "फिर से प्रयास" else "Retry")
                                }
                                OutlinedButton(
                                    onClick = {
                                        dismissKeyboard()
                                        multiPhotoReelPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("video_error_pick_photo_button")
                                ) {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isHindi) "फ़ोटो चुनें" else "Pick Photos")
                                }
                            }
                        }
                    }
                }
                else -> Unit
            }

            // Playable MP4 Player & Verified Download Bar
            val renderedPath = uiModel.lastRenderedMp4Path
            val validatedVideo = uiModel.lastValidatedVideoInfo
            if (!renderedPath.isNullOrBlank() && File(renderedPath).exists() && validatedVideo != null) {
                val mp4File = File(renderedPath)
                val verifiedSpec = "${validatedVideo.resolutionLabel} · ${(validatedVideo.durationMs / 1000L).coerceAtLeast(1)}s · ${validatedVideo.fileSizeLabel}" +
                    if (validatedVideo.hasAudioTrack) " · Audio" else ""
                val playerRatio = when (uiModel.selectedAspectRatio) {
                    AspectRatioOption.PORTRAIT_9_16 -> 9f / 16f
                    AspectRatioOption.SQUARE_1_1 -> 1f
                    AspectRatioOption.CLASSIC_4_3 -> 4f / 3f
                    AspectRatioOption.LANDSCAPE_16_9 -> 16f / 9f
                }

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
                                        title = uiModel.storyboard?.title ?: "Studio Video",
                                        subtitle = verifiedSpec,
                                        mp4File = mp4File
                                    )
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = StudioSuccess)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (isHindi) "MP4 वीडियो तैयार है" else "Verified MP4 Ready",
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
                                            title = uiModel.storyboard?.title ?: "Studio Video",
                                            subtitle = verifiedSpec,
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
                                .heightIn(max = 400.dp)
                                .aspectRatio(playerRatio, matchHeightConstraintsFirst = true)
                                .align(Alignment.CenterHorizontally)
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
                                        text = if (isHindi) {
                                            "प्रीव्यू लोड नहीं हो सका। फ़ुल स्क्रीन खोलें या डाउनलोड करें।"
                                        } else {
                                            "Preview unavailable inline. Open full screen or download."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(onClick = { inlineVideoError = false }) {
                                        Text(if (isHindi) "फिर से चलाएं" else "Retry")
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
                                onClick = { triggerGenerateVideo() },
                                enabled = !isBusy && uiModel.concept.isNotBlank(),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("video_regenerate_reel_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isHindi) "फिर बनाएं" else "Regenerate")
                            }
                            IconButton(
                                onClick = {
                                    val ok = StudioMediaExporter.shareFile(
                                        context = context,
                                        file = mp4File,
                                        mimeType = "video/mp4",
                                        chooserTitle = "Share MP4 Video"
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

                        Button(
                            onClick = {
                                val title = uiModel.storyboard?.title
                                    ?.takeIf { it.isNotBlank() }
                                    ?: uiModel.concept.take(60).ifBlank { "Suyog AI Studio Video" }
                                val ok = StudioMediaExporter.shareVideoToYouTubeOrChooser(
                                    context = context,
                                    file = mp4File,
                                    videoTitle = title
                                )
                                if (!ok) {
                                    onShowSnackbar(
                                        if (isHindi) "वीडियो शेयर खुल नहीं सका।" else "Could not open video share."
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("video_upload_youtube_button")
                        ) {
                            Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isHindi) "वीडियो शेयर / अपलोड करें" else "Share / Upload Video")
                        }
                    }
                }
            }

            // Read-only Scene Preview Summary (NO secondary prompt/caption edit boxes)
            val storyboard = uiModel.storyboard
            if (storyboard != null && uiModel.sceneBitmaps.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, StudioViolet.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${storyboard.title} · ${storyboard.scenes.size} scenes",
                            style = MaterialTheme.typography.titleSmall
                        )
                        storyboard.scenes.forEachIndexed { index, scene ->
                            val bmp = uiModel.sceneBitmaps[index] ?: return@forEachIndexed
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        fullScreenContent = FullScreenMediaContent.Photo(
                                            title = "Scene ${index + 1}: ${scene.title}",
                                            subtitle = "${scene.durationSeconds}s",
                                            bitmap = bmp
                                        )
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Scene ${index + 1} preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${String.format(Locale.US, "SCENE %02d", index + 1)} · ${scene.title}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ElectricCyan
                                    )
                                    Text(
                                        text = scene.caption.ifBlank { scene.sceneAction },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showConfirmDialog) {
        val summaryLine = "${parsedDirectives.aspectRatio.wireValue} · ${parsedDirectives.videoQuality.wireValue} · ~${parsedDirectives.durationTarget.targetSeconds}s"
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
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
                        showConfirmDialog = false
                        viewModel.autoCreateVideoReel(context, currentLanguage)
                    },
                    modifier = Modifier.testTag("confirm_video_frames_cost_button")
                ) {
                    Text(strings.costDialogProceed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    fullScreenContent?.let { content ->
        val downloadLabel = when (content) {
            is FullScreenMediaContent.Photo ->
                if (isHindi) "फ़ोटो गैलरी में सेव करें" else "Download Photo to Gallery"
            is FullScreenMediaContent.Video ->
                if (isHindi) "वीडियो गैलरी में डाउनलोड करें" else "Download MP4 to Gallery"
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
                            chooserTitle = "Share MP4 Video"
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
