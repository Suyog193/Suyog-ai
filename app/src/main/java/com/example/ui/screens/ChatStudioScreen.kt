package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ai.intelligence.ChatCreationSuggestion
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.ChatAiEngine
import com.example.data.model.ChatMessage
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.PromptTarget
import com.example.data.model.StudioStylePresets
import com.example.media.ChatVoiceRecognizerController
import com.example.media.MultiLanguageVoiceCatalog
import com.example.media.StudioMediaExporter
import com.example.media.VoiceInputHelpers
import com.example.media.VoiceInputPhase
import com.example.media.VoiceInputUiState
import com.example.media.VoiceLanguageOption
import com.example.ui.components.SuyogSquareAppMark
import com.example.ui.components.SuyogSymbolIcon
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.IsLightStudioTheme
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
    onSendStructuredImage: (ChatCreationSuggestion) -> Unit = { onSendPromptToImage(it.enhancedPrompt) },
    onSendStructuredVideo: (ChatCreationSuggestion) -> Unit = { onSendPromptToVideo(it.enhancedPrompt) },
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
    val activeCreationSuggestion by viewModel.activeChatCreationSuggestion.collectAsStateWithLifecycle()

    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var voiceState by remember { mutableStateOf(VoiceInputUiState()) }
    var showVoiceLanguageSheet by remember { mutableStateOf(false) }
    var pendingSystemSpeechDraft by remember { mutableStateOf("") }

    val listState = rememberLazyListState()
    val composerFocusRequester = remember { FocusRequester() }

    val voiceController = remember(context) {
        ChatVoiceRecognizerController(
            context = context,
            onStateChange = { next -> voiceState = next },
            onTranscriptUpdate = { mergedText -> viewModel.updateChatDraft(mergedText) },
            onErrorMessage = { errMsg -> onShowSnackbar(errMsg) }
        )
    }

    DisposableEffect(voiceController) {
        onDispose {
            voiceController.destroy()
        }
    }

    val voiceUnavailableText = stringResource(R.string.voice_unavailable)
    val voicePermissionDeniedText = stringResource(R.string.voice_permission_denied)

    val systemSpeechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val best = matches?.firstOrNull { it.isNotBlank() }.orEmpty()
            if (best.isNotBlank()) {
                val merged = VoiceInputHelpers.mergeDraftWithTranscript(pendingSystemSpeechDraft, best)
                viewModel.updateChatDraft(merged)
            }
        }
    }

    fun launchVoiceDictation() {
        dismissKeyboard()
        val isHindi = currentLanguage == AppLanguage.HINDI
        val promptHint = if (isHindi) {
            "किसी भी भाषा में बोलें…"
        } else {
            "Speak your prompt in any language…"
        }
        val startedInline = voiceController.startListening(
            existingDraft = inputText,
            promptHint = promptHint,
            isHindi = isHindi
        )
        if (!startedInline) {
            // Fallback to Android system voice recognition sheet when inline SpeechRecognizer is unavailable
            pendingSystemSpeechDraft = inputText
            val intent = VoiceInputHelpers.buildRecognitionIntent(
                language = voiceState.selectedLanguage,
                promptHint = promptHint
            )
            try {
                systemSpeechLauncher.launch(intent)
            } catch (_: Exception) {
                onShowSnackbar(voiceUnavailableText)
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchVoiceDictation()
        } else {
            onShowSnackbar(voicePermissionDeniedText)
        }
    }

    fun handleMicButtonClick() {
        if (voiceState.isListening) {
            voiceController.stopListening()
            return
        }
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudioPermission) {
            launchVoiceDictation()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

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

    val isStreamingActive = streamState is ChatStreamUiState.Loading || streamState is ChatStreamUiState.Streaming
    val streamingLengthBucket = (streamState as? ChatStreamUiState.Streaming)?.partialText?.length?.div(60) ?: 0
    val isNearBottom by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            layoutInfo.totalItemsCount == 0 || lastVisible >= (layoutInfo.totalItemsCount - 2).coerceAtLeast(0)
        }
    }

    LaunchedEffect(messages.size, isStreamingActive) {
        val totalItems = messages.size + if (isStreamingActive) 1 else 0
        if (workspaceMode == ChatWorkspaceMode.CHAT && totalItems > 0) {
            listState.animateScrollToItem((totalItems - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(streamingLengthBucket) {
        if (workspaceMode == ChatWorkspaceMode.CHAT && isStreamingActive && isNearBottom) {
            val totalItems = messages.size + 1
            listState.scrollToItem((totalItems - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(isKeyboardVisible) {
        if (isKeyboardVisible && workspaceMode == ChatWorkspaceMode.CHAT && messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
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
                            AssistChip(
                                onClick = {
                                    dismissKeyboard()
                                    showVoiceLanguageSheet = true
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Translate,
                                        contentDescription = stringResource(R.string.cd_voice_language),
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (voiceState.selectedLanguage.bcp47Tag == null) {
                                            if (currentLanguage == AppLanguage.HINDI) "वॉइस: सभी भाषाएँ" else "Voice: All Languages"
                                        } else {
                                            voiceState.selectedLanguage.displayLabel
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.testTag("chat_voice_language_chip")
                            )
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

                // Live Multi-Language Voice Dictation Bar (appears while listening/processing)
                AnimatedVisibility(
                    visible = voiceState.isListening,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    VoiceListeningBanner(
                        voiceState = voiceState,
                        currentLanguage = currentLanguage,
                        onPickLanguage = {
                            voiceController.cancel()
                            showVoiceLanguageSheet = true
                        },
                        onCancel = { voiceController.cancel() }
                    )
                }

                // MODULE 6: Smart Chatbot → Image/Video Studio Structured Handoff Card
                AnimatedVisibility(
                    visible = activeCreationSuggestion != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    activeCreationSuggestion?.let { suggestion ->
                        val isVideoTarget = suggestion.target == PromptTarget.VIDEO
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("chat_smart_creation_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (isVideoTarget) Icons.Filled.Movie else Icons.Filled.Image,
                                            contentDescription = null,
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isVideoTarget) {
                                                if (suggestion.isFollowUp) "Video Follow-Up Ready" else "Smart Video Request Ready"
                                            } else {
                                                if (suggestion.isFollowUp) "Photo Variation Ready" else "Smart Photo Request Ready"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ElectricCyan
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.clearChatCreationSuggestion() },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("chat_smart_creation_dismiss")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Dismiss creation suggestion",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = suggestion.enhancedPrompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2
                                )
                                if (suggestion.negativePrompt.isNotBlank()) {
                                    Text(
                                        text = "Exclude: ${suggestion.negativePrompt}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Button(
                                        onClick = {
                                            dismissKeyboard()
                                            if (isVideoTarget) {
                                                onSendStructuredVideo(suggestion)
                                            } else {
                                                onSendStructuredImage(suggestion)
                                            }
                                            viewModel.clearChatCreationSuggestion()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricCyan,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .testTag("chat_smart_create_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isVideoTarget) {
                                                if (currentLanguage == AppLanguage.HINDI) "वीडियो स्टूडियो में खोलें" else "Open in Video Studio"
                                            } else {
                                                if (currentLanguage == AppLanguage.HINDI) "फ़ोटो स्टूडियो में खोलें" else "Open in Photo Studio"
                                            },
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Sleek ChatGPT-style unified pill composer sitting flush above the keyboard
                val busy = streamState is ChatStreamUiState.Loading || streamState is ChatStreamUiState.Streaming
                val canSend = inputText.isNotBlank()
                val submitMessage: () -> Unit = {
                    if (voiceState.isListening) {
                        voiceController.stopListening()
                    }
                    val toSend = inputText
                    val img = attachedBitmap
                    if (toSend.isNotBlank()) {
                        dismissKeyboard()
                        attachedBitmap = null
                        viewModel.sendChatMessage(toSend, img, currentLanguage)
                    } else {
                        dismissKeyboard()
                    }
                }

                Surface(
                    color = if (IsLightStudioTheme) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(28.dp),
                    shadowElevation = if (IsLightStudioTheme) 4.dp else 0.dp,
                    border = BorderStroke(
                        1.dp,
                        when {
                            voiceState.isListening -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                            isKeyboardVisible || inputText.isNotBlank() -> ElectricCyan.copy(alpha = 0.70f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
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
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                    text = if (voiceState.isListening) {
                                        if (currentLanguage == AppLanguage.HINDI) "सुन रहा है… बोलिए" else "Listening… speak now"
                                    } else if (currentLanguage == AppLanguage.HINDI) {
                                        "Suyog AI से कुछ भी पूछें…"
                                    } else {
                                        "Ask Suyog AI…"
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (voiceState.isListening) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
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

                        // Microphone Voice-to-Text Button (all languages supported)
                        IconButton(
                            onClick = ::handleMicButtonClick,
                            enabled = !busy,
                            modifier = Modifier
                                .size(48.dp)
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (voiceState.isListening) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                                )
                                .testTag("chat_mic_button")
                        ) {
                            Icon(
                                imageVector = if (voiceState.isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = stringResource(
                                    if (voiceState.isListening) R.string.cd_stop_voice_input else R.string.cd_voice_input
                                ),
                                tint = if (voiceState.isListening) MaterialTheme.colorScheme.onError
                                else ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (busy && !canSend) {
                            IconButton(
                                onClick = { viewModel.cancelActiveChatGeneration() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                                    .testTag("chat_stop_stream_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = "Stop AI response",
                                    tint = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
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

    if (showVoiceLanguageSheet) {
        VoiceLanguagePickerSheet(
            selected = voiceState.selectedLanguage,
            currentLanguage = currentLanguage,
            onSelect = { option ->
                voiceController.selectLanguage(option)
                showVoiceLanguageSheet = false
                onShowSnackbar(
                    if (currentLanguage == AppLanguage.HINDI) {
                        "वॉइस भाषा चुनी गई: ${option.displayLabel}"
                    } else {
                        "Voice language set: ${option.displayLabel}"
                    }
                )
            },
            onDismiss = { showVoiceLanguageSheet = false }
        )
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
            "बच्चों के लिए एक प्यारी और शिक्षाप्रद सोने से पहले की कहानी सुनाएं",
            "कक्षा 8 विज्ञान के लिए प्रकाश संश्लेषण (Photosynthesis) आसान भाषा में समझाएं",
            "पूरे परिवार के लिए 15 मिनट में बनने वाली हेल्दी और स्वादिष्ट रेसिपी बताएं",
            "रंगीन प्रकृति और पहाड़ों का सुंदर AI फ़ोटो प्रॉम्प्ट बनाएं"
        )
    } else {
        listOf(
            "Tell a cheerful, creative bedtime story for kids about a friendly forest",
            "Explain how photosynthesis works in simple words for school homework",
            "Suggest a quick 15-minute healthy dinner recipe for the whole family",
            "Create a bright, cheerful nature illustration prompt for AI Photo Studio"
        )
    }
    val isLight = IsLightStudioTheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Fresh Botanical Green Family Hero Card (inspired by modern clean green app UI)
        Surface(
            shape = RoundedCornerShape(24.dp),
            shadowElevation = if (isLight) 6.dp else 2.dp,
            border = if (isLight) null else BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isLight) {
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF15803D),
                                    Color(0xFF16A34A),
                                    Color(0xFF22C55E)
                                )
                            )
                        } else {
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    )
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SuyogSquareAppMark(
                        size = 56.dp,
                        cornerRadius = 16.dp,
                        contentDescription = stringResource(R.string.cd_studio_logo)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            color = if (isLight) Color.White.copy(alpha = 0.22f) else ElectricCyan.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (isHindi) "फैमिली-फ्रेंडली · अनलिमिटेड" else "FAMILY-FRIENDLY · UNLIMITED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isLight) Color.White else ElectricCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.emptyChatTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isLight) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (isHindi) {
                                "पढ़ाई, कहानियाँ, रेसिपी, फ़ोटो और वीडियो — सबके लिए तेज़ और सुरक्षित AI।"
                            } else {
                                "Fast live answers, learning, stories, art & videos — friendly for every age."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isLight) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Clean 2-Column Rounded Quick Studio Shortcuts
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                onClick = onQuickPhoto,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isLight) 2.dp else 0.dp),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isHindi) "AI फ़ोटो" else "AI Photo",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isHindi) "तुरंत बनाएं" else "Fast & HD",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Card(
                onClick = onQuickVideo,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isLight) 2.dp else 0.dp),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Movie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isHindi) "AI वीडियो" else "AI Video",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isHindi) "स्टोरी रील" else "Story Reels",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Section Label for Family Starter Ideas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isHindi) "तुरंत पूछने के आइडिया" else "Friendly Ideas to Try",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        starters.forEach { starter ->
            Card(
                onClick = { onPickStarter(starter) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = if (isLight) 1.dp else 0.dp),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)
                ) {
                    Text(
                        text = starter,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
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
                            label = { Text(strings.sendToPhoto, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        )
                        AssistChip(
                            onClick = onSendToVideo,
                            label = { Text(strings.sendToVideo, style = MaterialTheme.typography.labelSmall) },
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
                    text = "$partialText ▍",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun VoiceListeningBanner(
    voiceState: VoiceInputUiState,
    currentLanguage: AppLanguage,
    onPickLanguage: () -> Unit,
    onCancel: () -> Unit
) {
    val isHindi = currentLanguage == AppLanguage.HINDI
    val level = voiceState.rmsLevel.coerceIn(0.08f, 1f)
    val multipliers = listOf(0.55f, 0.90f, 1.0f, 0.80f, 0.50f)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("chat_voice_listening_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live audio-level waveform bars
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.height(26.dp)
            ) {
                multipliers.forEach { weight ->
                    val targetHeight = if (voiceState.phase == VoiceInputPhase.PROCESSING) {
                        8.dp
                    } else {
                        (6f + (18f * level * weight)).dp
                    }
                    val animatedHeight by animateDpAsState(
                        targetValue = targetHeight,
                        label = "voice_bar_height"
                    )
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(animatedHeight)
                            .clip(RoundedCornerShape(999.dp))
                            .background(ElectricCyan)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (voiceState.phase) {
                        VoiceInputPhase.PROCESSING ->
                            if (isHindi) "आवाज़ समझी जा रही है…" else "Processing speech…"
                        else ->
                            if (isHindi) "सुन रहा है… किसी भी भाषा में बोलें" else "Listening… speak in any language"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan,
                    maxLines = 1
                )
                Text(
                    text = voiceState.partialTranscript.ifBlank {
                        "${voiceState.selectedLanguage.displayLabel} · ${voiceState.selectedLanguage.nativeHint}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            AssistChip(
                onClick = onPickLanguage,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = stringResource(R.string.cd_voice_language),
                        modifier = Modifier.size(15.dp)
                    )
                },
                label = {
                    Text(
                        text = if (voiceState.selectedLanguage.bcp47Tag == null) {
                            if (isHindi) "सभी" else "All"
                        } else {
                            voiceState.selectedLanguage.displayLabel.substringBefore(" ")
                        },
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                modifier = Modifier.testTag("chat_voice_banner_language_button")
            )

            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_voice_cancel_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_stop_voice_input),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceLanguagePickerSheet(
    selected: VoiceLanguageOption,
    currentLanguage: AppLanguage,
    onSelect: (VoiceLanguageOption) -> Unit,
    onDismiss: () -> Unit
) {
    val isHindi = currentLanguage == AppLanguage.HINDI
    var searchQuery by remember { mutableStateOf("") }
    val filteredOptions = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            MultiLanguageVoiceCatalog.allOptions
        } else {
            MultiLanguageVoiceCatalog.allOptions.filter { opt ->
                opt.displayLabel.lowercase().contains(q) ||
                    opt.nativeHint.lowercase().contains(q) ||
                    (opt.bcp47Tag?.lowercase()?.contains(q) == true)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isHindi) "वॉइस भाषा चुनें (सभी भाषाएँ)" else "Voice Dictation Language (All Languages)",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (isHindi) {
                    "Auto चुनकर किसी भी भाषा में बोलें, या नीचे से अपनी पसंदीदा भाषा चुनें।"
                } else {
                    "Keep Auto to speak in any language, or pick a specific regional or global language."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    Text(if (isHindi) "भाषा खोजें (Hindi, Marathi, English, Arabic…)" else "Search language (Hindi, Marathi, Tamil, Spanish…)")
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_language_search_input")
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(
                    items = filteredOptions,
                    key = { it.id },
                    contentType = { "lang_option" }
                ) { option ->
                    val isSelected = option.id == selected.id
                    Surface(
                        onClick = { onSelect(option) },
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) ElectricCyan else MaterialTheme.colorScheme.outlineVariant
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_lang_option_${option.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.displayLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = option.nativeHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected language",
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
}

