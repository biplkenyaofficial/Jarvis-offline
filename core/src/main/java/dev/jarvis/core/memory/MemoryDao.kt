package dev.jarvis.core.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {
    @Query("SELECT * FROM chat_threads ORDER BY updatedAt DESC")
    fun observeThreads(): Flow<List<ChatThread>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveThread(thread: ChatThread)

    @Query("UPDATE chat_threads SET updatedAt = :updatedAt WHERE id = :threadId")
    suspend fun touchThread(threadId: String, updatedAt: Long)

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY createdAt")
    fun observeMessages(threadId: String): Flow<List<ChatMessage>>

    @Insert
    suspend fun addMessage(message: ChatMessage)

    @Query("SELECT * FROM user_preferences WHERE `key` = :key LIMIT 1")
    suspend fun preference(key: String): UserPreference?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePreference(preference: UserPreference)

    @Query("SELECT * FROM voice_triggers ORDER BY phrase")
    fun observeTriggers(): Flow<List<VoiceTrigger>>

    @Query("SELECT * FROM voice_triggers ORDER BY phrase")
    suspend fun triggers(): List<VoiceTrigger>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTrigger(trigger: VoiceTrigger)

    @Query("DELETE FROM voice_triggers WHERE phrase = :phrase")
    suspend fun deleteTrigger(phrase: String)
}
