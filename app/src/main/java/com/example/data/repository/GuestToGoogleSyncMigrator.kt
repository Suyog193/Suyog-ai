package com.example.data.repository

import android.util.Log
import com.example.data.local.LocalGuestStudioRepository
import com.example.data.local.WorkspaceStateStorage
import com.example.data.model.AspectRatioOption
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.CreationStatus
import com.example.data.model.CreationType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "GuestSyncMigrator"

data class GuestMigrationResult(
    val migratedSessions: Int,
    val migratedCreations: Int
)

/**
 * Automatically migrates all locally stored Guest Mode history (chat sessions, messages,
 * generated photos, rendered MP4 reels, saved prompts, and aspect-ratio preference)
 * into the user's Google-authenticated Firestore account.
 *
 * Each migrated session/creation is removed from local guest storage only after its Firestore
 * write succeeds, preventing data loss on transient network failures and preventing duplicates.
 */
class GuestToGoogleSyncMigrator(
    private val localGuestRepository: LocalGuestStudioRepository,
    private val firestoreRepository: StudioFirestoreRepository,
    private val workspaceStore: WorkspaceStateStorage
) {
    suspend fun migrateIfNeeded(): GuestMigrationResult? = migrationMutex.withLock {
        if (!localGuestRepository.hasPendingGuestHistory()) return@withLock null
        val snapshot = localGuestRepository.getMigrationSnapshot()
        if (snapshot.isEmpty) return@withLock null

        val profileResult = firestoreRepository.ensureUserProfile()
        if (profileResult.isFailure) {
            Log.w(TAG, "Deferring guest migration until Firestore profile is ready", profileResult.exceptionOrNull())
            return@withLock null
        }

        // Sync preferred aspect ratio (best-effort).
        firestoreRepository.updatePreferredAspectRatio(snapshot.preferredAspectRatio)

        var migratedSessions = 0
        var migratedCreations = 0
        var hadAnyFailure = false
        val currentOpenSessionId = workspaceStore.getLastSessionId()

        for (guestSession in snapshot.sessions) {
            val mode = ChatWorkspaceMode.fromWire(guestSession.mode)
            val createdIdResult = firestoreRepository.createChatSession(
                title = guestSession.title,
                mode = mode,
                modelUsed = guestSession.modelUsed
            )
            val newSessionId = createdIdResult.getOrNull()
            if (newSessionId == null) {
                Log.w(TAG, "Failed to migrate guest session ${guestSession.id}", createdIdResult.exceptionOrNull())
                hadAnyFailure = true
                continue
            }

            val guestMessages = snapshot.messagesBySession[guestSession.id].orEmpty()
            var allMessagesSynced = true
            guestMessages.forEachIndexed { idx, msg ->
                val appendRes = firestoreRepository.appendChatMessage(
                    sessionId = newSessionId,
                    role = msg.role,
                    text = msg.text,
                    hasImageAttachment = msg.hasImageAttachment,
                    modelUsed = msg.modelUsed,
                    newMessageCount = (idx + 1).toLong(),
                    updatedTitle = if (idx == 0) guestSession.title else null
                )
                if (appendRes.isFailure) {
                    allMessagesSynced = false
                    hadAnyFailure = true
                    Log.w(TAG, "Failed to migrate message $idx of guest session ${guestSession.id}", appendRes.exceptionOrNull())
                }
            }

            if (allMessagesSynced) {
                migratedSessions++
                if (currentOpenSessionId == guestSession.id) {
                    workspaceStore.saveLastSessionId(newSessionId)
                }
                localGuestRepository.deleteChatSession(guestSession.id)
            }
        }

        for (creation in snapshot.creations) {
            val saveRes = firestoreRepository.saveCreation(
                type = CreationType.fromWire(creation.type),
                title = creation.title,
                prompt = creation.prompt,
                enhancedPrompt = creation.enhancedPrompt,
                aspectRatio = AspectRatioOption.fromWire(creation.aspectRatio),
                stylePreset = creation.stylePreset,
                status = CreationStatus.fromWire(creation.status),
                localFilePath = creation.localFilePath,
                durationSeconds = creation.durationSeconds.toInt(),
                sceneCount = creation.sceneCount.toInt(),
                sceneSummaries = creation.sceneSummaries,
                modelUsed = creation.modelUsed
            )
            if (saveRes.isSuccess) {
                migratedCreations++
                localGuestRepository.deleteCreation(creation.id)
            } else {
                hadAnyFailure = true
                Log.w(TAG, "Failed to migrate guest creation ${creation.id}", saveRes.exceptionOrNull())
            }
        }

        if (!hadAnyFailure && !localGuestRepository.hasPendingGuestHistory()) {
            localGuestRepository.clearAfterMigration()
        }

        if (migratedSessions > 0 || migratedCreations > 0) {
            Log.i(TAG, "Synced $migratedSessions guest chat(s) & $migratedCreations creation(s) to Google Cloud.")
            GuestMigrationResult(
                migratedSessions = migratedSessions,
                migratedCreations = migratedCreations
            )
        } else {
            null
        }
    }

    companion object {
        private val migrationMutex = Mutex()
    }
}
