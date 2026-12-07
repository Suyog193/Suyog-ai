package com.example.data.local

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class GuestFeatureType {
    CHAT,
    PHOTO,
    VIDEO
}

/**
 * Tracks local session creation counters across AI Chat, AI Photo, and AI Video.
 * All users (Guest, Signed-In, and Owner) enjoy 100% unlimited usage with zero locks.
 */
data class GuestQuotaStatus(
    val chatUses: Int = 0,
    val photoUses: Int = 0,
    val videoUses: Int = 0,
    val maxUsesPerFeature: Int = GuestQuotaManager.UNLIMITED_USES
) {
    val isUnlimited: Boolean get() = true
    val chatRemaining: Int get() = Int.MAX_VALUE
    val photoRemaining: Int get() = Int.MAX_VALUE
    val videoRemaining: Int get() = Int.MAX_VALUE

    val reachedLimitFeature: GuestFeatureType?
        get() = null

    val isLimitReached: Boolean
        get() = false

    val minRemaining: Int
        get() = Int.MAX_VALUE
}

/**
 * Tracks local usage stats across AI Chat, AI Photo, and AI Video without enforcing any limit.
 * Google Sign-In remains optional for multi-device Cloud Sync and Owner Admin tools.
 */
class GuestQuotaManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _quotaState = MutableStateFlow(readSnapshot())
    val quotaState: StateFlow<GuestQuotaStatus> = _quotaState.asStateFlow()

    private fun readSnapshot(): GuestQuotaStatus = GuestQuotaStatus(
        chatUses = prefs.getInt(KEY_CHAT_USES, 0).coerceAtLeast(0),
        photoUses = prefs.getInt(KEY_PHOTO_USES, 0).coerceAtLeast(0),
        videoUses = prefs.getInt(KEY_VIDEO_USES, 0).coerceAtLeast(0),
        maxUsesPerFeature = UNLIMITED_USES
    )

    fun currentStatus(): GuestQuotaStatus = _quotaState.value

    fun canUseFeatureInGuestMode(): Boolean = true

    fun recordUsage(feature: GuestFeatureType): GuestQuotaStatus {
        val current = _quotaState.value
        val updated = when (feature) {
            GuestFeatureType.CHAT -> current.copy(chatUses = current.chatUses + 1)
            GuestFeatureType.PHOTO -> current.copy(photoUses = current.photoUses + 1)
            GuestFeatureType.VIDEO -> current.copy(videoUses = current.videoUses + 1)
        }
        prefs.edit {
            putInt(KEY_CHAT_USES, updated.chatUses)
            putInt(KEY_PHOTO_USES, updated.photoUses)
            putInt(KEY_VIDEO_USES, updated.videoUses)
        }
        _quotaState.value = updated
        return updated
    }

    companion object {
        const val UNLIMITED_USES = Int.MAX_VALUE
        const val MAX_GUEST_USES = Int.MAX_VALUE
        private const val PREFS_NAME = "suyog_studio_workspace"
        private const val KEY_CHAT_USES = "guest_chat_uses"
        private const val KEY_PHOTO_USES = "guest_photo_uses"
        private const val KEY_VIDEO_USES = "guest_video_uses"
    }
}
