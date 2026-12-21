package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.StudioCrashGuard
import com.example.data.local.GuestQuotaStatus
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppTheme
import com.example.data.model.AppThemePreset
import com.example.data.model.AspectRatioOption
import com.example.data.repository.OwnerAppAnalytics
import com.example.data.repository.OwnerRevenueSummary
import com.example.data.repository.UserEntitlement
import com.example.media.StudioMediaExporter
import com.example.ui.components.AdminPerformanceDashboardCard
import com.example.ui.components.OwnerLiveAnalyticsCard
import com.example.ui.components.OwnerRevenueDashboardCard
import com.example.ui.components.ThemeSettings
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KineticMagenta
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet
import com.example.update.SoftwareUpdateUiState
import kotlinx.coroutines.launch

/**
 * Clean, spacious, family-friendly Profile & Settings screen (Profile Tab).
 * Preserves every existing working capability: Google Sign-In / Guest Trial,
 * Language, Theme Picker (Light default + Dark options), Aspect Ratio, Auto-Confirm,
 * 120Hz Smoothness & Haptics, Notifications, Software Updates, APK Sharing,
 * Owner-Only Live Analytics & Performance Dashboard, Switch Account & Sign Out.
 */
@Composable
fun FamilyProfileScreen(
    displayName: String,
    accountEmail: String,
    isGuestMode: Boolean,
    isUpgradingGuest: Boolean,
    guestQuotaStatus: GuestQuotaStatus,
    currentLanguage: AppLanguage,
    selectedAppTheme: AppTheme = AppTheme.LIGHT,
    activeThemePreset: AppThemePreset,
    preferredAspect: AspectRatioOption,
    autoSetupCompleted: Boolean,
    autoConfirmGeneration: Boolean,
    smoothnessMode: AppSmoothnessMode,
    hapticsEnabled: Boolean,
    notificationsEnabled: Boolean,
    softwareUpdateState: SoftwareUpdateUiState,
    installedVersionName: String,
    isOwnerAdmin: Boolean,
    ownerAnalytics: OwnerAppAnalytics?,
    ownerRevenueSummary: OwnerRevenueSummary? = null,
    userEntitlement: UserEntitlement = UserEntitlement(),
    onOpenProPlansStore: () -> Unit = {},
    onLanguageChange: (AppLanguage) -> Unit,
    onAppThemeChange: (AppTheme) -> Unit = {},
    onThemePresetChange: (AppThemePreset) -> Unit,
    onPreferredAspectChange: (AspectRatioOption) -> Unit,
    onAutoConfirmChange: (Boolean) -> Unit,
    onSmoothnessModeChange: (AppSmoothnessMode) -> Unit,
    onHapticsEnabledChange: (Boolean) -> Unit,
    onRequestEnableNotifications: () -> Unit,
    onOpenSoftwareUpdate: () -> Unit,
    onOpenAdminUpdateConsole: () -> Unit,
    onTriggerGuestGoogleSignIn: () -> Unit,
    onSwitchAccount: () -> Unit,
    onRequestSignOut: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val strings = LocalStudioStrings.current
    val isHindi = currentLanguage == AppLanguage.HINDI

    fun subtleHaptic() {
        if (hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = strings.settingsTitle,
            style = MaterialTheme.typography.headlineSmall
        )

        // Creator Account Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = displayName,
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
                            if (isHindi) "गेस्ट मोड · Google साइन-इन से अनलिमिटेड एक्सेस"
                            else "Guest Mode · Sign in with Google for unlimited cloud sync"
                        } else {
                            if (isHindi) "Google खाता · इस डिवाइस पर सेव है"
                            else "Google Account · Auto-login saved on device"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isGuestMode) ElectricCyan else StudioSuccess
                    )
                }
            }
        }

        if (isGuestMode) {
            val accent = if (guestQuotaStatus.isLimitReached) KineticMagenta else ElectricCyan
            Surface(
                color = accent.copy(alpha = 0.12f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isHindi) {
                        "गेस्ट मोड सीमा: ${guestQuotaStatus.totalUses.coerceAtMost(guestQuotaStatus.maxTotalUses)}/${guestQuotaStatus.maxTotalUses} उपयोग · अनलिमिटेड के लिए Google से साइन-इन करें"
                    } else {
                        "Guest Mode Trial: ${guestQuotaStatus.totalUses.coerceAtMost(guestQuotaStatus.maxTotalUses)}/${guestQuotaStatus.maxTotalUses} uses · Sign in with Google for unlimited access"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        }

        // Transparent Pro Plans & AI Credit Packs Card (Google Play Billing: UPI / GPay / Card)
        Surface(
            color = StudioAmber.copy(alpha = 0.12f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioAmber.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                    subtleHaptic()
                    onOpenProPlansStore()
                }
                .testTag("settings_pro_plans_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = StudioAmber.copy(alpha = 0.22f),
                    shape = CircleShape,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.WorkspacePremium,
                            contentDescription = null,
                            tint = StudioAmber,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (userEntitlement.isProActive) {
                            if (isHindi) "सुयोग प्रो सक्रिय · ${userEntitlement.creditBalance} क्रेडिट्स" else "Suyog Pro Active · ${userEntitlement.creditBalance} Credits"
                        } else {
                            if (isHindi) "प्रो प्लान और AI क्रेडिट पैक्स" else "Pro Plans & AI Credit Packs"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioAmber
                    )
                    Text(
                        text = if (isHindi) {
                            "Google Play (UPI / GPay / कार्ड) से अपग्रेड करें"
                        } else {
                            "Upgrade via Google Play (UPI, GPay & Cards)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open Pro Plans store",
                    tint = StudioAmber
                )
            }
        }

        // Language Switcher (English / हिन्दी)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.languageSectionTitle,
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = currentLanguage == lang,
                            onClick = {
                                subtleHaptic()
                                onLanguageChange(lang)
                            },
                            label = { Text(lang.nativeLabel) },
                            modifier = Modifier.testTag("settings_lang_${lang.wireValue}")
                        )
                    }
                }
            }
        }

        // Appearance (Light / Dark / System)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ThemeSettings(
                selectedTheme = selectedAppTheme,
                onThemeChange = { nextTheme ->
                    subtleHaptic()
                    onAppThemeChange(nextTheme)
                },
                currentLanguage = currentLanguage
            )
        }

        // Friendly Theme Picker (Light Mode default + optional Dark modes)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(20.dp),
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
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isHindi) "ऐप का रंग और थीम" else "App Colors & Theme",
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
                    AppThemePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = activeThemePreset == preset,
                            onClick = {
                                subtleHaptic()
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
                            label = { Text(if (isHindi) preset.labelHi else preset.labelEn) },
                            modifier = Modifier.testTag("settings_owner_theme_${preset.wireValue.lowercase()}")
                        )
                    }
                }
            }
        }

        // Preferred Aspect Ratio
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.defaultAspectRatioTitle,
                    style = MaterialTheme.typography.titleSmall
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
                                subtleHaptic()
                                onPreferredAspectChange(option)
                            },
                            label = { Text(option.label) }
                        )
                    }
                }
            }
        }

        // Auto-Setup & Auto-Confirm Toggle
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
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
                            if (isHindi) "ऑटो-सेटअप तैयार" else "Auto-Setup Active"
                        } else {
                            if (isHindi) "सिंक हो रहा है…" else "Syncing workspace…"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioSuccess
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isHindi) {
                            "फ़ोटो/वीडियो जनरेशन ऑटो-कन्फ़र्म करें"
                        } else {
                            "Auto-confirm AI photo/video runs"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = autoConfirmGeneration,
                        onCheckedChange = onAutoConfirmChange
                    )
                }
            }
        }

        // Smoothness & Touch Haptics
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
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
                        text = if (isHindi) "स्मूथनेस और एनिमेशन" else "Smoothness & Animations",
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
                                subtleHaptic()
                                onSmoothnessModeChange(mode)
                            },
                            label = { Text(if (isHindi) mode.labelHi else mode.labelEn) },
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
                        text = if (isHindi) "टच वाइब्रेशन (हैप्टिक)" else "Tactile touch feedback",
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
                Text(
                    text = if (isHindi) {
                        "40Hz–244Hz अल्ट्रा-स्मूथ अडैप्टिव डिस्प्ले सपोर्ट चालू · बैटरी सेवर का सम्मान करता है"
                    } else {
                        "40Hz–244Hz ultra-smooth adaptive refresh rate active · Respects Battery Saver"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Crash Monitor & Runtime Health Card (StudioCrashGuard)
        var lastCrash by remember { mutableStateOf(StudioCrashGuard.getLastRecordedCrash(context)) }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(
                1.dp,
                if (lastCrash == null) StudioSuccess.copy(alpha = 0.40f) else MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_crash_monitor_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.HealthAndSafety,
                        contentDescription = null,
                        tint = if (lastCrash == null) StudioSuccess else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isHindi) "क्रैश मॉनिटर और सिस्टम हेल्थ" else "Crash Monitor & System Health",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (lastCrash == null) StudioSuccess else MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    if (lastCrash != null) {
                        OutlinedButton(
                            onClick = {
                                StudioCrashGuard.clearLastRecordedCrash(context)
                                lastCrash = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("clear_crash_diagnostic_button")
                        ) {
                            Text(if (isHindi) "साफ़ करें" else "Clear")
                        }
                    }
                }
                val crashRecord = lastCrash
                Text(
                    text = if (crashRecord == null) {
                        if (isHindi) {
                            "सभी सिस्टम सुरक्षित हैं · 0 क्रैश दर्ज · स्मार्ट फ़ेल-सेफ़ और सर्किट ब्रेकर सक्रिय"
                        } else {
                            "All systems healthy · 0 crashes recorded · Smart fail-safes & circuit breakers active"
                        }
                    } else {
                        "${crashRecord.exceptionType} (${crashRecord.threadName}): ${crashRecord.summary}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Notifications Status Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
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
                    color = (if (notificationsEnabled) StudioSuccess else ElectricCyan).copy(alpha = 0.16f),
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isHindi) "ऐप नोटिफ़िकेशन" else "App Notifications",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (notificationsEnabled) {
                            if (isHindi) "ON · अपडेट और लाइव अलर्ट चालू हैं" else "ON · Live update alerts active"
                        } else {
                            if (isHindi) "OFF · अपडेट पाने के लिए ऑन करें" else "OFF · Turn on to stay connected"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (notificationsEnabled) StudioSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!notificationsEnabled) {
                    Button(
                        onClick = {
                            subtleHaptic()
                            onRequestEnableNotifications()
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("settings_enable_notifications_button")
                    ) {
                        Text(if (isHindi) "ऑन करें" else "Enable")
                    }
                }
            }
        }

        // Software Update Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(
                1.dp,
                if (softwareUpdateState.hasActionableUpdate) ElectricCyan else StudioViolet.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                    subtleHaptic()
                    onOpenSoftwareUpdate()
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
                    color = (if (softwareUpdateState.hasActionableUpdate) ElectricCyan else StudioViolet).copy(alpha = 0.16f),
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isHindi) "सॉफ़्टवेयर अपडेट" else "Software Update",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (softwareUpdateState.hasActionableUpdate) {
                            if (isHindi) "नया इन-ऐप अपडेट उपलब्ध है!" else "New in-app update available!"
                        } else {
                            if (isHindi) "वर्ज़न v$installedVersionName · अपडेट चेक करें"
                            else "Version v$installedVersionName · Check for updates"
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

        // Strictly Owner-Only Live Users, Performance Telemetry & Publish Update Console
        if (isOwnerAdmin && ownerAnalytics != null) {
            OwnerLiveAnalyticsCard(
                analytics = ownerAnalytics,
                currentLanguage = currentLanguage
            )
            OwnerRevenueDashboardCard(
                revenue = ownerRevenueSummary,
                analytics = ownerAnalytics,
                currentLanguage = currentLanguage,
                onShowSnackbar = onShowSnackbar
            )
        }
        if (isOwnerAdmin) {
            AdminPerformanceDashboardCard(currentLanguage = currentLanguage)
            Surface(
                color = ElectricCyan.copy(alpha = 0.12f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable {
                        subtleHaptic()
                        onOpenAdminUpdateConsole()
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
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isHindi) "अपडेट पब्लिश करें (सिर्फ़ ओनर)" else "Publish Update to All Users (Owner)",
                            style = MaterialTheme.typography.titleSmall,
                            color = ElectricCyan
                        )
                        Text(
                            text = if (isHindi) "सभी यूज़र्स के लिए नया अपडेट लाइव भेजें" else "Push a new live update from your phone",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open owner console",
                        tint = ElectricCyan
                    )
                }
            }
        }

        // Share App Link Card (WhatsApp, Telegram, Google, Social Media, Quick Share)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_share_app_link_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = ElectricCyan.copy(alpha = 0.16f),
                        shape = CircleShape,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isHindi) "ऐप लिंक शेयर करें" else "Share App Link",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (isHindi) {
                                "WhatsApp, Telegram, Google, Quick Share व सभी सोशल मीडिया पर भेजें"
                            } else {
                                "Send to WhatsApp, Telegram, Google, Quick Share & all social apps"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Exact clickable app link preview + quick copy
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = StudioMediaExporter.APP_SHARE_URL,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.IconButton(
                            onClick = {
                                subtleHaptic()
                                val copied = StudioMediaExporter.copyAppLinkToClipboard(context)
                                onShowSnackbar(
                                    if (copied) {
                                        if (isHindi) "ऐप लिंक कॉपी हो गया!" else "App link copied!"
                                    } else {
                                        if (isHindi) "लिंक कॉपी नहीं हो सका।" else "Could not copy link."
                                    }
                                )
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("settings_copy_app_link_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = if (isHindi) "ऐप लिंक कॉपी करें" else "Copy app link",
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        subtleHaptic()
                        val ok = StudioMediaExporter.shareAppLink(
                            context = context,
                            isHindi = isHindi
                        )
                        if (!ok) {
                            onShowSnackbar(
                                if (isHindi) "शेयर शीट नहीं खुल सकी।" else "Could not open share sheet."
                            )
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_share_app_link_all_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) {
                            "सभी ऐप्स / Quick Share पर लिंक भेजें"
                        } else {
                            "Share Link (All Apps & Quick Share)"
                        }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            subtleHaptic()
                            val ok = StudioMediaExporter.shareAppLink(
                                context = context,
                                isHindi = isHindi,
                                targetPackage = StudioMediaExporter.PACKAGE_WHATSAPP,
                                chooserTitle = "Share on WhatsApp"
                            )
                            if (!ok) {
                                onShowSnackbar(
                                    if (isHindi) "WhatsApp शेयर नहीं खुल सका।" else "Could not open WhatsApp share."
                                )
                            }
                        },
                        label = { Text("WhatsApp") },
                        modifier = Modifier.testTag("settings_share_link_whatsapp")
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            subtleHaptic()
                            val ok = StudioMediaExporter.shareAppLink(
                                context = context,
                                isHindi = isHindi,
                                targetPackage = StudioMediaExporter.PACKAGE_TELEGRAM,
                                chooserTitle = "Share on Telegram"
                            )
                            if (!ok) {
                                onShowSnackbar(
                                    if (isHindi) "Telegram शेयर नहीं खुल सका।" else "Could not open Telegram share."
                                )
                            }
                        },
                        label = { Text("Telegram") },
                        modifier = Modifier.testTag("settings_share_link_telegram")
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            subtleHaptic()
                            val ok = StudioMediaExporter.shareAppLink(
                                context = context,
                                isHindi = isHindi,
                                targetPackage = null,
                                chooserTitle = if (isHindi) "Google / Quick Share / Social पर शेयर करें" else "Share via Google, Quick Share & Social"
                            )
                            if (!ok) {
                                onShowSnackbar(
                                    if (isHindi) "शेयर विकल्प नहीं खुल सका।" else "Could not open share options."
                                )
                            }
                        },
                        label = { Text(if (isHindi) "Google / Quick Share" else "Google / Quick Share") },
                        modifier = Modifier.testTag("settings_share_link_more")
                    )
                }
            }
        }

        // Share Installed APK Card (with link attached)
        var isSharingApk by remember { mutableStateOf(false) }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable(enabled = !isSharingApk) {
                    subtleHaptic()
                    isSharingApk = true
                    scope.launch {
                        val res = StudioMediaExporter.shareInstalledAppApk(
                            context = context,
                            versionName = BuildConfig.VERSION_NAME,
                            chooserTitle = if (isHindi) "SUYOG AI STUDIO APK शेयर करें" else "Share SUYOG AI STUDIO APK"
                        )
                        isSharingApk = false
                        res.onFailure { err ->
                            onShowSnackbar(
                                err.localizedMessage ?: if (isHindi) "APK शेयर नहीं हो सका।" else "Could not share APK."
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isHindi) "ऐप APK + लिंक शेयर करें" else "Share App APK + Link",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (isHindi) {
                            "WhatsApp, Telegram, Google / Quick Share से APK भेजें"
                        } else {
                            "Send installable v${BuildConfig.VERSION_NAME} APK + app link"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Share APK",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (isGuestMode) {
            Button(
                onClick = onTriggerGuestGoogleSignIn,
                enabled = !isUpgradingGuest,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("settings_guest_google_signin_button")
            ) {
                Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "Google से लॉगिन करें और हिस्ट्री सिंक करें" else "Sign in with Google & Sync History"
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onSwitchAccount,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("settings_switch_account_button")
                ) {
                    Icon(Icons.Filled.SwitchAccount, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.switchAccountCta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onRequestSignOut,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier
                        .height(50.dp)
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
