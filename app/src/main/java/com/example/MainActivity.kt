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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.AuthStartupRouter
import com.example.auth.RootScreenStage
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.auth.switchGoogleAccount
import com.example.core.DisplayRefreshRateManager
import com.example.core.StudioCrashGuard
import com.example.core.configureAppCheck
import com.example.core.safeFirebaseAuthOrNull
import com.example.data.local.GuestQuotaManager
import com.example.data.local.LocalGuestStudioRepository
import com.example.data.local.WorkspacePreferencesStore
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppTheme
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
import com.example.ui.theme.paletteForThemePreset
import com.example.ui.theme.resolveStudioPalette
import com.example.update.AppSoftwareUpdateManager
import com.example.update.SemVerComparator
import com.example.update.SoftwareUpdateUiState
import com.example.update.StudioNotificationHelper
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val _openSoftwareUpdateFromNotification = MutableStateFlow(false)
    @Volatile
    private var activeSmoothnessMode: AppSmoothnessMode = AppSmoothnessMode.ULTRA_SMOOTH

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Install crash diagnostics guard & configure Firebase App Check before UI/ViewModels.
        StudioCrashGuard.install(applicationContext)
        configureAppCheck(this, intent)
        StudioNotificationHelper.ensureUpdateChannel(this)
        handleNotificationIntent(intent)

        // Ensure GPU hardware-accelerated rendering pipeline across all OEM ROMs.
        window.setFlags(
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        )

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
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

    fun syncSmoothnessMode(mode: AppSmoothnessMode) {
        activeSmoothnessMode = mode
        DisplayRefreshRateManager.applyPreferredRefreshRate(this, mode)
    }

    override fun onResume() {
        super.onResume()
        // Re-apply peak supported refresh rate (40–244Hz) because some OEMs reset to 60Hz after resume.
        DisplayRefreshRateManager.applyPreferredRefreshRate(this, activeSmoothnessMode)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            DisplayRefreshRateManager.applyPreferredRefreshRate(this, activeSmoothnessMode)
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

private fun applyPreferredRefreshRate(activity: ComponentActivity, mode: AppSmoothnessMode) {
    if (activity is MainActivity) {
        activity.syncSmoothnessMode(mode)
    } else {
        DisplayRefreshRateManager.applyPreferredRefreshRate(activity, mode)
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
    val monetizationRepo = remember(context) { com.example.data.repository.MonetizationRepository(context) }
    val playBillingManager = remember(context, monetizationRepo) {
        com.example.billing.PlayBillingManager(
            context = context,
            scope = scope,
            onVerifiedPurchase = { verified ->
                monetizationRepo.recordVerifiedPurchase(verified)
            }
        )
    }
    DisposableEffect(playBillingManager) {
        onDispose { playBillingManager.dispose() }
    }
    LaunchedEffect(playBillingManager) {
        playBillingManager.startConnection()
    }
    val playBillingState by playBillingManager.state.collectAsStateWithLifecycle()
    var userEntitlement by remember { mutableStateOf(com.example.data.repository.UserEntitlement()) }
    var ownerRevenueSummary by remember { mutableStateOf<com.example.data.repository.OwnerRevenueSummary?>(null) }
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

    val firebaseAuth = remember(context) { safeFirebaseAuthOrNull(context) }
    var currentUser by remember { mutableStateOf(firebaseAuth?.currentUser) }
    var isSigningOut by remember { mutableStateOf(false) }
    var appLanguage by remember { mutableStateOf(workspacePrefs.getAppLanguage()) }
    var appTheme by remember { mutableStateOf(workspacePrefs.getAppTheme()) }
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

    // Sync notification state without popping external OS permission dialogs on startup
    // (software update popups are shown strictly inside Suyog AI Studio)
    LaunchedEffect(showIntroSplash) {
        if (showIntroSplash) return@LaunchedEffect
        notificationsPermissionGranted = StudioNotificationHelper.areNotificationsEnabled(context)
        StudioNotificationHelper.cancelSoftwareUpdateNotification(context)
    }

    val isVerifiedOwner = remember(currentUser, isSigningOut) {
        val activeUser = if (isSigningOut) null else currentUser
        activeUser != null && SemVerComparator.isVerifiedOwnerAdmin(activeUser.email, activeUser.isEmailVerified)
    }
    var ownerAnalytics by remember { mutableStateOf<OwnerAppAnalytics?>(null) }

    LaunchedEffect(smoothnessMode) {
        applyPreferredRefreshRate(activity, smoothnessMode)
    }

    // Live user presence heartbeat while the app is open — ONLY active when user has turned ON app notifications
    LaunchedEffect(
        showIntroSplash,
        notificationsPermissionGranted,
        currentUser?.uid,
        isSigningOut,
        appliedRelease.versionCode
    ) {
        if (showIntroSplash) return@LaunchedEffect
        val signedInNow = currentUser != null && !isSigningOut
        if (!notificationsPermissionGranted) {
            if (workspacePrefs.hasRegisteredDeviceInstall()) {
                analyticsRepo.recordHeartbeat(
                    deviceId = deviceInstallId,
                    online = false,
                    signedIn = signedInNow,
                    appVersion = softwareUpdateManager.effectiveVersionName(),
                    notificationsEnabled = false,
                    alreadyRegistered = true
                )
            }
            return@LaunchedEffect
        }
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
                    if (!showIntroSplash && (notifNow || workspacePrefs.hasRegisteredDeviceInstall())) {
                        scope.launch {
                            analyticsRepo.recordHeartbeat(
                                deviceId = deviceInstallId,
                                online = notifNow,
                                signedIn = signedInNow,
                                appVersion = softwareUpdateManager.effectiveVersionName(),
                                notificationsEnabled = notifNow,
                                alreadyRegistered = workspacePrefs.hasRegisteredDeviceInstall(),
                                onRegistered = { workspacePrefs.markDeviceInstallRegistered() }
                            )
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    val notifNow = StudioNotificationHelper.areNotificationsEnabled(context)
                    if (notifNow || workspacePrefs.hasRegisteredDeviceInstall()) {
                        scope.launch {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                                analyticsRepo.recordHeartbeat(
                                    deviceId = deviceInstallId,
                                    online = false,
                                    signedIn = signedInNow,
                                    appVersion = softwareUpdateManager.effectiveVersionName(),
                                    notificationsEnabled = notifNow,
                                    alreadyRegistered = workspacePrefs.hasRegisteredDeviceInstall(),
                                    onRegistered = { workspacePrefs.markDeviceInstallRegistered() }
                                )
                            }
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

    // Keep update notifications strictly IN-APP ONLY (SoftwareUpdateNotificationDialog inside StudioShell);
    // never post external Android OS status-bar/lock-screen notifications for software updates.
    LaunchedEffect(softwareUpdateState) {
        StudioNotificationHelper.cancelSoftwareUpdateNotification(context)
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

    // Current signed-in user's Pro Plan & AI Credit entitlement stream
    LaunchedEffect(currentUser?.uid, isSigningOut) {
        val uid = currentUser?.uid
        if (uid.isNullOrBlank() || isSigningOut) {
            userEntitlement = com.example.data.repository.UserEntitlement()
            return@LaunchedEffect
        }
        monetizationRepo.observeCurrentUserEntitlement(uid).collect { entitlement ->
            userEntitlement = entitlement
        }
    }

    // Strictly Owner-Only real-time verified Google Play revenue & orders stream
    LaunchedEffect(isVerifiedOwner) {
        if (!isVerifiedOwner) {
            ownerRevenueSummary = null
            return@LaunchedEffect
        }
        monetizationRepo.observeOwnerRevenueSummary().collect { summary ->
            ownerRevenueSummary = summary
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
    var wasExplicitlySignedOut by remember {
        mutableStateOf(workspacePrefs.wasExplicitlySignedOut())
    }
    // Once a user signs in with Google, skip the Auth/Guest choice page on future launches
    // (auto-restoring silently if Firebase cache is cold) unless they explicitly sign out.
    // Fresh users & logged-out users always see Google Sign-In + Guest Mode right after entrance.
    val shouldAttemptSilentRestore = remember {
        AuthStartupRouter.shouldAttemptSilentGoogleRestore(
            hasActiveFirebaseUser = firebaseAuth?.currentUser != null,
            hasSavedGoogleAccount = hasSavedGoogleAccount,
            wasExplicitlySignedOut = wasExplicitlySignedOut
        )
    }
    var isGuestMode by rememberSaveable { mutableStateOf(false) }
    var isRestoringSession by remember { mutableStateOf(shouldAttemptSilentRestore) }
    var autoRestoreDismissed by remember { mutableStateOf(false) }

    DisposableEffect(firebaseAuth) {
        val authInstance = firebaseAuth ?: return@DisposableEffect onDispose { }
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val user = auth.currentUser
            currentUser = user
            if (user != null) {
                isGuestMode = false
                isRestoringSession = false
                wasExplicitlySignedOut = false
                workspacePrefs.saveSignedInAccount(
                    email = user.email,
                    displayName = user.displayName
                )
            }
        }
        authInstance.addAuthStateListener(listener)
        onDispose {
            authInstance.removeAuthStateListener(listener)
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
    LaunchedEffect(shouldAttemptSilentRestore, showIntroSplash) {
        if (!shouldAttemptSilentRestore || showIntroSplash) return@LaunchedEffect
        // Brief delay past first frame commit so SurfaceSyncGroup never times out.
        kotlinx.coroutines.delay(150L)
        if (autoRestoreDismissed) return@LaunchedEffect
        if (firebaseAuth?.currentUser != null) {
            currentUser = firebaseAuth.currentUser
            isGuestMode = false
            isRestoringSession = false
            wasExplicitlySignedOut = false
            return@LaunchedEffect
        }
        if (firebaseAuth == null) {
            isRestoringSession = false
            return@LaunchedEffect
        }
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            allowDeviceAccountFallback = true,
            onAuthSuccess = {
                if (autoRestoreDismissed) return@attemptAutoSignIn
                val user = firebaseAuth.currentUser
                if (user != null) {
                    workspacePrefs.saveSignedInAccount(email = user.email, displayName = user.displayName)
                }
                currentUser = user
                isGuestMode = false
                isRestoringSession = false
                wasExplicitlySignedOut = false
            },
            onUnauthenticated = {
                isRestoringSession = false
            },
            scope = scope
        )
    }

    val localizedStrings = remember(appLanguage) { StudioStrings.forLanguage(appLanguage) }
    val isSystemDark = isSystemInDarkTheme()
    val activePalette = remember(appTheme, appliedRelease.themePreset, isSystemDark) {
        resolveStudioPalette(
            appTheme = appTheme,
            themePreset = appliedRelease.themePreset,
            isSystemDark = isSystemDark
        )
    }
    val hostView = LocalView.current
    SideEffect {
        val controller = WindowCompat.getInsetsController(activity.window, hostView)
        controller.isAppearanceLightStatusBars = activePalette.isLight
        controller.isAppearanceLightNavigationBars = activePalette.isLight
    }

    val installedVersionName = remember(
        appliedRelease.versionName,
        appliedRelease.versionCode,
        softwareUpdateState
    ) {
        softwareUpdateManager.effectiveVersionName()
    }
    val installedVersionCode = remember(
        appliedRelease.versionCode,
        softwareUpdateState
    ) {
        softwareUpdateManager.effectiveVersionCode()
    }

    SuyogStudioTheme(
        themePreset = appliedRelease.themePreset,
        appTheme = appTheme
    ) {
        CompositionLocalProvider(LocalStudioStrings provides localizedStrings) {
            val signedInUser = if (isSigningOut) null else currentUser
            val currentStage = AuthStartupRouter.resolveRootStage(
                hasActiveGoogleUser = currentUser != null,
                isSigningOut = isSigningOut,
                isRestoringSession = isRestoringSession,
                isGuestModeActive = isGuestMode
            )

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
                                    selectedAppTheme = appTheme,
                                    activeThemePreset = appliedRelease.themePreset,
                                    smoothnessMode = smoothnessMode,
                                    hapticsEnabled = hapticsEnabled,
                                    autoCheckUpdates = autoCheckUpdates,
                                    notificationsEnabled = notificationsPermissionGranted,
                                    openSoftwareUpdateTrigger = openSoftwareUpdateTrigger,
                                    onConsumeOpenSoftwareUpdateTrigger = onConsumeOpenSoftwareUpdateTrigger,
                                    softwareUpdateState = softwareUpdateState,
                                    installedVersionName = installedVersionName,
                                    installedVersionCode = installedVersionCode,
                                    dismissedOptionalVersion = dismissedOptionalVersion,
                                    isOwnerAdmin = isVerifiedOwner,
                                    ownerAnalytics = if (isVerifiedOwner) ownerAnalytics else null,
                                    ownerRevenueSummary = if (isVerifiedOwner) ownerRevenueSummary else null,
                                    playBillingState = playBillingState,
                                    userEntitlement = userEntitlement,
                                    onLaunchPlanPurchase = { productId, onFeedback ->
                                        playBillingManager.launchPurchase(activity, productId, onFeedback)
                                    },
                                    onRestorePurchases = { onFeedback ->
                                        playBillingManager.restorePurchases(onFeedback)
                                    },
                                    onConsumeBillingStatusMessage = { playBillingManager.clearStatusMessage() },
                                    isAdminUpdateBusy = isAdminUpdateBusy,
                                    justUpdatedMessage = justUpdatedNotice,
                                    onConsumeJustUpdatedMessage = { softwareUpdateManager.dismissJustUpdatedNotice() },
                                    pendingMigrationBanner = pendingMigrationBanner,
                                    onConsumeMigrationBanner = { pendingMigrationBanner = null },
                                    onLanguageChange = { next ->
                                        appLanguage = next
                                        workspacePrefs.saveAppLanguage(next)
                                    },
                                    onAppThemeChange = { next: AppTheme ->
                                        appTheme = next
                                        workspacePrefs.saveAppTheme(next)
                                    },
                                    onThemePresetChange = { next: AppThemePreset ->
                                        softwareUpdateManager.updateLocalThemePreset(next)
                                        val syncedAppearance = if (paletteForThemePreset(next).isLight) AppTheme.LIGHT else AppTheme.DARK
                                        appTheme = syncedAppearance
                                        workspacePrefs.saveAppTheme(syncedAppearance)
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
                                        val nextUser = firebaseAuth?.currentUser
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
                                // Detach StudioShell & Firestore snapshot listeners BEFORE revoking FirebaseAuth,
                                // and return to the Google Sign-In / Guest choice screen until user signs in again.
                                isSigningOut = true
                                isGuestMode = false
                                isRestoringSession = false
                                wasExplicitlySignedOut = true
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
                            selectedAppTheme = appTheme,
                            activeThemePreset = appliedRelease.themePreset,
                            smoothnessMode = smoothnessMode,
                            hapticsEnabled = hapticsEnabled,
                            autoCheckUpdates = autoCheckUpdates,
                            notificationsEnabled = notificationsPermissionGranted,
                            openSoftwareUpdateTrigger = openSoftwareUpdateTrigger,
                            onConsumeOpenSoftwareUpdateTrigger = onConsumeOpenSoftwareUpdateTrigger,
                            softwareUpdateState = softwareUpdateState,
                            installedVersionName = installedVersionName,
                            installedVersionCode = installedVersionCode,
                            dismissedOptionalVersion = dismissedOptionalVersion,
                            isOwnerAdmin = false,
                            playBillingState = playBillingState,
                            userEntitlement = com.example.data.repository.UserEntitlement(),
                            onLaunchPlanPurchase = { productId, onFeedback ->
                                playBillingManager.launchPurchase(activity, productId, onFeedback)
                            },
                            onRestorePurchases = { onFeedback ->
                                playBillingManager.restorePurchases(onFeedback)
                            },
                            onConsumeBillingStatusMessage = { playBillingManager.clearStatusMessage() },
                            isAdminUpdateBusy = false,
                            justUpdatedMessage = justUpdatedNotice,
                            onConsumeJustUpdatedMessage = { softwareUpdateManager.dismissJustUpdatedNotice() },
                            onLanguageChange = { next ->
                                appLanguage = next
                                workspacePrefs.saveAppLanguage(next)
                            },
                            onAppThemeChange = { next: AppTheme ->
                                appTheme = next
                                workspacePrefs.saveAppTheme(next)
                            },
                            onThemePresetChange = { next: AppThemePreset ->
                                softwareUpdateManager.updateLocalThemePreset(next)
                                val syncedAppearance = if (paletteForThemePreset(next).isLight) AppTheme.LIGHT else AppTheme.DARK
                                appTheme = syncedAppearance
                                workspacePrefs.saveAppTheme(syncedAppearance)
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
                                        val user = firebaseAuth?.currentUser
                                        if (user != null) {
                                            workspacePrefs.saveSignedInAccount(
                                                email = user.email,
                                                displayName = user.displayName
                                            )
                                        }
                                        isSigningOut = false
                                        isGuestMode = false
                                        wasExplicitlySignedOut = false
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
                        wasExplicitlySignedOut = wasExplicitlySignedOut,
                        guestQuotaStatus = guestQuotaStatus,
                        onLanguageChange = { next ->
                            appLanguage = next
                            workspacePrefs.saveAppLanguage(next)
                        },
                        onContinueAsGuest = { desiredTab ->
                            if (!guestQuotaStatus.isLimitReached) {
                                if (desiredTab != null) {
                                    workspacePrefs.saveLastTab(desiredTab)
                                }
                                isGuestMode = true
                            }
                        },
                        onGoogleAuthSuccess = { desiredTab ->
                            if (desiredTab != null) {
                                workspacePrefs.saveLastTab(desiredTab)
                            }
                            val user = firebaseAuth?.currentUser
                            if (user != null) {
                                workspacePrefs.saveSignedInAccount(
                                    email = user.email,
                                    displayName = user.displayName
                                )
                            }
                            isSigningOut = false
                            isGuestMode = false
                            isRestoringSession = false
                            wasExplicitlySignedOut = false
                            currentUser = user
                        }
                    )
                }
            }
            }

                if (showIntroSplash) {
                    SuyogIntroSplashOverlay(
                        versionName = installedVersionName,
                        isJustUpdated = !justUpdatedNotice.isNullOrBlank(),
                        onFinished = { showIntroSplash = false }
                    )
                }

                // Require users to turn ON app notifications upon entering the studio so live active user tracking stays accurate
                val shouldRequireNotifications = !showIntroSplash &&
                    !notificationsPermissionGranted &&
                    (currentStage == RootScreenStage.GOOGLE_WORKSPACE || currentStage == RootScreenStage.GUEST_WORKSPACE)
                if (shouldRequireNotifications) {
                    NotificationPermissionRequiredDialog(
                        currentLanguage = appLanguage,
                        alreadyPromptedOnce = promptedNotificationsOnce,
                        onEnableNotifications = requestEnableNotifications
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationPermissionRequiredDialog(
    currentLanguage: AppLanguage,
    alreadyPromptedOnce: Boolean,
    onEnableNotifications: () -> Unit
) {
    val isHindi = currentLanguage == AppLanguage.HINDI
    AlertDialog(
        onDismissRequest = { /* Required before using the studio */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        icon = {
            Surface(
                color = ElectricCyan.copy(alpha = 0.16f),
                shape = CircleShape,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = if (isHindi) "ऐप नोटिफ़िकेशन ऑन करें" else "Turn ON App Notifications",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Text(
                text = if (isHindi) {
                    "Suyog AI Studio इस्तेमाल करने और नए अपडेट, AI क्रिएशन अलर्ट और लाइव ऐप कनेक्शन चालू रखने के लिए कृपया ऐप की नोटिफ़िकेशन ऑन करें।"
                } else {
                    "Please enable notifications for Suyog AI Studio to activate your workspace, stay connected, and receive instant software update alerts."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notification_required_dialog")
            )
        },
        confirmButton = {
            Button(
                onClick = onEnableNotifications,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("enable_notifications_required_button")
            ) {
                Text(
                    text = if (alreadyPromptedOnce) {
                        if (isHindi) "नोटिफ़िकेशन सेटिंग्स खोलें" else "Open Notification Settings"
                    } else {
                        if (isHindi) "नोटिफ़िकेशन ऑन करें" else "Turn ON Notifications"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    )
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
