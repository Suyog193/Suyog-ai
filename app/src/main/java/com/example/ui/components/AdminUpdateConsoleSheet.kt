package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.example.BuildConfig
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppThemePreset
import com.example.data.repository.OwnerAppAnalytics
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioSuccess
import com.example.update.CentralSoftwareUpdateConfig
import com.example.update.DeploymentStatus
import com.example.update.PublishReleaseRequest
import com.example.update.SemVerComparator

/**
 * Strictly Owner-Only In-App Update Publish Console.
 * Visible ONLY to the verified app owner (`suyogssawant15@gmail.com`) and enforced
 * server-side in Firestore rules (`/appConfig/softwareUpdate`).
 *
 * Requires ZERO external website URLs — updates are delivered Samsung One UI style
 * directly inside every user's Suyog AI Studio app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminUpdateConsoleSheet(
    currentConfig: CentralSoftwareUpdateConfig?,
    installedVersionName: String,
    installedVersionCode: Int,
    adminEmail: String,
    isBusy: Boolean,
    currentLanguage: AppLanguage,
    activeThemePreset: AppThemePreset = AppThemePreset.BRIGHT_SKY_FAMILY,
    activeSmoothnessMode: AppSmoothnessMode = AppSmoothnessMode.ULTRA_SMOOTH,
    activeHapticsEnabled: Boolean = true,
    ownerAnalytics: OwnerAppAnalytics? = null,
    onPublishRelease: (PublishReleaseRequest, onFeedback: (String, Boolean) -> Unit) -> Unit,
    onRollbackRelease: (onFeedback: (String, Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val isHindi = currentLanguage == AppLanguage.HINDI

    val remoteAheadOrSame = currentConfig != null &&
        currentConfig.latestVersionCode >= installedVersionCode
    val suggestedNextCode = if (remoteAheadOrSame) {
        maxOf(installedVersionCode + 1, currentConfig.latestVersionCode + 1)
    } else {
        installedVersionCode
    }
    val baseVer = currentConfig?.latestVersion?.takeIf { SemVerComparator.isValidSemVer(it) }
        ?: installedVersionName
    val suggestedNextVersion = remember(baseVer, remoteAheadOrSame, installedVersionName) {
        if (!remoteAheadOrSame && SemVerComparator.isValidSemVer(installedVersionName)) {
            installedVersionName
        } else {
            val parts = baseVer.split('.').mapNotNull { it.toIntOrNull() }
            if (parts.size == 3) "${parts[0]}.${parts[1]}.${parts[2] + 1}" else installedVersionName
        }
    }

    var latestVersion by remember(currentConfig, suggestedNextVersion) {
        mutableStateOf(suggestedNextVersion)
    }
    var latestVersionCode by remember(currentConfig, suggestedNextCode) {
        mutableStateOf(suggestedNextCode.toString())
    }
    var minimumRequiredVersion by remember(currentConfig) {
        mutableStateOf(currentConfig?.minimumRequiredVersion ?: BuildConfig.VERSION_NAME)
    }
    var releaseDate by remember(currentConfig) {
        mutableStateOf(SemVerComparator.todayDateLabel())
    }
    val defaultV31Notes = "• Single-prompt Image, Video & Voice Studios (+ Gallery photo upload)\n• Auto-detects ratio, 1K/2K/4K quality, duration, style, language, tone & audio from your prompt\n• Smart HD motion-reel fallback for Video & instant mood backdrops for Photo/Background edits\n• Clean neutral interface with zero clutter & built-in In-App Software Update"
    val defaultV31Fixes = "• Fixed image, video, background replace, and add/remove object crash/error paths\n• Fixed Voice Studio locale fallback on devices missing regional voice packs\n• Removed redundant prompt boxes, ratio/style chip walls & technical error text\n• Resolved compilation & stability issues across Studio screens"
    var releaseNotes by remember(currentConfig, remoteAheadOrSame) {
        mutableStateOf(
            if (remoteAheadOrSame) {
                currentConfig.releaseNotes.ifBlank { null } ?: defaultV31Notes
            } else {
                defaultV31Notes
            }
        )
    }
    var bugFixes by remember(currentConfig, remoteAheadOrSame) {
        mutableStateOf(
            if (remoteAheadOrSame) {
                currentConfig.bugFixes.ifBlank { null } ?: defaultV31Fixes
            } else {
                defaultV31Fixes
            }
        )
    }
    var updateAvailable by remember(currentConfig) {
        mutableStateOf(currentConfig?.updateAvailable ?: true)
    }
    var forceUpdate by remember(currentConfig) {
        mutableStateOf(currentConfig?.forceUpdate ?: false)
    }
    var notificationsEnabled by remember(currentConfig) {
        mutableStateOf(currentConfig?.notificationsEnabled ?: true)
    }
    var deploymentStatus by remember(currentConfig) {
        mutableStateOf(currentConfig?.deploymentStatus ?: DeploymentStatus.LIVE)
    }
    var selectedThemePreset by remember(currentConfig, activeThemePreset) {
        mutableStateOf(activeThemePreset)
    }
    var selectedSmoothnessPreset by remember(currentConfig, activeSmoothnessMode) {
        mutableStateOf(activeSmoothnessMode)
    }
    var enableUnlimitedAi by remember(currentConfig) {
        mutableStateOf(currentConfig?.enableUnlimitedAi ?: true)
    }
    var enableUltra4kMedia by remember(currentConfig) {
        mutableStateOf(currentConfig?.enableUltra4kMedia ?: true)
    }
    var enablePromptEnhancer by remember(currentConfig) {
        mutableStateOf(currentConfig?.enablePromptEnhancer ?: true)
    }
    var enableMultiAiChat by remember(currentConfig) {
        mutableStateOf(currentConfig?.enableMultiAiChat ?: true)
    }
    var enableHaptics by remember(currentConfig, activeHapticsEnabled) {
        mutableStateOf(activeHapticsEnabled)
    }

    var statusBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val parsedCode = latestVersionCode.trim().toIntOrNull()
    val versionValid = SemVerComparator.isValidSemVer(latestVersion)
    val minVersionValid = SemVerComparator.isValidSemVer(minimumRequiredVersion)
    val codeValid = parsedCode != null && parsedCode in 1..999_999
    val canPublish = !isBusy && versionValid && minVersionValid && codeValid

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("admin_update_console_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AdminPanelSettings,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "ओनर इन-ऐप अपडेट पब्लिश" else "Owner In-App Update Console",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = StudioSuccess,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = adminEmail,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioSuccess
                        )
                    }
                }
            }

            // Strictly Owner-Only Live Users & App Installs Counter
            if (ownerAnalytics != null) {
                OwnerLiveAnalyticsCard(
                    analytics = ownerAnalytics,
                    currentLanguage = currentLanguage
                )
            }

            // Direct In-App Delivery Banner (No Website Required)
            Surface(
                color = ElectricCyan.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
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
                        text = if (isHindi) {
                            "कोई वेबसाइट URL ज़रूरी नहीं — जैसे ही आप पब्लिश करेंगे, सभी यूज़र्स के फ़ोन में Samsung की तरह सीधे ऐप के अंदर डाउनलोड और इंस्टॉल होगा।"
                        } else {
                            "No website URL needed — once published, every user receives a Samsung-style Download & Install update directly inside Suyog AI Studio."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Live Deployment Status Summary
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isHindi) "लाइव सर्वर स्टेटस" else "Live In-App Update Server",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    if (currentConfig != null) {
                        Text(
                            text = "Published: v${currentConfig.latestVersion} (Build ${currentConfig.latestVersionCode}) · Min: v${currentConfig.minimumRequiredVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Status: ${currentConfig.deploymentStatus.labelEn} · Date: ${currentConfig.releaseDate.ifBlank { "—" }} · Force: ${if (currentConfig.forceUpdate) "ON" else "OFF"} · Alerts: ${if (currentConfig.notificationsEnabled) "ON" else "OFF"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "No central release published yet. Current app: v$installedVersionName (Build $installedVersionCode).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            statusBanner?.let { (msg, isSuccess) ->
                Surface(
                    color = if (isSuccess) StudioSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isSuccess) StudioSuccess.copy(alpha = 0.5f) else MaterialTheme.colorScheme.error
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSuccess) StudioSuccess else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Version & Build Code Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = latestVersion,
                    onValueChange = { latestVersion = it },
                    label = { Text("New Version") },
                    placeholder = { Text("1.3.1") },
                    isError = !versionValid,
                    supportingText = { if (!versionValid) Text("Use X.Y.Z") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_latest_version_input")
                )
                OutlinedTextField(
                    value = latestVersionCode,
                    onValueChange = { latestVersionCode = it.filter(Char::isDigit).take(6) },
                    label = { Text("Build Code") },
                    placeholder = { Text("5") },
                    isError = !codeValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.8f)
                        .testTag("admin_version_code_input")
                )
            }

            // Min Version & Release Date Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = minimumRequiredVersion,
                    onValueChange = { minimumRequiredVersion = it },
                    label = { Text("Min Required Ver") },
                    placeholder = { Text("1.3.0") },
                    isError = !minVersionValid,
                    supportingText = { if (!minVersionValid) Text("Use X.Y.Z") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_min_version_input")
                )
                OutlinedTextField(
                    value = releaseDate,
                    onValueChange = { releaseDate = it.take(40) },
                    label = { Text("Release Date") },
                    placeholder = { Text("2026-12-07") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_release_date_input")
                )
            }

            OutlinedTextField(
                value = releaseNotes,
                onValueChange = { releaseNotes = it.take(2000) },
                label = { Text("What's New / Features") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_release_notes_input")
            )

            OutlinedTextField(
                value = bugFixes,
                onValueChange = { bugFixes = it.take(2000) },
                label = { Text("Bug Fixes") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_bug_fixes_input")
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isHindi) "डिप्लॉयमेंट स्टेटस" else "Release Status",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf(
                        DeploymentStatus.LIVE,
                        DeploymentStatus.ROLLOUT,
                        DeploymentStatus.STAGING,
                        DeploymentStatus.PAUSED
                    ).forEach { status ->
                        FilterChip(
                            selected = deploymentStatus == status,
                            onClick = { deploymentStatus = status },
                            label = { Text(if (isHindi) status.labelHi else status.labelEn) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricCyan
                            ),
                            modifier = Modifier.testTag("admin_deploy_status_${status.wireValue.lowercase()}")
                        )
                    }
                }
            }

            // Live Theme, Smoothness & Feature Bundle delivered to every user on update
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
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
                            text = if (isHindi) {
                                "लाइव थीम, स्मूथनेस और फ़ीचर पैक (सभी यूज़र्स को मिलेगा)"
                            } else {
                                "Live Theme, Smoothness & Feature Pack (Sent to All Users)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = ElectricCyan
                        )
                    }

                    Text(
                        text = if (isHindi) "ऐप थीम चुनें" else "App Theme Delivered on Update",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        AppThemePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = selectedThemePreset == preset,
                                onClick = { selectedThemePreset = preset },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(preset.swatchHex))
                                    )
                                },
                                label = { Text(if (isHindi) preset.labelHi else preset.labelEn) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = ElectricCyan
                                ),
                                modifier = Modifier.testTag("admin_theme_${preset.wireValue.lowercase()}")
                            )
                        }
                    }

                    Text(
                        text = if (isHindi) "स्मूथनेस और 120Hz मोड" else "Smoothness & 120Hz Mode",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        AppSmoothnessMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedSmoothnessPreset == mode,
                                onClick = { selectedSmoothnessPreset = mode },
                                label = { Text(if (isHindi) mode.labelHi else mode.labelEn) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = ElectricCyan
                                ),
                                modifier = Modifier.testTag("admin_smooth_${mode.wireValue.lowercase()}")
                            )
                        }
                    }

                    AdminSwitchRow(
                        title = if (isHindi) "अनलिमिटेड AI चैट, फ़ोटो और वीडियो" else "Unlimited AI Chat, Photo & Video",
                        subtitle = if (isHindi) "सभी यूज़र्स को बिना किसी लिमिट के AI सुविधाएं दें" else "Unlock unlimited AI chat, photo & video for all users",
                        checked = enableUnlimitedAi,
                        onCheckedChange = { enableUnlimitedAi = it },
                        testTag = "admin_bundle_unlimited_switch"
                    )
                    AdminSwitchRow(
                        title = if (isHindi) "अल्ट्रा 4K फ़ोटो और वीडियो एक्सपोर्ट" else "Ultra 4K Photo & Video Engine",
                        subtitle = if (isHindi) "यूज़र्स के फ़ोन में 1K / 2K / 4K तेज़ जनरेशन ऑन रखें" else "Enable fast 1K / 2K / 4K photo & video rendering",
                        checked = enableUltra4kMedia,
                        onCheckedChange = { enableUltra4kMedia = it },
                        testTag = "admin_bundle_4k_switch"
                    )
                    AdminSwitchRow(
                        title = if (isHindi) "मल्टी-AI चैट + लाइव इंटरनेट सर्च" else "Multi-AI Chat + Live Internet Search",
                        subtitle = if (isHindi) "5 सेकंड में लाइव वेब से जवाब देने वाला चैटबॉट ऑन रखें" else "Keep 5-second live internet chatbot & all AI engines active",
                        checked = enableMultiAiChat,
                        onCheckedChange = { enableMultiAiChat = it },
                        testTag = "admin_bundle_multi_ai_switch"
                    )
                    AdminSwitchRow(
                        title = if (isHindi) "प्रॉम्प्ट एन्हांसर और हैप्टिक्स" else "Prompt Enhancer & Tactile Haptics",
                        subtitle = if (isHindi) "प्रॉम्प्ट स्टूडियो और स्मूथ टच वाइब्रेशन शामिल करें" else "Include Prompt Enhancer and smooth touch haptics",
                        checked = enablePromptEnhancer && enableHaptics,
                        onCheckedChange = { enabled ->
                            enablePromptEnhancer = enabled
                            enableHaptics = enabled
                        },
                        testTag = "admin_bundle_enhancer_haptics_switch"
                    )
                }
            }

            AdminSwitchRow(
                title = if (isHindi) "अपडेट उपलब्ध दिखाएं" else "Update Available",
                subtitle = if (isHindi) "पुराने वर्ज़न वाले सभी यूज़र्स को इन-ऐप अपडेट भेजें" else "Push this in-app update to users on older versions",
                checked = updateAvailable,
                onCheckedChange = { updateAvailable = it },
                testTag = "admin_update_available_switch"
            )
            AdminSwitchRow(
                title = if (isHindi) "अनिवार्य अपडेट (Force Update)" else "Force Update (Mandatory)",
                subtitle = if (isHindi) "यूज़र को ऐप आगे चलाने के लिए अपडेट इंस्टॉल करना ज़रूरी होगा" else "Require older versions to install this update before continuing",
                checked = forceUpdate,
                onCheckedChange = { forceUpdate = it },
                testTag = "admin_force_update_switch"
            )
            AdminSwitchRow(
                title = if (isHindi) "इन-ऐप अपडेट पॉपअप अलर्ट" else "In-App Update Popup Alert",
                subtitle = if (isHindi) "केवल ऐप के अंदर सभी यूज़र्स को ऑटो अपडेट पॉपअप दिखाएं" else "Show automatic update popup strictly inside the app for users",
                checked = notificationsEnabled,
                onCheckedChange = { notificationsEnabled = it },
                testTag = "admin_notifications_switch"
            )

            Button(
                onClick = {
                    statusBanner = null
                    val code = parsedCode ?: return@Button
                    onPublishRelease(
                        PublishReleaseRequest(
                            latestVersion = latestVersion.trim(),
                            latestVersionCode = code,
                            minimumRequiredVersion = minimumRequiredVersion.trim(),
                            releaseDate = releaseDate.trim().ifBlank { SemVerComparator.todayDateLabel() },
                            releaseNotes = releaseNotes.trim(),
                            bugFixes = bugFixes.trim(),
                            updateAvailable = updateAvailable,
                            forceUpdate = forceUpdate,
                            notificationsEnabled = notificationsEnabled,
                            deploymentStatus = deploymentStatus,
                            updateDeploymentUrl = "",
                            themePreset = selectedThemePreset.wireValue,
                            smoothnessPreset = selectedSmoothnessPreset.wireValue,
                            enableUnlimitedAi = enableUnlimitedAi,
                            enableUltra4kMedia = enableUltra4kMedia,
                            enablePromptEnhancer = enablePromptEnhancer,
                            enableMultiAiChat = enableMultiAiChat,
                            enableHaptics = enableHaptics
                        )
                    ) { msg, ok ->
                        statusBanner = msg to ok
                    }
                },
                enabled = canPublish,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_publish_release_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isHindi) "पब्लिश हो रहा है…" else "Publishing In-App Update…")
                } else {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isHindi) "सभी यूज़र्स को इन-ऐप अपडेट भेजें" else "Publish In-App Update to All Users")
                }
            }

            if (currentConfig?.canRollback == true) {
                OutlinedButton(
                    onClick = {
                        statusBanner = null
                        onRollbackRelease { msg, ok ->
                            statusBanner = msg to ok
                        }
                    },
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, StudioAmber),
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_rollback_release_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = StudioAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rollback to v${currentConfig.previousVersion} (Build ${currentConfig.previousVersionCode})",
                        color = StudioAmber
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun AdminSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
