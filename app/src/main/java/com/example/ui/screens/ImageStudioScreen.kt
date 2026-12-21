package com.example.ui.screens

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
import androidx.compose.material.icons.filled.TravelExplore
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
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.ImageResolutionOption
import com.example.data.model.ImageSpeedMode
import com.example.data.model.StudioStylePresets
import com.example.data.model.ThirdPartyImageEngine
import com.example.media.StudioMediaExporter
import com.example.ui.components.FullScreenMediaContent
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.SmartReferenceResearchPanel
import com.example.ui.components.SuyogSymbolIcon
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.viewmodel.ImageGenUiState
import com.example.ui.viewmodel.MediaStudioViewModel
import java.io.File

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
                        text = strings.photoStudioTitle,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = if (currentLanguage == AppLanguage.HINDI) {
                            "अनलिमिटेड 3P AI फ़ोटो · ${uiModel.selectedEngine.labelHi} · ${uiModel.selectedResolution.wireValue}"
                        } else {
                            "Unlimited 3P AI Photo · ${uiModel.selectedEngine.labelEn} · ${uiModel.selectedResolution.wireValue}"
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
                    modifier = Modifier.testTag("image_pick_reference_button")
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
                        .aspectRatio(
                            when (uiModel.selectedAspectRatio) {
                                AspectRatioOption.LANDSCAPE_16_9 -> 16f / 9f
                                AspectRatioOption.PORTRAIT_9_16 -> 3f / 4f
                                AspectRatioOption.SQUARE_1_1 -> 1f
                                AspectRatioOption.CLASSIC_4_3 -> 4f / 3f
                            }
                        )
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
                                    text = strings.readyToSynthesizeHint,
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
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (currentLanguage == AppLanguage.HINDI) {
                                        "${uiModel.selectedResolution.wireValue} · ${uiModel.selectedStyle} तैयार हो रहा है…"
                                    } else {
                                        "Target ${uiModel.selectedResolution.wireValue} · ${uiModel.selectedStyle}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                // Side Download shortcut right on the rendered image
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
                                // Verified dimensions & tap-to-view badge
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
                                                if (currentLanguage == AppLanguage.HINDI) "$verifiedLabel · देखें" else "$verifiedLabel · Tap to view"
                                            } else {
                                                if (currentLanguage == AppLanguage.HINDI) "फ़ुल स्क्रीन देखें" else "Tap to view"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                                // Automated Vision AI Quality Control Badge
                                state.qualityReport?.let { qc ->
                                    Surface(
                                        color = if (qc.passed) {
                                            StudioSuccess.copy(alpha = 0.88f)
                                        } else {
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.90f)
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(10.dp)
                                            .testTag("image_vision_qc_badge")
                                    ) {
                                        val timeSuffix = if (state.generationTimeMs > 0L) {
                                            String.format(java.util.Locale.US, " · %.1fs", state.generationTimeMs / 1000.0)
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = if (qc.visionEvaluated) {
                                                "AI QC ${qc.score}%$timeSuffix"
                                            } else {
                                                "QC ${qc.score}%$timeSuffix"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.Black,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                // Verified Google Reference Grounding Badge
                                state.googleReferenceTitle?.takeIf { it.isNotBlank() }?.let { refTitle ->
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.72f),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(10.dp)
                                            .testTag("image_google_ref_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.TravelExplore,
                                                contentDescription = null,
                                                tint = ElectricCyan,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "Google Ref · ${refTitle.take(24)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White
                                            )
                                        }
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
                                    text = if (currentLanguage == AppLanguage.HINDI) {
                                        "फ़ोटो जनरेट नहीं हो सकी"
                                    } else {
                                        "Third-Party Engine Busy"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (currentLanguage == AppLanguage.HINDI) {
                                        "नीचे दूसरा थर्ड-पार्टी इंजन चुनें या दोबारा प्रयास करें।"
                                    } else {
                                        "Switch third-party engine or tap Retry below."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Adaptive Third-Party Retry & Engine Switch Error Card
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
                                    val nextEngine = when (uiModel.selectedEngine) {
                                        ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA -> ThirdPartyImageEngine.POLLINATIONS_FLUX
                                        ThirdPartyImageEngine.POLLINATIONS_TURBO -> ThirdPartyImageEngine.AI_HORDE_SDXL
                                        ThirdPartyImageEngine.AI_HORDE_SDXL -> ThirdPartyImageEngine.ADOBE_FIREFLY_ULTRA
                                        else -> ThirdPartyImageEngine.POLLINATIONS_TURBO
                                    }
                                    viewModel.updateImageEngine(nextEngine)
                                    viewModel.generateImage(context, currentLanguage)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("image_switch_engine_button")
                            ) {
                                Text(
                                    text = if (currentLanguage == AppLanguage.HINDI) "दूसरा 3P इंजन" else "Try Alt 3P"
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    dismissKeyboard()
                                    viewModel.generateImage(context, currentLanguage)
                                },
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
                                Text(
                                    text = if (currentLanguage == AppLanguage.HINDI) "फिर से प्रयास" else "Retry Photo"
                                )
                            }
                        }
                    }
                }
            }

            // Action Bar when Image Generated & Verified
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
                        Text(if (currentLanguage == AppLanguage.HINDI) "फिर बनाएं" else "Regenerate")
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

            // Reference Image Strip — Exact Gallery Photo Editing Mode (like ChatGPT / Gemini)
            uiModel.referenceBitmap?.let { refBmp ->
                val isHindi = currentLanguage == AppLanguage.HINDI
                val quickEditActions = if (isHindi) {
                    listOf(
                        "सफ़ेद बैकग्राउंड" to "Background clean aur pure white kar do, mera chehra aur subject bilkul same rakho",
                        "बैकग्राउंड ब्लर" to "Background DSLR portrait blur kar do, main subject sharp rakho",
                        "ऑब्जेक्ट हटाएं" to "Photo ke piche se unwanted person ya extra object hata do aur natural fill karo",
                        "स्टूडियो बैकग्राउंड" to "Clean professional studio background laga do, mera face aur kapde same rakho",
                        "HD क्लियर करें" to "Photo ki lighting aur HD clarity enhance kar do, face natural rakho"
                    )
                } else {
                    listOf(
                        "Clean White BG" to "Clean and remove the background, replace with a crisp pure white background while keeping the exact subject untouched",
                        "Blur Background" to "Apply natural DSLR portrait background blur while keeping the main subject sharp and identical",
                        "Remove Subject" to "Remove the unwanted background person or extra object cleanly and fill naturally without altering the main subject",
                        "Studio Backdrop" to "Replace background with a clean soft professional studio backdrop while keeping face and clothes identical",
                        "HD Enhance" to "Enhance lighting, sharpness, and HD clarity naturally without changing the person"
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                bitmap = refBmp.asImageBitmap(),
                                contentDescription = "Selected gallery photo for exact editing",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindi) "गैलरी फ़ोटो एडिट मोड ऑन" else "Exact Gallery Photo Edit Active",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ElectricCyan
                                )
                                Text(
                                    text = if (isHindi) {
                                        "आपकी यही असली फ़ोटो एडिट होगी (बैकग्राउंड क्लीन, सब्जेक्ट हटाएं या कोई भी बदलाव)।"
                                    } else {
                                        "Edits your exact selected photo (clean BG, remove subject/object, retouch) without changing who you are."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { viewModel.clearReferenceImage() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove reference photo")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickEditActions.forEachIndexed { idx, (label, promptText) ->
                                FilterChip(
                                    selected = uiModel.prompt.equals(promptText, ignoreCase = true),
                                    onClick = {
                                        dismissKeyboard()
                                        viewModel.updateImagePrompt(promptText)
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("photo_quick_edit_chip_$idx")
                                )
                            }
                        }
                    }
                }
            }

            // Prompt Editor (auto-hides keyboard on IME Search/Done)
            OutlinedTextField(
                value = uiModel.prompt,
                onValueChange = { viewModel.updateImagePrompt(it) },
                label = {
                    Text(
                        if (uiModel.referenceBitmap != null) {
                            if (currentLanguage == AppLanguage.HINDI) "फ़ोटो में क्या एडिट करना है लिखें" else "Describe exact photo edit"
                        } else {
                            strings.visualPromptLabel
                        }
                    )
                },
                placeholder = {
                    Text(
                        if (uiModel.referenceBitmap != null) {
                            if (currentLanguage == AppLanguage.HINDI) {
                                "जैसे: बैकग्राउंड साफ़ और सफ़ेद कर दो, या पीछे खड़ा व्यक्ति हटा दो…"
                            } else {
                                "e.g. Clean white background, remove the person behind me, or blur the background…"
                            }
                        } else if (currentLanguage == AppLanguage.HINDI) {
                            "जो आप बनाना चाहते हैं वही लिखें (हिंदी, Hinglish या English में)…"
                        } else {
                            "Describe exactly what you want to create (English, Hindi, or Hinglish)…"
                        }
                    )
                },
                minLines = 3,
                maxLines = 5,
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

            // MODULE 1 & 3: Negative Prompt (Exclude unwanted objects) + Vision QC toggle
            OutlinedTextField(
                value = uiModel.negativePrompt,
                onValueChange = { viewModel.updateImageNegativePrompt(it) },
                label = {
                    Text(
                        if (currentLanguage == AppLanguage.HINDI) {
                            "नेगेटिव प्रॉम्प्ट (क्या नहीं चाहिए - वैकल्पिक)"
                        } else {
                            "Negative Prompt — Exclude unwanted objects (optional)"
                        }
                    )
                },
                placeholder = {
                    Text(
                        if (currentLanguage == AppLanguage.HINDI) {
                            "जैसे: no human, no text, no watermark, no extra objects"
                        } else {
                            "e.g. no human, no face, no watermark, no text, no clutter"
                        }
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_negative_prompt_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = uiModel.qualityControlEnabled,
                    onClick = { viewModel.toggleImageQualityControl(!uiModel.qualityControlEnabled) },
                    label = {
                        Text(
                            if (currentLanguage == AppLanguage.HINDI) {
                                if (uiModel.qualityControlEnabled) "AI विज़न QC: चालू" else "AI विज़न QC: बंद"
                            } else {
                                if (uiModel.qualityControlEnabled) "Vision AI Quality Check: ON" else "Vision AI Quality Check: OFF"
                            }
                        )
                    },
                    modifier = Modifier.testTag("image_qc_toggle_chip")
                )
            }

            // MODULE 3: Optional Enhanced Prompt Intelligence Preview Card
            uiModel.enhancedPlanPreview?.let { plan ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    border = BorderStroke(
                        1.dp,
                        if (plan.hasContradiction) MaterialTheme.colorScheme.error else ElectricCyan.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("image_enhanced_preview_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) {
                                    "स्मार्ट एन्हांस्ड प्रॉम्प्ट प्रीव्यू"
                                } else {
                                    "Smart Enhanced Prompt Preview"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = ElectricCyan
                            )
                            Text(
                                text = "Subject: ${plan.mainSubject.take(28)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (plan.hasContradiction && plan.clarificationQuestion.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = plan.clarificationQuestion,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Text(
                            text = plan.enhancedPrompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (plan.negativePrompt.isNotBlank()) {
                            Text(
                                text = "Auto-Exclude: ${plan.negativePrompt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { viewModel.dismissImageEnhancedPreview() },
                                modifier = Modifier.testTag("image_preview_dismiss_button")
                            ) {
                                Text(if (currentLanguage == AppLanguage.HINDI) "बंद करें" else "Dismiss")
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = { viewModel.applyImageEnhancedPreviewToPrompt() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("image_preview_apply_button")
                            ) {
                                Text(if (currentLanguage == AppLanguage.HINDI) "लागू करें" else "Apply Prompt")
                            }
                        }
                    }
                }
            }

            // MODULE 2: Generation Speed vs Quality Mode Selector (Fast / Balanced / High Quality)
            Text(
                text = if (currentLanguage == AppLanguage.HINDI) "स्पीड और क्वालिटी मोड" else "SPEED & QUALITY MODE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImageSpeedMode.entries.forEach { mode ->
                    FilterChip(
                        selected = uiModel.speedMode == mode,
                        onClick = {
                            dismissKeyboard()
                            viewModel.updateImageSpeedMode(mode)
                        },
                        label = {
                            Text(if (currentLanguage == AppLanguage.HINDI) mode.labelHi else mode.labelEn)
                        },
                        modifier = Modifier.testTag("image_speed_mode_${mode.wireValue.lowercase()}")
                    )
                }
            }
            Text(
                text = if (currentLanguage == AppLanguage.HINDI) uiModel.speedMode.hintHi else uiModel.speedMode.hintEn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Unlimited Third-Party AI Engine Selector
            Text(
                text = if (currentLanguage == AppLanguage.HINDI) "अनलिमिटेड थर्ड-पार्टी AI इंजन" else "UNLIMITED THIRD-PARTY AI ENGINE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                            viewModel.updateImageEngine(engine)
                        },
                        label = {
                            Text(if (currentLanguage == AppLanguage.HINDI) engine.labelHi else engine.labelEn)
                        },
                        modifier = Modifier.testTag("image_engine_${engine.wireValue.lowercase()}")
                    )
                }
            }

            // Automatic Google Subject Reference Search Card (identifies real people, characters & landmarks first)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    if (uiModel.googleReferenceSearchEnabled) {
                        ElectricCyan.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_google_ref_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.TravelExplore,
                        contentDescription = null,
                        tint = if (uiModel.googleReferenceSearchEnabled) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (currentLanguage == AppLanguage.HINDI) {
                                "Google रेफ़रेंस स्मार्ट सर्च"
                            } else {
                                "Google Reference Smart Search"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (currentLanguage == AppLanguage.HINDI) {
                                "इमेज बनाने से पहले Google पर पहचान सर्च करके सटीक आउटपुट देता है"
                            } else {
                                "Searches Google to identify people, characters & landmarks before generating"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiModel.googleReferenceSearchEnabled,
                        onCheckedChange = { enabled ->
                            dismissKeyboard()
                            viewModel.toggleGoogleReferenceSearch(enabled)
                        },
                        modifier = Modifier.testTag("image_google_ref_switch")
                    )
                }
            }

            // Smart Internet Reference Research Panel
            SmartReferenceResearchPanel(
                tagPrefix = "photo",
                currentLanguage = currentLanguage,
                enabled = uiModel.smartResearchEnabled,
                referenceCount = uiModel.referenceCount,
                creativeFreedom = uiModel.creativeFreedom,
                researchState = uiModel.researchState,
                canResearchNow = uiModel.prompt.isNotBlank() && uiModel.genState !is ImageGenUiState.Loading,
                onToggleEnabled = {
                    dismissKeyboard()
                    viewModel.togglePhotoSmartResearch(it)
                },
                onSelectReferenceCount = { viewModel.updatePhotoReferenceCount(it) },
                onSelectCreativeFreedom = { viewModel.updatePhotoCreativeFreedom(it) },
                onResearchNow = {
                    dismissKeyboard()
                    viewModel.researchPhotoReferences()
                },
                onShowMessage = onShowSnackbar
            )

            // Aspect Ratio Selector
            Text(
                text = strings.aspectRatioHeading,
                style = MaterialTheme.typography.labelMedium,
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
                        onClick = { viewModel.updateImageAspectRatio(ratio) },
                        label = { Text(ratio.label) },
                        modifier = Modifier.testTag("image_ratio_${ratio.wireValue}")
                    )
                }
            }

            // Resolution Selector (1K, 2K, 4K) with live pixel readout
            Text(
                text = strings.resolutionHeading,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImageResolutionOption.entries.forEach { res ->
                    val (pw, ph) = com.example.data.ai.ThirdPartyMediaAiService.targetDimensionsFor(
                        uiModel.selectedAspectRatio,
                        res
                    )
                    FilterChip(
                        selected = uiModel.selectedResolution == res,
                        onClick = { viewModel.updateImageResolution(res) },
                        label = { Text("${res.label} · ${pw}×${ph}") },
                        modifier = Modifier.testTag("image_resolution_${res.wireValue.lowercase()}")
                    )
                }
            }
            Text(
                text = "${uiModel.selectedResolution.label}: ${uiModel.selectedResolution.detailHint}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Style Preset Chips
            Text(
                text = strings.stylePresetHeading,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioStylePresets.imagePresets.forEach { preset ->
                    FilterChip(
                        selected = uiModel.selectedStyle == preset,
                        onClick = { viewModel.updateImageStyle(preset) },
                        label = { Text(preset) }
                    )
                }
            }

            // Generate + Enhance Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        dismissKeyboard()
                        viewModel.enhanceImagePrompt()
                    },
                    enabled = uiModel.prompt.isNotBlank() && !uiModel.enhancingPrompt,
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("image_enhance_prompt_button")
                ) {
                    if (uiModel.enhancingPrompt) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        SuyogSymbolIcon(size = 18.dp, contentDescription = null)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.enhanceButton)
                }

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
                        .weight(1f)
                        .height(52.dp)
                        .testTag("image_generate_button")
                ) {
                    SuyogSymbolIcon(size = 18.dp, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiModel.referenceBitmap != null) strings.editWithGeminiCta else strings.generateImageCta,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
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
                        text = "Config: ${uiModel.selectedAspectRatio.wireValue} · ${uiModel.selectedResolution.label} · ${uiModel.selectedStyle}" +
                            if (uiModel.smartResearchEnabled) " · Smart Refs (${uiModel.referenceCount}, ${uiModel.creativeFreedom.labelEn})" else "",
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
                subtitle = "${uiModel.selectedResolution.wireValue} · ${uiModel.selectedAspectRatio.wireValue} · ${uiModel.selectedStyle}",
                bitmap = fullScreenSuccess.bitmap,
                localFile = localFile
            ),
            downloadLabel = if (currentLanguage == AppLanguage.HINDI) "गैलरी में डाउनलोड करें" else "Download to Gallery",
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
