package com.example.ai

import com.example.data.ai.MultiEngineChatService
import com.example.data.model.AppLanguage
import com.example.data.model.ChatAiEngine
import com.example.data.model.ChatWorkspaceMode
import kotlinx.coroutines.CancellationException

/**
 * Production Chat AI Provider backed by MultiEngineChatService
 * (supports Express /api/chat, OpenAI gpt-4.1 streaming, and Firebase AI Logic Gemini routing).
 */
class ChatEngine(
    private val multiEngineChatService: MultiEngineChatService
) : AIProvider {

    override suspend fun generate(request: AIRequest): AIResult {
        val prompt = request.prompt.trim()
        if (prompt.isEmpty()) {
            return AIResult(success = false, error = "Prompt cannot be empty")
        }
        return try {
            val language = AppLanguage.fromWire(request.metadata["language"])
            val engine = ChatAiEngine.entries.firstOrNull {
                it.name.equals(request.metadata["engine"], ignoreCase = true)
            } ?: ChatAiEngine.AUTO
            val mode = ChatWorkspaceMode.fromWire(request.metadata["mode"])

            val response = multiEngineChatService.streamOrFetchChatTurn(
                engine = engine,
                mode = mode,
                historyMessages = emptyList(),
                userPrompt = prompt,
                attachedImage = null,
                preferredLanguage = language,
                onChunk = {}
            )
            val text = response.text.trim()
            if (text.isEmpty()) {
                AIResult(success = false, error = "Empty AI chat response")
            } else {
                AIResult(success = true, output = text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AIResult(success = false, error = e.localizedMessage ?: "Chat generation failed")
        }
    }
}
