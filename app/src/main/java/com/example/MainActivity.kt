package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.auth.switchGoogleAccount
import com.example.core.configureAppCheck
import com.example.data.local.GuestQuotaManager
import com.example.data.local.LocalGuestStudioRepository
import com.example.data.local.WorkspacePreferencesStore
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppThemePreset
import com.example.data.repository.AppAnalyticsRepository
import com.example.data.repository.GuestToGoogleSyncMigrator
import com.example.data.repository.OwnerAppAnalytics
import com.example.data.repository.StudioFirestoreRepository
import com.example.ui.components.SuyogIntroSplashOverlay
import com.example.ui.components.SuyogLoadingBrandLogo
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.i18n.StudioStrings
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.StudioShell
import com.example.ui.theme.AuthCanvasBg
import com.example.ui.theme.AuthTextMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SuyogStudioTheme
import com.example.update.AppSoftwareUpdateManager
import com.example.update.SemVerComparator
import com.example.update.SoftwareUpdateUiState
import com.example.update.StudioNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val _openSoftwareUpdateFromNotification = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)
        StudioNotificationHelper.ensureUpdateChannel(this)
        handleNotificationIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        @Suppress("DEPRECATION")
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        )

        setContent {
            SuyogStudioRoot(
                activity = this@MainActivity,
                openSoftwareUpdateTriggerFlow = _openSoftwareUpdateFromNotification.asStateFlow(),
                onConsumeOpenSoftwareUpdateTrigger = { _openSoftwareUpdateFromNotification.value = false }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(StudioNotificationHelper.EXTRA_OPEN_SOFTWARE_UPDATE, false) == true) {
            _openSoftwareUpdateFromNotification.value = true
            intent.removeExtra(StudioNotificationHelper.EXTRA_OPEN_SOFTWARE_UPDATE)
        }
    }
}

private enum class RootScreenStage {
    GOOGLE_WORKSPACE,
    RESTORING_SESSION,
    GUEST_WORKSPACE,
    AUTH_SCREEN
}

private fun applyPreferredRefreshRate(activity: ComponentActivity, mode: AppSmoothnessMode) {
    try {
        val window = activity.window ?: return
        val params = window.attributes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val display = activity.display
            if (mode == AppSmoothnessMode.ULTRA_SMOOTH && display != null) {
                val active = display.mode
                val best = display.supportedModes
                    .filter { it.physicalWidth == active.physicalWidth && it.physicalHeight == active.physicalHeight }
                    .maxByOrNull { it.refreshRate }
                if (best != null && params.preferredDisplayModeId != best.modeId) {
                    params.preferredDisplayModeId = best.modeId
                    window.attributes = params
                }
            } else if (params.preferredDisplayModeId != 0) {
                params.preferredDisplayModeId = 0
                window.attributes = params
            }
        }
    } catch (_: Exception) {
        // Non-fatal on emulators or locked displays
    }
}

@Composable
private fun SuyogStudioRoot(
    activity: ComponentActivity,
    openSoftwareUpdateTriggerFlow: StateFlow<Boolean>,
    onConsumeOpenSoftwareUpdateTrigger: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val workspacePrefs = remember(context) { WorkspacePreferencesStore(context) }
    val guestQuotaManager = remember(context) { GuestQuotaManager(context) }
    val localGuestRepo = remember(context) { LocalGuestStudioRepository(context) }
    val firestoreRepo = remember(context) { StudioFirestoreRepository(context) }
    val analyticsRepo = remember(context) { AppAnalyticsRepository(context) }
    val deviceInstallId = remember(workspacePrefs) { workspacePrefs.getOrCreateDeviceInstallId() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val guestQuotaStatus by guestQuotaManager.quotaState.collectAsStateWithLifecycle()
    val openSoftwareUpdateTrigger by openSoftwareUpdateTriggerFlow.collectAsStateWithLifecycle()

    val softwareUpdateManager = remember(context) {
        AppSoftwareUpdateManager(
            context = context,
            workspaceStore = workspacePrefs,
            scope = scope
        )
    }
    DisposableEffect(softwareUpdateManager) {
        onDispose { softwareUpdateManager.dispose() }
    }
    val softwareUpdateState by softwareUpdateManager.state.collectAsStateWithLifecycle()
    val dismissedOptionalVersion by softwareUpdateManager.dismissedOptionalVersion.collectAsStateWithLifecycle()
    val isAdminUpdateBusy by softwareUpdateManager.adminActionBusy.collectAsStateWithLifecycle()
    val justUpdatedNotice by softwareUpdateManager.justUpdatedNotice.collectAsStateWithLifecycle()
    val appliedRelease by softwareUpdateManager.appliedRelease.collectAsStateWithLifecycle()
    val updateFlowLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { /* Live install state updates arrive through InstallStateUpdatedListener */ }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isSigningOut by remember { mutableStateOf(false) }
    var appLanguage by remember { mutableStateOf(workspacePrefs.getAppLanguage()) }
    var smoothnessMode by remember { mutableStateOf(workspacePrefs.getSmoothnessMode()) }
    var hapticsEnabled by remember { mutableStateOf(workspacePrefs.isHapticsEnabled()) }
    var autoCheckUpdates by remember { mutableStateOf(workspacePrefs.isAutoCheckUpdatesEnabled()) }
    var pendingMigrationBanner by remember { mutableStateOf<String?>(null) }
    var showIntroSplash by rememberSaveable { mutableStateOf(true) }
    var notificationsPermissionGranted by remember {
        mutableStateOf(StudioNotificationHelper.areNotificationsEnabled(context))
    }
    var promptedNotificationsOnce by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsPermissionGranted = granted || StudioNotificationHelper.areNotificationsEnabled(context)
    }

    val requestEnableNotifications: () -> Unit = {
        val alreadyOn = StudioNotificationHelper.areNotificationsEnabled(context)
        notificationsPermissionGranted = alreadyOn
        if (!alreadyOn) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val shouldShowRationale = activity.shouldShowRequestPermissionRationale(
                    Manifest.permission.POST_NOTIFICATIONS
                )
                if (!promptedNotificationsOnce || shouldShowRationale) {
                    promptedNotificationsOnce = true
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    StudioNotificationHelper.openAppNotificationSettings(context)
                }
            } else {
                StudioNotificationHelper.openAppNotificationSettings(context)
            }
        }
    }

    // Apply owner-published OTA smoothness & haptics automatically whenever a software update is installed
    LaunchedEffect(appliedRelease.versionCode, appliedRelease.smoothnessMode, appliedRelease.enableHaptics) {
        if (appliedRelease.versionCode > 0) {
            smoothnessMode = appliedRelease.smoothnessMode
            hapticsEnabled = appliedRelease.enableHaptics
        }
    }

    // Prompt Android 13+ notification permission once right after splash so users receive updates & live count
    LaunchedEffect(showIntroSplash) {
        if (showIntroSplash) return@LaunchedEffect
        val enabledNow = StudioNotificationHelper.areNotificationsEnabled(context)
        notificationsPermissionGranted = enabledNow
        if (!enabledNow && !promptedNotificationsOnce && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            promptedNotificationsOnce = true
            kotlinx.coroutines.delay(400L)
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val isVerifiedOwner = remember(currentUser, isSigningOut) {
        val activeUser = if (isSigningOut) null else currentUser
        activeUser != null && SemVerComparator.isVerifiedOwnerAdmin(activeUser.email, activeUser.isEmailVerified)
    }
    var ownerAnalytics by remember { mutableStateOf<OwnerAppAnalytics?>(null) }

    LaunchedEffect(smoothnessMode) {
        applyPreferredRefreshRate(activity, smoothnessMode)
    }

    // Notification-triggered live user presence heartbeat (counts any user as soon as Notifications are ON — no login required)
    LaunchedEffect(showIntroSplash, currentUser?.uid, notificationsPermissionGranted, appliedRelease.versionCode) {
        if (showIntroSplash || !notificationsPermissionGranted) return@LaunchedEffect
        val signedInNow = currentUser != null && !isSigningOut
        while (true) {
            analyticsRepo.recordHeartbeat(
                deviceId = deviceInstallId,
                online = true,
                signedIn = signedInNow,
                appVersion = softwareUpdateManager.effectiveVersionName(),
                notificationsEnabled = true,
                alreadyRegistered = workspacePrefs.hasRegisteredDeviceInstall(),
                onRegistered = { workspacePrefs.markDeviceInstallRegistered() }
            )
            kotlinx.coroutines.delay(120_000L) // Refresh live presence every 2 minutes while open
        }
    }

    DisposableEffect(lifecycleOwner, currentUser?.uid, isSigningOut) {
        val observer = LifecycleEventObserver { _, event ->
            val signedInNow = currentUser != null && !isSigningOut
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val notifNow = StudioNotificationHelper.areNotificationsEnabled(context)
                    notificationsPermissionGranted = notifNow
                    if (notifNow) {
                        scope.launch {
                            analyticsRepo.recordHeartbeat(
                                deviceId = deviceInstallId,
                                online = true,
                                signedIn = signedInNow,
                                appVersion = softwareUpdateManager.effectiveVersionName(),
                                notificationsEnabled = true,
                                alreadyRegistered = workspacePrefs.hasRegisteredDeviceInstall(),
                                onRegistered = { workspacePrefs.markDeviceInstallRegistered() }
                            )
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (StudioNotificationHelper.areNotificationsEnabled(context)) {
                        scope.launch {
                            analyticsRepo.recordHeartbeat(
                                deviceId = deviceInstallId,
                                online = false,
                                signedIn = signedInNow,
                                appVersion = softwareUpdateManager.effectiveVersionName(),
                                notificationsEnabled = true,
                                alreadyRegistered = workspacePrefs.hasRegisteredDeviceInstall(),
                                onRegistered = { workspacePrefs.markDeviceInstallRegistered() }
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Fire a native Android notification when a newer owner-published update arrives
    LaunchedEffect(softwareUpdateState, notificationsPermissionGranted, appLanguage) {
        val available = softwareUpdateState as? SoftwareUpdateUiState.UpdateAvailable ?: return@LaunchedEffect
        if (!notificationsPermissionGranted) return@LaunchedEffect
        if (!available.notificationsEnabled && !available.isMandatoryUpdate) return@LaunchedEffect
        val lastNotifiedCode = workspacePrefs.getLastNotifiedUpdateVersionCode()
        if (available.availableVersionCode > lastNotifiedCode) {
            val posted = StudioNotificationHelper.showSoftwareUpdateNotification(
                context = context,
                versionName = available.latestVersionName,
                releaseNotes = available.releaseNotes,
                isHindi = appLanguage == AppLanguage.HINDI
            )
            if (posted) {
                workspacePrefs.saveLastNotifiedUpdateVersionCode(available.availableVersionCode)
            }
        }
    }

    // Strictly Owner-Only real-time stream of Total Installs, Notifications-ON & Active Live Users
    LaunchedEffect(isVerifiedOwner) {
        if (!isVerifiedOwner) {
            ownerAnalytics = null
            return@LaunchedEffect
        }
        analyticsRepo.observeOwnerAnalytics(
            latestVersionProvider = { softwareUpdateManager.latestPublishedVersionLabel() }
        ).collect { snapshot ->
            ownerAnalytics = snapshot
        }
    }

    // Defer background update check until the 4s entrance animation finishes so startup stays 60/120fps
    LaunchedEffect(autoCheckUpdates, showIntroSplash) {
        if (!autoCheckUpdates || showIntroSplash) return@LaunchedEffect
        kotlinx.coroutines.delay(500L)
        softwareUpdateManager.checkForUpdates(isManualCheck = false)
    }

    val hasSavedGoogleAccount = remember {
        !workspacePrefs.getSavedAccountEmail().isNullOrBlank()
    }
    // Returning Google users auto-restore their saved Google account;
    // fresh users automatically enter Guest Mode with zero manual setup friction.
    val shouldAttemptSilentRestore = remember {
        Firebase.auth.currentUser == null &&
            !workspacePrefs.wasExplicitlySignedOut() &&
            hasSavedGoogleAccount
    }
    var isGuestMode by remember {
        mutableStateOf(
            Firebase.auth.currentUser == null &&
                !workspacePrefs.wasExplicitlySignedOut() &&
                !hasSavedGoogleAccount
        )
    }
    var isRestoringSession by remember { mutableStateOf(shouldAttemptSilentRestore) }
    var autoRestoreDismissed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val user = auth.currentUser
            currentUser = user
            if (user != null) {
                isGuestMode = false
                isRestoringSession = false
                workspacePrefs.saveSignedInAccount(
                    email = user.email,
                    displayName = user.displayName
                )
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    // Keep persisted account saved, refresh cached Firebase token, AND automatically sync
    // any locally saved Guest Mode history (chats, photos, MP4 reels, prompts) into Firestore.
    LaunchedEffect(currentUser?.uid) {
        val user = currentUser ?: return@LaunchedEffect
        isGuestMode = false
        workspacePrefs.saveSignedInAccount(email = user.email, displayName = user.displayName)
        runCatching { user.getIdToken(false) }

        val migrationResult = GuestToGoogleSyncMigrator(
            localGuestRepository = localGuestRepo,
            firestoreRepository = firestoreRepo,
            workspaceStore = workspacePrefs
        ).migrateIfNeeded()
        if (migrationResult != null) {
            pendingMigrationBanner = if (appLanguage == AppLanguage.HINDI) {
                "गेस्ट हिस्ट्री सिंक हो गई: ${migrationResult.migratedSessions} चैट व ${migrationResult.migratedCreations} क्रिएशन Google खाते में जुड़ गए!"
            } else {
                "Guest history synced to Google: ${migrationResult.migratedSessions} chat(s) & ${migrationResult.migratedCreations} creation(s)!"
            }
        }
    }

    // Automatic zero-flash session restore for returning Google users
    // whose Firebase cache isn't warm yet and who have NOT explicitly signed out.
    LaunchedEffect(shouldAttemptSilentRestore) {
        if (!shouldAttemptSilentRestore) return@LaunchedEffect
        // Brief delay past first frame commit so SurfaceSyncGroup never times out.
        kotlinx.coroutines.delay(150L)
        if (autoRestoreDismissed) return@LaunchedEffect
        if (Firebase.auth.currentUser != null) {
            currentUser = Firebase.auth.currentUser
            isGuestMode = false
            isRestoringSession = false
            return@LaunchedEffect
        }
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            allowDeviceAccountFallback = true,
            onAuthSuccess = {
                if (autoRestoreDismissed) return@attemptAutoSignIn
                val user = Firebase.auth.currentUser
                if (user != null) {
                    workspacePrefs.saveSignedInAccount(email = user.email, displayName = user.displayName)
                }
                currentUser = user
                isGuestMode = false
                isRestoringSession = false
            },
            onUnauthenticated = {
                isRestoringSession = false
            },
            scope = scope
        )
    }

    val localizedStrings = remember(appLanguage) { StudioStrings.forLanguage(appLanguage) }

    SuyogStudioTheme(themePreset = appliedRelease.themePreset) {
        CompositionLocalProvider(LocalStudioStrings provides localizedStrings) {
            val signedInUser = if (isSigningOut) null else currentUser
            val currentStage = when {
                signedInUser != null -> RootScreenStage.GOOGLE_WORKSPACE
                isRestoringSession -> RootScreenStage.RESTORING_SESSION
                isGuestMode -> RootScreenStage.GUEST_WORKSPACE
                else -> RootScreenStage.AUTH_SCREEN
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = currentStage,
                    transitionSpec = {
                        val duration = when (smoothnessMode) {
                            AppSmoothnessMode.ULTRA_SMOOTH -> 260
                            AppSmoothnessMode.BALANCED -> 180
                            AppSmoothnessMode.REDUCED_MOTION -> 0
                        }
                        if (duration == 0) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (fadeIn(tween(duration, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.985f, animationSpec = tween(duration, easing = FastOutSlowInEasing)))
                                .togetherWith(fadeOut(tween((duration * 0.75f).toInt(), easing = FastOutSlowInEasing)))
                        }
                    },
                    label = "root_stage_transition"
                ) { stage ->
                    when (stage) {
                        RootScreenStage.GOOGLE_WORKSPACE -> {
                            val user = signedInUser ?: return@AnimatedContent
                            // Key by UID so switching Google accounts cleanly resets ViewModels and Firestore streams.
                            key(user.uid) {
                                StudioShell(
                                    currentUserId = user.uid,
                                    isGuestMode = false,
                                    guestQuotaManager = guestQuotaManager,
                                    localGuestRepository = localGuestRepo,
                                    firestoreRepository = firestoreRepo,
                                    accountDisplayName = user.displayName?.takeIf { it.isNotBlank() }
                                        ?: user.email?.substringBefore('@')
                                        ?: workspacePrefs.getSavedAccountName()
                                        ?: "Creator",
                                    accountEmail = user.email?.takeIf { it.isNotBlank() }
                                        ?: workspacePrefs.getSavedAccountEmail().orEmpty(),
                                    currentLanguage = appLanguage,
                                    activeThemePreset = appliedRelease.themePreset,
                                    smoothnessMode = smoothnessMode,
                                    hapticsEnabled = hapticsEnabled,
                                    autoCheckUpdates = autoCheckUpdates,
                                    notificationsEnabled = notificationsPermissionGranted,
                                    openSoftwareUpdateTrigger = openSoftwareUpdateTrigger,
                                    onConsumeOpenSoftwareUpdateTrigger = onConsumeOpenSoftwareUpdateTrigger,
                                    softwareUpdateState = softwareUpdateState,
                                    installedVersionName = softwareUpdateManager.effectiveVersionName(),
                                    installedVersionCode = softwareUpdateManager.effectiveVersionCode(),
                                    dismissedOptionalVersion = dismissedOptionalVersion,
                                    isOwnerAdmin = isVerifiedOwner,
                                    ownerAnalytics = if (isVerifiedOwner) ownerAnalytics else null,
                                    isAdminUpdateBusy = isAdminUpdateBusy,
                                    justUpdatedMessage = justUpdatedNotice,
                                    onConsumeJustUpdatedMessage = { softwareUpdateManager.dismissJustUpdatedNotice() },
                                    pendingMigrationBanner = pendingMigrationBanner,
                                    onConsumeMigrationBanner = { pendingMigrationBanner = null },
                                    onLanguageChange = { next ->
                                        appLanguage = next
                                        workspacePrefs.saveAppLanguage(next)
                                    },
                                    onThemePresetChange = { next: AppThemePreset ->
                                        softwareUpdateManager.updateLocalThemePreset(next)
                                    },
                                    onRequestEnableNotifications = requestEnableNotifications,
                            onSmoothnessModeChange = { next ->
                                smoothnessMode = next
                                workspacePrefs.saveSmoothnessMode(next)
                            },
                            onHapticsEnabledChange = { next ->
                                hapticsEnabled = next
                                workspacePrefs.setHapticsEnabled(next)
                            },
                            onAutoCheckUpdatesChange = { next ->
                                autoCheckUpdates = next
                                workspacePrefs.setAutoCheckUpdatesEnabled(next)
                            },
                            onCheckForUpdates = {
                                softwareUpdateManager.checkForUpdates(isManualCheck = true)
                            },
                            onStartSoftwareUpdate = {
                                softwareUpdateManager.startInAppUpdate(updateFlowLauncher)
                            },
                            onRestartToInstallUpdate = { onDone ->
                                softwareUpdateManager.installReadyUpdate {
                                    onDone()
                                    showIntroSplash = true
                                }
                            },
                            onDismissOptionalUpdate = { version ->
                                softwareUpdateManager.dismissOptionalUpdateNotification(version)
                            },
                            onPublishAdminRelease = { req, onFeedback ->
                                softwareUpdateManager.publishAdminRelease(req) { res ->
                                    res.onSuccess { published ->
                                        onFeedback(
                                            "Verified & published v${published.latestVersion} (Build ${published.latestVersionCode}) to all users.",
                                            true
                                        )
                                    }.onFailure { err ->
                                        onFeedback(
                                            err.localizedMessage ?: "Publish failed. Verify admin sign-in and connection.",
                                            false
                                        )
                                    }
                                }
                            },
                            onRollbackAdminRelease = { onFeedback ->
                                softwareUpdateManager.rollbackAdminRelease { res ->
                                    res.onSuccess { restored ->
                                        onFeedback(
                                            "Rolled back live release to v${restored.latestVersion} (Build ${restored.latestVersionCode}).",
                                            true
                                        )
                                    }.onFailure { err ->
                                        onFeedback(
                                            err.localizedMessage ?: "Rollback failed.",
                                            false
                                        )
                                    }
                                }
                            },
                            onSwitchAccount = { onError ->
                                switchGoogleAccount(
                                    context = context,
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onAccountSwitched = {
                                        val nextUser = Firebase.auth.currentUser
                                        if (nextUser != null) {
                                            workspacePrefs.saveSignedInAccount(
                                                email = nextUser.email,
                                                displayName = nextUser.displayName
                                            )
                                        }
                                        currentUser = nextUser
                                    },
                                    onSwitchError = onError
                                )
                            },
                            onSignOut = {
                                // Detach StudioShell & Firestore snapshot listeners BEFORE revoking FirebaseAuth.
                                isSigningOut = true
                                isGuestMode = false
                                workspacePrefs.markExplicitlySignedOut()
                                signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    preSignOutDelayMs = 100L,
                                    onSignOutComplete = {
                                        currentUser = null
                                        isSigningOut = false
                                    }
                                )
                            }
                        )
                    }
                }

                RootScreenStage.RESTORING_SESSION -> {
                    AutoSessionRestoreSplash(
                        savedEmail = workspacePrefs.getSavedAccountEmail(),
                        currentLanguage = appLanguage,
                        onManualSignIn = {
                            autoRestoreDismissed = true
                            isRestoringSession = false
                        }
                    )
                }

                RootScreenStage.GUEST_WORKSPACE -> {
                    key("guest_studio_workspace") {
                        StudioShell(
                            currentUserId = LocalGuestStudioRepository.GUEST_USER_ID,
                            isGuestMode = true,
                            guestQuotaManager = guestQuotaManager,
                            localGuestRepository = localGuestRepo,
                            firestoreRepository = firestoreRepo,
                            accountDisplayName = if (appLanguage == AppLanguage.HINDI) "गेस्ट क्रिएटर" else "Guest Creator",
                            accountEmail = "",
                            currentLanguage = appLanguage,
                            activeThemePreset = appliedRelease.themePreset,
                            smoothnessMode = smoothnessMode,
                            hapticsEnabled = hapticsEnabled,
                            autoCheckUpdates = autoCheckUpdates,
                            notificationsEnabled = notificationsPermissionGranted,
                            openSoftwareUpdateTrigger = openSoftwareUpdateTrigger,
                            onConsumeOpenSoftwareUpdateTrigger = onConsumeOpenSoftwareUpdateTrigger,
                            softwareUpdateState = softwareUpdateState,
                            installedVersionName = softwareUpdateManager.effectiveVersionName(),
                            installedVersionCode = softwareUpdateManager.effectiveVersionCode(),
                            dismissedOptionalVersion = dismissedOptionalVersion,
                            isOwnerAdmin = false,
                            isAdminUpdateBusy = false,
                            justUpdatedMessage = justUpdatedNotice,
                            onConsumeJustUpdatedMessage = { softwareUpdateManager.dismissJustUpdatedNotice() },
                            onLanguageChange = { next ->
                                appLanguage = next
                                workspacePrefs.saveAppLanguage(next)
                            },
                            onRequestEnableNotifications = requestEnableNotifications,
                            onSmoothnessModeChange = { next ->
                                smoothnessMode = next
                                workspacePrefs.saveSmoothnessMode(next)
                            },
                            onHapticsEnabledChange = { next ->
                                hapticsEnabled = next
                                workspacePrefs.setHapticsEnabled(next)
                            },
                            onAutoCheckUpdatesChange = { next ->
                                autoCheckUpdates = next
                                workspacePrefs.setAutoCheckUpdatesEnabled(next)
                            },
                            onCheckForUpdates = {
                                softwareUpdateManager.checkForUpdates(isManualCheck = true)
                            },
                            onStartSoftwareUpdate = {
                                softwareUpdateManager.startInAppUpdate(updateFlowLauncher)
                            },
                            onRestartToInstallUpdate = { onDone ->
                                softwareUpdateManager.installReadyUpdate {
                                    onDone()
                                    showIntroSplash = true
                                }
                            },
                            onDismissOptionalUpdate = { version ->
                                softwareUpdateManager.dismissOptionalUpdateNotification(version)
                            },
                            onUpgradeGuestToGoogle = { onDone, onError, onCancelled ->
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onAuthSuccess = {
                                        val user = Firebase.auth.currentUser
                                        if (user != null) {
                                            workspacePrefs.saveSignedInAccount(
                                                email = user.email,
                                                displayName = user.displayName
                                            )
                                        }
                                        isSigningOut = false
                                        isGuestMode = false
                                        currentUser = user
                                        onDone()
                                    },
                                    onAuthError = onError,
                                    onAuthCancelled = onCancelled
                                )
                            },
                            onSwitchAccount = {},
                            onSignOut = {
                                isGuestMode = false
                            }
                        )
                    }
                }

                RootScreenStage.AUTH_SCREEN -> {
                    AuthScreen(
                        currentLanguage = appLanguage,
                        savedAccountEmail = workspacePrefs.getSavedAccountEmail(),
                        guestQuotaStatus = guestQuotaStatus,
                        onLanguageChange = { next ->
                            appLanguage = next
                            workspacePrefs.saveAppLanguage(next)
                        },
                        onContinueAsGuest = { desiredTab ->
                            if (desiredTab != null) {
                                workspacePrefs.saveLastTab(desiredTab)
                            }
                            isGuestMode = true
                        },
                        onGoogleAuthSuccess = { desiredTab ->
                            if (desiredTab != null) {
                                workspacePrefs.saveLastTab(desiredTab)
                            }
                            val user = Firebase.auth.currentUser
                            if (user != null) {
                                workspacePrefs.saveSignedInAccount(
                                    email = user.email,
                                    displayName = user.displayName
                                )
                            }
                            isSigningOut = false
                            isGuestMode = false
                            isRestoringSession = false
                            currentUser = user
                        }
                    )
                }
            }
            }

                if (showIntroSplash) {
                    SuyogIntroSplashOverlay(
                        onFinished = { showIntroSplash = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoSessionRestoreSplash(
    savedEmail: String?,
    currentLanguage: AppLanguage,
    onManualSignIn: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuthCanvasBg)
            .systemBarsPadding()
            .padding(24.dp)
            .testTag("auto_restore_session_splash"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SuyogLoadingBrandLogo(
                label = if (currentLanguage == AppLanguage.HINDI) {
                    "आपका सेव किया गया खाता अपने आप खुल रहा है…"
                } else {
                    "Restoring your saved Google session…"
                }
            )
            if (!savedEmail.isNullOrBlank()) {
                Surface(
                    color = ElectricCyan.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = savedEmail,
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(
                onClick = onManualSignIn,
                modifier = Modifier.testTag("skip_auto_restore_button")
            ) {
                Text(
                    text = if (currentLanguage == AppLanguage.HINDI) {
                        "दूसरा खाता चुनें"
                    } else {
                        "Choose another account"
                    },
                    color = AuthTextMuted
                )
            }
        }
    }
}
