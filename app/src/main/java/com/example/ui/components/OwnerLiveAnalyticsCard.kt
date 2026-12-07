package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.repository.OwnerAppAnalytics
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet

/**
 * Strictly Owner-Only Real-Time App Installs & Live Active Users Dashboard Card.
 * Rendered ONLY when `isOwnerAdmin == true` (verified `suyogssawant15@gmail.com`).
 */
@Composable
fun OwnerLiveAnalyticsCard(
    analytics: OwnerAppAnalytics,
    currentLanguage: AppLanguage,
    modifier: Modifier = Modifier
) {
    val isHindi = currentLanguage == AppLanguage.HINDI

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner_live_analytics_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(StudioSuccess)
                    )
                    Text(
                        text = if (isHindi) "ओनर लाइव यूज़र स्टैट्स" else "Owner Live User Analytics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = StudioSuccess
                    )
                }
                Surface(
                    color = StudioSuccess.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (isHindi) "LIVE" else "LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioSuccess,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (analytics.isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = StudioSuccess
                    )
                    Text(
                        text = if (isHindi) "लाइव यूज़र्स का डेटा लोड हो रहा है…" else "Syncing live install & active user count…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (analytics.errorMessage != null) {
                Text(
                    text = analytics.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OwnerMetricTile(
                        icon = Icons.Filled.PhoneAndroid,
                        accent = ElectricCyan,
                        value = analytics.totalInstalledUsers.toString(),
                        label = if (isHindi) "कुल ऐप यूज़र्स" else "Total Users",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("owner_metric_total_installs")
                    )
                    OwnerMetricTile(
                        icon = Icons.Filled.Sensors,
                        accent = StudioSuccess,
                        value = analytics.activeNowUsers.toString(),
                        label = if (isHindi) "अभी लाइव एक्टिव" else "Active Now",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("owner_metric_active_now")
                    )
                    OwnerMetricTile(
                        icon = Icons.Filled.Groups,
                        accent = StudioViolet,
                        value = analytics.activeTodayUsers.toString(),
                        label = if (isHindi) "आज एक्टिव (24h)" else "Active 24h",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("owner_metric_active_today")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OwnerMetricTile(
                        icon = Icons.Filled.NotificationsActive,
                        accent = StudioSuccess,
                        value = analytics.notificationsEnabledUsers.toString(),
                        label = if (isHindi) "नोटिफ़िकेशन ON यूज़र्स" else "Notifications ON",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("owner_metric_notifications_on")
                    )
                    OwnerMetricTile(
                        icon = Icons.Filled.SystemUpdateAlt,
                        accent = ElectricCyan,
                        value = analytics.latestVersionUsers.toString(),
                        label = if (analytics.latestVersionLabel.isNotBlank()) {
                            if (isHindi) "अपडेटेड (v${analytics.latestVersionLabel})" else "On v${analytics.latestVersionLabel}"
                        } else {
                            if (isHindi) "लेटेस्ट वर्ज़न पर" else "On Latest Ver"
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("owner_metric_latest_version")
                    )
                }

                Text(
                    text = if (isHindi) {
                        "नोटिफ़िकेशन ON करते ही यूज़र काउंट होता है · Google: ${analytics.signedInUsers} · गेस्ट: ${analytics.guestUsers} · सिर्फ़ ओनर"
                    } else {
                        "Counted live when user enables Notifications · Google: ${analytics.signedInUsers} · Guest: ${analytics.guestUsers} · Owner only"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OwnerMetricTile(
    icon: ImageVector,
    accent: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
