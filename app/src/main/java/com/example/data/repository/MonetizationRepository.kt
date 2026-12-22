package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.billing.BillingRevenueMath
import com.example.billing.StudioPlanType
import com.example.billing.VerifiedPlayPurchase
import com.example.core.safeFirebaseAuthOrNull
import com.example.core.safeFirestoreOrNull
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

private const val TAG = "MonetizationRepository"
private const val BILLING_ORDERS_COLLECTION = "billingOrders"
private const val USERS_COLLECTION = "users"
private const val ENTITLEMENTS_COLLECTION = "entitlements"
private const val CURRENT_ENTITLEMENT_DOC = "current"

data class UserEntitlement(
    val isProActive: Boolean = false,
    val activePlanId: String = "free",
    val creditBalance: Int = 0,
    val totalPurchasesCount: Int = 0,
    val lastOrderId: String? = null
)

data class VerifiedOrderRecord(
    val orderId: String,
    val productId: String,
    val planType: String,
    val amountInrPaise: Long,
    val creditsGranted: Int,
    val buyerEmail: String,
    val provider: String,
    val status: String,
    val createdAtMs: Long
)

data class OwnerRevenueSummary(
    val grossRevenueInrPaise: Long = 0L,
    val estimatedNetPayoutInrPaise: Long = 0L,
    val verifiedOrderCount: Int = 0,
    val proSubscriberOrderCount: Int = 0,
    val creditPackOrderCount: Int = 0,
    val refundedOrderCount: Int = 0,
    val recentOrders: List<VerifiedOrderRecord> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Real Firestore-backed Monetization & Owner Revenue Repository.
 *
 * - Records ONLY verified Google Play Billing purchases into `/billingOrders/{orderId}`
 *   and updates `/users/{uid}/entitlements/current`.
 * - Streams real-time Owner Revenue & Order History strictly to the verified app owner
 *   (`suyogssawant15@gmail.com`, enforced server-side in `firestore.rules`).
 * - Never fabricates revenue, never manipulates user mobile data.
 */
class MonetizationRepository(context: Context) {

    private val appContext = context.applicationContext
    private val databaseId: String = runCatching {
        appContext.getString(R.string.firestore_database_id)
    }.getOrDefault("")
    private val firestore: FirebaseFirestore? by lazy {
        safeFirestoreOrNull(appContext, databaseId)
    }
    private val auth: FirebaseAuth? by lazy {
        safeFirebaseAuthOrNull(appContext)
    }
    private val ordersCol
        get() = firestore?.collection(BILLING_ORDERS_COLLECTION)

    fun observeCurrentUserEntitlement(userId: String): Flow<UserEntitlement> = callbackFlow {
        val safeUid = userId.trim()
        if (safeUid.isEmpty()) {
            trySend(UserEntitlement())
            close()
            return@callbackFlow
        }
        val db = firestore
        if (db == null) {
            trySend(UserEntitlement())
            close()
            return@callbackFlow
        }
        val docRef = db.collection(USERS_COLLECTION)
            .document(safeUid)
            .collection(ENTITLEMENTS_COLLECTION)
            .document(CURRENT_ENTITLEMENT_DOC)

        val reg = docRef.addSnapshotListener { snap, error ->
            if (error != null) {
                Log.w(TAG, "Entitlement listener warning: ${error.message}")
                trySend(UserEntitlement())
                return@addSnapshotListener
            }
            if (snap == null || !snap.exists()) {
                trySend(UserEntitlement())
                return@addSnapshotListener
            }
            trySend(
                UserEntitlement(
                    isProActive = snap.getBoolean("isProActive") == true,
                    activePlanId = snap.getString("activePlanId") ?: "free",
                    creditBalance = (snap.getLong("creditBalance") ?: 0L).toInt().coerceAtLeast(0),
                    totalPurchasesCount = (snap.getLong("totalPurchasesCount") ?: 0L).toInt().coerceAtLeast(0),
                    lastOrderId = snap.getString("lastOrderId")
                )
            )
        }
        awaitClose { reg.remove() }
    }

    /**
     * Records a Play-verified purchase order and grants credits / Pro entitlement to the buyer.
     * Safe against duplicate order replays via Firestore document ID `orderId`.
     */
    suspend fun recordVerifiedPurchase(purchase: VerifiedPlayPurchase): Result<Unit> {
        val db = firestore
            ?: return Result.failure(IllegalStateException("Cloud billing sync is unavailable in this build."))
        val col = ordersCol
            ?: return Result.failure(IllegalStateException("Cloud billing sync is unavailable in this build."))
        val currentUser = auth?.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google to bind your purchase."))
        val uid = currentUser.uid
        val safeOrderId = purchase.orderId.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(128)
        if (safeOrderId.length < 6) {
            return Result.failure(IllegalArgumentException("Invalid Play Store order ID."))
        }

        return try {
            val orderRef = col.document(safeOrderId)
            val existing = runCatching { orderRef.get().await() }.getOrNull()
            if (existing == null || !existing.exists()) {
                val orderDoc = hashMapOf<String, Any>(
                    "orderId" to safeOrderId,
                    "userId" to uid,
                    "buyerEmail" to (currentUser.email.orEmpty().take(200)),
                    "productId" to purchase.productId,
                    "planType" to purchase.planType.wireValue,
                    "amountInrPaise" to purchase.amountInrPaise,
                    "currency" to "INR",
                    "creditsGranted" to purchase.creditsGranted,
                    "purchaseTokenHash" to purchase.purchaseTokenHash,
                    "provider" to "GOOGLE_PLAY",
                    "status" to "VERIFIED",
                    "createdAt" to FieldValue.serverTimestamp()
                )
                orderRef.set(orderDoc).await()
            }

            val entitlementRef = db.collection(USERS_COLLECTION)
                .document(uid)
                .collection(ENTITLEMENTS_COLLECTION)
                .document(CURRENT_ENTITLEMENT_DOC)

            val prevSnap = runCatching { entitlementRef.get().await() }.getOrNull()
            val prevLastOrder = prevSnap?.getString("lastOrderId")
            val alreadyCounted = prevLastOrder == safeOrderId
            val prevCredits = (prevSnap?.getLong("creditBalance") ?: 0L).toInt().coerceAtLeast(0)
            val prevCount = (prevSnap?.getLong("totalPurchasesCount") ?: 0L).toInt().coerceAtLeast(0)
            val prevPro = prevSnap?.getBoolean("isProActive") == true
            val prevPlan = prevSnap?.getString("activePlanId") ?: "free"

            val nextPro = prevPro || purchase.planType == StudioPlanType.SUBSCRIPTION
            val nextPlan = if (purchase.planType == StudioPlanType.SUBSCRIPTION) purchase.productId else prevPlan
            val nextCredits = if (alreadyCounted) prevCredits else (prevCredits + purchase.creditsGranted).coerceAtMost(1_000_000)
            val nextCount = if (alreadyCounted) prevCount else (prevCount + 1)

            val entitlementDoc = hashMapOf<String, Any>(
                "userId" to uid,
                "isProActive" to nextPro,
                "activePlanId" to nextPlan,
                "creditBalance" to nextCredits,
                "totalPurchasesCount" to nextCount,
                "lastOrderId" to safeOrderId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            entitlementRef.set(entitlementDoc).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save verified Play order: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Strictly Owner-Only real-time revenue & order stream from `/billingOrders`.
     * MUST only be collected when `isOwnerAdmin == true`.
     */
    fun observeOwnerRevenueSummary(): Flow<OwnerRevenueSummary> = callbackFlow {
        trySend(OwnerRevenueSummary(isLoading = true))
        val col = ordersCol
        if (col == null) {
            trySend(
                OwnerRevenueSummary(
                    isLoading = false,
                    errorMessage = "Cloud billing ledger unavailable in this build."
                )
            )
            awaitClose { }
            return@callbackFlow
        }
        val registration = col
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(200)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Owner revenue listener error: ${error.message}")
                    trySend(
                        OwnerRevenueSummary(
                            isLoading = false,
                            errorMessage = error.localizedMessage ?: "Unable to sync verified revenue ledger."
                        )
                    )
                    return@addSnapshotListener
                }
                val orders = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val orderId = doc.getString("orderId") ?: doc.id
                    val productId = doc.getString("productId") ?: return@mapNotNull null
                    val planType = doc.getString("planType") ?: "CREDIT_PACK"
                    val amountPaise = doc.getLong("amountInrPaise") ?: 0L
                    val credits = (doc.getLong("creditsGranted") ?: 0L).toInt()
                    val buyerEmail = doc.getString("buyerEmail").orEmpty()
                    val provider = doc.getString("provider") ?: "GOOGLE_PLAY"
                    val status = doc.getString("status") ?: "VERIFIED"
                    val createdMs = doc.getTimestamp(
                        "createdAt",
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )?.toDate()?.time ?: 0L
                    VerifiedOrderRecord(
                        orderId = orderId,
                        productId = productId,
                        planType = planType,
                        amountInrPaise = amountPaise,
                        creditsGranted = credits,
                        buyerEmail = buyerEmail,
                        provider = provider,
                        status = status,
                        createdAtMs = createdMs
                    )
                }
                trySend(aggregateRevenueSummary(orders))
            }

        awaitClose { registration.remove() }
    }

    companion object {
        fun aggregateRevenueSummary(orders: List<VerifiedOrderRecord>): OwnerRevenueSummary {
            var grossPaise = 0L
            var verifiedCount = 0
            var proCount = 0
            var creditPackCount = 0
            var refundedCount = 0

            for (order in orders) {
                if (order.status.equals("REFUNDED", ignoreCase = true)) {
                    refundedCount++
                    continue
                }
                verifiedCount++
                grossPaise += order.amountInrPaise.coerceAtLeast(0L)
                if (order.planType == StudioPlanType.SUBSCRIPTION.wireValue) {
                    proCount++
                } else {
                    creditPackCount++
                }
            }

            return OwnerRevenueSummary(
                grossRevenueInrPaise = grossPaise,
                estimatedNetPayoutInrPaise = BillingRevenueMath.calculateNetPayoutPaise(grossPaise),
                verifiedOrderCount = verifiedCount,
                proSubscriberOrderCount = proCount,
                creditPackOrderCount = creditPackCount,
                refundedOrderCount = refundedCount,
                recentOrders = orders.take(10),
                isLoading = false,
                errorMessage = null
            )
        }
    }
}
