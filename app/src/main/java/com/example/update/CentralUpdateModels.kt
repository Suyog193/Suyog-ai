package com.example.update

import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppThemePreset
import com.example.data.model.AppliedReleaseBundle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DeploymentStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val isPubliclyDeliverable: Boolean
) {
    LIVE("LIVE", "Live", "लाइव", true),
    ROLLOUT("ROLLOUT", "Staged Rollout", "रोलआउट", true),
    STAGING("STAGING", "Staging Only", "स्टेजिंग", false),
    PAUSED("PAUSED", "Paused", "रुका हुआ", false),
    ROLLED_BACK("ROLLED_BACK", "Rolled Back", "रोलबैक", true);

    companion object {
        fun fromWire(raw: String?): DeploymentStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: LIVE
    }
}

data class CentralSoftwareUpdateConfig(
    val latestVersion: String,
    val latestVersionCode: Int,
    val minimumRequiredVersion: String,
    val releaseDate: String,
    val releaseNotes: String,
    val bugFixes: String,
    val updateAvailable: Boolean,
    val forceUpdate: Boolean,
    val notificationsEnabled: Boolean,
    val deploymentStatus: DeploymentStatus = DeploymentStatus.LIVE,
    val updateDeploymentUrl: String,
    val themePreset: String = AppThemePreset.BRIGHT_SKY_FAMILY.wireValue,
    val smoothnessPreset: String = AppSmoothnessMode.ULTRA_SMOOTH.wireValue,
    val enableUnlimitedAi: Boolean = true,
    val enableUltra4kMedia: Boolean = true,
    val enablePromptEnhancer: Boolean = true,
    val enableMultiAiChat: Boolean = true,
    val enableHaptics: Boolean = true,
    val previousVersion: String = "",
    val previousVersionCode: Int = 0,
    val previousMinimumRequiredVersion: String = "",
    val previousReleaseNotes: String = "",
    val previousBugFixes: String = "",
    val publishedByEmail: String = "",
    val updatedAtEpochMs: Long = 0L
) {
    val canRollback: Boolean
        get() = SemVerComparator.isValidSemVer(previousVersion) && previousVersionCode > 0

    fun toAppliedReleaseBundle(): AppliedReleaseBundle = AppliedReleaseBundle(
        versionName = latestVersion,
        versionCode = latestVersionCode,
        themePreset = AppThemePreset.fromWire(themePreset),
        smoothnessMode = AppSmoothnessMode.fromWire(smoothnessPreset),
        enableUnlimitedAi = enableUnlimitedAi,
        enableUltra4kMedia = enableUltra4kMedia,
        enablePromptEnhancer = enablePromptEnhancer,
        enableMultiAiChat = enableMultiAiChat,
        enableHaptics = enableHaptics
    )
}

data class PublishReleaseRequest(
    val latestVersion: String,
    val latestVersionCode: Int,
    val minimumRequiredVersion: String,
    val releaseDate: String,
    val releaseNotes: String,
    val bugFixes: String,
    val updateAvailable: Boolean,
    val forceUpdate: Boolean,
    val notificationsEnabled: Boolean,
    val deploymentStatus: DeploymentStatus = DeploymentStatus.LIVE,
    val updateDeploymentUrl: String,
    val themePreset: String = AppThemePreset.BRIGHT_SKY_FAMILY.wireValue,
    val smoothnessPreset: String = AppSmoothnessMode.ULTRA_SMOOTH.wireValue,
    val enableUnlimitedAi: Boolean = true,
    val enableUltra4kMedia: Boolean = true,
    val enablePromptEnhancer: Boolean = true,
    val enableMultiAiChat: Boolean = true,
    val enableHaptics: Boolean = true
)

data class UpdateCheckEvaluation(
    val installedVersion: String,
    val installedVersionCode: Int,
    val isNewerAvailable: Boolean,
    val isMandatoryUpdate: Boolean,
    val shouldNotifyUser: Boolean
)

object SemVerComparator {
    const val OWNER_ADMIN_EMAIL = "suyogssawant15@gmail.com"
    private val SEMVER_REGEX = Regex("^\\d+\\.\\d+\\.\\d+$")

    fun isVerifiedOwnerAdmin(email: String?, isEmailVerified: Boolean): Boolean {
        if (!isEmailVerified || email.isNullOrBlank()) return false
        return email.trim().equals(OWNER_ADMIN_EMAIL, ignoreCase = true)
    }

    fun isValidSemVer(version: String): Boolean {
        val trimmed = version.trim()
        return trimmed.length in 5..24 && SEMVER_REGEX.matches(trimmed)
    }

    /**
     * Compares two semantic versions (MAJOR.MINOR.PATCH).
     * Returns > 0 if v1 > v2, < 0 if v1 < v2, 0 if equal.
     */
    fun compare(v1: String, v2: String): Int {
        val p1 = parseParts(v1)
        val p2 = parseParts(v2)
        for (i in 0..2) {
            val diff = p1[i].compareTo(p2[i])
            if (diff != 0) return diff
        }
        return 0
    }

    private fun parseParts(raw: String): IntArray {
        val clean = raw.trim().substringBefore('-').substringBefore('+')
        val segments = clean.split('.')
        return IntArray(3) { idx ->
            segments.getOrNull(idx)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        }
    }

    /**
     * Strictly allows empty string OR valid HTTPS URLs to prevent unsafe URI schemes
     * (blocks javascript:, file:, data:, intent:, or cleartext http:).
     */
    fun isValidDeploymentUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return true
        if (trimmed.length > 500) return false
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val afterScheme = trimmed.substring(8)
        if (afterScheme.isBlank() || afterScheme.contains(" ")) return false
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return host.contains('.') && !host.startsWith('.') && !host.endsWith('.')
    }

    fun evaluate(
        installedVersion: String,
        installedVersionCode: Int,
        config: CentralSoftwareUpdateConfig
    ): UpdateCheckEvaluation {
        val publiclyActive = config.updateAvailable && config.deploymentStatus.isPubliclyDeliverable
        val hasValidLatest = isValidSemVer(config.latestVersion)
        val versionHigher = hasValidLatest && compare(config.latestVersion, installedVersion) > 0
        val codeHigher = config.latestVersionCode > installedVersionCode
        val isNewer = publiclyActive && (versionHigher || codeHigher)

        val belowMinimum = isValidSemVer(config.minimumRequiredVersion) &&
            compare(installedVersion, config.minimumRequiredVersion) < 0

        val isMandatory = (isNewer && config.forceUpdate) || (publiclyActive && belowMinimum)
        val shouldNotify = (isNewer || isMandatory) && (config.notificationsEnabled || isMandatory)

        return UpdateCheckEvaluation(
            installedVersion = installedVersion,
            installedVersionCode = installedVersionCode,
            isNewerAvailable = isNewer || isMandatory,
            isMandatoryUpdate = isMandatory,
            shouldNotifyUser = shouldNotify
        )
    }

    /**
     * Canonical release fingerprint combining semantic version and build code (e.g. "1.5.0|6").
     */
    fun releaseKey(versionName: String, versionCode: Int): String {
        val cleanVer = versionName.trim()
        return "$cleanVer|${versionCode.coerceAtLeast(0)}"
    }

    /**
     * Strictly decides whether a system notification should be posted for an available update.
     * Returns true ONLY when:
     * 1) The release is publicly deliverable & strictly newer than what the user already installed,
     * 2) Notifications are enabled for this release (or it is mandatory), AND
     * 3) This exact release (version + build code) has NOT already been notified or installed.
     */
    fun shouldPostReleaseNotification(
        installedVersion: String,
        installedVersionCode: Int,
        availableVersionName: String,
        availableVersionCode: Int,
        notificationsEnabled: Boolean,
        isMandatoryUpdate: Boolean,
        lastNotifiedVersionCode: Int,
        lastNotifiedReleaseKey: String,
        centralConfig: CentralSoftwareUpdateConfig? = null
    ): Boolean {
        if (!notificationsEnabled && !isMandatoryUpdate) return false

        // If a central config is attached, enforce public release availability strictly
        if (centralConfig != null) {
            val eval = evaluate(installedVersion, installedVersionCode, centralConfig)
            if (!eval.isNewerAvailable || !eval.shouldNotifyUser) return false
        } else {
            val verHigher = isValidSemVer(availableVersionName) &&
                compare(availableVersionName, installedVersion) > 0
            val codeHigher = availableVersionCode > installedVersionCode
            if (!verHigher && !codeHigher) return false
        }

        // Never notify again for an already-installed or already-notified release
        val candidateKey = releaseKey(availableVersionName, availableVersionCode)
        if (lastNotifiedReleaseKey.isNotBlank() && lastNotifiedReleaseKey.equals(candidateKey, ignoreCase = true)) {
            return false
        }

        val lastNotifiedVer = lastNotifiedReleaseKey.substringBefore('|', "")
        val strictlyHigherVerThanNotified = isValidSemVer(availableVersionName) &&
            isValidSemVer(lastNotifiedVer) &&
            compare(availableVersionName, lastNotifiedVer) > 0
        val strictlyHigherCodeThanNotified = availableVersionCode > lastNotifiedVersionCode

        if (!strictlyHigherCodeThanNotified && !strictlyHigherVerThanNotified) {
            return false
        }

        // Also block if available build is <= what's already installed AND version isn't strictly newer
        val installedAlreadyCoversIt = availableVersionCode <= installedVersionCode &&
            !(isValidSemVer(availableVersionName) && compare(availableVersionName, installedVersion) > 0)
        return !installedAlreadyCoversIt
    }

    fun todayDateLabel(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun formatDateTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.getDefault()).format(Date(epochMs))
    }
}
