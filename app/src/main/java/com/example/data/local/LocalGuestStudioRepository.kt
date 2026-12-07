package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.data.model.AspectRatioOption
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.ChatWorkspaceMode
import com.example.data.model.CreationStatus
import com.example.data.model.CreationType
import com.example.data.model.StudioCreation
import com.example.data.model.UserProfile
import com.example.data.repository.StudioRepository
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val TAG = "LocalGuestRepo"

data class GuestHistorySnapshot(
    val preferredAspectRatio: AspectRatioOption,
    val sessions: List<ChatSession>,
    val messagesBySession: Map<String, List<ChatMessage>>,
    val creations: List<StudioCreation>
) {
    val isEmpty: Boolean
        get() = sessions.isEmpty() && creations.isEmpty()
}

/**
 * Fully device-local repository for Guest Mode.
 * Never touches Firebase Firestore or anonymous auth; persists all guest chats, messages,
 * photos, rendered MP4 records, and saved prompts in JSON on device so they survive restarts
 * and can be migrated seamlessly into Firestore when the user signs in with Google.
 */
class LocalGuestStudioRepository(context: Context) : StudioRepository {

    private val storageFile = File(context.applicationContext.filesDir, "suyog_guest_history.json")
    private val lock = Any()

    private val profileFlow = MutableStateFlow(defaultGuestProfile(AspectRatioOption.LANDSCAPE_16_9))
    private val sessionsFlow = MutableStateFlow<List<ChatSession>>(emptyList())
    private val messagesFlow = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    private val creationsFlow = MutableStateFlow<List<StudioCreation>>(emptyList())

    init {
        loadFromDisk()
    }

    private fun defaultGuestProfile(ratio: AspectRatioOption): UserProfile = UserProfile(
        id = GUEST_USER_ID,
        userId = GUEST_USER_ID,
        displayName = "Guest Creator",
        email = null,
        photoUrl = null,
        preferredAspectRatio = ratio.wireValue,
        createdAt = Timestamp.now(),
        updatedAt = Timestamp.now()
    )

    fun hasPendingGuestHistory(): Boolean {
        synchronized(lock) {
            return sessionsFlow.value.isNotEmpty() || creationsFlow.value.isNotEmpty()
        }
    }

    fun getMigrationSnapshot(): GuestHistorySnapshot {
        synchronized(lock) {
            val ratio = AspectRatioOption.fromWire(profileFlow.value.preferredAspectRatio)
            return GuestHistorySnapshot(
                preferredAspectRatio = ratio,
                // Preserve chronological order (oldest first) so synced Firestore timestamps stay natural.
                sessions = sessionsFlow.value.reversed(),
                messagesBySession = messagesFlow.value.mapValues { it.value.toList() },
                creations = creationsFlow.value.reversed()
            )
        }
    }

    suspend fun clearAfterMigration() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            sessionsFlow.value = emptyList()
            messagesFlow.value = emptyMap()
            creationsFlow.value = emptyList()
            if (storageFile.exists()) {
                storageFile.delete()
            }
        }
    }

    override suspend fun ensureUserProfile(): Result<Unit> = Result.success(Unit)

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = profileFlow

    override suspend fun updatePreferredAspectRatio(option: AspectRatioOption): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                synchronized(lock) {
                    profileFlow.value = profileFlow.value.copy(
                        preferredAspectRatio = option.wireValue,
                        updatedAt = Timestamp.now()
                    )
                    persistToDiskLocked()
                }
            }
        }

    override fun observeChatSessions(userId: String): Flow<List<ChatSession>> = sessionsFlow

    override fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> =
        messagesFlow.map { it[sessionId].orEmpty() }

    override suspend fun createChatSession(
        title: String,
        mode: ChatWorkspaceMode,
        modelUsed: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val id = "guest_chat_${UUID.randomUUID().toString().take(10)}"
            val now = Timestamp.now()
            val session = ChatSession(
                id = id,
                userId = GUEST_USER_ID,
                title = title.trim().ifBlank { "New Studio Session" }.take(120),
                mode = mode.wireValue,
                modelUsed = modelUsed.trim().ifBlank { "gemini-4-hydrogen" }.take(80),
                messageCount = 0L,
                lastMessagePreview = "",
                createdAt = now,
                updatedAt = now
            )
            synchronized(lock) {
                sessionsFlow.value = listOf(session) + sessionsFlow.value
                messagesFlow.value = messagesFlow.value + (id to emptyList())
                persistToDiskLocked()
            }
            id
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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val now = Timestamp.now()
            val safeRole = if (role == "model") "model" else "user"
            val safeText = text.trim().ifBlank { " " }.take(20_000)
            val msg = ChatMessage(
                id = "guest_msg_${UUID.randomUUID().toString().take(10)}",
                userId = GUEST_USER_ID,
                sessionId = sessionId,
                role = safeRole,
                text = safeText,
                hasImageAttachment = hasImageAttachment,
                modelUsed = modelUsed.trim().take(80),
                createdAt = now
            )
            synchronized(lock) {
                val existingMsgs = messagesFlow.value[sessionId].orEmpty()
                messagesFlow.value = messagesFlow.value + (sessionId to (existingMsgs + msg))

                val updatedSessions = sessionsFlow.value.map { s ->
                    if (s.id == sessionId) {
                        s.copy(
                            title = if (!updatedTitle.isNullOrBlank()) updatedTitle.trim().take(120) else s.title,
                            messageCount = newMessageCount.coerceIn(0L, 10_000L),
                            lastMessagePreview = safeText.replace('\n', ' ').take(300),
                            modelUsed = modelUsed.ifBlank { s.modelUsed },
                            updatedAt = now
                        )
                    } else s
                }.sortedByDescending { it.updatedAt?.seconds ?: 0L }

                sessionsFlow.value = updatedSessions
                persistToDiskLocked()
            }
        }
    }

    override suspend fun deleteChatSession(sessionId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                synchronized(lock) {
                    sessionsFlow.value = sessionsFlow.value.filterNot { it.id == sessionId }
                    messagesFlow.value = messagesFlow.value - sessionId
                    persistToDiskLocked()
                }
            }
        }

    override fun observeCreations(userId: String): Flow<List<StudioCreation>> = creationsFlow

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
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val id = "guest_creation_${UUID.randomUUID().toString().take(10)}"
            val now = Timestamp.now()
            val safeTitle = title.trim().ifBlank { "Untitled Creation" }.take(140)
            val creation = StudioCreation(
                id = id,
                userId = GUEST_USER_ID,
                type = type.wireValue,
                title = safeTitle,
                prompt = prompt.trim().ifBlank { safeTitle }.take(4_000),
                enhancedPrompt = enhancedPrompt?.trim()?.takeIf { it.isNotBlank() }?.take(4_000),
                aspectRatio = aspectRatio.wireValue,
                stylePreset = stylePreset.trim().take(80),
                status = status.wireValue,
                localFilePath = localFilePath?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                durationSeconds = durationSeconds.coerceIn(0, 120).toLong(),
                sceneCount = sceneCount.coerceIn(0, 12).toLong(),
                sceneSummaries = sceneSummaries.take(12).map { it.trim().take(500) },
                modelUsed = modelUsed.trim().ifBlank { "gemini-4-hydrogen" }.take(80),
                createdAt = now,
                updatedAt = now
            )
            synchronized(lock) {
                creationsFlow.value = listOf(creation) + creationsFlow.value
                persistToDiskLocked()
            }
            id
        }
    }

    override suspend fun deleteCreation(creationId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                synchronized(lock) {
                    creationsFlow.value = creationsFlow.value.filterNot { it.id == creationId }
                    persistToDiskLocked()
                }
            }
        }

    private fun loadFromDisk() {
        synchronized(lock) {
            if (!storageFile.exists()) return
            try {
                val root = JSONObject(storageFile.readText())
                val ratio = AspectRatioOption.fromWire(root.optString("preferredAspectRatio", "16:9"))
                profileFlow.value = defaultGuestProfile(ratio)

                val sessionsArr = root.optJSONArray("sessions") ?: JSONArray()
                val loadedSessions = mutableListOf<ChatSession>()
                val loadedMessages = mutableMapOf<String, List<ChatMessage>>()

                for (i in 0 until sessionsArr.length()) {
                    val obj = sessionsArr.optJSONObject(i) ?: continue
                    val sessionId = obj.optString("id").ifBlank { continue }
                    val createdSec = obj.optLong("createdAtSec", System.currentTimeMillis() / 1000L)
                    val updatedSec = obj.optLong("updatedAtSec", createdSec)
                    loadedSessions.add(
                        ChatSession(
                            id = sessionId,
                            userId = GUEST_USER_ID,
                            title = obj.optString("title", "Studio Chat"),
                            mode = obj.optString("mode", ChatWorkspaceMode.CHAT.wireValue),
                            modelUsed = obj.optString("modelUsed", "gemini-4-hydrogen"),
                            messageCount = obj.optLong("messageCount", 0L),
                            lastMessagePreview = obj.optString("lastMessagePreview", ""),
                            createdAt = Timestamp(createdSec, 0),
                            updatedAt = Timestamp(updatedSec, 0)
                        )
                    )
                    val msgsArr = obj.optJSONArray("messages") ?: JSONArray()
                    val msgs = mutableListOf<ChatMessage>()
                    for (m in 0 until msgsArr.length()) {
                        val mObj = msgsArr.optJSONObject(m) ?: continue
                        val msgSec = mObj.optLong("createdAtSec", createdSec)
                        msgs.add(
                            ChatMessage(
                                id = mObj.optString("id", "guest_msg_$m"),
                                userId = GUEST_USER_ID,
                                sessionId = sessionId,
                                role = mObj.optString("role", "user"),
                                text = mObj.optString("text", ""),
                                hasImageAttachment = mObj.optBoolean("hasImageAttachment", false),
                                modelUsed = mObj.optString("modelUsed", ""),
                                createdAt = Timestamp(msgSec, 0)
                            )
                        )
                    }
                    loadedMessages[sessionId] = msgs
                }

                val creationsArr = root.optJSONArray("creations") ?: JSONArray()
                val loadedCreations = mutableListOf<StudioCreation>()
                for (i in 0 until creationsArr.length()) {
                    val obj = creationsArr.optJSONObject(i) ?: continue
                    val creationId = obj.optString("id").ifBlank { continue }
                    val createdSec = obj.optLong("createdAtSec", System.currentTimeMillis() / 1000L)
                    val updatedSec = obj.optLong("updatedAtSec", createdSec)
                    val summariesArr = obj.optJSONArray("sceneSummaries") ?: JSONArray()
                    val summaries = List(summariesArr.length()) { idx -> summariesArr.optString(idx) }
                    loadedCreations.add(
                        StudioCreation(
                            id = creationId,
                            userId = GUEST_USER_ID,
                            type = obj.optString("type", CreationType.IMAGE.wireValue),
                            title = obj.optString("title", "Untitled"),
                            prompt = obj.optString("prompt", ""),
                            enhancedPrompt = obj.optString("enhancedPrompt", "").ifBlank { null },
                            aspectRatio = obj.optString("aspectRatio", "16:9"),
                            stylePreset = obj.optString("stylePreset", "Cinematic Neon"),
                            status = obj.optString("status", CreationStatus.READY.wireValue),
                            localFilePath = obj.optString("localFilePath", "").ifBlank { null },
                            durationSeconds = obj.optLong("durationSeconds", 0L),
                            sceneCount = obj.optLong("sceneCount", 0L),
                            sceneSummaries = summaries,
                            modelUsed = obj.optString("modelUsed", "gemini-4-hydrogen"),
                            createdAt = Timestamp(createdSec, 0),
                            updatedAt = Timestamp(updatedSec, 0)
                        )
                    )
                }

                sessionsFlow.value = loadedSessions
                messagesFlow.value = loadedMessages
                creationsFlow.value = loadedCreations
            } catch (e: Exception) {
                Log.w(TAG, "Could not parse guest history file; starting clean.", e)
            }
        }
    }

    private fun persistToDiskLocked() {
        try {
            val root = JSONObject()
            root.put("preferredAspectRatio", profileFlow.value.preferredAspectRatio)

            val sessionsArr = JSONArray()
            sessionsFlow.value.forEach { session ->
                val obj = JSONObject().apply {
                    put("id", session.id)
                    put("title", session.title)
                    put("mode", session.mode)
                    put("modelUsed", session.modelUsed)
                    put("messageCount", session.messageCount)
                    put("lastMessagePreview", session.lastMessagePreview)
                    put("createdAtSec", session.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L))
                    put("updatedAtSec", session.updatedAt?.seconds ?: (System.currentTimeMillis() / 1000L))
                }
                val msgsArr = JSONArray()
                messagesFlow.value[session.id].orEmpty().forEach { msg ->
                    msgsArr.put(
                        JSONObject().apply {
                            put("id", msg.id)
                            put("role", msg.role)
                            put("text", msg.text)
                            put("hasImageAttachment", msg.hasImageAttachment)
                            put("modelUsed", msg.modelUsed)
                            put("createdAtSec", msg.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L))
                        }
                    )
                }
                obj.put("messages", msgsArr)
                sessionsArr.put(obj)
            }
            root.put("sessions", sessionsArr)

            val creationsArr = JSONArray()
            creationsFlow.value.forEach { creation ->
                val summariesArr = JSONArray()
                creation.sceneSummaries.forEach { summariesArr.put(it) }
                creationsArr.put(
                    JSONObject().apply {
                        put("id", creation.id)
                        put("type", creation.type)
                        put("title", creation.title)
                        put("prompt", creation.prompt)
                        put("enhancedPrompt", creation.enhancedPrompt.orEmpty())
                        put("aspectRatio", creation.aspectRatio)
                        put("stylePreset", creation.stylePreset)
                        put("status", creation.status)
                        put("localFilePath", creation.localFilePath.orEmpty())
                        put("durationSeconds", creation.durationSeconds)
                        put("sceneCount", creation.sceneCount)
                        put("sceneSummaries", summariesArr)
                        put("modelUsed", creation.modelUsed)
                        put("createdAtSec", creation.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L))
                        put("updatedAtSec", creation.updatedAt?.seconds ?: (System.currentTimeMillis() / 1000L))
                    }
                )
            }
            root.put("creations", creationsArr)

            val tempFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
            tempFile.writeText(root.toString())
            if (!tempFile.renameTo(storageFile)) {
                storageFile.writeText(root.toString())
                tempFile.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist guest history", e)
        }
    }

    companion object {
        const val GUEST_USER_ID = "local_guest_creator"
    }
}
