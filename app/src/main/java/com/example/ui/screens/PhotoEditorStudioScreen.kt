package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiPhotoEditResult
import com.example.data.ai.AiPhotoEditorService
import com.example.data.ai.AiPhotoEditorTool
import com.example.data.ai.GeminiAiService
import com.example.data.local.GuestFeatureType
import com.example.data.local.GuestQuotaManager
import com.example.data.model.AppLanguage
import com.example.media.StudioMediaExporter
import com.example.ui.theme.PastelMintAccent
import com.example.ui.theme.PastelPinkAccent
import com.example.ui.theme.PastelPinkBg
import com.example.ui.theme.PastelPinkBorder
import com.example.ui.theme.PastelPurpleAccent
import com.example.ui.theme.PastelSkyAccent
import kotlinx.coroutines.launch

/**
 * Friendly 5-Tool AI Photo Editor:
 * - Remove Background (true transparent PNG cutout)
 * - Replace Background
 * - Add Object
 * - Remove Object
 * - Enhance HD
 * Zero broad storage permissions: uses Android Photo Picker + MediaStore export.
 */
@Composable
fun PhotoEditorStudioScreen(
    currentLanguage: AppLanguage,
    aiService: GeminiAiService,
    isGuestMode: Boolean,
    guestQuotaManager: GuestQuotaManager,
    onGuestLimitReached: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = currentLanguage == AppLanguage.HINDI
    val editorService = remember(aiService) { AiPhotoEditorService(aiService) }

    var selectedTool by remember { mutableStateOf(AiPhotoEditorTool.REMOVE_BACKGROUND) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var editedResult by remember { mutableStateOf<AiPhotoEditResult?>(null) }
    var editPrompt by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = StudioMediaExporter.decodeScaledBitmapFromUri(context, uri, maxDimension = 1440)
                if (decoded != null) {
                    sourceBitmap = decoded
                    editedResult = null
                } else {
                    onShowSnackbar(
                        if (isHindi) "फ़ोटो लोड नहीं हो सकी। कृपया दूसरी फ़ोटो चुनें।"
                        else "Could not load photo. Please pick another image."
                    )
                }
            }
        }
    }

    fun toolIcon(tool: AiPhotoEditorTool): ImageVector = when (tool) {
        AiPhotoEditorTool.REMOVE_BACKGROUND -> Icons.Filled.ContentCut
        AiPhotoEditorTool.REPLACE_BACKGROUND -> Icons.Filled.Landscape
        AiPhotoEditorTool.ADD_OBJECT -> Icons.Filled.LibraryAdd
        AiPhotoEditorTool.REMOVE_OBJECT -> Icons.Filled.DeleteSweep
        AiPhotoEditorTool.ENHANCE_PHOTO -> Icons.Filled.AutoFixHigh
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Welcoming Header
        Card(
            colors = CardDefaults.cardColors(containerColor = PastelPinkBg),
            border = BorderStroke(1.dp, PastelPinkBorder),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isHindi) "मैजिक AI फ़ोटो एडिटर" else "Magic AI Photo Editor",
                    style = MaterialTheme.typography.titleLarge,
                    color = PastelPinkAccent
                )
                Text(
                    text = if (isHindi) {
                        "बैकग्राउंड हटाएं, बैकग्राउंड बदलें, चीज़ें जोड़ें/हटाएं या फ़ोटो HD बनाएं — बस 1 टैप में!"
                    } else {
                        "Remove or replace backgrounds, add or erase objects, and sharpen photos in 1 tap!"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 5-Tool Friendly Pill Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiPhotoEditorTool.entries.forEach { tool ->
                FilterChip(
                    selected = selectedTool == tool,
                    onClick = { selectedTool = tool },
                    leadingIcon = {
                        Icon(
                            imageVector = toolIcon(tool),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (isHindi) tool.titleHi else tool.titleEn) },
                    modifier = Modifier.testTag("photo_editor_tool_${tool.name.lowercase()}")
                )
            }
        }

        // Photo Picker & Preview Canvas
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val previewBmp = (editedResult?.bitmap ?: sourceBitmap)?.takeIf { !it.isRecycled }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    if (editedResult?.isTransparentCutout == true) {
                        // Subtle transparency checkerboard behind transparent PNG cutouts
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cell = 16.dp.toPx()
                            val cols = (size.width / cell).toInt() + 1
                            val rows = (size.height / cell).toInt() + 1
                            for (r in 0 until rows) {
                                for (c in 0 until cols) {
                                    val light = (r + c) % 2 == 0
                                    drawRect(
                                        color = if (light) Color(0xFFF3F4F6) else Color(0xFFE5E7EB),
                                        topLeft = Offset(c * cell, r * cell),
                                        size = Size(cell, cell)
                                    )
                                }
                            }
                        }
                    }

                    if (previewBmp != null) {
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = "Selected photo preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = null,
                                tint = PastelSkyAccent,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (isHindi) "एडिट करने के लिए अपनी फ़ोटो चुनें" else "Pick a photo to edit",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isHindi) selectedTool.subtitleHi else selectedTool.subtitleEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("photo_editor_pick_button")
                ) {
                    Icon(imageVector = Icons.Filled.AddPhotoAlternate, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (sourceBitmap == null) {
                            if (isHindi) "गैलरी से फ़ोटो चुनें" else "Choose Photo from Gallery"
                        } else {
                            if (isHindi) "दूसरी फ़ोटो चुनें" else "Pick Different Photo"
                        }
                    )
                }

                if (selectedTool.needsPromptInput) {
                    OutlinedTextField(
                        value = editPrompt,
                        onValueChange = { editPrompt = it },
                        label = { Text(if (isHindi) selectedTool.titleHi else selectedTool.titleEn) },
                        placeholder = {
                            Text(if (isHindi) selectedTool.promptPlaceholderHi else selectedTool.promptPlaceholderEn)
                        },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("photo_editor_prompt_input")
                    )
                }

                // Big Rounded Apply Action Button
                Button(
                    onClick = {
                        val bmp = sourceBitmap?.takeIf { !it.isRecycled }
                        if (bmp == null) {
                            onShowSnackbar(
                                if (isHindi) "पहले गैलरी से फ़ोटो चुनें!" else "Please choose a photo first!"
                            )
                            return@Button
                        }
                        if (selectedTool.needsPromptInput && editPrompt.isBlank()) {
                            onShowSnackbar(
                                if (isHindi) "बताएं कि फ़ोटो में क्या बदलना है।" else "Please describe what you want to change."
                            )
                            return@Button
                        }
                        if (isGuestMode && !guestQuotaManager.canUseFeatureInGuestMode()) {
                            onGuestLimitReached()
                            return@Button
                        }
                        scope.launch {
                            isProcessing = true
                            try {
                                val res = editorService.runPhotoEdit(
                                    sourceBitmap = bmp,
                                    tool = selectedTool,
                                    userInput = editPrompt
                                )
                                editedResult = res
                                if (isGuestMode) guestQuotaManager.recordUsage(GuestFeatureType.PHOTO)
                                onShowSnackbar(
                                    if (isHindi) "फ़ोटो एडिट हो गई! (${res.engineUsed})"
                                    else "Photo edited! (${res.engineUsed})"
                                )
                            } catch (e: Exception) {
                                onShowSnackbar(
                                    e.localizedMessage
                                        ?: if (isHindi) "फ़ोटो एडिट नहीं हो सकी। कृपया दोबारा कोशिश करें।"
                                        else "Photo edit could not finish. Please try again."
                                )
                            } finally {
                                isProcessing = false
                            }
                        }
                    },
                    enabled = !isProcessing && sourceBitmap != null,
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PastelPurpleAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("photo_editor_apply_button")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(if (isHindi) "मैजिक एडिट हो रहा है…" else "Editing your photo…")
                    } else {
                        Icon(imageVector = toolIcon(selectedTool), contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "${selectedTool.titleHi} करें" else "Apply ${selectedTool.titleEn}",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }

                // Download & Share edited result
                editedResult?.bitmap?.takeIf { !it.isRecycled }?.let { finalBmp ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = editedResult?.engineUsed.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = PastelMintAccent
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            StudioMediaExporter.exportPngToGallery(
                                                context = context,
                                                bitmap = finalBmp,
                                                displayTitle = "suyog_${selectedTool.name.lowercase()}"
                                            ).onSuccess {
                                                onShowSnackbar(
                                                    if (isHindi) "फ़ोटो गैलरी में सेव हो गई!"
                                                    else "Saved to Gallery → Pictures/SuyogAiStudio"
                                                )
                                            }.onFailure { err ->
                                                onShowSnackbar(err.localizedMessage ?: "Save failed.")
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("photo_editor_save_button")
                                ) {
                                    Icon(imageVector = Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isHindi) "गैलरी में सेव" else "Save PNG")
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val file = StudioMediaExporter.saveBitmapToAppStorage(
                                                context = context,
                                                bitmap = finalBmp,
                                                prefix = "edited_photo"
                                            )
                                            StudioMediaExporter.shareFile(
                                                context = context,
                                                file = file,
                                                mimeType = "image/png",
                                                chooserTitle = if (isHindi) "एडिट फ़ोटो शेयर करें" else "Share Edited Photo"
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("photo_editor_share_button")
                                ) {
                                    Icon(imageVector = Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isHindi) "शेयर करें" else "Share")
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
