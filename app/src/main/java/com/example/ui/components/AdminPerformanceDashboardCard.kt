package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ai.intelligence.AiGenerationRouter
import com.example.data.ai.intelligence.LatencyStats
import com.example.data.ai.intelligence.PerformanceTelemetryTracker
import com.example.data.model.AppLanguage
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioSuccess
import java.util.Locale

/**
 * MODULE 6: Owner/Admin Real Performance Monitoring Dashboard.
 *
 * Displays genuine runtime metrics measured by [PerformanceTelemetryTracker] and
 * [AiGenerationRouter] — never fabricates or pre-fills target latencies as measured data.
 */
@Composable
fun AdminPerformanceDashboardCard(
    currentLanguage: AppLanguage,
    modifier: Modifier = Modifier
) {
    val snapshot by PerformanceTelemetryTracker.metrics.collectAsStateWithLifecycle()
    val providerHealth = AiGenerationRouter.snapshotAllProviderHealth()
    val isHindi = currentLanguage == AppLanguage.HINDI

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_performance_dashboard_card")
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) {
                            "एडमिन लाइव परफॉर्मेंस मॉनिटर (असली डेटा)"
                        } else {
                            "Admin Performance Telemetry (Real Measured)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = ElectricCyan
                    )
                    Text(
                        text = if (snapshot.totalRequests == 0) {
                            if (isHindi) "अभी कोई रिक्वेस्ट नहीं चली — चैट/फ़ोटो/वीडियो चलाते ही असली लेटेंसी दिखेगी"
                            else "No calls recorded in this session yet — real timings populate live"
                        } else {
                            "${snapshot.totalRequests} calls · ${snapshot.generationSuccessRatePercent}% success · ${snapshot.apiFailureRatePercent}% fail · ${snapshot.providerFallbackRatePercent}% fallback · ${snapshot.totalRetries} retries"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Core Latency Grid (Row 1: Chat TTFT + Chat Total)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "Chat 1st Token",
                    value = formatLatency(snapshot.chatFirstToken),
                    sub = if (snapshot.chatFirstToken.sampleCount > 0) "p50 ${formatMs(snapshot.chatFirstToken.p50Ms)}" else "No runs",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Chat Total",
                    value = formatLatency(snapshot.chatTotalResponse),
                    sub = if (snapshot.chatTotalResponse.sampleCount > 0) "last ${formatMs(snapshot.chatTotalResponse.lastMs)}" else "No runs",
                    modifier = Modifier.weight(1f)
                )
            }

            // Core Latency Grid (Row 2: Image Gen + Video Job + Queue Wait)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "Image Gen",
                    value = formatLatency(snapshot.imageGeneration),
                    sub = if (snapshot.imageGeneration.sampleCount > 0) "${snapshot.imageGeneration.sampleCount} runs" else "No runs",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Video Job",
                    value = formatLatency(snapshot.videoCompletion),
                    sub = if (snapshot.videoCompletion.sampleCount > 0) "${snapshot.videoCompletion.sampleCount} runs" else "No runs",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Queue Wait",
                    value = formatLatency(snapshot.queueWait),
                    sub = if (snapshot.queueWait.sampleCount > 0) "avg wait" else "No runs",
                    modifier = Modifier.weight(1f)
                )
            }

            // Per-Provider Measured Latency Breakdown
            if (snapshot.providerStats.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Provider Latency & Reliability",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    snapshot.providerStats.take(4).forEach { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = p.providerName.take(28),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${formatMs(p.avgLatencyMs)} · ${p.successRatePercent}% (${p.totalCalls})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (p.successRatePercent >= 80) StudioSuccess else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Live Router Provider Health Summary
            val healthyCount = providerHealth.count { it.isConfigured && it.status.name == "HEALTHY" }
            val configuredCount = providerHealth.count { it.isConfigured }
            Text(
                text = "AI Router Health: $healthyCount/$configuredCount configured providers healthy",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ElectricCyan,
                maxLines = 1
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

private fun formatLatency(stats: LatencyStats): String {
    if (stats.sampleCount <= 0) return "—"
    return formatMs(stats.avgMs)
}

private fun formatMs(ms: Long): String {
    return if (ms < 1000L) {
        "${ms}ms"
    } else {
        String.format(Locale.US, "%.2fs", ms / 1000.0)
    }
}
