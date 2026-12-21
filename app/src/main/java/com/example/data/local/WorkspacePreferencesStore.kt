package com.example.data.local

import android.content.Context
import androidx.core.content.edit
import com.example.data.model.AppLanguage
import com.example.data.model.AppSmoothnessMode
import com.example.data.model.AppTheme
import com.example.data.model.AppThemePreset
import com.example.data.model.AppliedReleaseBundle
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.StudioTab
import java.util.UUID

interface WorkspaceStateStorage {
    fun getLastTab(): StudioTab
    fun saveLastTab(tab: StudioTab)

    fun getLastWorkspaceMode(): ChatWorkspaceMode
    fun saveLastWorkspaceMode(mode: ChatWorkspaceMode)

    fun getLastSessionId(): String?
    fun saveLastSessionId(sessionId: String?)

    fun getChatDraft(): String
    fun saveChatDraft(draft: String)

    fun getImagePromptDraft(): String
    fun saveImagePromptDraft(draft: String)

    fun getVideoConceptDraft(): String
    fun saveVideoConceptDraft(draft: String)

    fun getAppLanguage(): AppLanguage
    fun saveAppLanguage(language: AppLanguage)

    fun isAutoConfirmGenerationEnabled(): Boolean
    fun setAutoConfirmGenerationEnabled(enabled: Boolean)

    fun getSavedAccountEmail(): String?
    fun getSavedAccountName(): String?
    fun saveSignedInAccount(email: String?, displayName: String?)
    fun wasExplicitlySignedOut(): Boolean
    fun markExplicitlySignedOut()

    fun getSmoothnessMode(): AppSmoothnessMode
    fun saveSmoothnessMode(mode: AppSmoothnessMode)

    fun isHapticsEnabled(): Boolean
    fun setHapticsEnabled(enabled: Boolean)

    fun isAutoCheckUpdatesEnabled(): Boolean
    fun setAutoCheckUpdatesEnabled(enabled: Boolean)

    fun getLastUpdateCheckEpochMs(): Long
    fun saveLastUpdateCheckEpochMs(epochMs: Long)

    fun getLastKnownVersionCode(): Int
    fun saveLastKnownVersionCode(versionCode: Int)

    fun getAppliedCloudVersionName(): String
    fun getAppliedCloudVersionCode(): Int
    fun getAppliedCloudUpdatedAtMs(): Long
    fun saveAppliedCloudUpdate(versionName: String, versionCode: Int, updatedAtMs: Long)

    fun getAppTheme(): AppTheme
    fun saveAppTheme(theme: AppTheme)

    fun getAppliedThemePreset(): AppThemePreset
    fun saveAppliedThemePreset(preset: AppThemePreset)

    fun getAppliedReleaseBundle(): AppliedReleaseBundle
    fun saveAppliedReleaseBundle(bundle: AppliedReleaseBundle)

    fun getLastNotifiedUpdateVersionCode(): Int
    fun saveLastNotifiedUpdateVersionCode(versionCode: Int)

    fun getLastNotifiedReleaseKey(): String
    fun saveLastNotifiedReleaseKey(releaseKey: String)

    fun getDismissedUpdateVersion(): String?
    fun saveDismissedUpdateVersion(versionName: String?)

    fun hasRegisteredDeviceInstall(): Boolean
    fun markDeviceInstallRegistered()

    fun getOrCreateDeviceInstallId(): String
}

/**
 * Synchronous SharedPreferences store so the active tab, workspace mode,
 * selected language (English/Hindi), saved Google account auto-login preference,
 * auto-confirm preference, and unsent drafts restore on frame 0.
 */
class WorkspacePreferencesStore(
    context: Context
) : WorkspaceStateStorage {

    private val prefs = context.applicationContext.getSharedPreferences(
        "suyog_studio_workspace",
        Context.MODE_PRIVATE
    )

    override fun getLastTab(): StudioTab {
        val raw = prefs.getString(KEY_LAST_TAB, StudioTab.HOME.route)
        return StudioTab.fromSavedRoute(raw)
    }

    override fun saveLastTab(tab: StudioTab) {
        prefs.edit { putString(KEY_LAST_TAB, tab.route) }
    }

    override fun getLastWorkspaceMode(): ChatWorkspaceMode {
        return ChatWorkspaceMode.fromWire(prefs.getString(KEY_LAST_MODE, ChatWorkspaceMode.CHAT.wireValue))
    }

    override fun saveLastWorkspaceMode(mode: ChatWorkspaceMode) {
        prefs.edit { putString(KEY_LAST_MODE, mode.wireValue) }
    }

    override fun getLastSessionId(): String? {
        return prefs.getString(KEY_LAST_SESSION_ID, null)?.takeIf { it.isNotBlank() }
    }

    override fun saveLastSessionId(sessionId: String?) {
        prefs.edit {
            if (sessionId.isNullOrBlank()) remove(KEY_LAST_SESSION_ID)
            else putString(KEY_LAST_SESSION_ID, sessionId)
        }
    }

    override fun getChatDraft(): String = prefs.getString(KEY_CHAT_DRAFT, "").orEmpty()

    override fun saveChatDraft(draft: String) {
        prefs.edit { putString(KEY_CHAT_DRAFT, draft) }
    }

    override fun getImagePromptDraft(): String = prefs.getString(KEY_IMAGE_DRAFT, "").orEmpty()

    override fun saveImagePromptDraft(draft: String) {
        prefs.edit { putString(KEY_IMAGE_DRAFT, draft) }
    }

    override fun getVideoConceptDraft(): String = prefs.getString(KEY_VIDEO_DRAFT, "").orEmpty()

    override fun saveVideoConceptDraft(draft: String) {
        prefs.edit { putString(KEY_VIDEO_DRAFT, draft) }
    }

    override fun getAppLanguage(): AppLanguage {
        return AppLanguage.fromWire(prefs.getString(KEY_APP_LANGUAGE, AppLanguage.ENGLISH.wireValue))
    }

    override fun saveAppLanguage(language: AppLanguage) {
        prefs.edit { putString(KEY_APP_LANGUAGE, language.wireValue) }
    }

    override fun isAutoConfirmGenerationEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_CONFIRM_GEN, true)

    override fun setAutoConfirmGenerationEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_CONFIRM_GEN, enabled) }
    }

    override fun getSavedAccountEmail(): String? =
        prefs.getString(KEY_SAVED_ACCOUNT_EMAIL, null)?.takeIf { it.isNotBlank() }

    override fun getSavedAccountName(): String? =
        prefs.getString(KEY_SAVED_ACCOUNT_NAME, null)?.takeIf { it.isNotBlank() }

    override fun saveSignedInAccount(email: String?, displayName: String?) {
        prefs.edit {
            if (!email.isNullOrBlank()) putString(KEY_SAVED_ACCOUNT_EMAIL, email.trim())
            if (!displayName.isNullOrBlank()) putString(KEY_SAVED_ACCOUNT_NAME, displayName.trim())
            putBoolean(KEY_EXPLICITLY_SIGNED_OUT, false)
        }
    }

    override fun wasExplicitlySignedOut(): Boolean =
        prefs.getBoolean(KEY_EXPLICITLY_SIGNED_OUT, false)

    override fun markExplicitlySignedOut() {
        prefs.edit {
            putBoolean(KEY_EXPLICITLY_SIGNED_OUT, true)
        }
    }

    override fun getSmoothnessMode(): AppSmoothnessMode =
        AppSmoothnessMode.fromWire(prefs.getString(KEY_SMOOTHNESS_MODE, AppSmoothnessMode.ULTRA_SMOOTH.wireValue))

    override fun saveSmoothnessMode(mode: AppSmoothnessMode) {
        prefs.edit { putString(KEY_SMOOTHNESS_MODE, mode.wireValue) }
    }

    override fun isHapticsEnabled(): Boolean =
        prefs.getBoolean(KEY_HAPTICS_ENABLED, true)

    override fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_HAPTICS_ENABLED, enabled) }
    }

    override fun isAutoCheckUpdatesEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)

    override fun setAutoCheckUpdatesEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_CHECK_UPDATES, enabled) }
    }

    override fun getLastUpdateCheckEpochMs(): Long =
        prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)

    override fun saveLastUpdateCheckEpochMs(epochMs: Long) {
        prefs.edit { putLong(KEY_LAST_UPDATE_CHECK_MS, epochMs) }
    }

    override fun getLastKnownVersionCode(): Int =
        prefs.getInt(KEY_LAST_KNOWN_VERSION_CODE, 0)

    override fun saveLastKnownVersionCode(versionCode: Int) {
        prefs.edit { putInt(KEY_LAST_KNOWN_VERSION_CODE, versionCode) }
    }

    override fun getAppliedCloudVersionName(): String =
        prefs.getString(KEY_APPLIED_CLOUD_VERSION_NAME, "").orEmpty()

    override fun getAppliedCloudVersionCode(): Int =
        prefs.getInt(KEY_APPLIED_CLOUD_VERSION_CODE, 0)

    override fun getAppliedCloudUpdatedAtMs(): Long =
        prefs.getLong(KEY_APPLIED_CLOUD_UPDATED_AT_MS, 0L)

    override fun saveAppliedCloudUpdate(versionName: String, versionCode: Int, updatedAtMs: Long) {
        prefs.edit {
            putString(KEY_APPLIED_CLOUD_VERSION_NAME, versionName.trim())
            putInt(KEY_APPLIED_CLOUD_VERSION_CODE, versionCode)
            putLong(KEY_APPLIED_CLOUD_UPDATED_AT_MS, updatedAtMs)
        }
    }

    override fun getAppTheme(): AppTheme =
        AppTheme.fromWire(prefs.getString(KEY_APP_THEME, AppTheme.LIGHT.wireValue))

    override fun saveAppTheme(theme: AppTheme) {
        prefs.edit { putString(KEY_APP_THEME, theme.wireValue) }
    }

    override fun getAppliedThemePreset(): AppThemePreset =
        AppThemePreset.fromWire(prefs.getString(KEY_APPLIED_THEME_PRESET, AppThemePreset.BRIGHT_SKY_FAMILY.wireValue))

    override fun saveAppliedThemePreset(preset: AppThemePreset) {
        prefs.edit { putString(KEY_APPLIED_THEME_PRESET, preset.wireValue) }
    }

    override fun getAppliedReleaseBundle(): AppliedReleaseBundle {
        return AppliedReleaseBundle(
            versionName = getAppliedCloudVersionName(),
            versionCode = getAppliedCloudVersionCode(),
            themePreset = getAppliedThemePreset(),
            smoothnessMode = getSmoothnessMode(),
            enableUnlimitedAi = prefs.getBoolean(KEY_BUNDLE_UNLIMITED_AI, true),
            enableUltra4kMedia = prefs.getBoolean(KEY_BUNDLE_ULTRA_4K, true),
            enablePromptEnhancer = prefs.getBoolean(KEY_BUNDLE_PROMPT_ENHANCER, true),
            enableMultiAiChat = prefs.getBoolean(KEY_BUNDLE_MULTI_AI_CHAT, true),
            enableHaptics = isHapticsEnabled()
        )
    }

    override fun saveAppliedReleaseBundle(bundle: AppliedReleaseBundle) {
        prefs.edit {
            putString(KEY_APPLIED_THEME_PRESET, bundle.themePreset.wireValue)
            putString(KEY_SMOOTHNESS_MODE, bundle.smoothnessMode.wireValue)
            putBoolean(KEY_BUNDLE_UNLIMITED_AI, bundle.enableUnlimitedAi)
            putBoolean(KEY_BUNDLE_ULTRA_4K, bundle.enableUltra4kMedia)
            putBoolean(KEY_BUNDLE_PROMPT_ENHANCER, bundle.enablePromptEnhancer)
            putBoolean(KEY_BUNDLE_MULTI_AI_CHAT, bundle.enableMultiAiChat)
            putBoolean(KEY_HAPTICS_ENABLED, bundle.enableHaptics)
        }
    }

    override fun getLastNotifiedUpdateVersionCode(): Int =
        prefs.getInt(KEY_LAST_NOTIFIED_UPDATE_CODE, 0)

    override fun saveLastNotifiedUpdateVersionCode(versionCode: Int) {
        prefs.edit { putInt(KEY_LAST_NOTIFIED_UPDATE_CODE, versionCode) }
    }

    override fun getLastNotifiedReleaseKey(): String =
        prefs.getString(KEY_LAST_NOTIFIED_RELEASE_KEY, "").orEmpty()

    override fun saveLastNotifiedReleaseKey(releaseKey: String) {
        prefs.edit { putString(KEY_LAST_NOTIFIED_RELEASE_KEY, releaseKey.trim()) }
    }

    override fun getDismissedUpdateVersion(): String? =
        prefs.getString(KEY_DISMISSED_UPDATE_VERSION, null)?.takeIf { it.isNotBlank() }

    override fun saveDismissedUpdateVersion(versionName: String?) {
        prefs.edit {
            if (versionName.isNullOrBlank()) remove(KEY_DISMISSED_UPDATE_VERSION)
            else putString(KEY_DISMISSED_UPDATE_VERSION, versionName.trim())
        }
    }

    override fun hasRegisteredDeviceInstall(): Boolean =
        prefs.getBoolean(KEY_DEVICE_INSTALL_REGISTERED, false)

    override fun markDeviceInstallRegistered() {
        prefs.edit { putBoolean(KEY_DEVICE_INSTALL_REGISTERED, true) }
    }

    override fun getOrCreateDeviceInstallId(): String {
        val existing = prefs.getString(KEY_DEVICE_INSTALL_ID, null)?.trim()
        if (!existing.isNullOrBlank()) return existing
        val generated = "inst_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        prefs.edit { putString(KEY_DEVICE_INSTALL_ID, generated) }
        return generated
    }

    companion object {
        private const val KEY_LAST_TAB = "last_tab"
        private const val KEY_LAST_MODE = "last_workspace_mode"
        private const val KEY_LAST_SESSION_ID = "last_session_id"
        private const val KEY_CHAT_DRAFT = "chat_draft"
        private const val KEY_IMAGE_DRAFT = "image_prompt_draft"
        private const val KEY_VIDEO_DRAFT = "video_concept_draft"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_AUTO_CONFIRM_GEN = "auto_confirm_generation"
        private const val KEY_SAVED_ACCOUNT_EMAIL = "saved_account_email"
        private const val KEY_SAVED_ACCOUNT_NAME = "saved_account_name"
        private const val KEY_EXPLICITLY_SIGNED_OUT = "explicitly_signed_out"
        private const val KEY_SMOOTHNESS_MODE = "app_smoothness_mode"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
        private const val KEY_LAST_KNOWN_VERSION_CODE = "last_known_version_code"
        private const val KEY_APPLIED_CLOUD_VERSION_NAME = "applied_cloud_version_name"
        private const val KEY_APPLIED_CLOUD_VERSION_CODE = "applied_cloud_version_code"
        private const val KEY_APPLIED_CLOUD_UPDATED_AT_MS = "applied_cloud_updated_at_ms"
        private const val KEY_APP_THEME = "app_theme_mode"
        private const val KEY_APPLIED_THEME_PRESET = "applied_theme_preset_v3"
        private const val KEY_BUNDLE_UNLIMITED_AI = "bundle_unlimited_ai"
        private const val KEY_BUNDLE_ULTRA_4K = "bundle_ultra_4k"
        private const val KEY_BUNDLE_PROMPT_ENHANCER = "bundle_prompt_enhancer"
        private const val KEY_BUNDLE_MULTI_AI_CHAT = "bundle_multi_ai_chat"
        private const val KEY_LAST_NOTIFIED_UPDATE_CODE = "last_notified_update_version_code"
        private const val KEY_LAST_NOTIFIED_RELEASE_KEY = "last_notified_release_key"
        private const val KEY_DISMISSED_UPDATE_VERSION = "dismissed_update_version"
        private const val KEY_DEVICE_INSTALL_REGISTERED = "device_install_registered"
        private const val KEY_DEVICE_INSTALL_ID = "device_install_id"
    }
}
