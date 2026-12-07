package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.ChatAiEngine
import com.example.data.model.ChatMessage
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.PromptTarget
import com.example.data.model.StudioStylePresets
import com.example.media.StudioMediaExporter
import com.example.ui.components.SuyogSquareAppMark
import com.example.ui.components.SuyogSymbolIcon
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioViolet
import com.example.ui.viewmodel.ChatStreamUiState
import com.example.ui.viewmodel.DataUiState
import com.example.ui.viewmodel.PromptEnhancerUiModel
import com.example.ui.viewmodel.StudioSessionViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatStudioScreen(
    viewModel: StudioSessionViewModel,
    currentLanguage: AppLanguage,
    onOpenHistoryDrawer: () -> Unit,
    onSendPromptToImage: (String) -> Unit,
    onSendPromptToVideo: (String) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val strings = LocalStudioStrings.current

    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val workspaceMode by viewModel.workspaceMode.collectAsStateWithLifecycle()
    val selectedEngine by viewModel.selectedChatEngine.collectAsStateWithLifecycle()
    val streamState by viewModel.chatStreamState.collectAsStateWithLifecycle()
    val inputText by viewModel.chatDraft.collectAsStateWithLifecycle()
    val enhancerState by viewModel.enhancerState.collectAsStateWithLifecycle()

    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val listState = rememberLazyListState()
    val composerFocusRequester = remember { FocusRequester() }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = StudioMediaExporter.decodeScaledBitmapFromUri(context, uri, 1024)
                if (bmp != null) {
                    attachedBitmap = bmp
                } else {
                    onShowSnackbar("Could not read selected image.")
                }
            }
        }
    }

    val messages = (messagesState as? DataUiState.Success)?.data.orEmpty()
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val navInsets = WindowInsets.navigationBars
    val isKeyboardVisible by remember(imeInsets, navInsets, density) {
        derivedStateOf { imeInsets.getBottom(density) > navInsets.getBottom(density) + 48 }
    }

    LaunchedEffect(messages.size, streamState) {
        val hasStreamCard = streamState is ChatStreamUiState.Loading || streamState is ChatStreamUiState.Streaming
        val totalItems = messages.size + if (hasStreamCard) 1 else 0
        if (workspaceMode == ChatWorkspaceMode.CHAT && totalItems > 0) {
            listState.scrollToItem((totalItems - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(isKeyboardVisible) {
        if (isKeyboardVisible && workspaceMode == ChatWorkspaceMode.CHAT && messages.isNotEmpty()) {
            listState.scrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            // Mode Switcher & Engine Selector — collapse cleanly when keyboard is open in Chat for ChatGPT-style spacious focus
            AnimatedVisibility(
                visible = !isKeyboardVisible || workspaceMode == ChatWorkspaceMode.PROMPT_LAB,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChatWorkspaceMode.entries.forEach { mode ->
                                val chipLabel = if (mode == ChatWorkspaceMode.CHAT) {
                                    strings.modeChat
                                } else {
                                    strings.modePromptEnhancer
                                }
                                FilterChip(
                                    selected = workspaceMode == mode,
                                    onClick = { viewModel.setWorkspaceMode(mode) },
                                    label = {
                                        Text(
                                            text = chipLabel,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    modifier = Modifier.testTag("chat_mode_${mode.wireValue.lowercase()}")
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (workspaceMode == ChatWorkspaceMode.CHAT) {
                                IconButton(
                                    onClick = { viewModel.startNewSession() },
                                    modifier = Modifier.testTag("new_chat_session_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "New chat",
                                        tint = ElectricCyan
                                    )
                                }
                            }
                            IconButton(
                                onClick = onOpenHistoryDrawer,
                                modifier = Modifier.testTag("chat_sessions_history_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = stringResource(R.string.cd_sessions_drawer),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (workspaceMode == ChatWorkspaceMode.CHAT) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChatAiEngine.entries.forEach { engine ->
                                FilterChip(
                                    selected = selectedEngine == engine,
                                    onClick = {
                                        dismissKeyboard()
                                        viewModel.setChatEngine(engine)
                                    },
                                    label = {
                                        Text(
                                            text = if (currentLanguage == AppLanguage.HINDI) engine.labelHi else engine.labelEn,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    modifier = Modifier.testTag("chat_engine_${engine.wireValue.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            if (workspaceMode == ChatWorkspaceMode.PROMPT_LAB) {
                DedicatedPromptEnhancerPane(
                    state = enhancerState,
                    currentLanguage = currentLanguage,
                    onRawIdeaChange = viewModel::updateEnhancerRawIdea,
                    onTargetChange = viewModel::updateEnhancerTarget,
                    onAspectRatioChange = viewModel::updateEnhancerAspectRatio,
                    onStyleChange = viewModel::updateEnhancerStyle,
                    onEnhanceClick = {
                        dismissKeyboard()
                        viewModel.runDedicatedPromptEnhancer()
                    },
                    onEditedPromptChange = viewModel::updateEnhancedPromptText,
                    onCopy = { text ->
                        clipboard.setText(AnnotatedString(text))
                        onShowSnackbar("Enhanced prompt copied.")
                    },
                    onSaveToVault = { text ->
                        viewModel.savePromptToVault(
                            title = enhancerState.rawIdea.ifBlank { text }.take(48),
                            promptText = text,
                            aspectRatio = enhancerState.aspectRatio,
                            stylePreset = enhancerState.stylePreset
                        )
                    },
                    onSendToPhoto = onSendPromptToImage,
                    onSendToVideo = onSendPromptToVideo
                )
            } else {
                // Message Feed
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty() && streamState is ChatStreamUiState.Idle) {
                        EmptyChatStudioState(
                            currentLanguage = currentLanguage,
                            compactForKeyboard = isKeyboardVisible,
                            onPickStarter = { starter ->
                                viewModel.updateChatDraft(starter)
                                composerFocusRequester.requestFocus()
                                keyboardController?.show()
                            },
                            onQuickPhoto = {
                                dismissKeyboard()
                                onSendPromptToImage(inputText.trim())
                            },
                            onQuickVideo = {
                                dismissKeyboard()
                                onSendPromptToVideo(inputText.trim())
                            }
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = messages,
                                key = { it.id.ifBlank { "${it.role}_${it.text.hashCode()}" } },
                                contentType = { it.role }
                            ) { msg ->
                                ChatMessageBubble(
                                    message = msg,
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(msg.text))
                                        onShowSnackbar("Copied to clipboard.")
                                    },
                                    onSavePrompt = {
                                        viewModel.savePromptToVault(
                                            title = msg.text.replace('\n', ' ').take(48),
                                            promptText = msg.text
                                        )
                                    },
                                    onSendToImage = { onSendPromptToImage(msg.text) },
                                    onSendToVideo = { onSendPromptToVideo(msg.text) }
                                )
                            }

                            if (streamState is ChatStreamUiState.Loading) {
                                item(key = "stream_loading") {
                                    StreamingIndicatorCard(
                                        currentLanguage = currentLanguage,
                                        partialText = null
                                    )
                                }
                            } else if (streamState is ChatStreamUiState.Streaming) {
                                item(key = "stream_live") {
                                    StreamingIndicatorCard(
                                        currentLanguage = currentLanguage,
                                        partialText = (streamState as ChatStreamUiState.Streaming).partialText
                                    )
                                }
                            }
                        }
                    }
                }

                // Authentic Error Banner
                if (streamState is ChatStreamUiState.Error) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        Text(
                            text = (streamState as ChatStreamUiState.Error).message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (messagesState is DataUiState.Error) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = (messagesState as DataUiState.Error).message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Optional Attached Image Preview
                attachedBitmap?.let { bmp ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached multimodal image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Image attached for Gemini multimodal analysis",
                            style = MaterialTheme.typography.bodySmall,
                            color = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { attachedBitmap = null }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove attached image"
                            )
                        }
                    }
                }

                // Sleek ChatGPT-style unified pill composer sitting flush above the keyboard
                val busy = streamState is ChatStreamUiState.Loading || streamState is ChatStreamUiState.Streaming
                val canSend = inputText.isNotBlank() && !busy
                val submitMessage: () -> Unit = {
                    val toSend = inputText
                    val img = attachedBitmap
                    if (toSend.isNotBlank() && !busy) {
                        dismissKeyboard()
                        attachedBitmap = null
                        viewModel.sendChatMessage(toSend, img, currentLanguage)
                    } else {
                        dismissKeyboard()
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isKeyboardVisible || inputText.isNotBlank()) ElectricCyan.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = if (isKeyboardVisible) 8.dp else 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_attach_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.cd_attach_image),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    composerFocusRequester.requestFocus()
                                    keyboardController?.show()
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = if (currentLanguage == AppLanguage.HINDI) {
                                        "Suyog AI से कुछ भी पूछें…"
                                    } else {
                                        "Ask Suyog AI…"
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = { viewModel.updateChatDraft(it) },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(ElectricCyan),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { submitMessage() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(composerFocusRequester)
                                    .testTag("chat_prompt_input")
                            )
                        }

                        IconButton(
                            onClick = submitMessage,
                            enabled = canSend,
                            modifier = Modifier
                                .size(48.dp)
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (canSend) ElectricCyan
                                    else MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                                .testTag("chat_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.cd_send_prompt),
                                tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DedicatedPromptEnhancerPane(
    state: PromptEnhancerUiModel,
    currentLanguage: AppLanguage,
    onRawIdeaChange: (String) -> Unit,
    onTargetChange: (PromptTarget) -> Unit,
    onAspectRatioChange: (AspectRatioOption) -> Unit,
    onStyleChange: (String) -> Unit,
    onEnhanceClick: () -> Unit,
    onEditedPromptChange: (String) -> Unit,
    onCopy: (String) -> Unit,
    onSaveToVault: (String) -> Unit,
    onSendToPhoto: (String) -> Unit,
    onSendToVideo: (String) -> Unit
) {
    val strings = LocalStudioStrings.current
    val presets = if (state.target == PromptTarget.VIDEO) {
        StudioStylePresets.videoPresets
    } else {
        StudioStylePresets.imagePresets
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(text = strings.enhancerTitle, style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = strings.enhancerSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Photo vs Video Target Selector
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PromptTarget.entries.forEach { target ->
                FilterChip(
                    selected = state.target == target,
                    onClick = { onTargetChange(target) },
                    label = {
                        Text(
                            if (currentLanguage == AppLanguage.HINDI) target.labelHi else target.labelEn
                        )
                    },
                    modifier = Modifier.testTag("enhancer_target_${target.wireValue.lowercase()}")
                )
            }
        }

        // Raw Idea Field
        OutlinedTextField(
            value = state.rawIdea,
            onValueChange = onRawIdeaChange,
            placeholder = { Text(strings.enhancerPlaceholder) },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricCyan,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("enhancer_raw_input")
        )

        // Aspect Ratio & Style Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AspectRatioOption.entries.forEach { ratio ->
                FilterChip(
                    selected = state.aspectRatio == ratio,
                    onClick = { onAspectRatioChange(ratio) },
                    label = { Text(ratio.label) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                FilterChip(
                    selected = state.stylePreset == preset,
                    onClick = { onStyleChange(preset) },
                    label = { Text(preset) }
                )
            }
        }

        Button(
            onClick = onEnhanceClick,
            enabled = state.rawIdea.isNotBlank() && !state.isEnhancing,
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricCyan,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("enhancer_run_button")
        ) {
            if (state.isEnhancing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.enhancingPrompt)
            } else {
                SuyogSymbolIcon(size = 18.dp, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.enhancePromptCta, style = MaterialTheme.typography.titleSmall)
            }
        }

        if (state.errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (state.enhancedPrompt.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.enhancedPromptLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = ElectricCyan
                        )
                        Text(
                            text = if (currentLanguage == AppLanguage.HINDI) "तैयार" else "Ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Editable enhanced prompt before generation
                    OutlinedTextField(
                        value = state.enhancedPrompt,
                        onValueChange = onEditedPromptChange,
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("enhancer_editable_output")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onCopy(state.enhancedPrompt) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.copyLabel)
                        }
                        OutlinedButton(
                            onClick = { onSaveToVault(state.enhancedPrompt) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.saveToVault)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSendToPhoto(state.enhancedPrompt) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("enhancer_send_photo_button")
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.sendToPhoto)
                        }
                        Button(
                            onClick = { onSendToVideo(state.enhancedPrompt) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioViolet,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("enhancer_send_video_button")
                        ) {
                            Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.sendToVideo)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun EmptyChatStudioState(
    currentLanguage: AppLanguage,
    compactForKeyboard: Boolean = false,
    onPickStarter: (String) -> Unit,
    onQuickPhoto: () -> Unit = {},
    onQuickVideo: () -> Unit = {}
) {
    val strings = LocalStudioStrings.current
    val isHindi = currentLanguage == AppLanguage.HINDI

    if (compactForKeyboard) {
        // ChatGPT-style clean quick-action rows anchored right above the composer while keyboard is open
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onQuickPhoto)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Image,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (isHindi) "AI फ़ोटो बनाएं (5 सेकंड में)" else "Create an AI photo (in ~5s)",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onQuickVideo)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Movie,
                    contentDescription = null,
                    tint = StudioViolet,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (isHindi) "सिनेमैटिक AI वीडियो बनाएं" else "Generate a cinematic AI video",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onPickStarter(
                            if (isHindi) "एक शानदार हिंदी इंस्टाग्राम रील स्क्रिप्ट लिखें"
                            else "Write a punchy script or help me edit my idea"
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (isHindi) "लिखें या एडिट करें" else "Write or edit",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        return
    }

    val starters = if (isHindi) {
        listOf(
            "एक शानदार 30 सेकंड के AI ऐप लॉन्च वीडियो की हिंदी स्क्रिप्ट लिखें",
            "डार्क टेक प्रोडक्ट रिवील के लिए 4 सिनेमैटिक कैमरा एंगल बताएं",
            "बरसात में चमकते फ्यूचरिस्टिक मुंबई शहर के लिए AI फ़ोटो प्रॉम्प्ट बनाएं"
        )
    } else {
        listOf(
            "Outline a 30-second launch trailer script for an AI creative studio",
            "Give me 4 cinematic camera angles for a dark tech product reveal",
            "Write a bilingual Hindi & English voiceover hook for a vertical AI reel"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SuyogSquareAppMark(
            size = 64.dp,
            cornerRadius = 18.dp,
            contentDescription = stringResource(R.string.cd_studio_logo)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = strings.emptyChatTitle,
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = strings.emptyChatSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(20.dp))
        starters.forEach { starter ->
            Card(
                onClick = { onPickStarter(starter) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Text(
                    text = starter,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onCopy: () -> Unit,
    onSavePrompt: () -> Unit,
    onSendToImage: () -> Unit,
    onSendToVideo: () -> Unit
) {
    val strings = LocalStudioStrings.current
    val isUser = message.role == "user"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                }
            ),
            border = BorderStroke(
                1.dp,
                if (isUser) ElectricCyan.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outlineVariant
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.widthIn(max = 580.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "YOU",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                        if (message.hasImageAttachment) {
                            Text(
                                text = "· IMAGE ATTACHED",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("chat_reply_brand_header")
                    ) {
                        SuyogSquareAppMark(
                            size = 24.dp,
                            cornerRadius = 7.dp,
                            contentDescription = stringResource(R.string.cd_studio_logo)
                        )
                        Text(
                            text = "Suyog AI Studio",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (message.modelUsed.isNotBlank()) {
                            Text(
                                text = "· ${message.modelUsed.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioViolet,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (!isUser) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        AssistChip(
                            onClick = onCopy,
                            label = { Text(strings.copyLabel, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        )
                        AssistChip(
                            onClick = onSendToImage,
                            label = { Text(strings.navImage, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        )
                        AssistChip(
                            onClick = onSendToVideo,
                            label = { Text(strings.navVideo, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        )
                        IconButton(
                            onClick = onSavePrompt,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdd,
                                contentDescription = "Save prompt to creations",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingIndicatorCard(
    currentLanguage: AppLanguage,
    partialText: String?
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("chat_streaming_brand_header")
            ) {
                SuyogSquareAppMark(
                    size = 24.dp,
                    cornerRadius = 7.dp,
                    contentDescription = stringResource(R.string.cd_studio_logo)
                )
                Text(
                    text = "Suyog AI Studio",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 2.dp,
                    color = ElectricCyan
                )
                Text(
                    text = if (currentLanguage == AppLanguage.HINDI) "लिख रहा है…" else "Writing…",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
            if (!partialText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = partialText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
