package com.example.ui.components

import android.os.Build
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppThemePreset
import com.example.ui.i18n.LocalStudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KineticMagenta
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet
import com.example.update.DeploymentStatus
import com.example.update.SemVerComparator
import com.example.update.SoftwareUpdateUiState

/**
 * Samsung One UI–style 100% In-App Software Update sheet.
 *
 * All checking, downloading, verifying, and installing happens strictly inside Suyog AI Studio —
 * with zero external websites or browser redirects.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoftwareUpdateSheet(
    updateState: SoftwareUpdateUiState,
    installedVersionName: String,
    installedVersionCode: Int,
    currentLanguage: AppLanguage,
    autoCheckUpdates: Boolean,
    notificationsEnabled: Boolean = true,
    isOwnerAdmin: Boolean = false,
    justUpdatedMessage: String? = null,
    onToggleAutoCheck: (Boolean) -> Unit,
    onRequestEnableNotifications: () -> Unit = {},
    onCheckNow: () -> Unit,
    onStartUpdate: () -> Unit,
    onInstallNow: () -> Unit,
    onOpenAdminConsole: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalStudioStrings.current
    val isHindi = currentLanguage == AppLanguage.HINDI
    val isInstalling = updateState is SoftwareUpdateUiState.Installing
    val centralConfig = updateState.centralConfig

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !isInstalling }
    )

    val latestAvailableLabel = when (updateState) {
        is SoftwareUpdateUiState.UpdateAvailable ->
            "v${updateState.latestVersionName} (Build ${updateState.availableVersionCode})"
        is SoftwareUpdateUiState.Downloading ->
            if (updateState.targetVersionName.isNotBlank()) {
                "v${updateState.targetVersionName} (Build ${updateState.targetVersionCode})"
            } else {
                "v$installedVersionName (Build $installedVersionCode)"
            }
        is SoftwareUpdateUiState.ReadyToInstall ->
            if (updateState.targetVersionName.isNotBlank()) {
                "v${updateState.targetVersionName} (Build ${updateState.targetVersionCode})"
            } else {
                "v$installedVersionName (Build $installedVersionCode)"
            }
        is SoftwareUpdateUiState.Installing ->
            "v${updateState.targetVersionName} (Build ${updateState.targetVersionCode})"
        else -> centralConfig?.let {
            "v${it.latestVersion} (Build ${it.latestVersionCode})"
        } ?: "v$installedVersionName (Build $installedVersionCode)"
    }

    val releaseDateLabel = when (updateState) {
        is SoftwareUpdateUiState.UpdateAvailable -> updateState.releaseDate
        is SoftwareUpdateUiState.ReadyToInstall -> updateState.releaseDate
        else -> centralConfig?.releaseDate.orEmpty()
    }.ifBlank { SemVerComparator.todayDateLabel() }

    val dynamicReleaseNotes = when (updateState) {
        is SoftwareUpdateUiState.UpdateAvailable -> updateState.releaseNotes
        is SoftwareUpdateUiState.ReadyToInstall -> updateState.releaseNotes
        else -> centralConfig?.releaseNotes.orEmpty()
    }.ifBlank { strings.releaseNotesSummary }

    val dynamicBugFixes = when (updateState) {
        is SoftwareUpdateUiState.UpdateAvailable -> updateState.bugFixes
        is SoftwareUpdateUiState.ReadyToInstall -> updateState.bugFixes
        else -> centralConfig?.bugFixes.orEmpty()
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isInstalling) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 8.dp)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
                .testTag("software_update_sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Samsung One UI–style Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isHindi) "सॉफ़्टवेयर अपडेट" else "Software update",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isHindi) "SUYOG AI STUDIO · इन-ऐप अपडेट" else "SUYOG AI STUDIO · Direct In-App Update",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
                SuyogSymbolIcon(size = 28.dp, contentDescription = null)
            }

            // Samsung One UI–style Animated Status & Progress Ring
            SoftwareUpdateStatusOrb(updateState = updateState)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val headline = when (updateState) {
                    is SoftwareUpdateUiState.Checking ->
                        if (isHindi) "अपडेट चेक हो रहे हैं…" else "Checking for updates…"

                    is SoftwareUpdateUiState.UpdateAvailable ->
                        if (updateState.isMandatoryUpdate) {
                            if (isHindi) "अनिवार्य अपडेट उपलब्ध है" else "Important update available"
                        } else {
                            if (isHindi) "नया सॉफ्टवेयर अपडेट उपलब्ध है" else "Software update available"
                        }

                    is SoftwareUpdateUiState.Downloading -> {
                        val pct = (updateState.progressFraction * 100).toInt().coerceIn(0, 100)
                        if (isHindi) "अपडेट डाउनलोड हो रहा है… $pct%" else "Downloading update… $pct%"
                    }

                    is SoftwareUpdateUiState.ReadyToInstall ->
                        if (isHindi) "अपडेट इंस्टॉल के लिए तैयार है" else "Update ready to install"

                    is SoftwareUpdateUiState.Installing -> {
                        val pct = (updateState.progressFraction * 100).toInt().coerceIn(0, 100)
                        if (isHindi) "अपडेट इंस्टॉल हो रहा है… $pct%" else "Installing update… $pct%"
                    }

                    is SoftwareUpdateUiState.Error ->
                        if (isHindi) "अपडेट चेक पूरा नहीं हुआ" else "Couldn't check for updates"

                    is SoftwareUpdateUiState.UpToDate,
                    is SoftwareUpdateUiState.Idle ->
                        if (isHindi) "आपका सॉफ्टवेयर अप-टू-डेट है" else "Your software is up to date"
                }

                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (isHindi) {
                        "वर्तमान वर्ज़न: v$installedVersionName (Build $installedVersionCode)"
                    } else {
                        "Current version: v$installedVersionName (Build $installedVersionCode)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan,
                    textAlign = TextAlign.Center
                )

                val lastCheckedMs = when (updateState) {
                    is SoftwareUpdateUiState.Idle -> updateState.lastCheckedEpochMs
                    is SoftwareUpdateUiState.UpToDate -> updateState.lastCheckedEpochMs
                    is SoftwareUpdateUiState.UpdateAvailable -> updateState.lastCheckedEpochMs
                    is SoftwareUpdateUiState.Error -> updateState.lastCheckedEpochMs
                    else -> 0L
                }
                if (lastCheckedMs > 0L) {
                    val exactDateTime = SemVerComparator.formatDateTime(lastCheckedMs)
                    val relative = DateUtils.getRelativeTimeSpanString(
                        lastCheckedMs,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS
                    )
                    Text(
                        text = if (isHindi) "आखिरी जांच: $exactDateTime ($relative)" else "Last checked on $exactDateTime ($relative)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (!notificationsEnabled) {
                Surface(
                    color = ElectricCyan.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "अपडेट नोटिफ़िकेशन ऑन करें" else "Turn on Update Notifications",
                                style = MaterialTheme.typography.titleSmall,
                                color = ElectricCyan
                            )
                            Text(
                                text = if (isHindi) {
                                    "आने वाले सभी नए थीम, स्मूथनेस और फ़ीचर अपडेट तुरंत पाने के लिए नोटिफ़िकेशन ऑन करें।"
                                } else {
                                    "Enable mobile notifications to get every future theme, smoothness & feature update immediately."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onRequestEnableNotifications,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.testTag("software_update_enable_notifications_button")
                        ) {
                            Text(if (isHindi) "ऑन करें" else "Enable")
                        }
                    }
                }
            }

            if (!justUpdatedMessage.isNullOrBlank()) {
                Surface(
                    color = StudioSuccess.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = StudioSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = justUpdatedMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Live Stage & Progress Indicator (Samsung One UI Style)
            when (updateState) {
                is SoftwareUpdateUiState.Checking -> {
                    LinearProgressIndicator(
                        color = ElectricCyan,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                }

                is SoftwareUpdateUiState.Downloading -> {
                    val animatedProgress by animateFloatAsState(
                        targetValue = updateState.progressFraction.coerceIn(0.03f, 1f),
                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                        label = "in_app_download_progress"
                    )
                    Surface(
                        color = ElectricCyan.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isHindi) updateState.stageTitleHi else updateState.stageTitleEn,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                color = ElectricCyan,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isHindi) "ऐप के अंदर डाउनलोड हो रहा है" else "Downloading inside app",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (updateState.totalBytes > 0L) {
                                        val mbDown = updateState.bytesDownloaded / (1024f * 1024f)
                                        val mbTotal = updateState.totalBytes / (1024f * 1024f)
                                        String.format(Locale.US, "%.1f MB / %.1f MB", mbDown, mbTotal)
                                    } else {
                                        "${(animatedProgress * 100).toInt()}%"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                is SoftwareUpdateUiState.Installing -> {
                    val animatedProgress by animateFloatAsState(
                        targetValue = updateState.progressFraction.coerceIn(0.05f, 1f),
                        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                        label = "in_app_install_progress"
                    )
                    Surface(
                        color = StudioSuccess.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isHindi) updateState.stageTitleHi else updateState.stageTitleEn,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = StudioSuccess
                            )
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                color = StudioSuccess,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Text(
                                text = if (isHindi) {
                                    "कृपया ऐप बंद न करें — अपडेट पूरा होते ही ऐप अपने-आप रीस्टार्ट होगा।"
                                } else {
                                    "Please don't close the app — Suyog AI Studio will smoothly restart once complete."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is SoftwareUpdateUiState.ReadyToInstall -> {
                    Surface(
                        color = StudioSuccess.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.50f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = StudioSuccess,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (isHindi) {
                                    "v${updateState.targetVersionName} डाउनलोड और वेरीफाई हो चुका है। 'Install now' पर टैप करें — आपकी चैट, फ़ोटो और वीडियो 100% सुरक्षित रहेंगे।"
                                } else {
                                    "v${updateState.targetVersionName} is downloaded and verified. Tap 'Install now' to apply inside the app — your chats, photos, and videos stay 100% safe."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is SoftwareUpdateUiState.UpdateAvailable -> {
                    val accent = if (updateState.isMandatoryUpdate) KineticMagenta else ElectricCyan
                    Surface(
                        color = accent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (updateState.isMandatoryUpdate) {
                                    if (isHindi) {
                                        "वर्ज़न ${updateState.latestVersionName} ज़रूरी है। ऐप के अंदर ही तुरंत डाउनलोड और इंस्टॉल करें — कोई वेबसाइट नहीं खुलेगी।"
                                    } else {
                                        "Version ${updateState.latestVersionName} is required. Download and install directly inside the app — no website needed."
                                    }
                                } else {
                                    if (isHindi) {
                                        "नया वर्ज़न ${updateState.latestVersionName} तैयार है। बिना किसी वेबसाइट के सीधे ऐप में डाउनलोड और इंस्टॉल करें।"
                                    } else {
                                        "Version ${updateState.latestVersionName} is ready. Download and install directly inside Suyog AI Studio with zero data loss."
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is SoftwareUpdateUiState.UpToDate -> {
                    Surface(
                        color = StudioSuccess.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isHindi) {
                                "आप नवीनतम v$installedVersionName वर्ज़न पर हैं। जब भी नया अपडेट आएगा, वह सीधे इसी ऐप के अंदर डाउनलोड और इंस्टॉल होगा।"
                            } else {
                                "You're running the latest v$installedVersionName release. Whenever a new update is published, it downloads and installs right inside this app."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                is SoftwareUpdateUiState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = updateState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                else -> Unit
            }

            // Primary Samsung One UI–style Action Buttons (Zero External Website Links)
            when (updateState) {
                is SoftwareUpdateUiState.UpdateAvailable -> {
                    Button(
                        onClick = onStartUpdate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (updateState.isMandatoryUpdate) KineticMagenta else ElectricCyan,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("software_update_download_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "डाउनलोड और इंस्टॉल करें" else "Download and install",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckNow,
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("software_update_recheck_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "फिर से जांचें" else "Check again")
                    }
                }

                is SoftwareUpdateUiState.ReadyToInstall -> {
                    Button(
                        onClick = onInstallNow,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioSuccess,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("software_update_restart_button")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "अभी इंस्टॉल करें" else "Install now",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (!updateState.isMandatoryUpdate) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("software_update_install_later_button")
                        ) {
                            Text(if (isHindi) "बाद में" else "Later")
                        }
                    }
                }

                is SoftwareUpdateUiState.Downloading,
                is SoftwareUpdateUiState.Installing -> {
                    // Active in-app operation — keep UI focused like Samsung One UI
                }

                else -> {
                    Button(
                        onClick = onCheckNow,
                        enabled = updateState !is SoftwareUpdateUiState.Checking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("software_update_check_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (updateState is SoftwareUpdateUiState.Checking) {
                                if (isHindi) "अपडेट चेक हो रहे हैं…" else "Checking for updates…"
                            } else {
                                if (isHindi) "डाउनलोड और इंस्टॉल (चेक करें)" else "Download and install"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Samsung One UI–style Software Information Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "ऑटो अपडेट चेक" else "Auto download & check",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isHindi) {
                                    "ऐप खुलते ही नए अपडेट की अपने-आप जांच करें"
                                } else {
                                    "Check automatically for new updates inside the app"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoCheckUpdates,
                            onCheckedChange = onToggleAutoCheck,
                            modifier = Modifier.testTag("software_update_auto_check_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    val statusLabel = when (updateState) {
                        is SoftwareUpdateUiState.Checking -> if (isHindi) "जांच हो रही है…" else "Checking…"
                        is SoftwareUpdateUiState.UpdateAvailable -> if (updateState.isMandatoryUpdate) {
                            if (isHindi) "अनिवार्य अपडेट उपलब्ध" else "Important Update Available"
                        } else {
                            if (isHindi) "नया अपडेट उपलब्ध" else "Update Available"
                        }
                        is SoftwareUpdateUiState.Downloading -> "${(updateState.progressFraction * 100).toInt()}% Downloading"
                        is SoftwareUpdateUiState.ReadyToInstall -> if (isHindi) "इंस्टॉल के लिए तैयार" else "Ready to Install"
                        is SoftwareUpdateUiState.Installing -> "${(updateState.progressFraction * 100).toInt()}% Installing"
                        is SoftwareUpdateUiState.Error -> if (isHindi) "कनेक्शन त्रुटि" else "Check Interrupted"
                        is SoftwareUpdateUiState.UpToDate,
                        is SoftwareUpdateUiState.Idle -> if (isHindi) "अप-टू-डेट" else "Up to Date"
                    }
                    val deploymentStatus = centralConfig?.deploymentStatus ?: DeploymentStatus.LIVE

                    UpdateInfoRow(
                        label = if (isHindi) "अपडेट मोड" else "Update Channel",
                        value = if (isHindi) "इन-ऐप डायरेक्ट (कोई वेबसाइट नहीं)" else "In-App Direct (No Website)"
                    )
                    UpdateInfoRow(
                        label = if (isHindi) "स्टेटस" else "Status",
                        value = statusLabel
                    )
                    UpdateInfoRow(
                        label = if (isHindi) "रिलीज़ चैनल" else "Release Track",
                        value = if (isHindi) deploymentStatus.labelHi else deploymentStatus.labelEn
                    )
                    UpdateInfoRow(
                        label = if (isHindi) "वर्तमान वर्ज़न" else "Current Version",
                        value = "v$installedVersionName (Build $installedVersionCode)"
                    )
                    UpdateInfoRow(
                        label = if (isHindi) "लेटेस्ट वर्ज़न" else "Latest Version",
                        value = latestAvailableLabel
                    )
                    UpdateInfoRow(
                        label = if (isHindi) "रिलीज़ तारीख" else "Release Date",
                        value = releaseDateLabel
                    )
                    UpdateInfoRow(
                        label = if (isHindi) "Android वर्ज़न" else "Android Version",
                        value = "Android ${Build.VERSION.RELEASE} (Supported 7.0 – 19+)"
                    )
                }
            }

            // What's New / Release Notes & Bug Fixes Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, StudioViolet.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SuyogSymbolIcon(
                            size = 18.dp,
                            contentDescription = null
                        )
                        Text(
                            text = if (isHindi) "इस अपडेट में क्या नया है" else "What's new in this update",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    if (centralConfig != null) {
                        val bundledTheme = AppThemePreset.fromWire(centralConfig.themePreset)
                        val bundledSmooth = AppSmoothnessMode.fromWire(centralConfig.smoothnessPreset)
                        val activeFeatures = buildList {
                            add(if (isHindi) "थीम: ${bundledTheme.labelHi}" else "Theme: ${bundledTheme.labelEn}")
                            add(if (isHindi) "स्मूथनेस: ${bundledSmooth.labelHi}" else "Smoothness: ${bundledSmooth.labelEn}")
                            if (centralConfig.enableUnlimitedAi) add(if (isHindi) "अनलिमिटेड AI" else "Unlimited AI")
                            if (centralConfig.enableUltra4kMedia) add("4K Media")
                            if (centralConfig.enableMultiAiChat) add(if (isHindi) "5s लाइव इंटरनेट चैट" else "5s Live Web Chat")
                        }
                        Text(
                            text = activeFeatures.joinToString("  •  "),
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = dynamicReleaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (dynamicBugFixes.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = if (isHindi) "बग फ़िक्स और सुधार" else "Bug fixes & stability",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioSuccess
                        )
                        Text(
                            text = dynamicBugFixes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Strictly Owner-Only Publish Console Entry (Hidden from all other users & guests)
            if (isOwnerAdmin && !isInstalling) {
                OutlinedButton(
                    onClick = onOpenAdminConsole,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("software_update_admin_console_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AdminPanelSettings,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "अपडेट पब्लिश करें (सिर्फ़ ओनर)" else "Publish In-App Update (Owner Only)",
                        color = ElectricCyan
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SoftwareUpdateStatusOrb(updateState: SoftwareUpdateUiState) {
    val isPulsing = updateState is SoftwareUpdateUiState.Checking ||
        updateState is SoftwareUpdateUiState.UpdateAvailable

    val determinateProgress: Float? = when (updateState) {
        is SoftwareUpdateUiState.Downloading -> updateState.progressFraction.coerceIn(0f, 1f)
        is SoftwareUpdateUiState.Installing -> updateState.progressFraction.coerceIn(0f, 1f)
        else -> null
    }
    val smoothProgress by animateFloatAsState(
        targetValue = determinateProgress ?: 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "orb_determinate_progress"
    )

    val transition = rememberInfiniteTransition(label = "update_orb_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_ring_progress"
    )

    val ringColor = when (updateState) {
        is SoftwareUpdateUiState.Error -> KineticMagenta
        is SoftwareUpdateUiState.UpdateAvailable ->
            if (updateState.isMandatoryUpdate) KineticMagenta else ElectricCyan
        is SoftwareUpdateUiState.Downloading,
        is SoftwareUpdateUiState.Checking -> ElectricCyan
        is SoftwareUpdateUiState.Installing,
        is SoftwareUpdateUiState.ReadyToInstall,
        is SoftwareUpdateUiState.UpToDate,
        is SoftwareUpdateUiState.Idle -> StudioSuccess
    }

    val iconVector = when (updateState) {
        is SoftwareUpdateUiState.Error -> Icons.Filled.ErrorOutline
        is SoftwareUpdateUiState.UpdateAvailable,
        is SoftwareUpdateUiState.Downloading,
        is SoftwareUpdateUiState.Checking -> Icons.Filled.SystemUpdate
        is SoftwareUpdateUiState.ReadyToInstall,
        is SoftwareUpdateUiState.Installing -> Icons.Filled.RestartAlt
        is SoftwareUpdateUiState.UpToDate,
        is SoftwareUpdateUiState.Idle -> Icons.Filled.CheckCircle
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(104.dp)
    ) {
        Canvas(modifier = Modifier.size(104.dp)) {
            val maxRadius = size.minDimension / 2f
            val strokePx = 4.dp.toPx()
            if (determinateProgress != null) {
                val inset = strokePx + 6.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                drawArc(
                    color = ringColor.copy(alpha = 0.18f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * smoothProgress.coerceIn(0.03f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            } else {
                if (isPulsing) {
                    val r1 = maxRadius * (0.55f + 0.45f * pulse)
                    drawCircle(
                        color = ringColor.copy(alpha = (1f - pulse) * 0.55f),
                        radius = r1,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                drawCircle(
                    color = ringColor.copy(alpha = 0.25f),
                    radius = maxRadius * 0.72f,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
        Surface(
            color = ringColor.copy(alpha = 0.16f),
            shape = CircleShape,
            border = BorderStroke(1.5.dp, ringColor.copy(alpha = 0.65f)),
            modifier = Modifier.size(66.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (determinateProgress != null) {
                    Text(
                        text = "${(smoothProgress * 100).toInt().coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ringColor
                    )
                } else {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = null,
                        tint = ringColor,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
