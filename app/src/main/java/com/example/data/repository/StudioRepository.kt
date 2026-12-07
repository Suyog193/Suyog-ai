package com.example.data.repository

import com.example.data.model.AspectRatioOption
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.CreationStatus
import com.example.data.model.CreationType
import com.example.data.model.StudioCreation
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow

/**
 * Common data contract implemented by [StudioFirestoreRepository] for signed-in Google users
 * and [com.example.data.local.LocalGuestStudioRepository] for local Guest Mode sessions.
 */
interface StudioRepository {
    suspend fun ensureUserProfile(): Result<Unit>
    fun observeUserProfile(userId: String): Flow<UserProfile?>
    suspend fun updatePreferredAspectRatio(option: AspectRatioOption): Result<Unit>

    fun observeChatSessions(userId: String): Flow<List<ChatSession>>
    fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>>

    suspend fun createChatSession(
        title: String,
        mode: ChatWorkspaceMode,
        modelUsed: String = "gemini-4-hydrogen"
    ): Result<String>

    suspend fun appendChatMessage(
        sessionId: String,
        role: String,
        text: String,
        hasImageAttachment: Boolean,
        modelUsed: String,
        newMessageCount: Long,
        updatedTitle: String? = null
    ): Result<Unit>

    suspend fun deleteChatSession(sessionId: String): Result<Unit>

    fun observeCreations(userId: String): Flow<List<StudioCreation>>

    suspend fun saveCreation(
        type: CreationType,
        title: String,
        prompt: String,
        enhancedPrompt: String? = null,
        aspectRatio: AspectRatioOption = AspectRatioOption.LANDSCAPE_16_9,
        stylePreset: String = "Cinematic Neon",
        status: CreationStatus = CreationStatus.READY,
        localFilePath: String? = null,
        durationSeconds: Int = 0,
        sceneCount: Int = 0,
        sceneSummaries: List<String> = emptyList(),
        modelUsed: String = "gemini-4-hydrogen"
    ): Result<String>

    suspend fun deleteCreation(creationId: String): Result<Unit>
}
