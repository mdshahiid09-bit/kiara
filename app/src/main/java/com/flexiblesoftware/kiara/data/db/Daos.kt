package com.flexiblesoftware.kiara.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE title LIKE '%' || :q || '%' ORDER BY updatedAt DESC")
    suspend fun searchConversations(q: String): List<ConversationEntity>

    @Insert
    suspend fun insertConversation(c: ConversationEntity): Long

    @Update
    suspend fun updateConversation(c: ConversationEntity)

    @Delete
    suspend fun deleteConversation(c: ConversationEntity)

    @Query("SELECT * FROM messages WHERE conversationId = :cid ORDER BY timestamp ASC")
    fun observeMessages(cid: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :cid ORDER BY timestamp ASC")
    suspend fun getMessagesOnce(cid: Long): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE content LIKE '%' || :q || '%' ORDER BY timestamp DESC LIMIT 40")
    suspend fun searchMessages(q: String): List<MessageEntity>

    @Insert
    suspend fun insertMessage(m: MessageEntity): Long

    @Query("DELETE FROM conversations")
    suspend fun clearAllConversations()
}

@Dao
interface ProfileMemoryDao {
    @Query("SELECT * FROM profile_fields ORDER BY label ASC")
    fun observeProfile(): Flow<List<ProfileFieldEntity>>

    @Query("SELECT * FROM profile_fields")
    suspend fun getProfileOnce(): List<ProfileFieldEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfileField(field: ProfileFieldEntity)

    @Delete
    suspend fun deleteProfileField(field: ProfileFieldEntity)

    @Query("DELETE FROM profile_fields")
    suspend fun clearProfile()

    @Query("SELECT * FROM memories ORDER BY createdAt DESC")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY createdAt DESC")
    suspend fun getMemoriesOnce(): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE title LIKE '%' || :q || '%' OR content LIKE '%' || :q || '%'")
    suspend fun searchMemories(q: String): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(m: MemoryEntity): Long

    @Delete
    suspend fun deleteMemory(m: MemoryEntity)

    @Query("DELETE FROM memories")
    suspend fun clearMemories()
}

@Dao
interface ProductivityDao {
    @Query("SELECT * FROM notes ORDER BY pinned DESC, updatedAt DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE title LIKE '%' || :q || '%' OR body LIKE '%' || :q || '%'")
    suspend fun searchNotes(q: String): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity): Long

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Query("SELECT * FROM tasks ORDER BY completed ASC, createdAt DESC")
    fun observeTasks(): Flow<List<ReminderTaskEntity>>

    @Query("SELECT * FROM tasks WHERE title LIKE '%' || :q || '%' OR notes LIKE '%' || :q || '%'")
    suspend fun searchTasks(q: String): List<ReminderTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: ReminderTaskEntity): Long

    @Delete
    suspend fun deleteTask(task: ReminderTaskEntity)

    @Query("SELECT * FROM favourite_contacts ORDER BY pinned DESC, isEmergency DESC, displayName ASC")
    fun observeContacts(): Flow<List<FavouriteContactEntity>>

    @Query("SELECT * FROM favourite_contacts WHERE displayName LIKE '%' || :q || '%' OR nickname LIKE '%' || :q || '%' OR phoneNumber LIKE '%' || :q || '%'")
    suspend fun searchContacts(q: String): List<FavouriteContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContact(c: FavouriteContactEntity): Long

    @Delete
    suspend fun deleteContact(c: FavouriteContactEntity)
}

@Dao
interface AutomationDao {
    @Query("SELECT * FROM workflows ORDER BY id DESC")
    fun observeWorkflows(): Flow<List<WorkflowEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkflow(w: WorkflowEntity): Long

    @Delete
    suspend fun deleteWorkflow(w: WorkflowEntity)

    @Query("SELECT * FROM event_triggers ORDER BY id ASC")
    fun observeTriggers(): Flow<List<EventTriggerEntity>>

    @Query("SELECT * FROM event_triggers WHERE enabled = 1")
    suspend fun getEnabledTriggers(): List<EventTriggerEntity>

    @Query("SELECT * FROM event_triggers")
    suspend fun getAllTriggersOnce(): List<EventTriggerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrigger(t: EventTriggerEntity): Long

    @Delete
    suspend fun deleteTrigger(t: EventTriggerEntity)

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT 120")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogs()

    @Query("SELECT * FROM download_records ORDER BY timestamp DESC")
    fun observeDownloads(): Flow<List<DownloadRecordEntity>>

    @Insert
    suspend fun insertDownload(d: DownloadRecordEntity)
}
