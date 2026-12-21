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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.billing.PlayBillingUiState
import com.example.billing.ResolvedStoreProduct
import com.example.billing.StudioPlanType
import com.example.data.model.AppLanguage
import com.example.data.repository.UserEntitlement
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioViolet

/**
 * Transparent Google Play Billing Store sheet for Suyog Pro Subscriptions & AI Credit Packs.
 * Supports UPI, Google Pay, NetBanking, and Cards natively through Google Play Billing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProPlansStoreSheet(
    billingState: PlayBillingUiState,
    entitlement: UserEntitlement,
    isGuestMode: Boolean,
    currentLanguage: AppLanguage,
    onSelectProduct: (String) -> Unit,
    onRestorePurchases: () -> Unit,
    onSignInFirst: () -> Unit,
    onDismiss: () -> Unit
) {
    val isHindi = currentLanguage == AppLanguage.HINDI

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WorkspacePremium,
                    contentDescription = null,
                    tint = StudioAmber,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "सुयोग प्रो और AI क्रेडिट्स" else "Suyog Pro & AI Credits",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isHindi) {
                            "Google Play के ज़रिए सुरक्षित UPI / GPay / कार्ड पेमेंट"
                        } else {
                            "Secure UPI, Google Pay & Card checkout via Google Play"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Current Membership Status Banner
            Surface(
                color = if (entitlement.isProActive) StudioSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    if (entitlement.isProActive) StudioSuccess.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pro_store_entitlement_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (entitlement.isProActive) Icons.Filled.Verified else Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = if (entitlement.isProActive) StudioSuccess else ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = if (entitlement.isProActive) {
                                    if (isHindi) "प्रो मेंबरशिप सक्रिय" else "Pro Membership Active"
                                } else {
                                    if (isHindi) "फ़्री प्लान" else "Free Plan"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isHindi) {
                                    "उपलब्ध AI क्रेडिट्स: ${entitlement.creditBalance}"
                                } else {
                                    "Available AI Credits: ${entitlement.creditBalance}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (billingState.isLoadingCatalog || billingState.isPurchaseInProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                    }
                }
            }

            if (isGuestMode) {
                Surface(
                    color = ElectricCyan.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isHindi) {
                                "खरीदारी और क्रेडिट्स को अपने अकाउंट से जोड़ने के लिए पहले Google से साइन इन करें।"
                            } else {
                                "Sign in with Google first so your Pro plan and AI credits sync safely to your account."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = onSignInFirst,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("pro_store_signin_button")
                        ) {
                            Text(if (isHindi) "लॉगिन" else "Sign In")
                        }
                    }
                }
            }

            // Pro Subscriptions Section
            Text(
                text = if (isHindi) "प्रो सब्सक्रिप्शन" else "PRO SUBSCRIPTIONS",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan
            )
            billingState.products
                .filter { it.sku.planType == StudioPlanType.SUBSCRIPTION }
                .forEach { product ->
                    StorePlanCard(
                        product = product,
                        isHindi = isHindi,
                        isActivePlan = entitlement.isProActive && entitlement.activePlanId == product.sku.productId,
                        enabled = !isGuestMode && !billingState.isPurchaseInProgress,
                        onBuy = { onSelectProduct(product.sku.productId) }
                    )
                }

            // One-Time Credit Packs Section
            Text(
                text = if (isHindi) "वन-टाइम AI क्रेडिट पैक्स" else "ONE-TIME AI CREDIT PACKS",
                style = MaterialTheme.typography.labelMedium,
                color = StudioViolet
            )
            billingState.products
                .filter { it.sku.planType == StudioPlanType.CREDIT_PACK }
                .forEach { product ->
                    StorePlanCard(
                        product = product,
                        isHindi = isHindi,
                        isActivePlan = false,
                        enabled = !isGuestMode && !billingState.isPurchaseInProgress,
                        onBuy = { onSelectProduct(product.sku.productId) }
                    )
                }

            if (!billingState.playStoreCatalogAvailable) {
                Text(
                    text = if (isHindi) {
                        "नोट: लाइव UPI / GPay पेमेंट Google Play Store पर ऐप पब्लिश करने और Play Console में ये प्रोडक्ट IDs एक्टिव करने के बाद चालू होते हैं।"
                    } else {
                        "Note: Live UPI / Google Pay checkout activates automatically once published on Google Play Console with these SKU product IDs enabled."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRestorePurchases,
                    enabled = !billingState.isPurchaseInProgress,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pro_store_restore_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isHindi) "खरीदारी रीस्टोर करें" else "Restore Purchases")
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pro_store_close_button")
                ) {
                    Text(if (isHindi) "बंद करें" else "Close")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StorePlanCard(
    product: ResolvedStoreProduct,
    isHindi: Boolean,
    isActivePlan: Boolean,
    enabled: Boolean,
    onBuy: () -> Unit
) {
    val sku = product.sku
    val accent = if (sku.planType == StudioPlanType.SUBSCRIPTION) ElectricCyan else StudioViolet
    val badgeText = if (isHindi) sku.badgeHi else sku.badgeEn

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isActivePlan) 1.5.dp else 1.dp,
            color = if (isActivePlan) StudioSuccess else accent.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("store_plan_card_${sku.productId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (sku.planType == StudioPlanType.SUBSCRIPTION) {
                            Icons.Filled.WorkspacePremium
                        } else {
                            Icons.Filled.Bolt
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isHindi) sku.titleHi else sku.titleEn,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = if (isHindi) sku.subtitleHi else sku.subtitleEn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = product.formattedPrice,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = if (sku.planType == StudioPlanType.SUBSCRIPTION) {
                            if (sku.productId.contains("yearly")) {
                                if (isHindi) "प्रति वर्ष · Play Billing" else "per year · Play Billing"
                            } else {
                                if (isHindi) "प्रति माह · Play Billing" else "per month · Play Billing"
                            }
                        } else {
                            if (isHindi) "+${sku.creditsGranted} क्रेडिट्स · वन-टाइम" else "+${sku.creditsGranted} credits · one-time"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isActivePlan) {
                    Surface(
                        color = StudioSuccess.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = StudioSuccess,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isHindi) "सक्रिय" else "Active",
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioSuccess
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onBuy,
                        enabled = enabled,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("buy_plan_${sku.productId}")
                    ) {
                        Text(
                            text = if (isHindi) "चुनें" else "Choose",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}
