package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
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
import com.example.data.ai.GeminiAiService
import com.example.data.ai.ThirdPartyMediaAiService
import com.example.data.local.GuestQuotaManager
import com.example.data.local.LocalGuestStudioRepository
import com.example.data.local.WorkspacePreferencesStore
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppThemePreset
import com.example.data.model.AspectRatioOption
import com.example.data.model.CreationType
import com.example.data.model.StudioTab
import com.example.data.repository.OwnerAppAnalytics
import com.example.data.repository.StudioFirestoreRepository
import com.example.data.repository.StudioRepository
import com.example.media.StudioMediaExporter
import com.example.ui.components.AdminUpdateConsoleSheet
import com.example.ui.components.OwnerLiveAnalyticsCard
import com.example.ui.components.SoftwareUpdateNotificationDialog
import com.example.ui.components.SoftwareUpdateSheet
import com.example.ui.components.StudioHistoryDrawerContent
import com.example.ui.components.SuyogHorizontalBrandLogo
import com.example.ui.components.SuyogSymbolIcon
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KineticMagenta
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet
import com.example.ui.viewmodel.ChatStreamUiState
import com.example.ui.viewmodel.DataUiState
import com.example.ui.viewmodel.ImageGenUiState
import com.example.ui.viewmodel.MediaStudioViewModel
import com.example.ui.viewmodel.StudioSessionViewModel
import com.example.ui.viewmodel.VideoPipelineUiState
import com.example.update.PublishReleaseRequest
import com.example.update.SoftwareUpdateUiState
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
    activeThemePreset: AppThemePreset = AppThemePreset.EMERALD_AMOLED,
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
    isAdminUpdateBusy: Boolean = false,
    justUpdatedMessage: String? = null,
    onConsumeJustUpdatedMessage: () -> Unit = {},
    pendingMigrationBanner: String? = null,
    onConsumeMigrationBanner: () -> Unit = {},
    onLanguageChange: (AppLanguage) -> Unit,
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
    val thirdPartyMediaAi = remember { ThirdPartyMediaAiService() }
    val vmKeySuffix = if (isGuestMode) "guest" else currentUserId

    val sessionViewModel: StudioSessionViewModel = viewModel(
        key = "studio_session_vm_$vmKeySuffix",
        factory = StudioSessionViewModel.provideFactory(
            currentUserId = currentUserId,
            repository = repository,
            aiService = aiService,
            workspaceStore = workspacePrefs,
            isGuestMode = isGuestMode,
            guestQuotaManager = guestQuotaManager
        )
    )
    val mediaViewModel: MediaStudioViewModel = viewModel(
        key = "studio_media_vm_$vmKeySuffix",
        factory = MediaStudioViewModel.provideFactory(
            repository = repository,
            thirdPartyMediaAi = thirdPartyMediaAi,
            workspaceStore = workspacePrefs,
            isGuestMode = isGuestMode,
            guestQuotaManager = guestQuotaManager
        )
    )

    // Restore exact last open tab synchronously on frame 0 so relaunch stays on page.
    var selectedTab by remember {
        mutableStateOf(workspacePrefs.getLastTab())
    }
    val navigateToTab: (StudioTab) -> Unit = { tab ->
        dismissKeyboard()
        if (selectedTab != tab) {
            triggerSubtleHaptic()
            selectedTab = tab
            workspacePrefs.saveLastTab(tab)
        }
    }

    var showProfileSettingsSheet by remember { mutableStateOf(false) }
    var showSoftwareUpdateSheet by remember { mutableStateOf(false) }
    var showAdminUpdateConsole by remember { mutableStateOf(false) }
    var showSignOutConfirmDialog by remember { mutableStateOf(false) }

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

    BackHandler(enabled = drawerState.isOpen || selectedTab != StudioTab.CHAT) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            navigateToTab(StudioTab.CHAT)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val guestQuotaStatus by guestQuotaManager.quotaState.collectAsStateWithLifecycle()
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
                    navigateToTab(StudioTab.CHAT)
                    scope.launch { drawerState.close() }
                },
                onSelectSession = { session ->
                    sessionViewModel.selectSession(session)
                    navigateToTab(StudioTab.CHAT)
                    scope.launch { drawerState.close() }
                },
                onDeleteSession = { id -> sessionViewModel.deleteSession(id) },
                onSelectCreation = { creation ->
                    sessionViewModel.openVaultCreation(creation.id)
                    navigateToTab(StudioTab.VAULT)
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
                    showProfileSettingsSheet = true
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
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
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
                                    if (isHindi) "अनलिमिटेड · लोकल" else "UNLIMITED · LOCAL"
                                } else {
                                    strings.liveCloudBadge
                                },
                                subtitleColor = if (isGuestMode) ElectricCyan else StudioSuccess
                            )
                        },
                        actions = {
                            if (isGuestMode) {
                                Surface(
                                    color = StudioViolet.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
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
                                                color = ElectricCyan
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.CloudSync,
                                                contentDescription = null,
                                                tint = ElectricCyan,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Text(
                                            text = if (isHindi) "लॉगिन" else "Sign In",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyan
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    triggerSubtleHaptic()
                                    showProfileSettingsSheet = true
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
                },
                bottomBar = {
                    if (!useNavRail && !isKeyboardVisible) {
                        Column {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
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
                                        label = { Text(tabLabel, style = MaterialTheme.typography.labelMedium) },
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

                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                val movingForward = targetState.ordinal >= initialState.ordinal
                                when (smoothnessMode) {
                                    AppSmoothnessMode.ULTRA_SMOOTH -> {
                                        val slideSpec = spring<androidx.compose.ui.unit.IntOffset>(
                                            dampingRatio = 0.90f,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                        val fadeSpec = tween<Float>(220, easing = FastOutSlowInEasing)
                                        (slideInHorizontally(slideSpec) { w -> if (movingForward) w / 10 else -w / 10 } +
                                            fadeIn(fadeSpec))
                                            .togetherWith(
                                                slideOutHorizontally(slideSpec) { w -> if (movingForward) -w / 14 else w / 14 } +
                                                    fadeOut(tween(150, easing = FastOutSlowInEasing))
                                            )
                                    }

                                    AppSmoothnessMode.BALANCED -> {
                                        fadeIn(tween(150, easing = FastOutSlowInEasing))
                                            .togetherWith(fadeOut(tween(110, easing = FastOutSlowInEasing)))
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
                                StudioTab.CHAT -> ChatStudioScreen(
                                    viewModel = sessionViewModel,
                                    currentLanguage = currentLanguage,
                                    onOpenHistoryDrawer = { scope.launch { drawerState.open() } },
                                    onSendPromptToImage = { prompt ->
                                        mediaViewModel.updateImagePrompt(prompt)
                                        navigateToTab(StudioTab.IMAGE)
                                    },
                                    onSendPromptToVideo = { prompt ->
                                        mediaViewModel.updateVideoConcept(prompt)
                                        navigateToTab(StudioTab.VIDEO)
                                    },
                                    onShowSnackbar = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )

                                StudioTab.IMAGE -> ImageStudioScreen(
                                    viewModel = mediaViewModel,
                                    currentLanguage = currentLanguage,
                                    autoConfirmGeneration = autoConfirmGeneration,
                                    onSetAutoConfirmGeneration = updateAutoConfirm,
                                    onNavigateToVideo = { navigateToTab(StudioTab.VIDEO) },
                                    onShowSnackbar = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )

                                StudioTab.VIDEO -> VideoStudioScreen(
                                    viewModel = mediaViewModel,
                                    currentLanguage = currentLanguage,
                                    autoConfirmGeneration = autoConfirmGeneration,
                                    onSetAutoConfirmGeneration = updateAutoConfirm,
                                    onShowSnackbar = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )

                                StudioTab.VAULT -> VaultScreen(
                                    sessionViewModel = sessionViewModel,
                                    mediaViewModel = mediaViewModel,
                                    isGuestMode = isGuestMode,
                                    onUpgradeToGoogle = { triggerGuestGoogleSignIn() },
                                    onEditInImage = { prompt, localPath ->
                                        mediaViewModel.loadCreationForEditingInPhotoStudio(prompt, localPath)
                                        navigateToTab(StudioTab.IMAGE)
                                    },
                                    onReuseInVideo = { prompt ->
                                        mediaViewModel.updateVideoConcept(prompt)
                                        navigateToTab(StudioTab.VIDEO)
                                    },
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

    if (showProfileSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProfileSettingsSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = strings.settingsTitle,
                    style = MaterialTheme.typography.headlineSmall
                )

                // Creator Google Account Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(40.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile?.displayName ?: accountDisplayName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (accountEmail.isNotBlank()) {
                                Text(
                                    text = accountEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = if (isGuestMode) {
                                    if (isHindi) {
                                        "गेस्ट मोड · Google साइन-इन करते ही पूरी हिस्ट्री सिंक हो जाएगी"
                                    } else {
                                        "Guest Mode · All history auto-syncs when you sign in with Google"
                                    }
                                } else {
                                    if (isHindi) {
                                        "Google खाता · इस डिवाइस पर ऑटो-लॉगिन सेव है"
                                    } else {
                                        "Google Account · Auto-login saved on device"
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isGuestMode) ElectricCyan else StudioSuccess
                            )
                        }
                    }
                }

                if (isGuestMode) {
                    Surface(
                        color = ElectricCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isHindi) {
                                "अनलिमिटेड AI चैट, फ़ोटो और वीडियो सक्रिय हैं · कोई सीमा नहीं"
                            } else {
                                "Unlimited AI Chat, Photo & Video active · No usage limits"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                // Language Switcher (English / हिन्दी)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.languageSectionTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = currentLanguage == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang.nativeLabel) },
                                modifier = Modifier.testTag("settings_lang_${lang.wireValue}")
                            )
                        }
                    }
                }

                // Cloud-Synced Preferred Aspect Ratio
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.defaultAspectRatioTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AspectRatioOption.entries.forEach { option ->
                            FilterChip(
                                selected = preferredAspect == option,
                                onClick = {
                                    sessionViewModel.updatePreferredAspectRatio(option)
                                    mediaViewModel.updateImageAspectRatio(option)
                                    mediaViewModel.updateVideoAspectRatio(option)
                                },
                                label = { Text(option.label) }
                            )
                        }
                    }
                }

                // Auto-Setup Status & Auto-Confirm Toggle
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = StudioSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (autoSetupCompleted) {
                                    if (currentLanguage == AppLanguage.HINDI) "ऑटो-सेटअप तैयार" else "Auto-Setup Active"
                                } else {
                                    if (currentLanguage == AppLanguage.HINDI) "सिंक हो रहा है…" else "Syncing workspace…"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioSuccess
                            )
                        }
                        Text(
                            text = if (currentLanguage == AppLanguage.HINDI) {
                                "✓ Google खाता और क्लाउड सिंक अपने आप तैयार\n✓ AI चैट, फ़ोटो और वीडियो स्टूडियो रेडी\n✓ गैलरी में सीधा डाउनलोड सपोर्ट"
                            } else {
                                "✓ Automatic Google sign-in & private cloud sync\n✓ AI Chat, Photo & Video studios ready\n✓ Direct one-tap Gallery downloads enabled"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (currentLanguage == AppLanguage.HINDI) {
                                    "फ़ोटो/फ़्रेम जनरेशन ऑटो-कन्फ़र्म करें"
                                } else {
                                    "Auto-confirm AI photo/frame runs"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                            Switch(
                                checked = autoConfirmGeneration,
                                onCheckedChange = updateAutoConfirm
                            )
                        }
                    }
                }

                // Display Smoothness & Motion Controls
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.40f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Speed,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isHindi) "स्मूथनेस और एनिमेशन (120Hz)" else "Smoothness & Motion (120Hz)",
                                style = MaterialTheme.typography.titleSmall,
                                color = ElectricCyan
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppSmoothnessMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = smoothnessMode == mode,
                                    onClick = {
                                        triggerSubtleHaptic()
                                        onSmoothnessModeChange(mode)
                                    },
                                    label = {
                                        Text(if (isHindi) mode.labelHi else mode.labelEn)
                                    },
                                    modifier = Modifier.testTag("settings_smoothness_${mode.wireValue}")
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isHindi) {
                                    "टच वाइब्रेशन (हैप्टिक फीडबैक)"
                                } else {
                                    "Tactile touch haptics"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                            Switch(
                                checked = hapticsEnabled,
                                onCheckedChange = { enabled ->
                                    onHapticsEnabledChange(enabled)
                                    if (enabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                modifier = Modifier.testTag("settings_haptics_switch")
                            )
                        }
                    }
                }

                // Live Studio Theme Card (Owner can switch live & publish to all users; users see their active OTA theme)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Palette,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isOwnerAdmin) {
                                    if (isHindi) "स्टूडियो थीम (ओनर लाइव कंट्रोल)" else "Studio Theme (Owner Live Control)"
                                } else {
                                    if (isHindi) "एक्टिव स्टूडियो थीम" else "Active Studio Theme"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = ElectricCyan
                            )
                        }
                        if (isOwnerAdmin) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppThemePreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = activeThemePreset == preset,
                                        onClick = {
                                            triggerSubtleHaptic()
                                            onThemePresetChange(preset)
                                        },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(preset.swatchHex))
                                            )
                                        },
                                        label = {
                                            Text(if (isHindi) preset.labelHi else preset.labelEn)
                                        },
                                        modifier = Modifier.testTag("settings_owner_theme_${preset.wireValue.lowercase()}")
                                    )
                                }
                            }
                            Text(
                                text = if (isHindi) {
                                    "यहाँ जो थीम और स्मूथनेस चुनेंगे, अपडेट पब्लिश करने पर सभी यूज़र्स के फ़ोन में लोड होगी।"
                                } else {
                                    "Theme & smoothness chosen here are pre-packed when you publish an update to all users."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(activeThemePreset.swatchHex))
                                )
                                Text(
                                    text = if (isHindi) {
                                        "${activeThemePreset.labelHi} · v$installedVersionName अपडेट से एक्टिव"
                                    } else {
                                        "${activeThemePreset.labelEn} · Loaded from v$installedVersionName"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Mobile Update Notifications Status & Quick Enable Card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (notificationsEnabled) StudioSuccess.copy(alpha = 0.45f) else ElectricCyan.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = (if (notificationsEnabled) StudioSuccess else ElectricCyan).copy(alpha = 0.18f),
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (notificationsEnabled) StudioSuccess else ElectricCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isHindi) "मोबाइल अपडेट नोटिफ़िकेशन" else "Mobile Update Notifications",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (notificationsEnabled) {
                                    if (isHindi) "ON · नए अपडेट और फ़ीचर अलर्ट एक्टिव हैं" else "ON · Live update & feature alerts active"
                                } else {
                                    if (isHindi) "OFF · आने वाले अपडेट पाने के लिए ऑन करें" else "OFF · Turn on to receive new updates"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (notificationsEnabled) StudioSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!notificationsEnabled) {
                            Button(
                                onClick = {
                                    triggerSubtleHaptic()
                                    onRequestEnableNotifications()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.testTag("settings_enable_notifications_button")
                            ) {
                                Text(if (isHindi) "ऑन करें" else "Enable")
                            }
                        }
                    }
                }

                // Phone-Style Software Update Entry Card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (softwareUpdateState.hasActionableUpdate) ElectricCyan
                        else StudioViolet.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            triggerSubtleHaptic()
                            showProfileSettingsSheet = false
                            showSoftwareUpdateSheet = true
                            if (softwareUpdateState is SoftwareUpdateUiState.Idle) {
                                onCheckForUpdates()
                            }
                        }
                        .testTag("settings_software_update_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = (if (softwareUpdateState.hasActionableUpdate) ElectricCyan else StudioViolet)
                                .copy(alpha = 0.18f),
                            shape = CircleShape,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = null,
                                    tint = if (softwareUpdateState.hasActionableUpdate) ElectricCyan else StudioViolet,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isHindi) "सॉफ़्टवेयर अपडेट" else "Software Update",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = when {
                                    softwareUpdateState is SoftwareUpdateUiState.Installing ->
                                        if (isHindi) "ऐप में अपडेट इंस्टॉल हो रहा है…" else "Installing update inside app…"
                                    softwareUpdateState is SoftwareUpdateUiState.Downloading ->
                                        if (isHindi) "अपडेट डाउनलोड हो रहा है…" else "Downloading update inside app…"
                                    softwareUpdateState is SoftwareUpdateUiState.ReadyToInstall ->
                                        if (isHindi) "डाउनलोड पूरा · अभी इंस्टॉल करें" else "Downloaded · Tap to install now"
                                    softwareUpdateState is SoftwareUpdateUiState.UpdateAvailable ->
                                        if (isHindi) "नया इन-ऐप अपडेट उपलब्ध है!" else "New in-app update available!"
                                    softwareUpdateState is SoftwareUpdateUiState.Checking ->
                                        if (isHindi) "अपडेट चेक हो रहे हैं…" else "Checking for updates…"
                                    else ->
                                        if (isHindi) "वर्ज़न v$installedVersionName · इन-ऐप अपडेट चेक करें"
                                        else "Version v$installedVersionName · Download and install"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (softwareUpdateState.hasActionableUpdate) ElectricCyan
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open software update",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Strictly Owner-Only Live Users & App Installs Counter (Hidden from all other users & guests)
                if (isOwnerAdmin && ownerAnalytics != null) {
                    OwnerLiveAnalyticsCard(
                        analytics = ownerAnalytics,
                        currentLanguage = currentLanguage
                    )
                }

                // Owner-Only Quick Publish Update Entry (Strictly hidden from all other users & guests)
                if (isOwnerAdmin) {
                    Surface(
                        color = ElectricCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                triggerSubtleHaptic()
                                showProfileSettingsSheet = false
                                showAdminUpdateConsole = true
                            }
                            .testTag("settings_owner_publish_update_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = ElectricCyan.copy(alpha = 0.22f),
                                shape = CircleShape,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "अपडेट पब्लिश करें (सिर्फ़ ओनर)" else "Publish Update to All Users (Owner)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ElectricCyan
                                )
                                Text(
                                    text = if (isHindi) {
                                        "अपने फ़ोन से सभी यूज़र्स के लिए नया अपडेट लाइव भेजें"
                                    } else {
                                        "Push a new live update from your phone to every user"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Open owner publish update console",
                                tint = ElectricCyan
                            )
                        }
                    }
                }

                // One-Tap Share App APK (Quick Share / WhatsApp / Bluetooth)
                var isSharingApk by remember { mutableStateOf(false) }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !isSharingApk) {
                            triggerSubtleHaptic()
                            isSharingApk = true
                            scope.launch {
                                val res = StudioMediaExporter.shareInstalledAppApk(
                                    context = context,
                                    versionName = BuildConfig.VERSION_NAME,
                                    chooserTitle = if (isHindi) "SUYOG AI STUDIO APK शेयर करें" else "Share SUYOG AI STUDIO APK"
                                )
                                isSharingApk = false
                                res.onFailure { err ->
                                    snackbarHostState.showSnackbar(
                                        err.localizedMessage ?: if (isHindi) "APK शेयर नहीं हो सका।" else "Could not prepare APK for sharing."
                                    )
                                }
                            }
                        }
                        .testTag("settings_share_app_apk_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = StudioSuccess.copy(alpha = 0.16f),
                            shape = CircleShape,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isSharingApk) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = StudioSuccess
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = null,
                                        tint = StudioSuccess,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isHindi) "ऐप APK शेयर करें (Quick Share / WhatsApp)" else "Share App APK (Quick Share / WhatsApp)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isHindi) {
                                    "Android 7.0 – 16 सभी मोबाइल के लिए इंस्टॉल APK भेजें"
                                } else {
                                    "Send installable v${BuildConfig.VERSION_NAME} APK · Works on Android 7.0 – 16"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Share installed APK",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (isGuestMode) {
                    Button(
                        onClick = {
                            showProfileSettingsSheet = false
                            triggerGuestGoogleSignIn()
                        },
                        enabled = !isUpgradingGuest,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_guest_google_signin_button")
                    ) {
                        Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) {
                                "Google से लॉगिन करें और हिस्ट्री सिंक करें"
                            } else {
                                "Sign in with Google & Sync History"
                            }
                        )
                    }
                } else {
                    // Account Switching & Sign Out
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showProfileSettingsSheet = false
                                onSwitchAccount { errMsg ->
                                    scope.launch { snackbarHostState.showSnackbar(errMsg) }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_switch_account_button")
                        ) {
                            Icon(Icons.Filled.SwitchAccount, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.switchAccountCta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Button(
                            onClick = {
                                showProfileSettingsSheet = false
                                showSignOutConfirmDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.signOutCta)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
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

    // Automatic Optional or Mandatory Update Dialog (deferred safely while active generation/chat is running)
    val actionableUpdate = softwareUpdateState as? SoftwareUpdateUiState.UpdateAvailable
    val shouldShowPromptDialog = actionableUpdate != null &&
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
}

@Composable
private fun StudioTabIcon(
    tab: StudioTab,
    selected: Boolean,
    contentDescription: String
) {
    when (tab) {
        StudioTab.CHAT -> {
            Icon(
                painter = painterResource(id = R.drawable.ic_chatbot_tab),
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp)
            )
        }
        StudioTab.VAULT -> {
            SuyogSymbolIcon(
                size = 24.dp,
                alpha = if (selected) 1f else 0.78f,
                contentDescription = contentDescription
            )
        }
        StudioTab.IMAGE -> {
            Icon(
                imageVector = if (selected) Icons.Filled.Image else Icons.Outlined.Image,
                contentDescription = contentDescription
            )
        }
        StudioTab.VIDEO -> {
            Icon(
                imageVector = if (selected) Icons.Filled.Movie else Icons.Outlined.Movie,
                contentDescription = contentDescription
            )
        }
    }
}
