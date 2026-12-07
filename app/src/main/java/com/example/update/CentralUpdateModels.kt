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
    val themePreset: String = AppThemePreset.EMERALD_AMOLED.wireValue,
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
    val themePreset: String = AppThemePreset.EMERALD_AMOLED.wireValue,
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

    fun todayDateLabel(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun formatDateTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.getDefault()).format(Date(epochMs))
    }
}
