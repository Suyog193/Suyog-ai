package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.GuestFeatureType
import com.example.data.local.GuestQuotaStatus
import com.example.data.model.AppLanguage
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KineticMagenta
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet

/**
 * Mandatory Google Sign-In upgrade gate displayed as soon as a Guest user hits
 * 8 AI Chat uses, 8 AI Photos, or 8 AI Videos. Prevents further guest generation
 * until Google Sign-In completes and reassures the user that all local guest
 * chats, photos, and videos will automatically sync to their Google account.
 */
@Composable
fun GuestLimitReachedDialog(
    quotaStatus: GuestQuotaStatus,
    triggeredFeature: GuestFeatureType?,
    currentLanguage: AppLanguage,
    isSigningIn: Boolean,
    errorMessage: String?,
    onContinueWithGoogle: () -> Unit
) {
    val isHindi = currentLanguage == AppLanguage.HINDI
    val maxedFeature = quotaStatus.reachedLimitFeature ?: triggeredFeature ?: GuestFeatureType.CHAT

    val featureLabel = when (maxedFeature) {
        GuestFeatureType.CHAT -> if (isHindi) "AI चैटबॉट" else "AI Chatbot"
        GuestFeatureType.PHOTO -> if (isHindi) "AI फ़ोटो जनरेटर" else "AI Photo Generator"
        GuestFeatureType.VIDEO -> if (isHindi) "AI वीडियो जनरेटर" else "AI Video Generator"
    }

    AlertDialog(
        onDismissRequest = { /* Hard gate: user must sign in with Google to continue */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        icon = {
            Surface(
                color = StudioViolet.copy(alpha = 0.18f),
                shape = CircleShape,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = if (isHindi) {
                    "गेस्ट मोड सीमा पूरी (8/8)"
                } else {
                    "Guest Limit Reached (8/8)"
                },
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("guest_limit_reached_dialog")
            ) {
                Text(
                    text = if (isHindi) {
                        "आपने गेस्ट मोड में $featureLabel के 8 फ्री उपयोग पूरे कर लिए हैं। आगे इस्तेमाल जारी रखने के लिए अभी Google से लॉगिन करें।"
                    } else {
                        "You have completed your 8 free Guest Mode uses on $featureLabel. Sign in with Google now to keep creating without limits."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                // Compact 3-feature quota summary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuotaMetricPill(
                        label = if (isHindi) "चैट" else "Chat",
                        used = quotaStatus.chatUses,
                        max = quotaStatus.maxUsesPerFeature,
                        modifier = Modifier.weight(1f)
                    )
                    QuotaMetricPill(
                        label = if (isHindi) "फ़ोटो" else "Photo",
                        used = quotaStatus.photoUses,
                        max = quotaStatus.maxUsesPerFeature,
                        modifier = Modifier.weight(1f)
                    )
                    QuotaMetricPill(
                        label = if (isHindi) "वीडियो" else "Video",
                        used = quotaStatus.videoUses,
                        max = quotaStatus.maxUsesPerFeature,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Auto cloud-sync reassurance card
                Surface(
                    color = StudioSuccess.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudSync,
                            contentDescription = null,
                            tint = StudioSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isHindi) {
                                "आपकी पूरी गेस्ट हिस्ट्री (चैट, फ़ोटो और वीडियो) अपने आप आपकी Google ID में सिंक होकर दिखेगी — जिसे आप फिर से देख, इस्तेमाल और एडिट कर सकते हैं।"
                            } else {
                                "Your entire Guest history (chats, photos & videos) will automatically sync into your Google account so you can view, reuse, and edit everything."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onContinueWithGoogle,
                enabled = !isSigningIn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("guest_gate_google_signin_button")
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "Google से साइन-इन हो रहा है…" else "Signing in with Google…"
                    )
                } else {
                    Text(
                        text = if (isHindi) "Google से लॉगिन करें और हिस्ट्री सिंक करें" else "Continue with Google & Sync History",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    )
}

@Composable
fun QuotaMetricPill(
    label: String,
    used: Int,
    max: Int,
    modifier: Modifier = Modifier
) {
    val exhausted = used >= max
    val accent = if (exhausted) KineticMagenta else ElectricCyan
    Surface(
        color = accent.copy(alpha = if (exhausted) 0.18f else 0.10f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${used.coerceAtMost(max)}/$max",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}
