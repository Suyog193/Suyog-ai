package com.example.update

import android.content.Context
import android.util.Log
import com.example.R
import com.example.core.safeFirebaseAuthOrNull
import com.example.core.safeFirestoreOrNull
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppThemePreset
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val TAG = "CentralUpdateRepo"

/**
 * Firebase Firestore-backed central software update configuration repository.
 * Reads `/appConfig/softwareUpdate` from the provisioned named Firestore database.
 * Writes are strictly enforced server-side in `/firestore.rules` to the verified owner admin.
 */
class CentralUpdateRepository(context: Context) {

    private val appContext = context.applicationContext
    private val databaseId: String = runCatching {
        appContext.getString(R.string.firestore_database_id)
    }.getOrDefault("")
    private val db: FirebaseFirestore? by lazy {
        safeFirestoreOrNull(appContext, databaseId)
    }

    private val configDocRef
        get() = db?.collection("appConfig")?.document("softwareUpdate")

    fun observeCentralConfig(): Flow<CentralSoftwareUpdateConfig?> {
        val ref = configDocRef ?: return emptyFlow()
        return ref.snapshots()
            .map { snapshot -> parseSnapshot(snapshot) }
            .catch { err ->
                Log.w(TAG, "Central update listener paused: ${err.message}")
            }
    }

    suspend fun fetchCentralConfig(forceServer: Boolean = false): Result<CentralSoftwareUpdateConfig?> {
        val ref = configDocRef
            ?: return Result.failure(IllegalStateException("Cloud update service unavailable in this build."))
        return try {
            val snap = if (forceServer) {
                try {
                    ref.get(Source.SERVER).await()
                } catch (_: Exception) {
                    ref.get().await()
                }
            } else {
                ref.get().await()
            }
            Result.success(parseSnapshot(snap))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching central software update config", e)
            Result.failure(e)
        }
    }

    suspend fun publishRelease(
        request: PublishReleaseRequest,
        existingConfig: CentralSoftwareUpdateConfig?
    ): Result<CentralSoftwareUpdateConfig> {
        val ref = configDocRef
            ?: return Result.failure(IllegalStateException("Cloud update service unavailable in this build."))
        return try {
            val user = safeFirebaseAuthOrNull(appContext)?.currentUser
                ?: return Result.failure(IllegalStateException("Admin Google Sign-In required to publish updates."))
            if (!SemVerComparator.isVerifiedOwnerAdmin(user.email, user.isEmailVerified)) {
                return Result.failure(SecurityException("Only the authorized app administrator can publish releases."))
            }

            val latestVer = request.latestVersion.trim()
            val minVer = request.minimumRequiredVersion.trim()
            val deployUrl = request.updateDeploymentUrl.trim()

            require(SemVerComparator.isValidSemVer(latestVer)) {
                "Latest version must follow MAJOR.MINOR.PATCH format (for example, 1.3.0)."
            }
            require(SemVerComparator.isValidSemVer(minVer)) {
                "Minimum required version must follow MAJOR.MINOR.PATCH format (for example, 1.2.0)."
            }
            require(SemVerComparator.compare(minVer, latestVer) <= 0) {
                "Minimum required version ($minVer) cannot be higher than the latest version ($latestVer)."
            }
            require(request.latestVersionCode in 1..999_999) {
                "Build version code must be between 1 and 999999."
            }
            require(SemVerComparator.isValidDeploymentUrl(deployUrl)) {
                "Deployment URL must be empty or a valid https:// link."
            }

            // Refresh Firebase ID token so email_verified claim is active for server rules
            runCatching { user.getIdToken(false).await() }

            // Preserve the previous live release for safe one-tap rollback
            val preservePrevious = existingConfig != null &&
                SemVerComparator.isValidSemVer(existingConfig.latestVersion) &&
                existingConfig.latestVersion != latestVer

            val prevVer = if (preservePrevious && existingConfig != null) existingConfig.latestVersion else existingConfig?.previousVersion.orEmpty()
            val prevCode = if (preservePrevious && existingConfig != null) existingConfig.latestVersionCode else existingConfig?.previousVersionCode ?: 0
            val prevMin = if (preservePrevious && existingConfig != null) existingConfig.minimumRequiredVersion else existingConfig?.previousMinimumRequiredVersion.orEmpty()
            val prevNotes = if (preservePrevious && existingConfig != null) existingConfig.releaseNotes else existingConfig?.previousReleaseNotes.orEmpty()
            val prevFixes = if (preservePrevious && existingConfig != null) existingConfig.bugFixes else existingConfig?.previousBugFixes.orEmpty()

            val safeThemePreset = AppThemePreset.fromWire(request.themePreset).wireValue
            val safeSmoothnessPreset = AppSmoothnessMode.fromWire(request.smoothnessPreset).wireValue

            val payload = hashMapOf<String, Any>(
                "latestVersion" to latestVer,
                "latestVersionCode" to request.latestVersionCode,
                "minimumRequiredVersion" to minVer,
                "releaseDate" to request.releaseDate.trim().ifBlank { SemVerComparator.todayDateLabel() }.take(40),
                "releaseNotes" to request.releaseNotes.trim().take(2000),
                "bugFixes" to request.bugFixes.trim().take(2000),
                "updateAvailable" to request.updateAvailable,
                "forceUpdate" to request.forceUpdate,
                "notificationsEnabled" to request.notificationsEnabled,
                "deploymentStatus" to request.deploymentStatus.wireValue,
                "updateDeploymentUrl" to deployUrl,
                "themePreset" to safeThemePreset,
                "smoothnessPreset" to safeSmoothnessPreset,
                "enableUnlimitedAi" to request.enableUnlimitedAi,
                "enableUltra4kMedia" to request.enableUltra4kMedia,
                "enablePromptEnhancer" to request.enablePromptEnhancer,
                "enableMultiAiChat" to request.enableMultiAiChat,
                "enableHaptics" to request.enableHaptics,
                "previousVersion" to prevVer,
                "previousVersionCode" to prevCode,
                "previousMinimumRequiredVersion" to prevMin,
                "previousReleaseNotes" to prevNotes,
                "previousBugFixes" to prevFixes,
                "publishedByEmail" to user.email.orEmpty().take(200),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            ref.set(payload).await()
            val verifiedSnap = ref.get(Source.SERVER).await()
            val parsed = parseSnapshot(verifiedSnap)
                ?: throw IllegalStateException("Release saved, but server verification returned invalid data.")
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Admin release publish failed", e)
            Result.failure(e)
        }
    }

    suspend fun rollbackToPreviousRelease(
        currentConfig: CentralSoftwareUpdateConfig
    ): Result<CentralSoftwareUpdateConfig> {
        if (!currentConfig.canRollback) {
            return Result.failure(IllegalStateException("No previous release snapshot is available for rollback."))
        }
        val rollbackRequest = PublishReleaseRequest(
            latestVersion = currentConfig.previousVersion,
            latestVersionCode = currentConfig.previousVersionCode,
            minimumRequiredVersion = currentConfig.previousMinimumRequiredVersion
                .takeIf { SemVerComparator.isValidSemVer(it) } ?: currentConfig.previousVersion,
            releaseDate = SemVerComparator.todayDateLabel(),
            releaseNotes = currentConfig.previousReleaseNotes.ifBlank { "Rolled back to stable release v${currentConfig.previousVersion}." },
            bugFixes = currentConfig.previousBugFixes,
            updateAvailable = true,
            forceUpdate = false,
            notificationsEnabled = true,
            deploymentStatus = DeploymentStatus.ROLLED_BACK,
            updateDeploymentUrl = currentConfig.updateDeploymentUrl,
            themePreset = currentConfig.themePreset,
            smoothnessPreset = currentConfig.smoothnessPreset,
            enableUnlimitedAi = currentConfig.enableUnlimitedAi,
            enableUltra4kMedia = currentConfig.enableUltra4kMedia,
            enablePromptEnhancer = currentConfig.enablePromptEnhancer,
            enableMultiAiChat = currentConfig.enableMultiAiChat,
            enableHaptics = currentConfig.enableHaptics
        )
        return publishRelease(rollbackRequest, existingConfig = null)
    }

    private fun parseSnapshot(snap: DocumentSnapshot): CentralSoftwareUpdateConfig? {
        if (!snap.exists()) return null
        val latestVersion = snap.getString("latestVersion")?.trim().orEmpty()
        if (!SemVerComparator.isValidSemVer(latestVersion)) return null
        val minimumRequired = snap.getString("minimumRequiredVersion")?.trim()
            ?.takeIf { SemVerComparator.isValidSemVer(it) } ?: "1.0.0"
        val deployUrl = snap.getString("updateDeploymentUrl")?.trim()
            ?.takeIf { SemVerComparator.isValidDeploymentUrl(it) }.orEmpty()

        return CentralSoftwareUpdateConfig(
            latestVersion = latestVersion,
            latestVersionCode = (snap.getLong("latestVersionCode") ?: 1L).toInt().coerceIn(1, 999_999),
            minimumRequiredVersion = minimumRequired,
            releaseDate = snap.getString("releaseDate")?.trim().orEmpty(),
            releaseNotes = snap.getString("releaseNotes")?.trim().orEmpty(),
            bugFixes = snap.getString("bugFixes")?.trim().orEmpty(),
            updateAvailable = snap.getBoolean("updateAvailable") ?: false,
            forceUpdate = snap.getBoolean("forceUpdate") ?: false,
            notificationsEnabled = snap.getBoolean("notificationsEnabled") ?: true,
            deploymentStatus = DeploymentStatus.fromWire(snap.getString("deploymentStatus")),
            updateDeploymentUrl = deployUrl,
            themePreset = AppThemePreset.fromWire(snap.getString("themePreset")).wireValue,
            smoothnessPreset = AppSmoothnessMode.fromWire(snap.getString("smoothnessPreset")).wireValue,
            enableUnlimitedAi = snap.getBoolean("enableUnlimitedAi") ?: true,
            enableUltra4kMedia = snap.getBoolean("enableUltra4kMedia") ?: true,
            enablePromptEnhancer = snap.getBoolean("enablePromptEnhancer") ?: true,
            enableMultiAiChat = snap.getBoolean("enableMultiAiChat") ?: true,
            enableHaptics = snap.getBoolean("enableHaptics") ?: true,
            previousVersion = snap.getString("previousVersion")?.trim().orEmpty(),
            previousVersionCode = (snap.getLong("previousVersionCode") ?: 0L).toInt().coerceAtLeast(0),
            previousMinimumRequiredVersion = snap.getString("previousMinimumRequiredVersion")?.trim().orEmpty(),
            previousReleaseNotes = snap.getString("previousReleaseNotes")?.trim().orEmpty(),
            previousBugFixes = snap.getString("previousBugFixes")?.trim().orEmpty(),
            publishedByEmail = snap.getString("publishedByEmail")?.trim().orEmpty(),
            updatedAtEpochMs = snap.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
        )
    }
}
