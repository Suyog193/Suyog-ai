package com.example.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.text.NumberFormat
import java.util.Locale

private const val TAG = "PlayBillingManager"

enum class StudioPlanType(val wireValue: String) {
    SUBSCRIPTION("SUBSCRIPTION"),
    CREDIT_PACK("CREDIT_PACK")
}

data class StudioPlanSku(
    val productId: String,
    val titleEn: String,
    val titleHi: String,
    val subtitleEn: String,
    val subtitleHi: String,
    val planType: StudioPlanType,
    val fallbackPriceInrPaise: Long,
    val creditsGranted: Int,
    val badgeEn: String? = null,
    val badgeHi: String? = null
)

data class ResolvedStoreProduct(
    val sku: StudioPlanSku,
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val isLivePlayProduct: Boolean
)

data class VerifiedPlayPurchase(
    val orderId: String,
    val productId: String,
    val planType: StudioPlanType,
    val amountInrPaise: Long,
    val creditsGranted: Int,
    val purchaseTokenHash: String
)

data class PlayBillingUiState(
    val isConnected: Boolean = false,
    val isLoadingCatalog: Boolean = false,
    val isPurchaseInProgress: Boolean = false,
    val products: List<ResolvedStoreProduct> = StudioPlanCatalog.defaultResolvedProducts(),
    val playStoreCatalogAvailable: Boolean = false,
    val statusMessage: String? = null
)

/**
 * Official SKU catalog for Suyog AI Studio Google Play Billing (UPI / GPay / Cards supported natively by Google Play).
 */
object StudioPlanCatalog {
    const val PRO_MONTHLY_ID = "suyog_pro_monthly"
    const val PRO_YEARLY_ID = "suyog_pro_yearly"
    const val CREDITS_100_ID = "suyog_credits_100"
    const val CREDITS_500_ID = "suyog_credits_500"

    val allSkus: List<StudioPlanSku> = listOf(
        StudioPlanSku(
            productId = PRO_MONTHLY_ID,
            titleEn = "Suyog Pro Monthly",
            titleHi = "सुयोग प्रो मासिक",
            subtitleEn = "Priority AI chat, 4K images, HD video reels & voice assistant",
            subtitleHi = "प्रायोरिटी AI चैट, 4K इमेज, HD वीडियो रील्स और वॉइस असिस्टेंट",
            planType = StudioPlanType.SUBSCRIPTION,
            fallbackPriceInrPaise = 19_900L, // ₹199
            creditsGranted = 250,
            badgeEn = "POPULAR",
            badgeHi = "लोकप्रिय"
        ),
        StudioPlanSku(
            productId = PRO_YEARLY_ID,
            titleEn = "Suyog Pro Yearly",
            titleHi = "सुयोग प्रो वार्षिक",
            subtitleEn = "Save 37% · Full year of Pro AI Studio access + 3,000 bonus credits",
            subtitleHi = "37% बचत · पूरे साल प्रो एक्सेस + 3,000 बोनस क्रेडिट्स",
            planType = StudioPlanType.SUBSCRIPTION,
            fallbackPriceInrPaise = 149_900L, // ₹1,499
            creditsGranted = 3_000,
            badgeEn = "BEST VALUE",
            badgeHi = "बेस्ट वैल्यू"
        ),
        StudioPlanSku(
            productId = CREDITS_100_ID,
            titleEn = "100 HD AI Credits",
            titleHi = "100 HD AI क्रेडिट्स",
            subtitleEn = "One-time pack for 4K images & multi-scene HD videos",
            subtitleHi = "4K इमेज और HD वीडियो के लिए वन-टाइम पैक",
            planType = StudioPlanType.CREDIT_PACK,
            fallbackPriceInrPaise = 9_900L, // ₹99
            creditsGranted = 100
        ),
        StudioPlanSku(
            productId = CREDITS_500_ID,
            titleEn = "500 Creator Credits",
            titleHi = "500 क्रिएटर क्रेडिट्स",
            subtitleEn = "Best one-time creator top-up · Never expires",
            subtitleHi = "क्रिएटर्स के लिए बेस्ट टॉप-अप · कभी एक्सपायर नहीं होता",
            planType = StudioPlanType.CREDIT_PACK,
            fallbackPriceInrPaise = 39_900L, // ₹399
            creditsGranted = 500,
            badgeEn = "20% OFF",
            badgeHi = "20% छूट"
        )
    )

    fun findById(productId: String): StudioPlanSku? =
        allSkus.firstOrNull { it.productId == productId }

    fun isValidProductId(productId: String): Boolean = findById(productId) != null

    fun defaultResolvedProducts(): List<ResolvedStoreProduct> = allSkus.map { sku ->
        ResolvedStoreProduct(
            sku = sku,
            formattedPrice = BillingRevenueMath.formatInrFromPaise(sku.fallbackPriceInrPaise),
            priceAmountMicros = sku.fallbackPriceInrPaise * 10_000L,
            isLivePlayProduct = false
        )
    }
}

/**
 * Pure, unit-testable revenue & payout math helpers (transparent Google Play 15% service fee tier).
 */
object BillingRevenueMath {
    const val PLAY_SMALL_BUSINESS_FEE_PERCENT = 15

    fun calculateNetPayoutPaise(grossPaise: Long, feePercent: Int = PLAY_SMALL_BUSINESS_FEE_PERCENT): Long {
        if (grossPaise <= 0L) return 0L
        val safeFee = feePercent.coerceIn(0, 50)
        return (grossPaise * (100 - safeFee)) / 100L
    }

    fun formatInrFromPaise(paise: Long): String {
        val safe = paise.coerceAtLeast(0L)
        val rupees = safe / 100L
        val remainder = safe % 100L
        val formatter = NumberFormat.getIntegerInstance(Locale("en", "IN"))
        return if (remainder == 0L) {
            "₹${formatter.format(rupees)}"
        } else {
            "₹${formatter.format(rupees)}.${remainder.toString().padStart(2, '0')}"
        }
    }

    fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Real Google Play Billing v7 manager.
 *
 * - Supports native UPI, Google Pay, NetBanking, Debit/Credit Cards through Google Play Billing.
 * - NEVER fakes or simulates purchases when Google Play Console products are not yet published.
 * - Real earnings settle automatically from Google Play Console to the owner's linked bank account.
 */
class PlayBillingManager(
    context: Context,
    private val scope: CoroutineScope,
    private val onVerifiedPurchase: suspend (VerifiedPlayPurchase) -> Unit
) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(PlayBillingUiState())
    val state: StateFlow<PlayBillingUiState> = _state.asStateFlow()

    private val liveProductDetails = mutableMapOf<String, ProductDetails>()

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            queryCatalogAndActivePurchases()
            return
        }
        _state.update { it.copy(isLoadingCatalog = true) }
        try {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        _state.update { it.copy(isConnected = true, isLoadingCatalog = false) }
                        queryCatalogAndActivePurchases()
                    } else {
                        Log.w(TAG, "Play Billing setup unavailable (${result.responseCode}): ${result.debugMessage}")
                        _state.update {
                            it.copy(
                                isConnected = false,
                                isLoadingCatalog = false,
                                playStoreCatalogAvailable = false
                            )
                        }
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _state.update { it.copy(isConnected = false) }
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "Play Billing unavailable on this device: ${e.message}")
            _state.update { it.copy(isConnected = false, isLoadingCatalog = false) }
        }
    }

    fun queryCatalogAndActivePurchases() {
        if (!billingClient.isReady) return
        _state.update { it.copy(isLoadingCatalog = true) }

        val subsProducts = StudioPlanCatalog.allSkus
            .filter { it.planType == StudioPlanType.SUBSCRIPTION }
            .map { sku ->
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(sku.productId)
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build()
            }

        val inAppProducts = StudioPlanCatalog.allSkus
            .filter { it.planType == StudioPlanType.CREDIT_PACK }
            .map { sku ->
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(sku.productId)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            }

        val subsParams = QueryProductDetailsParams.newBuilder().setProductList(subsProducts).build()
        val inAppParams = QueryProductDetailsParams.newBuilder().setProductList(inAppProducts).build()

        billingClient.queryProductDetailsAsync(subsParams) { subsRes, subsList ->
            if (subsRes.responseCode == BillingClient.BillingResponseCode.OK) {
                subsList.forEach { liveProductDetails[it.productId] = it }
            }
            billingClient.queryProductDetailsAsync(inAppParams) { inAppRes, inAppList ->
                if (inAppRes.responseCode == BillingClient.BillingResponseCode.OK) {
                    inAppList.forEach { liveProductDetails[it.productId] = it }
                }
                publishResolvedCatalog()
                restorePurchases()
            }
        }
    }

    private fun publishResolvedCatalog() {
        val resolved = StudioPlanCatalog.allSkus.map { sku ->
            val details = liveProductDetails[sku.productId]
            if (details != null) {
                val (priceText, micros) = extractPrice(details)
                ResolvedStoreProduct(
                    sku = sku,
                    formattedPrice = priceText,
                    priceAmountMicros = micros,
                    isLivePlayProduct = true
                )
            } else {
                ResolvedStoreProduct(
                    sku = sku,
                    formattedPrice = BillingRevenueMath.formatInrFromPaise(sku.fallbackPriceInrPaise),
                    priceAmountMicros = sku.fallbackPriceInrPaise * 10_000L,
                    isLivePlayProduct = false
                )
            }
        }
        _state.update {
            it.copy(
                isLoadingCatalog = false,
                products = resolved,
                playStoreCatalogAvailable = liveProductDetails.isNotEmpty()
            )
        }
    }

    private fun extractPrice(details: ProductDetails): Pair<String, Long> {
        val oneTime = details.oneTimePurchaseOfferDetails
        if (oneTime != null) {
            return oneTime.formattedPrice to oneTime.priceAmountMicros
        }
        val firstPhase = details.subscriptionOfferDetails
            ?.firstOrNull()
            ?.pricingPhases
            ?.pricingPhaseList
            ?.firstOrNull()
        if (firstPhase != null) {
            return firstPhase.formattedPrice to firstPhase.priceAmountMicros
        }
        val fallback = StudioPlanCatalog.findById(details.productId)?.fallbackPriceInrPaise ?: 0L
        return BillingRevenueMath.formatInrFromPaise(fallback) to (fallback * 10_000L)
    }

    fun launchPurchase(
        activity: Activity,
        productId: String,
        onFeedback: (String) -> Unit
    ) {
        if (!billingClient.isReady) {
            onFeedback("Google Play Billing is unavailable on this device. Install via Google Play Store to purchase with UPI, GPay, or Card.")
            startConnection()
            return
        }
        val details = liveProductDetails[productId]
        if (details == null) {
            onFeedback(
                "Plan \"$productId\" is not live yet in Google Play Console. Publish this app & activate SKU \"$productId\" in Play Console to accept real UPI / GPay / Card payments."
            )
            return
        }

        val productParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)

        if (details.productType == BillingClient.ProductType.SUBS) {
            val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
            if (offerToken.isNullOrBlank()) {
                onFeedback("Subscription offer is not active yet in Google Play Console.")
                return
            }
            productParamsBuilder.setOfferToken(offerToken)
        }

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
            .build()

        _state.update { it.copy(isPurchaseInProgress = true) }
        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _state.update { it.copy(isPurchaseInProgress = false) }
            onFeedback("Unable to open Google Play Checkout (${result.debugMessage.ifBlank { "code ${result.responseCode}" }}).")
        }
    }

    fun restorePurchases(onFeedback: ((String) -> Unit)? = null) {
        if (!billingClient.isReady) {
            onFeedback?.invoke("Google Play Billing is not connected.")
            return
        }
        val subsParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val inAppParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(subsParams) { res, subsPurchases ->
            var restoredCount = 0
            if (res.responseCode == BillingClient.BillingResponseCode.OK) {
                subsPurchases.forEach {
                    if (it.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        restoredCount++
                        handleConfirmedPurchase(it)
                    }
                }
            }
            billingClient.queryPurchasesAsync(inAppParams) { inAppRes, inAppPurchases ->
                if (inAppRes.responseCode == BillingClient.BillingResponseCode.OK) {
                    inAppPurchases.forEach {
                        if (it.purchaseState == Purchase.PurchaseState.PURCHASED) {
                            restoredCount++
                            handleConfirmedPurchase(it)
                        }
                    }
                }
                onFeedback?.invoke(
                    if (restoredCount > 0) {
                        "Restored $restoredCount active Play Store purchase(s)."
                    } else {
                        "No active Play Store purchases found for this Google account."
                    }
                )
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        _state.update { it.copy(isPurchaseInProgress = false) }
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases.orEmpty().forEach { purchase ->
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        handleConfirmedPurchase(purchase)
                    } else if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
                        _state.update {
                            it.copy(statusMessage = "Payment pending via UPI/Bank. Your plan unlocks automatically once Google Play confirms payment.")
                        }
                    }
                }
            }

            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _state.update { it.copy(statusMessage = "Checkout canceled.") }
            }

            else -> {
                _state.update {
                    it.copy(statusMessage = "Play Billing returned: ${result.debugMessage.ifBlank { "code ${result.responseCode}" }}")
                }
            }
        }
    }

    private fun handleConfirmedPurchase(purchase: Purchase) {
        val productId = purchase.products.firstOrNull() ?: return
        val sku = StudioPlanCatalog.findById(productId) ?: return
        val orderId = purchase.orderId?.takeIf { it.isNotBlank() }
            ?: "GPA-${BillingRevenueMath.sha256Hex(purchase.purchaseToken).take(16)}"

        val details = liveProductDetails[productId]
        val livePaise = details?.let { extractPrice(it).second / 10_000L }
            ?.takeIf { it >= 100L }
            ?: sku.fallbackPriceInrPaise

        val verified = VerifiedPlayPurchase(
            orderId = orderId,
            productId = sku.productId,
            planType = sku.planType,
            amountInrPaise = livePaise,
            creditsGranted = sku.creditsGranted,
            purchaseTokenHash = BillingRevenueMath.sha256Hex(purchase.purchaseToken)
        )

        if (sku.planType == StudioPlanType.CREDIT_PACK) {
            val consumeParams = ConsumeParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.consumeAsync(consumeParams) { consumeRes, _ ->
                if (consumeRes.responseCode == BillingClient.BillingResponseCode.OK) {
                    scope.launch(Dispatchers.IO) {
                        runCatching { onVerifiedPurchase(verified) }
                        _state.update {
                            it.copy(statusMessage = "${sku.titleEn} unlocked (+${sku.creditsGranted} credits)!")
                        }
                    }
                }
            }
        } else {
            if (!purchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()
                billingClient.acknowledgePurchase(ackParams) { ackRes ->
                    if (ackRes.responseCode == BillingClient.BillingResponseCode.OK) {
                        scope.launch(Dispatchers.IO) {
                            runCatching { onVerifiedPurchase(verified) }
                            _state.update { it.copy(statusMessage = "${sku.titleEn} is now active!") }
                        }
                    }
                }
            } else {
                scope.launch(Dispatchers.IO) {
                    runCatching { onVerifiedPurchase(verified) }
                }
            }
        }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun dispose() {
        runCatching { billingClient.endConnection() }
    }
}
