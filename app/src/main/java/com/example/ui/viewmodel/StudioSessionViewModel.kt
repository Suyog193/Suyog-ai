package com.example.ui.viewmodel

import android.graphics.Bitmap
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
import com.example.data.ai.MultiEngineChatService
import com.example.data.ai.intelligence.ChatCreationIntentRouter
import com.example.data.ai.intelligence.ChatCreationSuggestion
import com.example.data.ai.intelligence.ChatPerformanceOptimizer
import com.example.data.local.GuestFeatureType
import com.example.data.local.GuestQuotaManager
import com.example.data.local.WorkspaceStateStorage
import com.example.data.model.AppLanguage
import com.example.data.model.AspectRatioOption
import com.example.data.model.ChatAiEngine
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.CreationStatus
import com.example.data.model.CreationType
import com.example.data.model.PromptTarget
import com.example.data.model.StudioCreation
import com.example.data.model.StudioStylePresets
import com.example.data.model.UserProfile
import com.example.data.repository.StudioRepository
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "StudioSessionVM"

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface ChatStreamUiState {
    data object Idle : ChatStreamUiState
    data object Loading : ChatStreamUiState
    data class Streaming(val partialText: String) : ChatStreamUiState
    data class Error(val message: String) : ChatStreamUiState
}

data class PromptEnhancerUiModel(
    val rawIdea: String = "",
    val target: PromptTarget = PromptTarget.PHOTO,
    val stylePreset: String = StudioStylePresets.imagePresets.first(),
    val aspectRatio: AspectRatioOption = AspectRatioOption.LANDSCAPE_16_9,
    val enhancedPrompt: String = "",
    val isEnhancing: Boolean = false,
    val lastModelUsed: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudioSessionViewModel(
    private val currentUserId: String,
    private val repository: StudioRepository,
    private val aiService: GeminiAiService,
    private val workspaceStore: WorkspaceStateStorage,
    private val isGuestMode: Boolean = false,
    private val guestQuotaManager: GuestQuotaManager? = null,
    private val aiOrchestrator: AIOrchestrator? = null
) : ViewModel() {

    private val _activeSessionId = MutableStateFlow(workspaceStore.getLastSessionId())
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _workspaceMode = MutableStateFlow(workspaceStore.getLastWorkspaceMode())
    val workspaceMode: StateFlow<ChatWorkspaceMode> = _workspaceMode.asStateFlow()

    private val _selectedChatEngine = MutableStateFlow(ChatAiEngine.AUTO)
    val selectedChatEngine: StateFlow<ChatAiEngine> = _selectedChatEngine.asStateFlow()

    private val multiEngineChatService = MultiEngineChatService(aiService)

    private val _chatDraft = MutableStateFlow(workspaceStore.getChatDraft())
    val chatDraft: StateFlow<String> = _chatDraft.asStateFlow()

    private val _chatStreamState = MutableStateFlow<ChatStreamUiState>(ChatStreamUiState.Idle)
    val chatStreamState: StateFlow<ChatStreamUiState> = _chatStreamState.asStateFlow()

    private val _lastModelUsed = MutableStateFlow(GeminiAiService.DEFAULT_CHAT_MODEL)
    val lastModelUsed: StateFlow<String> = _lastModelUsed.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pendingVaultCreationId = MutableStateFlow<String?>(null)
    val pendingVaultCreationId: StateFlow<String?> = _pendingVaultCreationId.asStateFlow()

    private val _enhancerState = MutableStateFlow(PromptEnhancerUiModel())
    val enhancerState: StateFlow<PromptEnhancerUiModel> = _enhancerState.asStateFlow()

    private val _activeChatCreationSuggestion = MutableStateFlow<ChatCreationSuggestion?>(null)
    val activeChatCreationSuggestion: StateFlow<ChatCreationSuggestion?> =
        _activeChatCreationSuggestion.asStateFlow()

    private val _autoSetupCompleted = MutableStateFlow(isGuestMode)
    val autoSetupCompleted: StateFlow<Boolean> = _autoSetupCompleted.asStateFlow()

    private val _guestLimitPromptFeature = MutableStateFlow<GuestFeatureType?>(null)
    val guestLimitPromptFeature: StateFlow<GuestFeatureType?> = _guestLimitPromptFeature.asStateFlow()

    private val _ephemeralMessages = MutableStateFlow<List<ChatMessage>>(emptyList())

    private var saveChatDraftJob: Job? = null
    private var activeChatJob: Job? = null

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

    private fun isSessionStillActive(): Boolean =
        if (isGuestMode) true else Firebase.auth.currentUser?.uid == currentUserId

    private fun unwrapFirestoreFlowError(err: Throwable, operation: String): String? {
        val firestoreError = generateSequence(err) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && err is CancellationException) throw err
        // Suppress transient teardown errors when user just signed out or switched accounts.
        if (!isSessionStillActive()) return null
        return FirestoreErrorHandler.toUserMessage(firestoreError ?: err, operation, shouldLog = false)
    }

    val userProfileState: StateFlow<DataUiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, DataUiState<UserProfile?>> { profile ->
            if (profile != null) {
                _autoSetupCompleted.value = true
            }
            DataUiState.Success(profile)
        }
        .catch { err ->
            val msg = unwrapFirestoreFlowError(err, "loading profile")
            if (msg != null) emit(DataUiState.Error(msg))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(0L),
            initialValue = DataUiState.Loading
        )

    val sessionsState: StateFlow<DataUiState<List<ChatSession>>> = repository.observeChatSessions(currentUserId)
        .map<List<ChatSession>, DataUiState<List<ChatSession>>> { sessions ->
            val currentId = _activeSessionId.value
            if (currentId != null && sessions.none { it.id == currentId }) {
                val fallbackId = sessions.firstOrNull()?.id
                _activeSessionId.value = fallbackId
                workspaceStore.saveLastSessionId(fallbackId)
            }
            DataUiState.Success(sessions)
        }
        .catch { err ->
            val msg = unwrapFirestoreFlowError(err, "loading chat history")
            if (msg != null) emit(DataUiState.Error(msg))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(0L),
            initialValue = DataUiState.Loading
        )

    val messagesState: StateFlow<DataUiState<List<ChatMessage>>> = combine(
        _activeSessionId.flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) {
                flowOf<DataUiState<List<ChatMessage>>>(DataUiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, sessionId)
                    .map<List<ChatMessage>, DataUiState<List<ChatMessage>>> { DataUiState.Success(it) }
                    .catch { err ->
                        val msg = unwrapFirestoreFlowError(err, "loading messages")
                        if (msg != null) emit(DataUiState.Error(msg))
                    }
            }
        },
        _ephemeralMessages
    ) { repoState, ephemeral ->
        if (ephemeral.isEmpty()) {
            repoState
        } else {
            val remoteList = (repoState as? DataUiState.Success)?.data.orEmpty()
            val merged = buildList {
                addAll(remoteList)
                ephemeral.forEach { localMsg ->
                    val alreadySynced = remoteList.any {
                        it.role == localMsg.role && it.text == localMsg.text
                    }
                    if (!alreadySynced) add(localMsg)
                }
            }
            DataUiState.Success(merged)
        }
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(0L),
            initialValue = DataUiState.Success(emptyList())
        )

    val creationsState: StateFlow<DataUiState<List<StudioCreation>>> = repository.observeCreations(currentUserId)
        .map<List<StudioCreation>, DataUiState<List<StudioCreation>>> { DataUiState.Success(it) }
        .catch { err ->
            val msg = unwrapFirestoreFlowError(err, "loading creations")
            if (msg != null) emit(DataUiState.Error(msg))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(0L),
            initialValue = DataUiState.Loading
        )

    init {
        if (isGuestMode) {
            _autoSetupCompleted.value = true
        } else {
            viewModelScope.launch {
                val retryDelaysMs = listOf(0L, 700L, 1_800L)
                var lastError: Throwable? = null
                for (delayMs in retryDelaysMs) {
                    if (!isSessionStillActive()) return@launch
                    if (delayMs > 0L) kotlinx.coroutines.delay(delayMs)
                    val result = repository.ensureUserProfile()
                    if (result.isSuccess) {
                        _autoSetupCompleted.value = true
                        return@launch
                    }
                    lastError = result.exceptionOrNull()
                }
                if (isSessionStillActive() && lastError != null) {
                    _statusMessage.value = FirestoreErrorHandler.toUserMessage(lastError, "cloud sync")
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun updatePreferredAspectRatio(option: AspectRatioOption) {
        viewModelScope.launch {
            repository.updatePreferredAspectRatio(option)
                .onSuccess {
                    _statusMessage.value = "Default aspect ratio updated (${option.wireValue})."
                }
                .onFailure { err ->
                    _statusMessage.value = FirestoreErrorHandler.toUserMessage(err, "saving aspect ratio")
                }
        }
    }

    fun updateChatDraft(text: String) {
        _chatDraft.value = text
        saveChatDraftJob?.cancel()
        if (text.isEmpty()) {
            workspaceStore.saveChatDraft("")
        } else {
            saveChatDraftJob = viewModelScope.launch {
                delay(400L)
                workspaceStore.saveChatDraft(text)
            }
        }
    }

    fun setWorkspaceMode(mode: ChatWorkspaceMode) {
        _workspaceMode.value = mode
        workspaceStore.saveLastWorkspaceMode(mode)
    }

    fun setChatEngine(engine: ChatAiEngine) {
        _selectedChatEngine.value = engine
    }

    fun selectSession(session: ChatSession) {
        activeChatJob?.cancel()
        activeChatJob = null
        _ephemeralMessages.value = emptyList()
        _activeSessionId.value = session.id
        workspaceStore.saveLastSessionId(session.id)
        val restoredMode = ChatWorkspaceMode.fromWire(session.mode)
        _workspaceMode.value = restoredMode
        workspaceStore.saveLastWorkspaceMode(restoredMode)
        _chatStreamState.value = ChatStreamUiState.Idle
        _activeChatCreationSuggestion.value = null
    }

    fun startNewSession() {
        activeChatJob?.cancel()
        activeChatJob = null
        _ephemeralMessages.value = emptyList()
        _activeSessionId.value = null
        workspaceStore.saveLastSessionId(null)
        _chatStreamState.value = ChatStreamUiState.Idle
        _activeChatCreationSuggestion.value = null
    }

    fun cancelActiveChatGeneration() {
        val currentPartial = (_chatStreamState.value as? ChatStreamUiState.Streaming)?.partialText?.trim().orEmpty()
        activeChatJob?.cancel()
        activeChatJob = null
        if (currentPartial.isNotEmpty()) {
            _ephemeralMessages.update {
                it + ChatMessage(
                    id = "local_stopped_${System.currentTimeMillis()}",
                    sessionId = _activeSessionId.value.orEmpty(),
                    role = "model",
                    text = "$currentPartial\n\n_(Stopped)_",
                    hasImageAttachment = false,
                    modelUsed = _lastModelUsed.value,
                    createdAt = Timestamp.now()
                )
            }
        }
        _chatStreamState.value = ChatStreamUiState.Idle
    }

    fun clearChatCreationSuggestion() {
        _activeChatCreationSuggestion.value = null
    }

    fun openVaultCreation(creationId: String) {
        _pendingVaultCreationId.value = creationId
    }

    fun clearPendingVaultCreation() {
        _pendingVaultCreationId.value = null
    }

    // --- DEDICATED PROMPT ENHANCER ---

    fun updateEnhancerRawIdea(value: String) {
        _enhancerState.update { it.copy(rawIdea = value, errorMessage = null) }
    }

    fun updateEnhancerTarget(target: PromptTarget) {
        val defaultStyle = if (target == PromptTarget.VIDEO) {
            StudioStylePresets.videoPresets.first()
        } else {
            StudioStylePresets.imagePresets.first()
        }
        _enhancerState.update { it.copy(target = target, stylePreset = defaultStyle) }
    }

    fun updateEnhancerStyle(style: String) {
        _enhancerState.update { it.copy(stylePreset = style) }
    }

    fun updateEnhancerAspectRatio(option: AspectRatioOption) {
        _enhancerState.update { it.copy(aspectRatio = option) }
    }

    fun updateEnhancedPromptText(edited: String) {
        _enhancerState.update { it.copy(enhancedPrompt = edited) }
    }

    fun runDedicatedPromptEnhancer() {
        if (!checkGuestGate(GuestFeatureType.CHAT)) return
        val current = _enhancerState.value
        val idea = current.rawIdea.trim()
        if (idea.isEmpty() || current.isEnhancing) return

        viewModelScope.launch {
            _enhancerState.update { it.copy(isEnhancing = true, errorMessage = null) }
            try {
                val result = aiService.enhanceVisualPrompt(
                    rawPrompt = idea,
                    stylePreset = current.stylePreset,
                    aspectRatio = current.aspectRatio,
                    target = current.target
                )
                _enhancerState.update {
                    it.copy(
                        enhancedPrompt = result.text,
                        lastModelUsed = result.modelUsed,
                        isEnhancing = false
                    )
                }
                if (isGuestMode && guestQuotaManager != null) {
                    guestQuotaManager.recordUsage(GuestFeatureType.CHAT)
                }
            } catch (e: TimeoutCancellationException) {
                _enhancerState.update {
                    it.copy(
                        isEnhancing = false,
                        errorMessage = "Prompt enhancer timed out. Please retry."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Dedicated prompt enhancement failed", e)
                _enhancerState.update {
                    it.copy(
                        isEnhancing = false,
                        errorMessage = e.localizedMessage ?: "Prompt enhancement failed."
                    )
                }
            }
        }
    }

    // --- AI CHAT ---

    fun sendChatMessage(
        prompt: String,
        attachedImage: Bitmap? = null,
        preferredLanguage: AppLanguage = AppLanguage.ENGLISH
    ) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        if (!checkGuestGate(GuestFeatureType.CHAT)) return
        if (!ChatPerformanceOptimizer.tryAcquireDedupToken("chat", "$trimmed:${attachedImage != null}")) {
            return
        }

        // Cancel any previous in-flight chat stream cleanly when user sends a new request
        activeChatJob?.cancel()
        updateChatDraft("")

        activeChatJob = viewModelScope.launch {
            _chatStreamState.value = ChatStreamUiState.Loading
            val mode = _workspaceMode.value
            val existingMessages = (messagesState.value as? DataUiState.Success)?.data.orEmpty()
            val titlePreview = trimmed.replace('\n', ' ').take(48)
            val nowMs = System.currentTimeMillis()
            val localUserMessage = ChatMessage(
                id = "local_user_$nowMs",
                sessionId = _activeSessionId.value.orEmpty(),
                role = "user",
                text = trimmed,
                hasImageAttachment = attachedImage != null,
                modelUsed = "",
                createdAt = Timestamp.now()
            )
            // Show user's message instantly with zero Firestore round-trip delay
            _ephemeralMessages.update { it + localUserMessage }

            // MODULE 6: Detect structured Image/Video creation or follow-up visual edit intent
            ChatCreationIntentRouter.detectCreationSuggestion(
                userMessage = trimmed,
                recentMessages = existingMessages,
                lastCreationContext = _activeChatCreationSuggestion.value
            )?.let { suggestion ->
                _activeChatCreationSuggestion.value = suggestion
            }

            try {
                val activeEngine = _selectedChatEngine.value
                val initialSessionId = _activeSessionId.value
                val userCount = existingMessages.size.toLong() + 1L

                // Run Firestore session/message persistence CONCURRENTLY with live AI answer generation
                // so responses start streaming immediately (~1-3s) and never fail on transient Firestore glitches.
                val (aiResult, persistedSessionId) = coroutineScope {
                    val persistUserDeferred = async {
                        var sid = initialSessionId
                        if (sid.isNullOrBlank()) {
                            val created = repository.createChatSession(
                                title = titlePreview,
                                mode = mode,
                                modelUsed = GeminiAiService.DEFAULT_CHAT_MODEL
                            )
                            sid = created.getOrNull()
                            if (!sid.isNullOrBlank()) {
                                _activeSessionId.value = sid
                                workspaceStore.saveLastSessionId(sid)
                            }
                        }
                        if (!sid.isNullOrBlank()) {
                            val saved = repository.appendChatMessage(
                                sessionId = sid,
                                role = "user",
                                text = trimmed,
                                hasImageAttachment = attachedImage != null,
                                modelUsed = "",
                                newMessageCount = userCount,
                                updatedTitle = if (existingMessages.isEmpty()) titlePreview else null
                            )
                            if (saved.isSuccess) sid else null
                        } else {
                            null
                        }
                    }

                    val aiDeferred = async {
                        val runChat: suspend () -> com.example.data.ai.AiTextResult = {
                            multiEngineChatService.streamOrFetchChatTurn(
                                engine = activeEngine,
                                mode = mode,
                                historyMessages = existingMessages,
                                userPrompt = trimmed,
                                attachedImage = attachedImage,
                                preferredLanguage = preferredLanguage,
                                onChunk = { accumulated ->
                                    _chatStreamState.value = ChatStreamUiState.Streaming(accumulated)
                                }
                            )
                        }
                        aiOrchestrator?.runManaged(AIType.CHAT) { runChat() } ?: runChat()
                    }

                    val aiOut = aiDeferred.await()
                    val syncedSid = runCatching { persistUserDeferred.await() }.getOrNull()
                    aiOut to syncedSid
                }

                _lastModelUsed.value = aiResult.modelUsed
                val localModelMessage = ChatMessage(
                    id = "local_model_${System.currentTimeMillis()}",
                    sessionId = persistedSessionId.orEmpty(),
                    role = "model",
                    text = aiResult.text,
                    hasImageAttachment = false,
                    modelUsed = aiResult.modelUsed,
                    createdAt = Timestamp.now()
                )

                val modelSaved = if (!persistedSessionId.isNullOrBlank()) {
                    repository.appendChatMessage(
                        sessionId = persistedSessionId,
                        role = "model",
                        text = aiResult.text,
                        hasImageAttachment = false,
                        modelUsed = aiResult.modelUsed,
                        newMessageCount = userCount + 1L
                    ).isSuccess
                } else {
                    false
                }

                if (modelSaved) {
                    // Firestore snapshot listener now owns the turn; clear local optimistic copies
                    _ephemeralMessages.update { list ->
                        list.filterNot { it.id == localUserMessage.id }
                    }
                } else {
                    // Keep complete AI answer visible locally even if cloud sync was offline/busy
                    _ephemeralMessages.update { it + localModelMessage }
                }

                _chatStreamState.value = ChatStreamUiState.Idle
                if (isGuestMode && guestQuotaManager != null) {
                    guestQuotaManager.recordUsage(GuestFeatureType.CHAT)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat generation timed out", e)
                _chatStreamState.value = ChatStreamUiState.Error(
                    "AI engine timed out after automatic failover. Switch engine or try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                _chatStreamState.value = ChatStreamUiState.Error(
                    e.localizedMessage ?: "AI request failed. Check your connection or switch engine."
                )
            }
        }
    }

    fun savePromptToVault(
        title: String,
        promptText: String,
        aspectRatio: AspectRatioOption = AspectRatioOption.LANDSCAPE_16_9,
        stylePreset: String = "Cinematic Neon"
    ) {
        viewModelScope.launch {
            repository.saveCreation(
                type = CreationType.PROMPT,
                title = title.ifBlank { promptText.take(48) },
                prompt = promptText,
                aspectRatio = aspectRatio,
                stylePreset = stylePreset,
                status = CreationStatus.READY,
                modelUsed = _lastModelUsed.value
            ).onSuccess {
                _statusMessage.value = if (isGuestMode) {
                    "Prompt saved locally (auto-syncs when you sign in with Google)."
                } else {
                    "Prompt saved to My Creations (Cloud Synced)."
                }
            }.onFailure { err ->
                _statusMessage.value = FirestoreErrorHandler.toUserMessage(err, "saving prompt")
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteChatSession(sessionId)
                .onSuccess {
                    if (_activeSessionId.value == sessionId) {
                        _activeSessionId.value = null
                        workspaceStore.saveLastSessionId(null)
                    }
                    _statusMessage.value = "Chat session deleted."
                }
                .onFailure { err ->
                    _statusMessage.value = FirestoreErrorHandler.toUserMessage(err, "deleting chat session")
                }
        }
    }

    fun deleteCreation(creationId: String) {
        viewModelScope.launch {
            repository.deleteCreation(creationId)
                .onSuccess { _statusMessage.value = "Removed from My Creations." }
                .onFailure { err ->
                    _statusMessage.value = FirestoreErrorHandler.toUserMessage(err, "deleting creation")
                }
        }
    }

    companion object {
        fun provideFactory(
            currentUserId: String,
            repository: StudioRepository,
            aiService: GeminiAiService,
            workspaceStore: WorkspaceStateStorage,
            isGuestMode: Boolean = false,
            guestQuotaManager: GuestQuotaManager? = null,
            aiOrchestrator: AIOrchestrator? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                StudioSessionViewModel(
                    currentUserId = currentUserId,
                    repository = repository,
                    aiService = aiService,
                    workspaceStore = workspaceStore,
                    isGuestMode = isGuestMode,
                    guestQuotaManager = guestQuotaManager,
                    aiOrchestrator = aiOrchestrator
                )
            }
        }
    }
}
