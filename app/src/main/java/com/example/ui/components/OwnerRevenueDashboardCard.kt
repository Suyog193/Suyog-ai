package com.example.ui.components

import android.content.Intent
import androidx.core.net.toUri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.billing.BillingRevenueMath
import com.example.billing.StudioPlanCatalog
import com.example.data.model.AppLanguage
import com.example.data.repository.OwnerAppAnalytics
import com.example.data.repository.OwnerRevenueSummary
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet

private const val PLAY_CONSOLE_PAYOUTS_URL = "https://play.google.com/console"

/**
 * Strictly Owner-Only Verified Revenue & Usage Dashboard.
 *
 * - Visible ONLY to the verified app owner (`suyogssawant15@gmail.com`) and backed by
 *   zero-trust Firestore security rules (`/billingOrders` readable exclusively by owner).
 * - Displays ONLY real verified Google Play Billing orders & INR totals (never simulated cash).
 * - Links directly to Google Play Console for official bank payout settlement.
 */
@Composable
fun OwnerRevenueDashboardCard(
    revenue: OwnerRevenueSummary?,
    analytics: OwnerAppAnalytics?,
    currentLanguage: AppLanguage,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val isHindi = currentLanguage == AppLanguage.HINDI
    val summary = revenue ?: OwnerRevenueSummary(isLoading = false)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, StudioAmber.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_revenue_dashboard_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.CurrencyRupee,
                    contentDescription = null,
                    tint = StudioAmber,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) {
                            "ओनर रेवेन्यू और ऑर्डर डैशबोर्ड"
                        } else {
                            "Owner Revenue & Orders Dashboard"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = StudioAmber
                    )
                    Text(
                        text = if (isHindi) {
                            "सत्यापित Google Play खरीदारी · असली INR लेजर"
                        } else {
                            "Verified Google Play purchases · Real INR ledger"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (summary.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = StudioAmber
                    )
                } else {
                    Surface(
                        color = StudioSuccess.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = StudioSuccess,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "OWNER",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioSuccess,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (summary.errorMessage != null) {
                Text(
                    text = summary.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Primary INR Revenue Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RevenueMetricTile(
                    label = if (isHindi) "कुल सत्यापित आय" else "Verified Gross",
                    value = BillingRevenueMath.formatInrFromPaise(summary.grossRevenueInrPaise),
                    accent = StudioSuccess,
                    modifier = Modifier.weight(1f)
                )
                RevenueMetricTile(
                    label = if (isHindi) "अनुमानित नेट पेआउट (85%)" else "Est. Net Payout (85%)",
                    value = BillingRevenueMath.formatInrFromPaise(summary.estimatedNetPayoutInrPaise),
                    accent = StudioAmber,
                    modifier = Modifier.weight(1f)
                )
            }

            // Secondary Counts Row (Orders, Pro, Credit Packs, Active Users)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RevenueMetricTile(
                    label = if (isHindi) "सत्यापित ऑर्डर" else "Orders",
                    value = summary.verifiedOrderCount.toString(),
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                RevenueMetricTile(
                    label = if (isHindi) "प्रो प्लान्स" else "Pro Plans",
                    value = summary.proSubscriberOrderCount.toString(),
                    accent = StudioViolet,
                    modifier = Modifier.weight(1f)
                )
                RevenueMetricTile(
                    label = if (isHindi) "सक्रिय यूज़र्स" else "Active Today",
                    value = (analytics?.activeTodayUsers ?: 0).toString(),
                    accent = StudioSuccess,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Recent Verified Orders List
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isHindi) "हाल की सत्यापित खरीदारी" else "Recent Verified Orders",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (summary.recentOrders.isEmpty()) {
                Text(
                    text = if (isHindi) {
                        "अभी तक ₹0 सत्यापित ऑर्डर हैं। जब यूज़र्स Google Play से Pro प्लान या Credit Pack खरीदेंगे, तो हर असली ऑर्डर यहाँ तुरंत दिखेगा।"
                    } else {
                        "₹0 in verified orders so far. Once users purchase Pro Plans or Credit Packs via Google Play, every verified order appears here in real time."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summary.recentOrders.take(5).forEach { order ->
                        val sku = StudioPlanCatalog.findById(order.productId)
                        val title = if (isHindi) sku?.titleHi ?: order.productId else sku?.titleEn ?: order.productId
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${order.orderId.take(22)} · ${order.status}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = BillingRevenueMath.formatInrFromPaise(order.amountInrPaise),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = StudioSuccess
                                )
                            }
                        }
                    }
                }
            }

            // Official Bank Payout Settlement Action (Google Play Console)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalance,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isHindi) {
                                "बैंक पेआउट सेटलमेंट (Google Play Console)"
                            } else {
                                "Bank Payout Settlement (Google Play Console)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = if (isHindi) {
                            "सत्यापित UPI / GPay / कार्ड बिक्री की असली कमाई Google Play Console से सीधे आपके लिंक्ड बैंक अकाउंट में सेटल होती है।"
                        } else {
                            "Verified UPI, GPay & Card earnings settle directly from Google Play Console into your verified bank account."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, PLAY_CONSOLE_PAYOUTS_URL.toUri()).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                onShowSnackbar(
                                    if (isHindi) "ब्राउज़र में play.google.com/console खोलें।"
                                    else "Open play.google.com/console in your browser."
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("owner_open_play_console_payouts_button")
                    ) {
                        Text(
                            text = if (isHindi) "Play Console पेआउट्स खोलें" else "Open Play Console Payouts"
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RevenueMetricTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
