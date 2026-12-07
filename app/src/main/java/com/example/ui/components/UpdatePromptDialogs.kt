package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.SecurityUpdateWarning
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.model.AppLanguage
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KineticMagenta
import com.example.ui.theme.StudioSuccess
import com.example.update.SoftwareUpdateUiState

/**
 * User-facing update prompt for both Optional ("Later" allowed) and Mandatory Force Updates.
 * Only shown when the user is NOT in the middle of an active AI generation, chat stream, or download.
 */
@Composable
fun SoftwareUpdateNotificationDialog(
    update: SoftwareUpdateUiState.UpdateAvailable,
    installedVersionName: String,
    currentLanguage: AppLanguage,
    isOwnerAdmin: Boolean,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    onOpenAdminConsole: () -> Unit
) {
    val isHindi = currentLanguage == AppLanguage.HINDI
    val isMandatory = update.isMandatoryUpdate

    AlertDialog(
        onDismissRequest = {
            if (!isMandatory) onLater()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isMandatory,
            dismissOnClickOutside = !isMandatory
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        icon = {
            Icon(
                imageVector = if (isMandatory) Icons.Filled.SecurityUpdateWarning else Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = if (isMandatory) KineticMagenta else ElectricCyan,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (isMandatory) {
                    if (isHindi) "अनिवार्य SUYOG AI STUDIO अपडेट" else "Important SUYOG AI STUDIO Update"
                } else {
                    if (isHindi) "नया सॉफ्टवेयर अपडेट उपलब्ध है" else "Software update available"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = (if (isMandatory) KineticMagenta else ElectricCyan).copy(alpha = 0.14f),
                    border = BorderStroke(
                        1.dp,
                        (if (isMandatory) KineticMagenta else ElectricCyan).copy(alpha = 0.45f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Version ${update.latestVersionName} (Build ${update.availableVersionCode})",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isMandatory) KineticMagenta else ElectricCyan
                        )
                        Text(
                            text = "Installed: v$installedVersionName" +
                                if (update.releaseDate.isNotBlank()) " · Released ${update.releaseDate}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = if (isMandatory) {
                        if (isHindi) {
                            "यह अपडेट सीधा इसी ऐप के अंदर डाउनलोड और इंस्टॉल होगा (कोई वेबसाइट नहीं खुलेगी)। आपकी सभी चैट, फ़ोटो और वीडियो सुरक्षित रहेंगे।"
                        } else {
                            "This update downloads and installs directly inside Suyog AI Studio (no website). All your chats, photos, and videos stay safely preserved."
                        }
                    } else {
                        if (isHindi) {
                            "बिना किसी वेबसाइट के सीधे ऐप के अंदर नया अपडेट डाउनलोड और इंस्टॉल करें।"
                        } else {
                            "Download and install directly inside Suyog AI Studio — no external website needed."
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (update.releaseNotes.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SuyogSymbolIcon(
                                size = 16.dp,
                                contentDescription = null
                            )
                            Text(
                                text = if (isHindi) "नए फीचर्स" else "What's new",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan
                            )
                        }
                        Text(
                            text = update.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (update.bugFixes.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isHindi) "बग फ़िक्स" else "Bug fixes",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioSuccess
                        )
                        Text(
                            text = update.bugFixes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isMandatory && isOwnerAdmin) {
                    OutlinedButton(
                        onClick = onOpenAdminConsole,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mandatory_update_admin_override_button")
                    ) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Owner Console (Manage / Rollback)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateNow,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isMandatory) KineticMagenta else ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("update_prompt_update_now_button")
            ) {
                Text(if (isHindi) "डाउनलोड और इंस्टॉल" else "Download & install")
            }
        },
        dismissButton = if (!isMandatory) {
            {
                TextButton(
                    onClick = onLater,
                    modifier = Modifier.testTag("update_prompt_later_button")
                ) {
                    Text(if (isHindi) "बाद में" else "Later")
                }
            }
        } else null
    )
}
