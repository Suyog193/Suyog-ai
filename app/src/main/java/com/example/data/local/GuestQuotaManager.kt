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
 * Tracks Guest Mode usage across AI Chat, AI Photo, and AI Video.
 * Guest Mode allows strictly 3 total free uses ([GuestQuotaManager.MAX_GUEST_USES]);
 * once all 3 uses are completed, the user is directly prompted to sign in with Google
 * for unlimited access and automatic cloud history sync.
 */
data class GuestQuotaStatus(
    val chatUses: Int = 0,
    val photoUses: Int = 0,
    val videoUses: Int = 0,
    val maxTotalUses: Int = GuestQuotaManager.MAX_GUEST_USES
) {
    val totalUses: Int get() = (chatUses + photoUses + videoUses).coerceAtLeast(0)
    val remainingUses: Int get() = (maxTotalUses - totalUses).coerceAtLeast(0)
    val isUnlimited: Boolean get() = false

    val isLimitReached: Boolean
        get() = totalUses >= maxTotalUses

    val reachedLimitFeature: GuestFeatureType?
        get() = if (!isLimitReached) {
            null
        } else {
            when {
                videoUses >= chatUses && videoUses >= photoUses && videoUses > 0 -> GuestFeatureType.VIDEO
                photoUses >= chatUses && photoUses > 0 -> GuestFeatureType.PHOTO
                else -> GuestFeatureType.CHAT
            }
        }

    val minRemaining: Int
        get() = remainingUses
}

/**
 * Persists Guest Mode usage counts in SharedPreferences so closing or restarting the app
 * cannot reset the 3-use Guest Mode trial limit.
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
        maxTotalUses = MAX_GUEST_USES
    )

    fun currentStatus(): GuestQuotaStatus = _quotaState.value

    fun canUseFeatureInGuestMode(): Boolean = !_quotaState.value.isLimitReached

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
        const val MAX_GUEST_USES = 3
        private const val PREFS_NAME = "suyog_studio_workspace"
        private const val KEY_CHAT_USES = "guest_chat_uses"
        private const val KEY_PHOTO_USES = "guest_photo_uses"
        private const val KEY_VIDEO_USES = "guest_video_uses"
    }
}
