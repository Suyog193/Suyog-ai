package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.viewmodel.ImageGenUiState
import com.example.ui.viewmodel.MediaStudioViewModel
import java.io.File

/**
 * Minimal single-prompt Image Studio:
 * Users describe ratio, quality, style & exclusions right inside ONE prompt box.
 * Smart HD defaults apply automatically when not specified, plus optional Gallery upload for photo/background edits.
 */
@Composable
fun ImageStudioScreen(
    viewModel: MediaStudioViewModel,
    currentLanguage: AppLanguage,
    autoConfirmGeneration: Boolean,
    onSetAutoConfirmGeneration: (Boolean) -> Unit,
    onNavigateToVideo: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val strings = LocalStudioStrings.current
    val uiModel by viewModel.imageState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    val isHindi = currentLanguage == AppLanguage.HINDI

    val parsedDirectives = remember(uiModel.prompt) {
        PromptDirectiveParser.parseImagePrompt(uiModel.prompt)
    }

    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    var showCostConfirmDialog by remember { mutableStateOf(false) }
    var pendingRegenerateFlag by remember { mutableStateOf(false) }
    var rememberConfirmationChecked by remember { mutableStateOf(false) }
    var showFullScreenPreview by remember { mutableStateOf(false) }

    val referencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.loadReferenceImageFromUri(context, uri)
        }
    }

    val previewRatio = when (if (uiModel.prompt.isNotBlank()) parsedDirectives.aspectRatio else uiModel.selectedAspectRatio) {
        AspectRatioOption.LANDSCAPE_16_9 -> 16f / 9f
        AspectRatioOption.PORTRAIT_9_16 -> 3f / 4f
        AspectRatioOption.SQUARE_1_1 -> 1f
        AspectRatioOption.CLASSIC_4_3 -> 4f / 3f
    }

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
            // Minimal Header + Gallery Photo Upload
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.photoStudioTitle,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = if (isHindi) {
                            "बस प्रॉम्प्ट लिखें — रेशियो, क्वालिटी और स्टाइल अपने-आप समझ आएगा"
                        } else {
                            "Write everything in one prompt — smart HD auto-detect"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                }
                OutlinedButton(
                    onClick = {
                        referencePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("image_pick_reference_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.editPhotoButton)
                }
            }

            // Preview Stage
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(previewRatio)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    StudioSurfaceHigh,
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when (val state = uiModel.genState) {
                        is ImageGenUiState.Idle -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Image,
                                    contentDescription = null,
                                    tint = ElectricCyan.copy(alpha = 0.7f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = strings.readyToSynthesize,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isHindi) {
                                        "रेशियो, 4K/HD, स्टाइल या फोटो एडिट सीधे नीचे प्रॉम्प्ट में लिखें।"
                                    } else {
                                        "Mention ratio (9:16, 16:9), quality (4K/HD), or style right in the prompt."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is ImageGenUiState.Loading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = ElectricCyan,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(42.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = state.statusMessage,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ElectricCyan
                                )
                            }
                        }

                        is ImageGenUiState.Success -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { showFullScreenPreview = true }
                                    .testTag("image_generated_preview")
                            ) {
                                Image(
                                    bitmap = state.bitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.cd_generated_image),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                ) {
                                    IconButton(
                                        onClick = { viewModel.exportCurrentImageToGallery(context) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("image_overlay_download_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Download,
                                            contentDescription = "Download photo to phone gallery",
                                            tint = ElectricCyan
                                        )
                                    }
                                }
                                Surface(
                                    color = Color.Black.copy(alpha = 0.68f),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Fullscreen,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        val verifiedLabel = state.validatedInfo?.let {
                                            "${it.resolutionLabel} · ${it.fileSizeLabel}"
                                        }
                                        Text(
                                            text = if (verifiedLabel != null) {
                                                if (isHindi) "$verifiedLabel · देखें" else "$verifiedLabel · Tap to view"
                                            } else {
                                                if (isHindi) "फ़ुल स्क्रीन देखें" else "Tap to view"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        is ImageGenUiState.Error -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (isHindi) "फ़ोटो तैयार नहीं हो सकी" else "Photo Unavailable Right Now",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isHindi) {
                                        "दोबारा कोशिश करें या गैलरी फ़ोटो अपलोड करके एडिट करें।"
                                    } else {
                                        "Tap Retry or upload a gallery photo to edit instantly."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Clean neutral error banner with Retry
            val errorState = uiModel.genState as? ImageGenUiState.Error
            if (errorState != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("image_error_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = errorState.message,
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
                                    viewModel.generateImage(context, currentLanguage)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("image_retry_error_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isHindi) "फिर से प्रयास" else "Retry")
                            }
                            OutlinedButton(
                                onClick = {
                                    referencePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("image_error_gallery_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isHindi) "गैलरी फ़ोटो" else "Edit Photo")
                            }
                        }
                    }
                }
            }

            // Verified output actions
            val successState = uiModel.genState as? ImageGenUiState.Success
            if (successState != null && successState.validatedInfo != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.exportCurrentImageToGallery(context) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioSuccess,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("image_save_png_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.savePngCta)
                    }
                    OutlinedButton(
                        onClick = {
                            if (autoConfirmGeneration) {
                                viewModel.generateImage(context, currentLanguage, isRegenerate = true)
                            } else {
                                pendingRegenerateFlag = true
                                rememberConfirmationChecked = false
                                showCostConfirmDialog = true
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("image_regenerate_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "फिर बनाएं" else "Regenerate")
                    }
                    IconButton(
                        onClick = {
                            viewModel.sendGeneratedImageToVideoStudio()
                            onNavigateToVideo()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("image_animate_video_button")
                    ) {
                        Icon(Icons.Filled.MovieCreation, contentDescription = strings.animateCta, tint = ElectricCyan)
                    }
                    IconButton(
                        onClick = {
                            val ok = StudioMediaExporter.shareFile(
                                context = context,
                                file = File(successState.localFilePath),
                                mimeType = "image/png",
                                chooserTitle = "Share Studio Image"
                            )
                            if (!ok) onShowSnackbar("Unable to share image file.")
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("image_share_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
                    }
                }
            }

            // Compact Gallery Reference Photo Indicator (no option chip walls)
            uiModel.referenceBitmap?.let { refBmp ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            bitmap = refBmp.asImageBitmap(),
                            contentDescription = "Selected gallery photo for editing",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "गैलरी फ़ोटो जुड़ा हुआ है" else "Gallery Photo Attached",
                                style = MaterialTheme.typography.titleSmall,
                                color = ElectricCyan
                            )
                            Text(
                                text = if (isHindi) {
                                    "प्रॉम्प्ट में लिखें क्या बदलना है (जैसे: white background, sunset background, blur background, enhance hd)।"
                                } else {
                                    "Type your edit below (e.g. white background, sunset background, blur background, enhance hd)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { viewModel.clearReferenceImage() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove selected photo")
                        }
                    }
                }
            }

            // Single Prompt Box (ratio, quality, style & exclusions all auto-detected here)
            OutlinedTextField(
                value = uiModel.prompt,
                onValueChange = { viewModel.updateImagePrompt(it) },
                label = {
                    Text(
                        if (uiModel.referenceBitmap != null) {
                            if (isHindi) "फ़ोटो एडिट प्रॉम्प्ट" else "Photo Edit Prompt"
                        } else {
                            strings.visualPromptLabel
                        }
                    )
                },
                placeholder = {
                    Text(
                        if (uiModel.referenceBitmap != null) {
                            if (isHindi) {
                                "जैसे: sunset background laga do aur face bilkul same rakho…"
                            } else {
                                "e.g. Replace with sunset beach background, keep face exact…"
                            }
                        } else if (isHindi) {
                            "जैसे: 9:16 4K cinematic portrait of tiger in rain, no text…"
                        } else {
                            "e.g. 9:16 4K cinematic mountain sunrise, no watermark…"
                        }
                    )
                },
                minLines = 3,
                maxLines = 6,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        dismissKeyboard()
                        if (uiModel.prompt.isNotBlank() && uiModel.genState !is ImageGenUiState.Loading) {
                            viewModel.generateImage(context, currentLanguage, isRegenerate = false)
                        }
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_prompt_input")
            )

            // Read-only auto-detected directive summary (zero interactive chip walls)
            if (uiModel.referenceBitmap == null) {
                Text(
                    text = buildString {
                        append(if (isHindi) "ऑटो सेटिंग: " else "Auto: ")
                        append(parsedDirectives.aspectRatio.wireValue)
                        append(" · ")
                        append(parsedDirectives.resolution.wireValue)
                        append(" · ")
                        append(parsedDirectives.stylePreset)
                        if (parsedDirectives.negativePrompt.isNotBlank()) {
                            append(" · ")
                            append(if (isHindi) "हटाएं: " else "No: ")
                            append(parsedDirectives.negativePrompt.take(28))
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            // Primary Generate Action
            Button(
                onClick = {
                    dismissKeyboard()
                    if (autoConfirmGeneration) {
                        viewModel.generateImage(context, currentLanguage, isRegenerate = false)
                    } else {
                        pendingRegenerateFlag = false
                        rememberConfirmationChecked = false
                        showCostConfirmDialog = true
                    }
                },
                enabled = uiModel.prompt.isNotBlank() && uiModel.genState !is ImageGenUiState.Loading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("image_generate_button")
            ) {
                SuyogSymbolIcon(size = 18.dp, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiModel.referenceBitmap != null) {
                        if (isHindi) "फ़ोटो एडिट करें" else "Apply Photo Edit"
                    } else {
                        strings.generateImageCta
                    },
                    style = MaterialTheme.typography.titleSmall
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showCostConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showCostConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = strings.costDialogTitle,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.costDialogImageBody,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "${parsedDirectives.aspectRatio.wireValue} · ${parsedDirectives.resolution.wireValue} · ${parsedDirectives.stylePreset}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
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
                        val regen = pendingRegenerateFlag
                        showCostConfirmDialog = false
                        viewModel.generateImage(context, currentLanguage, isRegenerate = regen)
                    },
                    modifier = Modifier.testTag("confirm_image_cost_button")
                ) {
                    Text(strings.costDialogProceed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCostConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_image_cost_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    val fullScreenSuccess = uiModel.genState as? ImageGenUiState.Success
    if (showFullScreenPreview && fullScreenSuccess != null) {
        val localFile = File(fullScreenSuccess.localFilePath).takeIf { it.exists() }
        FullScreenMediaViewerDialog(
            content = FullScreenMediaContent.Photo(
                title = uiModel.prompt.ifBlank { strings.photoStudioTitle },
                subtitle = "${parsedDirectives.resolution.wireValue} · ${parsedDirectives.aspectRatio.wireValue}",
                bitmap = fullScreenSuccess.bitmap,
                localFile = localFile
            ),
            downloadLabel = if (isHindi) "गैलरी में डाउनलोड करें" else "Download to Gallery",
            shareLabel = stringResource(R.string.action_share),
            onDownload = { viewModel.exportCurrentImageToGallery(context) },
            onShare = localFile?.let { file ->
                {
                    val ok = StudioMediaExporter.shareFile(
                        context = context,
                        file = file,
                        mimeType = "image/png",
                        chooserTitle = "Share Studio Image"
                    )
                    if (!ok) onShowSnackbar("Unable to share image file.")
                }
            },
            onDismiss = { showFullScreenPreview = false }
        )
    }
}
