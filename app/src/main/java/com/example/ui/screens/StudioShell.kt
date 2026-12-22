package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.clickable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.example.BuildConfig
import com.example.R
import com.example.ai.AIOrchestrator
import com.example.ai.SensitiveVoiceAction
import com.example.core.NetworkConnectivityObserver
import com.example.data.ai.GeminiAiService
import com.example.data.ai.ThirdPartyMediaAiService
import com.example.data.local.GuestQuotaManager
import com.example.data.local.LocalGuestStudioRepository
import com.example.data.local.WorkspacePreferencesStore
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppTheme
import com.example.data.model.AppThemePreset
import com.example.data.model.AspectRatioOption
import com.example.data.model.CreateToolMode
import com.example.data.model.CreationType
import com.example.data.model.StudioTab
import com.example.data.repository.OwnerAppAnalytics
import com.example.data.repository.StudioFirestoreRepository
import com.example.data.repository.StudioRepository
import com.example.ui.components.AdminUpdateConsoleSheet
import com.example.ui.components.GuestLimitReachedDialog
import com.example.ui.components.SoftwareUpdateNotificationDialog
import com.example.ui.components.SoftwareUpdateSheet
import com.example.ui.components.StudioHistoryDrawerContent
import com.example.ui.components.SuyogHorizontalBrandLogo
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.IsLightStudioTheme
import com.example.ui.theme.KineticMagenta
import com.example.ui.theme.StudioSuccess
import com.example.ui.viewmodel.ChatStreamUiState
import com.example.ui.viewmodel.DataUiState
import com.example.ui.viewmodel.ImageGenUiState
import com.example.ui.viewmodel.MediaStudioViewModel
import com.example.ui.viewmodel.StudioSessionViewModel
import com.example.ui.viewmodel.VideoPipelineUiState
import com.example.update.PublishReleaseRequest
import com.example.update.SoftwareUpdateUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioShell(
    currentUserId: String,
    isGuestMode: Boolean,
    guestQuotaManager: GuestQuotaManager,
    localGuestRepository: LocalGuestStudioRepository,
    firestoreRepository: StudioFirestoreRepository,
    accountDisplayName: String,
    accountEmail: String,
    currentLanguage: AppLanguage,
    selectedAppTheme: AppTheme = AppTheme.LIGHT,
    activeThemePreset: AppThemePreset = AppThemePreset.BRIGHT_SKY_FAMILY,
    smoothnessMode: AppSmoothnessMode = AppSmoothnessMode.ULTRA_SMOOTH,
    hapticsEnabled: Boolean = true,
    autoCheckUpdates: Boolean = true,
    notificationsEnabled: Boolean = true,
    openSoftwareUpdateTrigger: Boolean = false,
    onConsumeOpenSoftwareUpdateTrigger: () -> Unit = {},
    softwareUpdateState: SoftwareUpdateUiState = SoftwareUpdateUiState.Idle(0L),
    installedVersionName: String = BuildConfig.VERSION_NAME,
    installedVersionCode: Int = BuildConfig.VERSION_CODE,
    dismissedOptionalVersion: String? = null,
    isOwnerAdmin: Boolean = false,
    ownerAnalytics: OwnerAppAnalytics? = null,
    ownerRevenueSummary: com.example.data.repository.OwnerRevenueSummary? = null,
    playBillingState: com.example.billing.PlayBillingUiState = com.example.billing.PlayBillingUiState(),
    userEntitlement: com.example.data.repository.UserEntitlement = com.example.data.repository.UserEntitlement(),
    onLaunchPlanPurchase: (productId: String, onFeedback: (String) -> Unit) -> Unit = { _, _ -> },
    onRestorePurchases: (onFeedback: (String) -> Unit) -> Unit = {},
    onConsumeBillingStatusMessage: () -> Unit = {},
    isAdminUpdateBusy: Boolean = false,
    justUpdatedMessage: String? = null,
    onConsumeJustUpdatedMessage: () -> Unit = {},
    pendingMigrationBanner: String? = null,
    onConsumeMigrationBanner: () -> Unit = {},
    onLanguageChange: (AppLanguage) -> Unit,
    onAppThemeChange: (AppTheme) -> Unit = {},
    onThemePresetChange: (AppThemePreset) -> Unit = {},
    onRequestEnableNotifications: () -> Unit = {},
    onSmoothnessModeChange: (AppSmoothnessMode) -> Unit = {},
    onHapticsEnabledChange: (Boolean) -> Unit = {},
    onAutoCheckUpdatesChange: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onStartSoftwareUpdate: () -> Unit = {},
    onRestartToInstallUpdate: (onDone: () -> Unit) -> Unit = {},
    onDismissOptionalUpdate: (String) -> Unit = {},
    onPublishAdminRelease: (PublishReleaseRequest, onFeedback: (String, Boolean) -> Unit) -> Unit = { _, _ -> },
    onRollbackAdminRelease: (onFeedback: (String, Boolean) -> Unit) -> Unit = { _ -> },
    onUpgradeGuestToGoogle: (
        onDone: () -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit
    ) -> Unit = { _, _, _ -> },
    onSwitchAccount: (onError: (String) -> Unit) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val strings = LocalStudioStrings.current
    val isHindi = currentLanguage == AppLanguage.HINDI

    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    fun triggerSubtleHaptic() {
        if (hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val workspacePrefs = remember(context) { WorkspacePreferencesStore(context) }
    val repository: StudioRepository = remember(isGuestMode, localGuestRepository, firestoreRepository) {
        if (isGuestMode) localGuestRepository else firestoreRepository
    }
    val aiService = remember { GeminiAiService() }
    val thirdPartyMediaAi = remember(aiService) { ThirdPartyMediaAiService(geminiAiService = aiService) }
    val aiOrchestrator = remember(context, aiService, thirdPartyMediaAi) {
        AIOrchestrator.createDefault(
            context = context,
            geminiAiService = aiService,
            thirdPartyMediaAi = thirdPartyMediaAi
        )
    }
    DisposableEffect(aiOrchestrator) {
        onDispose { aiOrchestrator.shutdown() }
    }
    val vmKeySuffix = if (isGuestMode) "guest" else currentUserId

    val sessionViewModel: StudioSessionViewModel = viewModel(
        key = "studio_session_vm_$vmKeySuffix",
        factory = StudioSessionViewModel.provideFactory(
            currentUserId = currentUserId,
            repository = repository,
            aiService = aiService,
            workspaceStore = workspacePrefs,
            isGuestMode = isGuestMode,
            guestQuotaManager = guestQuotaManager,
            aiOrchestrator = aiOrchestrator
        )
    )
    val mediaViewModel: MediaStudioViewModel = viewModel(
        key = "studio_media_vm_$vmKeySuffix",
        factory = MediaStudioViewModel.provideFactory(
            repository = repository,
            thirdPartyMediaAi = thirdPartyMediaAi,
            geminiAiService = aiService,
            workspaceStore = workspacePrefs,
            isGuestMode = isGuestMode,
            guestQuotaManager = guestQuotaManager,
            aiOrchestrator = aiOrchestrator
        )
    )

    // Restore exact last open tab synchronously on frame 0 so relaunch stays on page.
    var selectedTab by remember {
        mutableStateOf(workspacePrefs.getLastTab())
    }
    var selectedCreateTool by remember { mutableStateOf(CreateToolMode.IMAGE) }
    var voiceInitialScript by remember { mutableStateOf("") }

    val navigateToTab: (StudioTab) -> Unit = { tab ->
        dismissKeyboard()
        if (selectedTab != tab) {
            triggerSubtleHaptic()
            selectedTab = tab
            workspacePrefs.saveLastTab(tab)
        }
    }

    val openCreateTool: (CreateToolMode, String?) -> Unit = { tool, prefillPrompt ->
        dismissKeyboard()
        triggerSubtleHaptic()
        selectedCreateTool = tool
        if (!prefillPrompt.isNullOrBlank()) {
            when (tool) {
                CreateToolMode.IMAGE -> mediaViewModel.updateImagePrompt(prefillPrompt)
                CreateToolMode.VIDEO -> mediaViewModel.updateVideoConcept(prefillPrompt)
                CreateToolMode.CHAT -> sessionViewModel.updateChatDraft(prefillPrompt)
                CreateToolMode.VOICE -> voiceInitialScript = prefillPrompt
                CreateToolMode.PHOTO_EDITOR -> Unit
            }
        }
        if (selectedTab != StudioTab.CREATE) {
            selectedTab = StudioTab.CREATE
            workspacePrefs.saveLastTab(StudioTab.CREATE)
        }
    }

    var showSoftwareUpdateSheet by remember { mutableStateOf(false) }
    var showAdminUpdateConsole by remember { mutableStateOf(false) }
    var showProPlansStore by remember { mutableStateOf(false) }
    var showSignOutConfirmDialog by remember { mutableStateOf(false) }
    var showVoiceAssistant by remember { mutableStateOf(false) }

    LaunchedEffect(openSoftwareUpdateTrigger) {
        if (openSoftwareUpdateTrigger) {
            showSoftwareUpdateSheet = true
            onConsumeOpenSoftwareUpdateTrigger()
        }
    }
    var isUpgradingGuest by remember { mutableStateOf(false) }
    var guestUpgradeError by remember { mutableStateOf<String?>(null) }
    var autoConfirmGeneration by remember {
        mutableStateOf(workspacePrefs.isAutoConfirmGenerationEnabled())
    }
    val updateAutoConfirm: (Boolean) -> Unit = { enabled ->
        autoConfirmGeneration = enabled
        workspacePrefs.setAutoConfirmGenerationEnabled(enabled)
    }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    BackHandler(enabled = drawerState.isOpen || selectedTab != StudioTab.HOME) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            navigateToTab(StudioTab.HOME)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(playBillingState.statusMessage) {
        val msg = playBillingState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onConsumeBillingStatusMessage()
        }
    }
    val guestQuotaStatus by guestQuotaManager.quotaState.collectAsStateWithLifecycle()
    val sessionGuestLimitFeature by sessionViewModel.guestLimitPromptFeature.collectAsStateWithLifecycle()
    val mediaGuestLimitFeature by mediaViewModel.guestLimitPromptFeature.collectAsStateWithLifecycle()
    val triggeredGuestLimitFeature = sessionGuestLimitFeature ?: mediaGuestLimitFeature
    var autoLaunchedGoogleForLimit by remember(isGuestMode) { mutableStateOf(false) }
    val sessionStatus by sessionViewModel.statusMessage.collectAsStateWithLifecycle()
    val mediaFeedback by mediaViewModel.feedbackMessage.collectAsStateWithLifecycle()
    val userProfileState by sessionViewModel.userProfileState.collectAsStateWithLifecycle()
    val autoSetupCompleted by sessionViewModel.autoSetupCompleted.collectAsStateWithLifecycle()
    val sessionsState by sessionViewModel.sessionsState.collectAsStateWithLifecycle()
    val activeSessionId by sessionViewModel.activeSessionId.collectAsStateWithLifecycle()
    val creationsState by sessionViewModel.creationsState.collectAsStateWithLifecycle()
    val chatStreamState by sessionViewModel.chatStreamState.collectAsStateWithLifecycle()
    val imageStudioState by mediaViewModel.imageState.collectAsStateWithLifecycle()
    val videoStudioState by mediaViewModel.videoState.collectAsStateWithLifecycle()

    // Never interrupt users with update prompts while chat streaming, photo gen, or MP4 rendering is active
    val isBusyWithImportantTask = chatStreamState is ChatStreamUiState.Loading ||
        chatStreamState is ChatStreamUiState.Streaming ||
        imageStudioState.genState is ImageGenUiState.Loading ||
        imageStudioState.enhancingPrompt ||
        videoStudioState.pipelineState is VideoPipelineUiState.DirectingStoryboard ||
        videoStudioState.pipelineState is VideoPipelineUiState.GeneratingFrames ||
        videoStudioState.pipelineState is VideoPipelineUiState.RenderingMp4

    fun triggerGuestGoogleSignIn() {
        if (isUpgradingGuest) return
        isUpgradingGuest = true
        guestUpgradeError = null
        onUpgradeGuestToGoogle(
            {
                isUpgradingGuest = false
                sessionViewModel.clearGuestLimitPrompt()
                mediaViewModel.clearGuestLimitPrompt()
            },
            { err ->
                isUpgradingGuest = false
                guestUpgradeError = err
                if (!guestQuotaStatus.isLimitReached) {
                    scope.launch { snackbarHostState.showSnackbar(err) }
                }
            },
            {
                isUpgradingGuest = false
                val msg = if (isHindi) {
                    "Google साइन-इन रद्द किया गया। जारी रखने के लिए दोबारा टैप करें।"
                } else {
                    "Google Sign-In dismissed. Tap Continue with Google to try again."
                }
                guestUpgradeError = msg
                if (!guestQuotaStatus.isLimitReached) {
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            }
        )
    }

    // As soon as Guest Mode completes all 3 free uses (or user tries a 4th action), directly launch Google Sign-In
    LaunchedEffect(
        isGuestMode,
        guestQuotaStatus.isLimitReached,
        isBusyWithImportantTask,
        triggeredGuestLimitFeature
    ) {
        if (isGuestMode && guestQuotaStatus.isLimitReached && !isBusyWithImportantTask) {
            if (!autoLaunchedGoogleForLimit || triggeredGuestLimitFeature != null) {
                autoLaunchedGoogleForLimit = true
                if (triggeredGuestLimitFeature == null) {
                    delay(900L)
                }
                if (!isUpgradingGuest) {
                    triggerGuestGoogleSignIn()
                }
            }
        }
    }

    LaunchedEffect(pendingMigrationBanner) {
        pendingMigrationBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeMigrationBanner()
        }
    }

    LaunchedEffect(sessionStatus) {
        sessionStatus?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            sessionViewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(mediaFeedback) {
        mediaFeedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            mediaViewModel.clearFeedback()
        }
    }

    LaunchedEffect(justUpdatedMessage, showSoftwareUpdateSheet) {
        val msg = justUpdatedMessage
        if (!msg.isNullOrBlank() && !showSoftwareUpdateSheet) {
            snackbarHostState.showSnackbar(msg)
            onConsumeJustUpdatedMessage()
        }
    }

    val sessions = (sessionsState as? DataUiState.Success)?.data.orEmpty()
    val creations = (creationsState as? DataUiState.Success)?.data.orEmpty()
    val userProfile = (userProfileState as? DataUiState.Success)?.data
    val preferredAspect = AspectRatioOption.fromWire(userProfile?.preferredAspectRatio)

    // Automatically apply cloud-synced preferred aspect ratio once profile loads
    var appliedProfileDefaults by remember(currentUserId) { mutableStateOf(false) }
    LaunchedEffect(userProfile?.preferredAspectRatio) {
        if (!appliedProfileDefaults && userProfile != null) {
            appliedProfileDefaults = true
            val syncedRatio = AspectRatioOption.fromWire(userProfile.preferredAspectRatio)
            mediaViewModel.updateImageAspectRatio(syncedRatio)
            mediaViewModel.updateVideoAspectRatio(syncedRatio)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            StudioHistoryDrawerContent(
                sessions = sessions,
                activeSessionId = activeSessionId,
                mediaCreations = creations,
                isGuestMode = isGuestMode,
                guestQuotaStatus = guestQuotaStatus,
                hasSoftwareUpdate = softwareUpdateState.hasActionableUpdate,
                onUpgradeToGoogle = {
                    scope.launch { drawerState.close() }
                    triggerGuestGoogleSignIn()
                },
                onOpenSoftwareUpdate = {
                    triggerSubtleHaptic()
                    scope.launch { drawerState.close() }
                    showSoftwareUpdateSheet = true
                    if (softwareUpdateState is SoftwareUpdateUiState.Idle) {
                        onCheckForUpdates()
                    }
                },
                onNewChat = {
                    sessionViewModel.startNewSession()
                    openCreateTool(CreateToolMode.CHAT, null)
                    scope.launch { drawerState.close() }
                },
                onSelectSession = { session ->
                    sessionViewModel.selectSession(session)
                    openCreateTool(CreateToolMode.CHAT, null)
                    scope.launch { drawerState.close() }
                },
                onDeleteSession = { id -> sessionViewModel.deleteSession(id) },
                onSelectCreation = { creation ->
                    sessionViewModel.openVaultCreation(creation.id)
                    navigateToTab(StudioTab.LIBRARY)
                    scope.launch { drawerState.close() }
                },
                onDownloadCreation = { creation ->
                    val path = creation.localFilePath
                    if (path.isNullOrBlank()) {
                        scope.launch { snackbarHostState.showSnackbar("Media file is not cached on this device.") }
                    } else if (creation.type == CreationType.VIDEO.wireValue) {
                        mediaViewModel.downloadRenderedMp4(context, path, creation.title)
                    } else {
                        mediaViewModel.downloadImageFileToGallery(context, path, creation.title)
                    }
                },
                accountLabel = accountDisplayName,
                accountEmail = accountEmail,
                onOpenProfileSettings = {
                    scope.launch { drawerState.close() }
                    navigateToTab(StudioTab.PROFILE)
                },
                onSignOut = {
                    scope.launch { drawerState.close() }
                    showSignOutConfirmDialog = true
                },
                onCloseDrawer = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp
            val density = LocalDensity.current
            val imeInsets = WindowInsets.ime
            val navInsets = WindowInsets.navigationBars
            val isKeyboardVisible by remember(imeInsets, navInsets, density) {
                derivedStateOf { imeInsets.getBottom(density) > navInsets.getBottom(density) + 48 }
            }

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shadowElevation = if (IsLightStudioTheme) 2.dp else 0.dp
                    ) {
                        Column {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = Color.Transparent,
                                    titleContentColor = MaterialTheme.colorScheme.onBackground
                                ),
                                navigationIcon = {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("open_history_drawer_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Menu,
                                            contentDescription = "Open generation history sidebar",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                },
                                title = {
                                    SuyogHorizontalBrandLogo(
                                        subtitle = if (isGuestMode) {
                                            if (isHindi) {
                                                "गेस्ट · ${guestQuotaStatus.remainingUses}/${guestQuotaStatus.maxTotalUses} बार बाकी"
                                            } else {
                                                "GUEST · ${guestQuotaStatus.remainingUses}/${guestQuotaStatus.maxTotalUses} LEFT"
                                            }
                                        } else {
                                            strings.liveCloudBadge
                                        },
                                        subtitleColor = if (isGuestMode) {
                                            if (guestQuotaStatus.isLimitReached) KineticMagenta else ElectricCyan
                                        } else {
                                            StudioSuccess
                                        }
                                    )
                                },
                                actions = {
                                    if (isGuestMode) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable(enabled = !isUpgradingGuest) {
                                                    triggerGuestGoogleSignIn()
                                                }
                                                .testTag("topbar_guest_google_signin_chip")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                if (isUpgradingGuest) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(14.dp),
                                                        strokeWidth = 2.dp,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Filled.CloudSync,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                                Text(
                                                    text = if (isHindi) "लॉगिन" else "Sign In",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            dismissKeyboard()
                                            triggerSubtleHaptic()
                                            showVoiceAssistant = true
                                        },
                                        modifier = Modifier.testTag("open_voice_assistant_top_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Mic,
                                            contentDescription = "Open AI Studio Voice Assistant",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            navigateToTab(StudioTab.PROFILE)
                                        },
                                        modifier = Modifier.testTag("open_profile_settings_button")
                                    ) {
                                        Box(contentAlignment = Alignment.TopEnd) {
                                            Icon(
                                                imageVector = Icons.Filled.AccountCircle,
                                                contentDescription = strings.settingsTitle,
                                                tint = ElectricCyan
                                            )
                                            if (softwareUpdateState.hasActionableUpdate) {
                                                Surface(
                                                    color = KineticMagenta,
                                                    shape = CircleShape,
                                                    modifier = Modifier.size(9.dp)
                                                ) {}
                                            }
                                        }
                                    }
                                }
                            )
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                },
                bottomBar = {
                    if (!useNavRail && !isKeyboardVisible) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            shadowElevation = if (IsLightStudioTheme) 8.dp else 0.dp,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        ) {
                            NavigationBar(
                                containerColor = Color.Transparent,
                                tonalElevation = 0.dp
                            ) {
                                StudioTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    val tabLabel = strings.tabLabel(tab)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab) },
                                        icon = {
                                            StudioTabIcon(tab = tab, selected = selected, contentDescription = tabLabel)
                                        },
                                        label = {
                                            Text(
                                                text = tabLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_tab_${tab.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            StudioTab.entries.forEach { tab ->
                                val selected = selectedTab == tab
                                val tabLabel = strings.tabLabel(tab)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab) },
                                    icon = {
                                        StudioTabIcon(tab = tab, selected = selected, contentDescription = tabLabel)
                                    },
                                    label = { Text(tabLabel) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_rail_${tab.route}")
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        // Live non-blocking Offline Banner when internet is unavailable
                        val isDeviceOnline by remember(context) {
                            NetworkConnectivityObserver.observeIsOnline(context)
                        }.collectAsStateWithLifecycle(
                            initialValue = NetworkConnectivityObserver.isCurrentlyOnline(context)
                        )
                        AnimatedVisibility(
                            visible = !isDeviceOnline,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                    .testTag("offline_status_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isHindi) {
                                            "आप ऑफ़लाइन हैं — AI जनरेशन और क्लाउड सिंक के लिए इंटरनेट कनेक्ट करें"
                                        } else {
                                            "You are offline — reconnect to use AI Chat, Image, Video & Cloud Sync"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // Phone-style live Software Update notification banner when an update is ready
                        AnimatedVisibility(
                            visible = softwareUpdateState.hasActionableUpdate,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Surface(
                                color = ElectricCyan.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        triggerSubtleHaptic()
                                        if (softwareUpdateState is SoftwareUpdateUiState.ReadyToInstall) {
                                            showSoftwareUpdateSheet = true
                                            onRestartToInstallUpdate {
                                                showSoftwareUpdateSheet = false
                                            }
                                        } else {
                                            showSoftwareUpdateSheet = true
                                        }
                                    }
                                    .testTag("live_software_update_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SystemUpdate,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = when (softwareUpdateState) {
                                            is SoftwareUpdateUiState.ReadyToInstall ->
                                                if (isHindi) "नया अपडेट तैयार है — रीस्टार्ट करके इंस्टॉल करें"
                                                else "Software update ready — Tap to restart & install"
                                            is SoftwareUpdateUiState.Downloading -> {
                                                val pct = (softwareUpdateState.progressFraction * 100).toInt()
                                                if (isHindi) "सॉफ़्टवेयर अपडेट डाउनलोड हो रहा है… $pct%"
                                                else "Downloading software update… $pct%"
                                            }
                                            else ->
                                                if (isHindi) "नया सॉफ़्टवेयर अपडेट उपलब्ध है — अपडेट करने के लिए टैप करें"
                                                else "New software update available — Tap to update"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = ElectricCyan
                                    )
                                }
                            }
                        }

                        // MODULE 3: Non-blocking Background Video Status Pill (lets users keep chatting while video renders!)
                        val bgVideoState = videoStudioState.pipelineState
                        val isViewingVideoTool = selectedTab == StudioTab.CREATE && selectedCreateTool == CreateToolMode.VIDEO
                        val showBgVideoBanner = !isViewingVideoTool && (
                            bgVideoState is VideoPipelineUiState.DirectingStoryboard ||
                                bgVideoState is VideoPipelineUiState.GeneratingFrames ||
                                bgVideoState is VideoPipelineUiState.RenderingMp4
                            )
                        if (showBgVideoBanner) {
                            Surface(
                                color = ElectricCyan.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { openCreateTool(CreateToolMode.VIDEO, null) }
                                    .testTag("background_video_job_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Movie,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    val bgVideoLabel = when (bgVideoState) {
                                        is VideoPipelineUiState.DirectingStoryboard ->
                                            "Video running in background: directing storyboard…"
                                        is VideoPipelineUiState.GeneratingFrames ->
                                            "Video running in background: scene ${bgVideoState.currentScene}/${bgVideoState.totalScenes}…"
                                        is VideoPipelineUiState.RenderingMp4 ->
                                            "Rendering MP4 in background: ${(bgVideoState.progress * 100).toInt()}%…"
                                        VideoPipelineUiState.Idle,
                                        is VideoPipelineUiState.Rendered,
                                        is VideoPipelineUiState.Error ->
                                            "Video rendering in background…"
                                    }
                                    Text(
                                        text = bgVideoLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (isHindi) "देखें" else "View",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ElectricCyan
                                    )
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                val movingForward = targetState.ordinal >= initialState.ordinal
                                when (smoothnessMode) {
                                    AppSmoothnessMode.ULTRA_SMOOTH -> {
                                        val slideSpec = spring<androidx.compose.ui.unit.IntOffset>(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = 620f
                                        )
                                        val fadeSpec = tween<Float>(130, easing = FastOutSlowInEasing)
                                        ((slideInHorizontally(slideSpec) { w -> if (movingForward) w / 18 else -w / 18 } +
                                            scaleIn(initialScale = 0.992f, animationSpec = tween(130, easing = FastOutSlowInEasing)) +
                                            fadeIn(fadeSpec))
                                            .togetherWith(
                                                slideOutHorizontally(slideSpec) { w -> if (movingForward) -w / 24 else w / 24 } +
                                                    fadeOut(tween(95, easing = FastOutSlowInEasing))
                                            )).using(SizeTransform(clip = false))
                                    }

                                    AppSmoothnessMode.BALANCED -> {
                                        (fadeIn(tween(140, easing = FastOutSlowInEasing))
                                            .togetherWith(fadeOut(tween(100, easing = FastOutSlowInEasing))))
                                            .using(SizeTransform(clip = false))
                                    }

                                    AppSmoothnessMode.REDUCED_MOTION -> {
                                        fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                                    }
                                }
                            },
                            label = "studio_tab_smooth_transition",
                            modifier = Modifier.weight(1f)
                        ) { activeTab ->
                            when (activeTab) {
                                StudioTab.HOME -> FamilyHomeScreen(
                                    displayName = userProfile?.displayName ?: accountDisplayName,
                                    currentLanguage = currentLanguage,
                                    creations = creations,
                                    onOpenTool = { tool, prompt -> openCreateTool(tool, prompt) },
                                    onOpenExplore = { navigateToTab(StudioTab.EXPLORE) },
                                    onOpenLibrary = { navigateToTab(StudioTab.LIBRARY) },
                                    onOpenCreation = { creation ->
                                        sessionViewModel.openVaultCreation(creation.id)
                                        navigateToTab(StudioTab.LIBRARY)
                                    },
                                    onOpenVoiceAssistant = {
                                        dismissKeyboard()
                                        triggerSubtleHaptic()
                                        showVoiceAssistant = true
                                    }
                                )

                                StudioTab.EXPLORE -> ExploreTemplatesScreen(
                                    currentLanguage = currentLanguage,
                                    onTryTemplate = { tool, prompt -> openCreateTool(tool, prompt) }
                                )

                                StudioTab.CREATE -> Column(modifier = Modifier.fillMaxSize()) {
                                    // Simple, friendly 5-tool pill switcher for Image, Video, Chat, Voice & Photo Editor
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CreateToolMode.entries.forEach { tool ->
                                                val toolIcon = when (tool) {
                                                    CreateToolMode.IMAGE -> Icons.Filled.Image
                                                    CreateToolMode.VIDEO -> Icons.Filled.Movie
                                                    CreateToolMode.CHAT -> Icons.Filled.ChatBubble
                                                    CreateToolMode.VOICE -> Icons.Filled.RecordVoiceOver
                                                    CreateToolMode.PHOTO_EDITOR -> Icons.Filled.AutoFixHigh
                                                }
                                                FilterChip(
                                                    selected = selectedCreateTool == tool,
                                                    onClick = {
                                                        dismissKeyboard()
                                                        triggerSubtleHaptic()
                                                        selectedCreateTool = tool
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = toolIcon,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    label = { Text(if (isHindi) tool.labelHi else tool.labelEn) },
                                                    shape = RoundedCornerShape(18.dp),
                                                    modifier = Modifier.testTag("create_tool_pill_${tool.wireValue}")
                                                )
                                            }
                                        }
                                    }

                                    AnimatedContent(
                                        targetState = selectedCreateTool,
                                        transitionSpec = {
                                            val forward = targetState.ordinal >= initialState.ordinal
                                            when (smoothnessMode) {
                                                AppSmoothnessMode.ULTRA_SMOOTH -> {
                                                    val slideSpec = spring<androidx.compose.ui.unit.IntOffset>(
                                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                                        stiffness = 680f
                                                    )
                                                    ((slideInHorizontally(slideSpec) { w -> if (forward) w / 22 else -w / 22 } +
                                                        fadeIn(tween(120, easing = FastOutSlowInEasing)))
                                                        .togetherWith(
                                                            slideOutHorizontally(slideSpec) { w -> if (forward) -w / 28 else w / 28 } +
                                                                fadeOut(tween(85, easing = FastOutSlowInEasing))
                                                        )).using(SizeTransform(clip = false))
                                                }

                                                AppSmoothnessMode.BALANCED -> {
                                                    fadeIn(tween(120, easing = FastOutSlowInEasing))
                                                        .togetherWith(fadeOut(tween(90, easing = FastOutSlowInEasing)))
                                                }

                                                AppSmoothnessMode.REDUCED_MOTION -> {
                                                    fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                                                }
                                            }
                                        },
                                        label = "create_tool_smooth_transition",
                                        modifier = Modifier.weight(1f)
                                    ) { activeTool ->
                                        when (activeTool) {
                                            CreateToolMode.IMAGE -> ImageStudioScreen(
                                                viewModel = mediaViewModel,
                                                currentLanguage = currentLanguage,
                                                autoConfirmGeneration = autoConfirmGeneration,
                                                onSetAutoConfirmGeneration = updateAutoConfirm,
                                                onNavigateToVideo = { openCreateTool(CreateToolMode.VIDEO, null) },
                                                onShowSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )

                                            CreateToolMode.VIDEO -> VideoStudioScreen(
                                                viewModel = mediaViewModel,
                                                currentLanguage = currentLanguage,
                                                autoConfirmGeneration = autoConfirmGeneration,
                                                onSetAutoConfirmGeneration = updateAutoConfirm,
                                                onShowSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )

                                            CreateToolMode.CHAT -> ChatStudioScreen(
                                                viewModel = sessionViewModel,
                                                currentLanguage = currentLanguage,
                                                onOpenHistoryDrawer = { scope.launch { drawerState.open() } },
                                                onSendPromptToImage = { prompt ->
                                                    openCreateTool(CreateToolMode.IMAGE, prompt)
                                                },
                                                onSendPromptToVideo = { prompt ->
                                                    openCreateTool(CreateToolMode.VIDEO, prompt)
                                                },
                                                onSendStructuredImage = { suggestion ->
                                                    mediaViewModel.applyStructuredChatImageSuggestion(
                                                        enhancedPrompt = suggestion.enhancedPrompt,
                                                        negativePrompt = suggestion.negativePrompt,
                                                        stylePreset = suggestion.stylePreset
                                                    )
                                                    openCreateTool(CreateToolMode.IMAGE, null)
                                                },
                                                onSendStructuredVideo = { suggestion ->
                                                    mediaViewModel.applyStructuredChatVideoSuggestion(
                                                        enhancedPrompt = suggestion.enhancedPrompt,
                                                        negativePrompt = suggestion.negativePrompt,
                                                        stylePreset = suggestion.stylePreset
                                                    )
                                                    openCreateTool(CreateToolMode.VIDEO, null)
                                                },
                                                onShowSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )

                                            CreateToolMode.VOICE -> VoiceStudioScreen(
                                                initialScript = voiceInitialScript,
                                                currentLanguage = currentLanguage,
                                                aiService = aiService,
                                                aiOrchestrator = aiOrchestrator,
                                                isGuestMode = isGuestMode,
                                                guestQuotaManager = guestQuotaManager,
                                                onGuestLimitReached = { triggerGuestGoogleSignIn() },
                                                onShowSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )

                                            CreateToolMode.PHOTO_EDITOR -> PhotoEditorStudioScreen(
                                                currentLanguage = currentLanguage,
                                                aiService = aiService,
                                                isGuestMode = isGuestMode,
                                                guestQuotaManager = guestQuotaManager,
                                                onGuestLimitReached = { triggerGuestGoogleSignIn() },
                                                onShowSnackbar = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )
                                        }
                                    }
                                }

                                StudioTab.LIBRARY -> VaultScreen(
                                    sessionViewModel = sessionViewModel,
                                    mediaViewModel = mediaViewModel,
                                    isGuestMode = isGuestMode,
                                    onUpgradeToGoogle = { triggerGuestGoogleSignIn() },
                                    onEditInImage = { prompt, localPath ->
                                        mediaViewModel.loadCreationForEditingInPhotoStudio(prompt, localPath)
                                        openCreateTool(CreateToolMode.IMAGE, null)
                                    },
                                    onReuseInVideo = { prompt ->
                                        openCreateTool(CreateToolMode.VIDEO, prompt)
                                    },
                                    onShowSnackbar = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )

                                StudioTab.PROFILE -> FamilyProfileScreen(
                                    displayName = userProfile?.displayName ?: accountDisplayName,
                                    accountEmail = accountEmail,
                                    isGuestMode = isGuestMode,
                                    isUpgradingGuest = isUpgradingGuest,
                                    guestQuotaStatus = guestQuotaStatus,
                                    currentLanguage = currentLanguage,
                                    selectedAppTheme = selectedAppTheme,
                                    activeThemePreset = activeThemePreset,
                                    preferredAspect = preferredAspect,
                                    autoSetupCompleted = autoSetupCompleted,
                                    autoConfirmGeneration = autoConfirmGeneration,
                                    smoothnessMode = smoothnessMode,
                                    hapticsEnabled = hapticsEnabled,
                                    notificationsEnabled = notificationsEnabled,
                                    softwareUpdateState = softwareUpdateState,
                                    installedVersionName = installedVersionName,
                                    isOwnerAdmin = isOwnerAdmin,
                                    ownerAnalytics = ownerAnalytics,
                                    ownerRevenueSummary = ownerRevenueSummary,
                                    userEntitlement = userEntitlement,
                                    onOpenProPlansStore = { showProPlansStore = true },
                                    onLanguageChange = onLanguageChange,
                                    onAppThemeChange = onAppThemeChange,
                                    onThemePresetChange = onThemePresetChange,
                                    onPreferredAspectChange = { option ->
                                        sessionViewModel.updatePreferredAspectRatio(option)
                                        mediaViewModel.updateImageAspectRatio(option)
                                        mediaViewModel.updateVideoAspectRatio(option)
                                    },
                                    onAutoConfirmChange = updateAutoConfirm,
                                    onSmoothnessModeChange = onSmoothnessModeChange,
                                    onHapticsEnabledChange = onHapticsEnabledChange,
                                    onRequestEnableNotifications = onRequestEnableNotifications,
                                    onOpenSoftwareUpdate = {
                                        showSoftwareUpdateSheet = true
                                        if (softwareUpdateState is SoftwareUpdateUiState.Idle) {
                                            onCheckForUpdates()
                                        }
                                    },
                                    onOpenAdminUpdateConsole = { showAdminUpdateConsole = true },
                                    onTriggerGuestGoogleSignIn = { triggerGuestGoogleSignIn() },
                                    onSwitchAccount = {
                                        onSwitchAccount { errMsg ->
                                            scope.launch { snackbarHostState.showSnackbar(errMsg) }
                                        }
                                    },
                                    onRequestSignOut = { showSignOutConfirmDialog = true },
                                    onShowSnackbar = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSoftwareUpdateSheet) {
        SoftwareUpdateSheet(
            updateState = softwareUpdateState,
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            currentLanguage = currentLanguage,
            autoCheckUpdates = autoCheckUpdates,
            notificationsEnabled = notificationsEnabled,
            isOwnerAdmin = isOwnerAdmin,
            justUpdatedMessage = justUpdatedMessage,
            onToggleAutoCheck = { enabled ->
                triggerSubtleHaptic()
                onAutoCheckUpdatesChange(enabled)
            },
            onRequestEnableNotifications = {
                triggerSubtleHaptic()
                onRequestEnableNotifications()
            },
            onCheckNow = {
                triggerSubtleHaptic()
                onCheckForUpdates()
            },
            onStartUpdate = {
                triggerSubtleHaptic()
                onStartSoftwareUpdate()
            },
            onInstallNow = {
                triggerSubtleHaptic()
                onRestartToInstallUpdate {
                    showSoftwareUpdateSheet = false
                }
            },
            onOpenAdminConsole = {
                triggerSubtleHaptic()
                showSoftwareUpdateSheet = false
                showAdminUpdateConsole = true
            },
            onDismiss = {
                showSoftwareUpdateSheet = false
                if (!justUpdatedMessage.isNullOrBlank()) {
                    onConsumeJustUpdatedMessage()
                }
            }
        )
    }

    if (showAdminUpdateConsole && isOwnerAdmin) {
        AdminUpdateConsoleSheet(
            currentConfig = softwareUpdateState.centralConfig,
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            adminEmail = accountEmail,
            isBusy = isAdminUpdateBusy,
            currentLanguage = currentLanguage,
            activeThemePreset = activeThemePreset,
            activeSmoothnessMode = smoothnessMode,
            activeHapticsEnabled = hapticsEnabled,
            ownerAnalytics = ownerAnalytics,
            onPublishRelease = onPublishAdminRelease,
            onRollbackRelease = onRollbackAdminRelease,
            onDismiss = { showAdminUpdateConsole = false }
        )
    }

    if (showProPlansStore) {
        com.example.ui.components.ProPlansStoreSheet(
            billingState = playBillingState,
            entitlement = userEntitlement,
            isGuestMode = isGuestMode,
            currentLanguage = currentLanguage,
            onSelectProduct = { productId ->
                onLaunchPlanPurchase(productId) { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            },
            onRestorePurchases = {
                onRestorePurchases { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            },
            onSignInFirst = {
                showProPlansStore = false
                triggerGuestGoogleSignIn()
            },
            onDismiss = { showProPlansStore = false }
        )
    }

    // Strictly In-App Software Update Popup (never shown outside the app, never repeats after install)
    val actionableUpdate = softwareUpdateState as? SoftwareUpdateUiState.UpdateAvailable
    val isStrictlyNewerRelease = actionableUpdate != null && (
        actionableUpdate.availableVersionCode > installedVersionCode ||
            (
                com.example.update.SemVerComparator.isValidSemVer(actionableUpdate.latestVersionName) &&
                    com.example.update.SemVerComparator.compare(actionableUpdate.latestVersionName, installedVersionName) > 0
                )
        )
    val shouldShowPromptDialog = actionableUpdate != null &&
        isStrictlyNewerRelease &&
        !isBusyWithImportantTask &&
        !showSoftwareUpdateSheet &&
        !showAdminUpdateConsole &&
        actionableUpdate.shouldShowUpdateBanner &&
        (actionableUpdate.isMandatoryUpdate || dismissedOptionalVersion != actionableUpdate.latestVersionName)

    if (actionableUpdate != null && shouldShowPromptDialog) {
        SoftwareUpdateNotificationDialog(
            update = actionableUpdate,
            installedVersionName = installedVersionName,
            currentLanguage = currentLanguage,
            isOwnerAdmin = isOwnerAdmin,
            onUpdateNow = {
                triggerSubtleHaptic()
                showSoftwareUpdateSheet = true
                onStartSoftwareUpdate()
            },
            onLater = {
                triggerSubtleHaptic()
                onDismissOptionalUpdate(actionableUpdate.latestVersionName)
            },
            onOpenAdminConsole = {
                triggerSubtleHaptic()
                showAdminUpdateConsole = true
            }
        )
    }

    if (showSignOutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = if (currentLanguage == AppLanguage.HINDI) "साइन आउट करें?" else "Sign out of Suyog AI Studio?",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = if (currentLanguage == AppLanguage.HINDI) {
                        "आपका खाता ($accountEmail) अभी इस डिवाइस पर ऑटो-लॉगिन के लिए सेव है। केवल तभी साइन आउट करें जब आप लॉगिन हटाना चाहते हों।"
                    } else {
                        "Your account ($accountEmail) stays saved automatically on this device. Only sign out if you want to disconnect auto-login."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirmDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text(strings.signOutCta)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_sign_out_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showVoiceAssistant) {
        VoiceAssistantScreen(
            currentLanguage = currentLanguage,
            aiService = aiService,
            aiOrchestrator = aiOrchestrator,
            onClose = { showVoiceAssistant = false },
            onNavigateCreateTool = { tool, prompt -> openCreateTool(tool, prompt) },
            onChangeTheme = { nextTheme -> onAppThemeChange(nextTheme) },
            onOpenChatHistory = {
                openCreateTool(CreateToolMode.CHAT, null)
                scope.launch { drawerState.open() }
            },
            onOpenLibrary = { navigateToTab(StudioTab.LIBRARY) },
            onOpenProfile = { navigateToTab(StudioTab.PROFILE) },
            onOpenSoftwareUpdates = {
                showSoftwareUpdateSheet = true
                if (softwareUpdateState is SoftwareUpdateUiState.Idle) {
                    onCheckForUpdates()
                }
            },
            onConfirmedSensitiveAction = { sensitiveAction ->
                when (sensitiveAction) {
                    SensitiveVoiceAction.SIGN_OUT -> onSignOut()
                    SensitiveVoiceAction.CLEAR_CHAT -> {
                        sessionViewModel.startNewSession()
                        openCreateTool(CreateToolMode.CHAT, null)
                    }
                    SensitiveVoiceAction.PUBLISH_UPDATE -> {
                        if (isOwnerAdmin) {
                            showAdminUpdateConsole = true
                        } else {
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (isHindi) "अपडेट पब्लिश करने की अनुमति केवल ऐप ओनर को है।"
                                    else "Only the verified app owner can publish updates."
                                )
                            }
                        }
                    }
                }
            }
        )
    }

    if (isGuestMode && guestQuotaStatus.isLimitReached && !isBusyWithImportantTask) {
        GuestLimitReachedDialog(
            quotaStatus = guestQuotaStatus,
            triggeredFeature = triggeredGuestLimitFeature,
            currentLanguage = currentLanguage,
            isSigningIn = isUpgradingGuest,
            errorMessage = guestUpgradeError,
            onContinueWithGoogle = { triggerGuestGoogleSignIn() }
        )
    }
}

@Composable
private fun StudioTabIcon(
    tab: StudioTab,
    selected: Boolean,
    contentDescription: String
) {
    val icon = when (tab) {
        StudioTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
        StudioTab.EXPLORE -> if (selected) Icons.Filled.Explore else Icons.Outlined.Explore
        StudioTab.CREATE -> if (selected) Icons.Filled.AddCircle else Icons.Outlined.AddCircleOutline
        StudioTab.LIBRARY -> if (selected) Icons.Filled.PhotoLibrary else Icons.Outlined.PhotoLibrary
        StudioTab.PROFILE -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
    }
    Icon(
        imageVector = icon,
        contentDescription = contentDescription
    )
}
