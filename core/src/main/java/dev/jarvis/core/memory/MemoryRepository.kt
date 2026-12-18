package dev.jarvis.core.memory

import kotlinx.coroutines.flow.Flow
import java.util.UUID

class MemoryRepository(private val database: JarvisDatabase) {
    private val dao = database.memoryDao()

    val threads: Flow<List<ChatThread>> = dao.observeThreads()
    val triggers: Flow<List<VoiceTrigger>> = dao.observeTriggers()

    fun messages(threadId: String): Flow<List<ChatMessage>> = dao.observeMessages(threadId)

    suspend fun createThread(firstMessage: String): String {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        dao.saveThread(ChatThread(id, firstMessage.take(48).ifBlank { "New chat" }, now, now))
        return id
    }

    suspend fun addMessage(threadId: String, role: String, content: String) {
        val now = System.currentTimeMillis()
        dao.addMessage(ChatMessage(threadId = threadId, role = role, content = content, createdAt = now))
        dao.touchThread(threadId, now)
    }

    suspend fun preference(key: String): String? = dao.preference(key)?.value

    suspend fun savePreference(key: String, value: String) {
        dao.savePreference(UserPreference(key, value))
    }

    suspend fun triggersSnapshot(): List<VoiceTrigger> = dao.triggers()

    suspend fun saveTrigger(phrase: String, response: String) {
        require(phrase.isNotBlank()) { "Trigger phrase cannot be blank." }
        dao.saveTrigger(VoiceTrigger(phrase.trim(), response.trim()))
    }

    suspend fun deleteTrigger(phrase: String) = dao.deleteTrigger(phrase)
}
