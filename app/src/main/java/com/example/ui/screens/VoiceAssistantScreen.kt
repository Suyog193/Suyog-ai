package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.edit
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ai.AIOrchestrator
import com.example.ai.AIType
import com.example.ai.AssistantSoundCues
import com.example.ai.SensitiveVoiceAction
import com.example.ai.StreamingSpeechBuffer
import com.example.ai.StudioVoiceProfile
import com.example.ai.StudioVoiceSelector
import com.example.ai.VoiceCommandAction
import com.example.ai.VoiceCommandRouter
import com.example.data.ai.GeminiAiService
import com.example.data.ai.MultiEngineChatService
import com.example.data.model.AppLanguage
import com.example.data.model.AppTheme
import com.example.data.model.ChatAiEngine
import com.example.data.model.ChatMessage
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.CreateToolMode
import com.example.media.ChatVoiceRecognizerController
import com.example.media.VoiceInputPhase
import com.example.media.VoiceInputUiState
import com.example.ui.components.CuteAiRobotMascot
import com.example.ui.components.LiveAudioSpectrumWave
import com.example.ui.components.LiveOrbVisualState
import com.example.ui.components.LiveVoiceOrb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

private const val MAX_VISIBLE_ASSISTANT_TURNS = 40
private const val STREAM_UI_THROTTLE_MS = 40L

private data class AssistantTurn(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val language: AppLanguage,
    val badge: String? = null,
    val isError: Boolean = false
)

/**
 * **Suyog AI Studio Assistant** — Next-gen Google Assistant / Gemini Live / ChatGPT Voice experience.
 *
 * Key upgrades for zero hang/lag & instant sub-second feel:
 * - **Talk-while-thinking streaming TTS**: speaks the first completed sentence immediately via
 *   pre-warmed Google neural/local voices (`TextToSpeech.QUEUE_ADD`) while the rest still streams!
 * - **Hands-Free Live Mode**: automatically resumes listening right after finishing each reply.
 * - **Instant Barge-In**: tap the glowing orb anytime while speaking to interrupt immediately.
 * - **4 Google-Assistant-style Studio Voices**: Orion (Male), Aria (Female), Aarav (Warm Hindi/EN),
 *   Vega (Deep Studio) — cached off the main thread for 0ms UI frame impact.
 * - **No Partial-Transcript Spam**: uses `onFinalResult` + fast 1.05s endpointer + throttled RMS.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAssistantScreen(
    currentLanguage: AppLanguage,
    aiService: GeminiAiService,
    aiOrchestrator: AIOrchestrator,
    onClose: () -> Unit,
    onNavigateCreateTool: (CreateToolMode, String?) -> Unit,
    onChangeTheme: (AppTheme) -> Unit,
    onOpenChatHistory: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSoftwareUpdates: () -> Unit,
    onConfirmedSensitiveAction: (SensitiveVoiceAction) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isHindiUi = currentLanguage == AppLanguage.HINDI
    val chatService = remember(aiService) { MultiEngineChatService(aiService) }

    val voicePrefs = remember(context) {
        context.applicationContext.getSharedPreferences("suyog_voice_assistant_prefs", Context.MODE_PRIVATE)
    }

    var orbState by remember { mutableStateOf(LiveOrbVisualState.IDLE) }
    var voiceInputState by remember { mutableStateOf(VoiceInputUiState()) }
    var typedInput by remember { mutableStateOf("") }
    var lastSpokenText by remember { mutableStateOf("") }
    var lastSpokenLang by remember { mutableStateOf(currentLanguage) }
    var lastFailedQuery by remember { mutableStateOf<String?>(null) }
    var selectedVoiceProfile by remember {
        mutableStateOf(
            StudioVoiceProfile.fromId(voicePrefs.getString("voice_profile_id", null))
        )
    }
    var voiceReplyEnabled by remember { mutableStateOf(true) }
    var liveHandsFreeMode by remember {
        mutableStateOf(voicePrefs.getBoolean("live_hands_free_mode", true))
    }
    var showVoicePickerSheet by remember { mutableStateOf(false) }
    var pendingConfirmation by remember { mutableStateOf<VoiceCommandAction.ConfirmSensitiveAction?>(null) }
    var activeRequestJob by remember { mutableStateOf<Job?>(null) }
    var autoListenJob by remember { mutableStateOf<Job?>(null) }

    val pendingUtterances = remember { AtomicInteger(0) }
    val streamSpeechBuffer = remember { StreamingSpeechBuffer() }

    val turns = remember {
        mutableStateListOf(
            AssistantTurn(
                id = "welcome",
                isUser = false,
                text = if (isHindiUi) {
                    "नमस्ते! मैं Suyog AI Studio Assistant हूँ। बस बोलें — मैं 1 सेकंड में जवाब दूँगा, फ़ोटो या वीडियो बनाऊँगा और पूरा ऐप कंट्रोल करूँगा!"
                } else {
                    "Hi! I'm Suyog AI Studio Assistant. Just speak naturally — I'll answer in ~1 second, create photos or videos, and control the app hands-free!"
                },
                language = currentLanguage,
                badge = "Suyog AI Studio · Live"
            )
        )
    }

    fun appendTurn(turn: AssistantTurn) {
        turns.add(turn)
        if (turns.size > MAX_VISIBLE_ASSISTANT_TURNS) {
            turns.removeAt(0)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) {
            listState.animateScrollToItem(turns.lastIndex)
        }
    }

    // Pre-warmed Android TextToSpeech with cached Google neural voice selection off the main thread
    val ttsRef = remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var onSpeechBatchComplete by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun configureTtsOffMain(tts: TextToSpeech, language: AppLanguage, profile: StudioVoiceProfile, onApplied: () -> Unit) {
        scope.launch(Dispatchers.Default) {
            val locale = StudioVoiceSelector.targetLocaleFor(language, profile)
            val resolvedVoice = StudioVoiceSelector.resolveVoice(tts, language, profile)
            withContext(Dispatchers.Main) {
                runCatching {
                    val support = tts.setLanguage(locale)
                    if (support == TextToSpeech.LANG_MISSING_DATA || support == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts.setLanguage(Locale.US)
                    }
                    if (resolvedVoice != null) {
                        tts.voice = resolvedVoice
                    }
                    tts.setPitch(profile.pitch)
                    tts.setSpeechRate(profile.speechRate)
                }
                onApplied()
            }
        }
    }

    DisposableEffect(context) {
        var ttsInstance: TextToSpeech? = null
        ttsInstance = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = ttsInstance ?: return@TextToSpeech
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {
                        scope.launch(Dispatchers.Main) {
                            orbState = LiveOrbVisualState.SPEAKING
                        }
                    }

                    override fun onDone(id: String?) {
                        val remaining = pendingUtterances.decrementAndGet().coerceAtLeast(0)
                        if (remaining == 0) {
                            scope.launch(Dispatchers.Main) {
                                if (orbState == LiveOrbVisualState.SPEAKING) {
                                    orbState = LiveOrbVisualState.IDLE
                                    onSpeechBatchComplete?.invoke()
                                }
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        pendingUtterances.set(0)
                        scope.launch(Dispatchers.Main) { orbState = LiveOrbVisualState.IDLE }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        pendingUtterances.set(0)
                        scope.launch(Dispatchers.Main) { orbState = LiveOrbVisualState.IDLE }
                    }
                })
                // Warm both English & Hindi Google voices off the main thread immediately
                scope.launch(Dispatchers.Default) {
                    StudioVoiceSelector.resolveVoice(engine, AppLanguage.ENGLISH, selectedVoiceProfile)
                    StudioVoiceSelector.resolveVoice(engine, AppLanguage.HINDI, selectedVoiceProfile)
                }
                configureTtsOffMain(engine, currentLanguage, selectedVoiceProfile) {
                    ttsReady = true
                }
            }
        }
        ttsRef.value = ttsInstance
        onDispose {
            activeRequestJob?.cancel()
            autoListenJob?.cancel()
            pendingUtterances.set(0)
            runCatching {
                ttsInstance?.stop()
                ttsInstance?.shutdown()
            }
            ttsRef.value = null
        }
    }

    fun stopSpeaking() {
        autoListenJob?.cancel()
        pendingUtterances.set(0)
        runCatching { ttsRef.value?.stop() }
        if (orbState == LiveOrbVisualState.SPEAKING || orbState == LiveOrbVisualState.PAUSED) {
            orbState = LiveOrbVisualState.IDLE
        }
    }

    /**
     * Queues a single clean sentence into pre-warmed TTS immediately (0ms network stall!).
     * Used both for complete instant replies (`flushFirst = true`) and live streaming clauses (`QUEUE_ADD`).
     */
    fun enqueueSpeechSentence(
        sentence: String,
        language: AppLanguage,
        flushFirst: Boolean,
        profile: StudioVoiceProfile = selectedVoiceProfile
    ) {
        val clean = StreamingSpeechBuffer.sanitizeForSpeech(sentence)
        if (clean.isEmpty() || !voiceReplyEnabled) return
        val tts = ttsRef.value
        if (tts == null || !ttsReady) return

        if (flushFirst) {
            autoListenJob?.cancel()
            pendingUtterances.set(0)
        }
        lastSpokenLang = language
        val mode = if (flushFirst) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = "suyog_live_${System.nanoTime()}"

        configureTtsOffMain(tts, language, profile) {
            pendingUtterances.incrementAndGet()
            orbState = LiveOrbVisualState.SPEAKING
            runCatching {
                tts.speak(clean.take(900), mode, null, utteranceId)
            }.onFailure {
                pendingUtterances.decrementAndGet().coerceAtLeast(0)
                orbState = LiveOrbVisualState.IDLE
            }
        }
    }

    fun speakCompleteResponse(text: String, language: AppLanguage, profile: StudioVoiceProfile = selectedVoiceProfile) {
        val clean = StreamingSpeechBuffer.sanitizeForSpeech(text)
        if (clean.isEmpty() || !voiceReplyEnabled) {
            orbState = LiveOrbVisualState.IDLE
            return
        }
        lastSpokenText = clean
        enqueueSpeechSentence(clean, language, flushFirst = true, profile = profile)
    }

    fun pauseOrResumeSpeaking() {
        if (orbState == LiveOrbVisualState.SPEAKING) {
            autoListenJob?.cancel()
            pendingUtterances.set(0)
            runCatching { ttsRef.value?.stop() }
            orbState = LiveOrbVisualState.PAUSED
        } else if (orbState == LiveOrbVisualState.PAUSED && lastSpokenText.isNotBlank()) {
            speakCompleteResponse(lastSpokenText, lastSpokenLang)
        }
    }

    var startMicIfPermittedRef: (() -> Unit)? = null

    fun scheduleHandsFreeResume() {
        if (!liveHandsFreeMode) return
        autoListenJob?.cancel()
        autoListenJob = scope.launch {
            delay(420L)
            if (orbState == LiveOrbVisualState.IDLE && pendingConfirmation == null && !showVoicePickerSheet) {
                startMicIfPermittedRef?.invoke()
            }
        }
    }

    // Wire hands-free auto-continue after each assistant speech batch completes
    LaunchedEffect(liveHandsFreeMode, pendingConfirmation, showVoicePickerSheet) {
        onSpeechBatchComplete = {
            if (liveHandsFreeMode) {
                scheduleHandsFreeResume()
            }
        }
    }

    fun handleUtterance(rawText: String) {
        val clean = rawText.trim()
        if (clean.isEmpty()) return
        stopSpeaking()
        activeRequestJob?.cancel()
        lastFailedQuery = null

        val routed = VoiceCommandRouter.route(clean)
        val replyLang = routed.detectedLanguage
        appendTurn(
            AssistantTurn(
                id = "u_${System.nanoTime()}",
                isUser = true,
                text = clean,
                language = replyLang
            )
        )

        val feedback = if (replyLang == AppLanguage.HINDI) routed.spokenFeedbackHi else routed.spokenFeedbackEn

        when (val action = routed.action) {
            VoiceCommandAction.CloseAssistant -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "Suyog AI Studio"
                    )
                )
                stopSpeaking()
                onClose()
            }

            is VoiceCommandAction.InstantReply -> {
                val instantText = if (replyLang == AppLanguage.HINDI) action.replyHi else action.replyEn
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = instantText,
                        language = replyLang,
                        badge = "Suyog AI Studio · Instant"
                    )
                )
                speakCompleteResponse(instantText, replyLang)
            }

            is VoiceCommandAction.ConfirmSensitiveAction -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = if (replyLang == AppLanguage.HINDI) "पुष्टि आवश्यक" else "Confirm"
                    )
                )
                pendingConfirmation = action
                speakCompleteResponse(feedback, replyLang)
            }

            is VoiceCommandAction.ChangeTheme -> {
                onChangeTheme(action.theme)
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "Suyog AI Studio · ${action.theme.labelEn}"
                    )
                )
                speakCompleteResponse(feedback, replyLang)
            }

            is VoiceCommandAction.GenerateImage -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "Suyog AI Studio · Image"
                    )
                )
                speakCompleteResponse(feedback, replyLang)
                onNavigateCreateTool(CreateToolMode.IMAGE, action.prompt)
                onClose()
            }

            is VoiceCommandAction.GenerateVideo -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "Suyog AI Studio · Video"
                    )
                )
                speakCompleteResponse(feedback, replyLang)
                onNavigateCreateTool(CreateToolMode.VIDEO, action.prompt)
                onClose()
            }

            is VoiceCommandAction.OpenPhotoEditor -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "Suyog AI Studio · Editor"
                    )
                )
                speakCompleteResponse(feedback, replyLang)
                onNavigateCreateTool(CreateToolMode.PHOTO_EDITOR, action.instruction)
                onClose()
            }

            is VoiceCommandAction.GenerateVoice -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "Suyog AI Studio · Voice"
                    )
                )
                speakCompleteResponse(feedback, replyLang)
                onNavigateCreateTool(CreateToolMode.VOICE, action.script)
                onClose()
            }

            VoiceCommandAction.OpenChatHistory -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "History"
                    )
                )
                onClose()
                onOpenChatHistory()
            }

            VoiceCommandAction.OpenLibrary -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "Library"
                    )
                )
                onClose()
                onOpenLibrary()
            }

            VoiceCommandAction.OpenProfile -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "Settings"
                    )
                )
                onClose()
                onOpenProfile()
            }

            VoiceCommandAction.OpenSoftwareUpdates -> {
                appendTurn(
                    AssistantTurn(
                        id = "a_${System.nanoTime()}",
                        isUser = false,
                        text = feedback,
                        language = replyLang,
                        badge = "Update"
                    )
                )
                onClose()
                onOpenSoftwareUpdates()
            }

            is VoiceCommandAction.ConverseWithAi -> {
                activeRequestJob = scope.launch {
                    orbState = LiveOrbVisualState.THINKING
                    streamSpeechBuffer.reset()
                    val streamingTurnId = "a_${System.nanoTime()}"
                    var insertedBubble = false
                    var spokeAnySentence = false
                    var lastUiUpdateMs = 0L

                    fun handleStreamedChunk(streamedSoFar: String) {
                        val trimmed = streamedSoFar.trimStart()
                        if (trimmed.isEmpty()) return

                        // 1. Talk-while-thinking: speak each finished sentence IMMEDIATELY!
                        val newlyCompletedSentences = streamSpeechBuffer.push(trimmed)
                        if (newlyCompletedSentences.isNotEmpty() && voiceReplyEnabled) {
                            newlyCompletedSentences.forEach { sentence ->
                                val isFirst = !spokeAnySentence
                                spokeAnySentence = true
                                enqueueSpeechSentence(sentence, replyLang, flushFirst = isFirst)
                            }
                        }

                        // 2. Throttled UI update (~25fps max) so Compose stays 100% jank-free
                        val now = System.currentTimeMillis()
                        if (!insertedBubble || now - lastUiUpdateMs >= STREAM_UI_THROTTLE_MS) {
                            lastUiUpdateMs = now
                            scope.launch(Dispatchers.Main) {
                                if (!insertedBubble) {
                                    insertedBubble = true
                                    appendTurn(
                                        AssistantTurn(
                                            id = streamingTurnId,
                                            isUser = false,
                                            text = trimmed,
                                            language = replyLang,
                                            badge = "Suyog AI Studio · Live"
                                        )
                                    )
                                } else {
                                    val idx = turns.indexOfLast { it.id == streamingTurnId }
                                    if (idx >= 0) {
                                        turns[idx] = turns[idx].copy(text = trimmed)
                                    }
                                }
                            }
                        }
                    }

                    try {
                        val history = turns.takeLast(6).dropLast(1).map { turn ->
                            ChatMessage(
                                role = if (turn.isUser) "user" else "model",
                                text = turn.text
                            )
                        }
                        val reply = withContext(Dispatchers.IO) {
                            aiOrchestrator.runManaged(AIType.CHAT) {
                                try {
                                    aiService.streamFastVoiceAssistantReply(
                                        historyMessages = history,
                                        userPrompt = action.query,
                                        preferredLanguage = replyLang,
                                        onChunk = ::handleStreamedChunk
                                    )
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    chatService.streamOrFetchChatTurn(
                                        engine = ChatAiEngine.AUTO,
                                        mode = ChatWorkspaceMode.CHAT,
                                        historyMessages = history,
                                        userPrompt = action.query,
                                        attachedImage = null,
                                        preferredLanguage = replyLang,
                                        onChunk = ::handleStreamedChunk
                                    )
                                }
                            }
                        }

                        val cleanAnswer = reply.text.trim().ifBlank {
                            if (replyLang == AppLanguage.HINDI) "Suyog AI Studio अभी जवाब नहीं बना पाया। कृपया दोबारा पूछें।"
                            else "Suyog AI Studio couldn't generate a response right now. Please try again."
                        }
                        lastSpokenText = StreamingSpeechBuffer.sanitizeForSpeech(cleanAnswer)

                        if (!insertedBubble) {
                            appendTurn(
                                AssistantTurn(
                                    id = streamingTurnId,
                                    isUser = false,
                                    text = cleanAnswer,
                                    language = replyLang,
                                    badge = "Suyog AI Studio"
                                )
                            )
                        } else {
                            val idx = turns.indexOfLast { it.id == streamingTurnId }
                            if (idx >= 0) {
                                turns[idx] = turns[idx].copy(text = cleanAnswer, badge = "Suyog AI Studio")
                            }
                        }

                        // Flush any remaining trailing words into TTS queue seamlessly
                        val remainder = streamSpeechBuffer.flush(cleanAnswer)
                        if (voiceReplyEnabled) {
                            if (remainder != null) {
                                enqueueSpeechSentence(remainder, replyLang, flushFirst = !spokeAnySentence)
                            } else if (!spokeAnySentence) {
                                speakCompleteResponse(cleanAnswer, replyLang)
                            }
                        } else {
                            orbState = LiveOrbVisualState.IDLE
                            scheduleHandsFreeResume()
                        }
                    } catch (e: CancellationException) {
                        orbState = LiveOrbVisualState.IDLE
                        throw e
                    } catch (_: Exception) {
                        lastFailedQuery = action.query
                        orbState = LiveOrbVisualState.IDLE
                        appendTurn(
                            AssistantTurn(
                                id = "err_${System.nanoTime()}",
                                isUser = false,
                                text = if (replyLang == AppLanguage.HINDI) {
                                    "Suyog AI Studio को नेटवर्क में समस्या आई। कृपया Retry दबाकर फिर कोशिश करें।"
                                } else {
                                    "Suyog AI Studio hit a network error. Tap Retry to ask again."
                                },
                                language = replyLang,
                                isError = true
                            )
                        )
                    }
                }
            }
        }
    }

    val voiceController = remember(context) {
        ChatVoiceRecognizerController(
            context = context,
            onStateChange = { next ->
                voiceInputState = next
                orbState = when (next.phase) {
                    VoiceInputPhase.LISTENING -> LiveOrbVisualState.LISTENING
                    VoiceInputPhase.PROCESSING -> LiveOrbVisualState.THINKING
                    VoiceInputPhase.IDLE -> if (orbState == LiveOrbVisualState.LISTENING) LiveOrbVisualState.IDLE else orbState
                }
            },
            onFinalResult = { finalTranscript ->
                // Fires ONCE per completed utterance (zero partial-spam hang/lag!)
                if (finalTranscript.isNotBlank()) {
                    AssistantSoundCues.playListenStopCue()
                    handleUtterance(finalTranscript)
                }
            },
            onErrorMessage = { err ->
                orbState = LiveOrbVisualState.IDLE
                // Avoid cluttering chat on silent timeout in hands-free mode
                val isBenignSilence = err.contains("No speech", ignoreCase = true) ||
                    err.contains("कोई आवाज़ नहीं", ignoreCase = true)
                if (!isBenignSilence) {
                    appendTurn(
                        AssistantTurn(
                            id = "mic_err_${System.nanoTime()}",
                            isUser = false,
                            text = err,
                            language = currentLanguage,
                            isError = true
                        )
                    )
                }
            }
        )
    }

    DisposableEffect(voiceController) {
        onDispose { voiceController.destroy() }
    }

    fun startMicListening() {
        stopSpeaking()
        activeRequestJob?.cancel()
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        AssistantSoundCues.playListenStartCue()
        val started = voiceController.startListening(
            existingDraft = "",
            promptHint = if (isHindiUi) "Suyog AI Studio सुन रहा है…" else "Suyog AI Studio is listening…",
            isHindi = isHindiUi,
            fastEndpointer = true
        )
        if (!started) {
            appendTurn(
                AssistantTurn(
                    id = "mic_unavail_${System.nanoTime()}",
                    isUser = false,
                    text = if (isHindiUi) {
                        "इस डिवाइस पर लाइव स्पीच रिकग्निशन उपलब्ध नहीं है — आप नीचे टाइप करके भी तुरंत बात कर सकते हैं।"
                    } else {
                        "Live speech recognizer isn't available on this device — you can type any command below!"
                    },
                    language = currentLanguage,
                    isError = true
                )
            )
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startMicListening()
        } else {
            appendTurn(
                AssistantTurn(
                    id = "perm_${System.nanoTime()}",
                    isUser = false,
                    text = if (isHindiUi) {
                        "माइक्रोफ़ोन अनुमति नहीं मिली। आप नीचे टाइप करके भी कमांड दे सकते हैं।"
                    } else {
                        "Microphone permission was denied. You can still type commands below or enable mic access in Settings."
                    },
                    language = currentLanguage,
                    isError = true
                )
            )
        }
    }

    fun startMicWithPermissionCheck() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startMicListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    startMicIfPermittedRef = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startMicListening()
        }
    }

    fun onOrbClicked() {
        when (orbState) {
            LiveOrbVisualState.LISTENING -> {
                voiceController.stopListening()
            }
            LiveOrbVisualState.SPEAKING, LiveOrbVisualState.THINKING -> {
                // Instant Barge-In (ChatGPT Voice / Gemini Live style): interrupt and listen immediately!
                stopSpeaking()
                activeRequestJob?.cancel()
                startMicWithPermissionCheck()
            }
            LiveOrbVisualState.PAUSED -> {
                pauseOrResumeSpeaking()
            }
            LiveOrbVisualState.IDLE -> {
                startMicWithPermissionCheck()
            }
        }
    }

    BackHandler {
        voiceController.cancel()
        stopSpeaking()
        activeRequestJob?.cancel()
        onClose()
    }

    val voiceDisplayLabel = if (isHindiUi) selectedVoiceProfile.displayNameHi else selectedVoiceProfile.displayNameEn
    val statusText = when (orbState) {
        LiveOrbVisualState.LISTENING -> if (isHindiUi) "सुन रहा हूँ… बोलें" else "Listening… Speak naturally"
        LiveOrbVisualState.THINKING -> if (isHindiUi) "जवाब तैयार हो रहा है…" else "Thinking…"
        LiveOrbVisualState.SPEAKING -> if (isHindiUi) "$voiceDisplayLabel बोल रहा है · रोकने के लिए टैप करें" else "$voiceDisplayLabel speaking · Tap orb to interrupt"
        LiveOrbVisualState.PAUSED -> if (isHindiUi) "रुका हुआ है" else "Speech paused"
        LiveOrbVisualState.IDLE -> if (isHindiUi) {
            if (liveHandsFreeMode) "लाइव मोड चालू · माइक टैप करें" else "माइक टैप करें और बोलें"
        } else {
            if (liveHandsFreeMode) "Live Mode ON · Tap orb to talk" else "Tap the orb and speak"
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("voice_assistant_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar with Suyog AI Studio branding, Voice Picker, Live Mode toggle & Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CuteAiRobotMascot(size = 42.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Suyog AI Studio Assistant",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { showVoicePickerSheet = true },
                    modifier = Modifier.testTag("assistant_voice_picker_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RecordVoiceOver,
                        contentDescription = "Choose Google-style assistant voice",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = {
                        voiceReplyEnabled = !voiceReplyEnabled
                        if (!voiceReplyEnabled) stopSpeaking()
                    },
                    modifier = Modifier.testTag("assistant_toggle_voice_reply_button")
                ) {
                    Icon(
                        imageVector = if (voiceReplyEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = if (voiceReplyEnabled) "Mute voice replies" else "Unmute voice replies",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = {
                        voiceController.cancel()
                        stopSpeaking()
                        activeRequestJob?.cancel()
                        onClose()
                    },
                    modifier = Modifier.testTag("assistant_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close Suyog AI Studio Assistant"
                    )
                }
            }

            // Live Mode + Active Google Voice Status Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = liveHandsFreeMode,
                    onClick = {
                        liveHandsFreeMode = !liveHandsFreeMode
                        voicePrefs.edit { putBoolean("live_hands_free_mode", liveHandsFreeMode) }
                        if (!liveHandsFreeMode) autoListenJob?.cancel()
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            if (isHindiUi) {
                                if (liveHandsFreeMode) "लाइव हैंड्स-फ़्री: ON" else "लाइव हैंड्स-फ़्री: OFF"
                            } else {
                                if (liveHandsFreeMode) "Live Hands-Free: ON" else "Live Hands-Free: OFF"
                            }
                        )
                    },
                    modifier = Modifier.testTag("assistant_live_mode_chip")
                )
                FilterChip(
                    selected = true,
                    onClick = { showVoicePickerSheet = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            if (isHindiUi) "आवाज़: ${selectedVoiceProfile.displayNameHi} (${selectedVoiceProfile.subtitleHi})"
                            else "Voice: ${selectedVoiceProfile.displayNameEn} (${selectedVoiceProfile.subtitleEn})"
                        )
                    },
                    modifier = Modifier.testTag("assistant_active_voice_chip")
                )
            }

            // Real-time live speech captions while listening (never triggers early AI requests)
            if (orbState == LiveOrbVisualState.LISTENING && voiceInputState.partialTranscript.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "\"${voiceInputState.partialTranscript}\"",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Smooth bounded conversation stream
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(
                    items = turns,
                    key = { it.id },
                    contentType = { if (it.isUser) "user" else "assistant" }
                ) { turn ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (turn.isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = when {
                                    turn.isError -> MaterialTheme.colorScheme.errorContainer
                                    turn.isUser -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                }
                            ),
                            border = if (turn.isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(0.86f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (!turn.badge.isNullOrBlank()) {
                                    Text(
                                        text = turn.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = turn.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = when {
                                        turn.isError -> MaterialTheme.colorScheme.onErrorContainer
                                        turn.isUser -> MaterialTheme.colorScheme.onPrimary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Retry button on transient error
            lastFailedQuery?.let { failedQ ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = { handleUtterance(failedQ) },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("assistant_retry_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHindiUi) "फिर कोशिश करें" else "Retry")
                    }
                }
            }

            // Quick voice prompt chips
            val quickCommands = remember(isHindiUi) {
                if (isHindiUi) {
                    listOf(
                        "नमस्ते, तुम कौन हो?",
                        "Suyog AI Studio, meri photo generate karo",
                        "Ek cartoon video banao",
                        "Dark theme enable karo",
                        "Mera chat history dikhao"
                    )
                } else {
                    listOf(
                        "Hi, who are you?",
                        "Generate a magical forest photo",
                        "Create a cartoon video",
                        "Enable dark theme",
                        "Show my chat history"
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickCommands.forEach { cmd ->
                    FilterChip(
                        selected = false,
                        onClick = { handleUtterance(cmd) },
                        label = { Text(cmd, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }

            // Live Audio Spectrum Visualizer Wave when Listening or Speaking
            LiveAudioSpectrumWave(
                state = orbState,
                rmsLevel = voiceInputState.rmsLevel,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 44.dp, vertical = 2.dp)
                    .height(26.dp)
                    .testTag("assistant_audio_spectrum_wave")
            )

            // Speaking controls + Glowing Audio-Reactive Gemini/Google Live Orb
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (orbState == LiveOrbVisualState.SPEAKING || orbState == LiveOrbVisualState.PAUSED) {
                    OutlinedButton(
                        onClick = { pauseOrResumeSpeaking() },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("assistant_pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (orbState == LiveOrbVisualState.SPEAKING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "Pause or resume speaking",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (orbState == LiveOrbVisualState.SPEAKING) (if (isHindiUi) "पॉज़" else "Pause")
                            else (if (isHindiUi) "जारी रखें" else "Resume")
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }

                LiveVoiceOrb(
                    state = orbState,
                    rmsLevel = voiceInputState.rmsLevel,
                    onClick = { onOrbClicked() },
                    orbSize = 98.dp
                )

                if (orbState == LiveOrbVisualState.SPEAKING || orbState == LiveOrbVisualState.PAUSED) {
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(
                        onClick = { stopSpeaking() },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("assistant_stop_speaking_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = "Stop speaking", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isHindiUi) "रोकें" else "Stop")
                    }
                }
            }

            // Manual command input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = typedInput,
                    onValueChange = { typedInput = it },
                    placeholder = {
                        Text(
                            if (isHindiUi) "या यहाँ कुछ भी पूछें / कमांड लिखें…"
                            else "Or type anything to Suyog AI Studio…"
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (typedInput.isNotBlank()) {
                                val cmd = typedInput
                                typedInput = ""
                                handleUtterance(cmd)
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("assistant_command_input")
                )
                Button(
                    onClick = {
                        if (typedInput.isNotBlank()) {
                            val cmd = typedInput
                            typedInput = ""
                            handleUtterance(cmd)
                        }
                    },
                    enabled = typedInput.isNotBlank(),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("assistant_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send voice command"
                    )
                }
            }
        }
    }

    // Google-Assistant-style Studio Voice Picker Modal Sheet
    if (showVoicePickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showVoicePickerSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isHindiUi) "Suyog AI Studio वॉइस चुनें" else "Choose Suyog AI Studio Voice",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = if (isHindiUi) {
                        "Google Assistant और Gemini Live जैसी प्राकृतिक आवाज़ चुनें — टैप करते ही प्रीव्यू सुनें।"
                    } else {
                        "Pick a natural Google Assistant / Gemini Live-style voice — tap any voice to preview immediately."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                StudioVoiceProfile.entries.forEach { profile ->
                    val isSelected = selectedVoiceProfile == profile
                    Surface(
                        onClick = {
                            selectedVoiceProfile = profile
                            voicePrefs.edit { putString("voice_profile_id", profile.id) }
                            val previewText = if (isHindiUi) {
                                "नमस्ते! मैं Suyog AI Studio से ${profile.displayNameHi} हूँ, आपकी मदद के लिए तैयार।"
                            } else {
                                "Hi! I'm ${profile.displayNameEn} from Suyog AI Studio, ready to help you fast."
                            }
                            speakCompleteResponse(previewText, currentLanguage, profile)
                        },
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_profile_${profile.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindiUi) profile.displayNameHi else profile.displayNameEn,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (isHindiUi) profile.subtitleHi else profile.subtitleEn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Text(
                                    text = if (isHindiUi) "चुना गया" else "Active",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
            }
        }
    }

    // Confirmation dialog before executing destructive/sensitive voice commands
    pendingConfirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingConfirmation = null },
            title = {
                Text(if (isHindiUi) pending.confirmationTitleHi else pending.confirmationTitleEn)
            },
            text = {
                Text(if (isHindiUi) pending.descriptionHi else pending.descriptionEn)
            },
            confirmButton = {
                Button(
                    onClick = {
                        val confirmedType = pending.actionType
                        pendingConfirmation = null
                        stopSpeaking()
                        onConfirmedSensitiveAction(confirmedType)
                        if (confirmedType != SensitiveVoiceAction.CLEAR_CHAT) {
                            onClose()
                        }
                    },
                    modifier = Modifier.testTag("assistant_confirm_sensitive_action")
                ) {
                    Text(if (isHindiUi) "हाँ, आगे बढ़ें" else "Confirm")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingConfirmation = null },
                    modifier = Modifier.testTag("assistant_cancel_sensitive_action")
                ) {
                    Text(if (isHindiUi) "रद्द करें" else "Cancel")
                }
            }
        )
    }
}
