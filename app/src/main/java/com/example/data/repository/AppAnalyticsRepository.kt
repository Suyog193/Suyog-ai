package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.core.safeFirestoreOrNull
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

import java.util.concurrent.atomic.AtomicReference

private const val TAG = "AppAnalyticsRepository"
private const val INSTALLATIONS_COLLECTION = "appInstallations"
private const val ACTIVE_NOW_WINDOW_MS = 5 * 60 * 1000L // 5 minutes
private const val ACTIVE_TODAY_WINDOW_MS = 24 * 60 * 60 * 1000L // 24 hours
private const val MIN_DUPLICATE_ONLINE_HEARTBEAT_GAP_MS = 15_000L

internal data class HeartbeatFingerprint(
    val deviceId: String,
    val online: Boolean,
    val signedIn: Boolean,
    val appVersion: String,
    val notificationsEnabled: Boolean,
    val sentAtMs: Long
)

data class OwnerAppAnalytics(
    val totalInstalledUsers: Int = 0,
    val activeNowUsers: Int = 0,
    val activeTodayUsers: Int = 0,
    val signedInUsers: Int = 0,
    val guestUsers: Int = 0,
    val notificationsEnabledUsers: Int = 0,
    val latestVersionUsers: Int = 0,
    val latestVersionLabel: String = "",
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Tracks anonymous per-install presence heartbeats in `/appInstallations/{deviceId}`
 * and streams real-time Total Installs + Live Active Users strictly to the verified app owner.
 *
 * Security rules enforce that ONLY the verified owner (`suyogssawant15@gmail.com`) can read/list
 * `/appInstallations`, while each installed device can register and update its own heartbeat
 * as soon as mobile notifications are turned ON.
 */
class AppAnalyticsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val databaseId: String = runCatching {
        appContext.getString(R.string.firestore_database_id)
    }.getOrDefault("")
    private val firestore: FirebaseFirestore? by lazy {
        safeFirestoreOrNull(appContext, databaseId)
    }
    private val installationsCol
        get() = firestore?.collection(INSTALLATIONS_COLLECTION)
    private val lastHeartbeatRef = AtomicReference<HeartbeatFingerprint?>(null)

    suspend fun recordHeartbeat(
        deviceId: String,
        online: Boolean,
        signedIn: Boolean,
        appVersion: String,
        notificationsEnabled: Boolean = true,
        alreadyRegistered: Boolean = false,
        onRegistered: (() -> Unit)? = null
    ) {
        val safeId = deviceId.trim().take(64)
        if (safeId.isEmpty()) return
        val safeVersion = appVersion.trim().ifBlank { "1.0.0" }.take(24)

        val nowMs = System.currentTimeMillis()
        if (shouldThrottleDuplicateHeartbeat(
                previous = lastHeartbeatRef.get(),
                deviceId = safeId,
                online = online,
                signedIn = signedIn,
                appVersion = safeVersion,
                notificationsEnabled = notificationsEnabled,
                nowMs = nowMs
            )
        ) {
            return
        }
        lastHeartbeatRef.set(
            HeartbeatFingerprint(
                deviceId = safeId,
                online = online,
                signedIn = signedIn,
                appVersion = safeVersion,
                notificationsEnabled = notificationsEnabled,
                sentAtMs = nowMs
            )
        )

        val col = installationsCol ?: return
        val docRef = col.document(safeId)

        val updatePayload = hashMapOf<String, Any>(
            "appVersion" to safeVersion,
            "platform" to "android",
            "online" to online,
            "signedIn" to signedIn,
            "notificationsEnabled" to notificationsEnabled,
            "lastActiveAt" to FieldValue.serverTimestamp()
        )

        val createPayload = hashMapOf<String, Any>(
            "deviceId" to safeId,
            "appVersion" to safeVersion,
            "platform" to "android",
            "online" to online,
            "signedIn" to signedIn,
            "notificationsEnabled" to notificationsEnabled,
            "firstSeenAt" to FieldValue.serverTimestamp(),
            "lastActiveAt" to FieldValue.serverTimestamp()
        )

        if (!alreadyRegistered) {
            try {
                docRef.set(createPayload).await()
                onRegistered?.invoke()
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    // Document likely already exists from a prior session; fall through to update()
                    onRegistered?.invoke()
                } else {
                    Log.w(TAG, "Analytics first registration skipped (${e.code}): ${e.message}")
                    return
                }
            } catch (e: Exception) {
                Log.w(TAG, "Analytics first registration skipped: ${e.message}")
                return
            }
        }

        try {
            docRef.update(updatePayload).await()
            onRegistered?.invoke()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (
                e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            ) {
                try {
                    docRef.set(createPayload).await()
                    onRegistered?.invoke()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (createErr: Exception) {
                    Log.w(TAG, "Analytics install registration fallback skipped: ${createErr.message}")
                }
            } else {
                Log.w(TAG, "Analytics heartbeat update skipped (${e.code}): ${e.message}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Analytics heartbeat skipped: ${e.message}")
        }
    }

    /**
     * Real-time snapshot stream of all app installations & active users.
     * MUST only be collected when `isOwnerAdmin == true` (verified owner account).
     */
    fun observeOwnerAnalytics(
        latestVersionProvider: () -> String = { "" }
    ): Flow<OwnerAppAnalytics> = callbackFlow {
        trySend(OwnerAppAnalytics(isLoading = true))
        val col = installationsCol
        if (col == null) {
            trySend(
                OwnerAppAnalytics(
                    isLoading = false,
                    errorMessage = "Cloud sync unavailable in this build."
                )
            )
            awaitClose { }
            return@callbackFlow
        }
        val registration = col.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Owner analytics listener error: ${error.message}")
                trySend(
                    OwnerAppAnalytics(
                        isLoading = false,
                        errorMessage = error.localizedMessage ?: "Unable to sync live user count."
                    )
                )
                return@addSnapshotListener
            }

            val docs = snapshot?.documents.orEmpty()
            val nowMs = System.currentTimeMillis()
            val latestVer = latestVersionProvider().trim()
            var activeNow = 0
            var activeToday = 0
            var signedInCount = 0
            var notificationsOnCount = 0
            var latestVersionCount = 0

            for (doc in docs) {
                val notifOn = doc.getBoolean("notificationsEnabled") == true
                if (!notifOn) continue

                val isOnline = doc.getBoolean("online") == true
                val isSignedIn = doc.getBoolean("signedIn") == true
                val docVersion = doc.getString("appVersion")?.trim().orEmpty()
                val lastActiveMs = doc.getTimestamp(
                    "lastActiveAt",
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toDate()?.time ?: 0L

                notificationsOnCount++
                if (isSignedIn) {
                    signedInCount++
                }
                if (latestVer.isNotEmpty() && docVersion.equals(latestVer, ignoreCase = true)) {
                    latestVersionCount++
                }
                val ageMs = (nowMs - lastActiveMs).coerceAtLeast(0L)
                if (lastActiveMs > 0L && ageMs <= ACTIVE_TODAY_WINDOW_MS) {
                    activeToday++
                }
                if (isOnline && lastActiveMs > 0L && ageMs <= ACTIVE_NOW_WINDOW_MS) {
                    activeNow++
                }
            }

            val total = notificationsOnCount
            trySend(
                OwnerAppAnalytics(
                    totalInstalledUsers = total,
                    activeNowUsers = activeNow,
                    activeTodayUsers = activeToday,
                    signedInUsers = signedInCount,
                    guestUsers = (total - signedInCount).coerceAtLeast(0),
                    notificationsEnabledUsers = notificationsOnCount,
                    latestVersionUsers = latestVersionCount,
                    latestVersionLabel = latestVer,
                    isLoading = false,
                    errorMessage = null
                )
            )
        }

        awaitClose {
            registration.remove()
        }
    }

    companion object {
        internal fun shouldThrottleDuplicateHeartbeat(
            previous: HeartbeatFingerprint?,
            deviceId: String,
            online: Boolean,
            signedIn: Boolean,
            appVersion: String,
            notificationsEnabled: Boolean,
            nowMs: Long
        ): Boolean {
            if (previous == null) return false
            // Always flush offline transitions immediately
            if (!online) return false
            val isSameState = previous.deviceId == deviceId &&
                previous.online == online &&
                previous.signedIn == signedIn &&
                previous.appVersion == appVersion &&
                previous.notificationsEnabled == notificationsEnabled
            if (!isSameState) return false
            val elapsedMs = nowMs - previous.sentAtMs
            return elapsedMs in 0L until MIN_DUPLICATE_ONLINE_HEARTBEAT_GAP_MS
        }
    }
}
