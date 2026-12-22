package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.safeFirebaseAuthOrNull
import com.example.core.safeFirestoreOrNull
import com.example.data.model.AspectRatioOption
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.CreationStatus
import com.example.data.model.CreationType
import com.example.data.model.StudioCreation
import com.example.data.model.UserProfile
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Authenticated, owner-scoped Firestore repository backed by the provisioned named database
 * (`R.string.firestore_database_id`) and validated against `/firestore.rules`.
 */
class StudioFirestoreRepository(context: Context) : StudioRepository {

    private val appContext = context.applicationContext
    private val databaseId: String = runCatching {
        appContext.getString(R.string.firestore_database_id)
    }.getOrDefault("")
    private val firestoreOrNull: FirebaseFirestore? by lazy {
        safeFirestoreOrNull(appContext, databaseId)
    }
    private val authOrNull
        get() = safeFirebaseAuthOrNull(appContext)

    private fun requireDb(): FirebaseFirestore =
        firestoreOrNull
            ?: throw IllegalStateException("Cloud sync is unavailable in this build configuration.")

    private fun requireUid(): String =
        authOrNull?.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to sync your studio data.")

    private fun userDoc(uid: String) = requireDb().collection("users").document(uid)
    private fun sessionsCol(uid: String) = userDoc(uid).collection("chatSessions")
    private fun messagesCol(uid: String, sessionId: String) =
        sessionsCol(uid).document(sessionId).collection("messages")
    private fun creationsCol(uid: String) = userDoc(uid).collection("creations")

    private fun Map<String, Any?>.stripNulls(): Map<String, Any> {
        val result = HashMap<String, Any>(size)
        for ((k, v) in this) {
            if (v != null) result[k] = v
        }
        return result
    }

    private suspend fun ensureAuthTokenReady(uid: String) {
        val user = authOrNull?.currentUser ?: return
        if (user.uid != uid) return
        try {
            user.getIdToken(false).await()
        } catch (err: CancellationException) {
            throw err
        } catch (_: Exception) {
            // Proceed with cached token if network refresh fails transiently.
        }
    }

    override suspend fun ensureUserProfile(): Result<Unit> {
        if (firestoreOrNull == null) {
            return Result.failure(IllegalStateException("Cloud sync is unavailable in this build."))
        }
        val user = authOrNull?.currentUser
            ?: return Result.failure(IllegalStateException("Google Sign-In required."))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            ensureAuthTokenReady(uid)
            val docRef = userDoc(uid)
            val snap = docRef.get().await()
            val displayName = user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(100)
                ?: user.email?.substringBefore('@')?.takeIf { it.isNotBlank() }?.take(100)
                ?: "Creator"
            val email = user.email?.trim()?.takeIf { it.isNotBlank() }?.take(200)
            val photoUrl = user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.take(1000)

            if (!snap.exists()) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photoUrl,
                    "preferredAspectRatio" to AspectRatioOption.LANDSCAPE_16_9.wireValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
                docRef.set(payload).await()
            } else {
                val updates = mapOf<String, Any?>(
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photoUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).stripNulls()
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            if (authOrNull?.currentUser?.uid == uid) {
                handleFirestoreError(err, OperationType.WRITE, path)
            }
            Result.failure(err)
        }
    }

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = userId.takeIf { it.isNotBlank() } ?: return@flow
        if (firestoreOrNull == null || authOrNull?.currentUser?.uid != uid) {
            emit(null)
            return@flow
        }
        ensureAuthTokenReady(uid)
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    snap.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (authOrNull?.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun updatePreferredAspectRatio(option: AspectRatioOption): Result<Unit> {
        var path = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUid()
            path = "users/$uid"
            userDoc(uid).update(
                mapOf(
                    "preferredAspectRatio" to option.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            handleFirestoreError(err, OperationType.UPDATE, path)
            Result.failure(err)
        }
    }

    override fun observeChatSessions(userId: String): Flow<List<ChatSession>> = flow {
        val uid = userId.takeIf { it.isNotBlank() } ?: return@flow
        if (firestoreOrNull == null || authOrNull?.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        ensureAuthTokenReady(uid)
        val path = "users/$uid/chatSessions"
        emitAll(
            sessionsCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        doc.toObject(
                            ChatSession::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (authOrNull?.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> = flow {
        val uid = userId.takeIf { it.isNotBlank() } ?: return@flow
        if (firestoreOrNull == null || authOrNull?.currentUser?.uid != uid || sessionId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        ensureAuthTokenReady(uid)
        val path = "users/$uid/chatSessions/$sessionId/messages"
        emitAll(
            messagesCol(uid, sessionId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(200)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        doc.toObject(
                            ChatMessage::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (authOrNull?.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun createChatSession(
        title: String,
        mode: ChatWorkspaceMode,
        modelUsed: String
    ): Result<String> {
        var path = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/chatSessions"
        return try {
            val uid = requireUid()
            val safeTitle = title.trim().ifBlank { "New Studio Session" }.take(120)
            val safeModel = modelUsed.trim().ifBlank { "gemini-4-hydrogen" }.take(80)
            val docRef = sessionsCol(uid).document()
            path = docRef.path
            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "title" to safeTitle,
                "mode" to mode.wireValue,
                "modelUsed" to safeModel,
                "messageCount" to 0L,
                "lastMessagePreview" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            handleFirestoreError(err, OperationType.CREATE, path)
            Result.failure(err)
        }
    }

    override suspend fun appendChatMessage(
        sessionId: String,
        role: String,
        text: String,
        hasImageAttachment: Boolean,
        modelUsed: String,
        newMessageCount: Long,
        updatedTitle: String?
    ): Result<Unit> {
        var path = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/chatSessions/$sessionId/messages"
        return try {
            val uid = requireUid()
            val safeRole = if (role == "model") "model" else "user"
            val safeText = text.trim().ifBlank { " " }.take(20_000)
            val safeModel = modelUsed.trim().take(80)
            val safeCount = newMessageCount.coerceIn(0L, 10_000L)

            val msgRef = messagesCol(uid, sessionId).document()
            path = msgRef.path
            val msgPayload = hashMapOf<String, Any>(
                "userId" to uid,
                "sessionId" to sessionId,
                "role" to safeRole,
                "text" to safeText,
                "hasImageAttachment" to hasImageAttachment,
                "modelUsed" to safeModel,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val sessionUpdates = hashMapOf<String, Any>(
                "messageCount" to safeCount,
                "lastMessagePreview" to safeText.replace('\n', ' ').take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!updatedTitle.isNullOrBlank()) {
                sessionUpdates["title"] = updatedTitle.trim().take(120)
            }
            if (safeModel.isNotBlank()) {
                sessionUpdates["modelUsed"] = safeModel
            }

            val batch = requireDb().batch()
            batch.set(msgRef, msgPayload)
            batch.update(sessionsCol(uid).document(sessionId), sessionUpdates)
            batch.commit().await()
            Result.success(Unit)
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            handleFirestoreError(err, OperationType.WRITE, path)
            Result.failure(err)
        }
    }

    override suspend fun deleteChatSession(sessionId: String): Result<Unit> {
        var path = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/chatSessions/$sessionId"
        return try {
            val uid = requireUid()
            path = "users/$uid/chatSessions/$sessionId"
            // Delete message subcollection in bounded batches (Firestore batch limit is 500 ops)
            // so long conversations (>200 messages) never leave orphaned message documents.
            while (true) {
                val chunk = messagesCol(uid, sessionId).limit(400).get().await()
                if (chunk.isEmpty) break
                val msgBatch = requireDb().batch()
                chunk.documents.forEach { msgBatch.delete(it.reference) }
                msgBatch.commit().await()
                if (chunk.size() < 400) break
            }
            sessionsCol(uid).document(sessionId).delete().await()
            Result.success(Unit)
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            handleFirestoreError(err, OperationType.DELETE, path)
            Result.failure(err)
        }
    }

    override fun observeCreations(userId: String): Flow<List<StudioCreation>> = flow {
        val uid = userId.takeIf { it.isNotBlank() } ?: return@flow
        if (firestoreOrNull == null || authOrNull?.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        ensureAuthTokenReady(uid)
        val path = "users/$uid/creations"
        emitAll(
            creationsCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(80)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        doc.toObject(
                            StudioCreation::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (authOrNull?.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun saveCreation(
        type: CreationType,
        title: String,
        prompt: String,
        enhancedPrompt: String?,
        aspectRatio: AspectRatioOption,
        stylePreset: String,
        status: CreationStatus,
        localFilePath: String?,
        durationSeconds: Int,
        sceneCount: Int,
        sceneSummaries: List<String>,
        modelUsed: String
    ): Result<String> {
        var path = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/creations"
        return try {
            val uid = requireUid()
            val safeTitle = title.trim().ifBlank { "Untitled Creation" }.take(140)
            val safePrompt = prompt.trim().ifBlank { safeTitle }.take(4_000)
            val safeEnhanced = enhancedPrompt?.trim()?.takeIf { it.isNotBlank() }?.take(4_000)
            val safeStyle = stylePreset.trim().take(80)
            val safePath = localFilePath?.trim()?.takeIf { it.isNotBlank() }?.take(500)
            val safeDuration = durationSeconds.coerceIn(0, 120).toLong()
            val safeScenes = sceneCount.coerceIn(0, 12).toLong()
            val safeSummaries = sceneSummaries.take(12).map { it.trim().take(500) }
            val safeModel = modelUsed.trim().ifBlank { "gemini-4-hydrogen" }.take(80)

            val docRef = creationsCol(uid).document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "type" to type.wireValue,
                "title" to safeTitle,
                "prompt" to safePrompt,
                "enhancedPrompt" to safeEnhanced,
                "aspectRatio" to aspectRatio.wireValue,
                "stylePreset" to safeStyle,
                "status" to status.wireValue,
                "localFilePath" to safePath,
                "durationSeconds" to safeDuration,
                "sceneCount" to safeScenes,
                "sceneSummaries" to safeSummaries,
                "modelUsed" to safeModel,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).stripNulls()
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            handleFirestoreError(err, OperationType.CREATE, path)
            Result.failure(err)
        }
    }

    override suspend fun deleteCreation(creationId: String): Result<Unit> {
        var path = "users/${authOrNull?.currentUser?.uid ?: "unauthenticated"}/creations/$creationId"
        return try {
            val uid = requireUid()
            path = "users/$uid/creations/$creationId"
            creationsCol(uid).document(creationId).delete().await()
            Result.success(Unit)
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            handleFirestoreError(err, OperationType.DELETE, path)
            Result.failure(err)
        }
    }
}
