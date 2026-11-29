package com.flexiblesoftware.kiara.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val providerId: String,
    val modelName: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(
        entity = ConversationEntity::class,
        parentColumns = ["id"],
        childColumns = ["conversationId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val providerTag: String = ""
)

@Serializable
@Entity(tableName = "profile_fields")
data class ProfileFieldEntity(
    @PrimaryKey val fieldKey: String,
    val label: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val category: String = "General",
    val pinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "tasks")
data class ReminderTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val priority: String = "Normal",
    val dueAtMillis: Long? = null,
    val recurringDaily: Boolean = false,
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "favourite_contacts")
data class FavouriteContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val nickname: String = "",
    val relationship: String = "",
    val phoneNumber: String,
    val isEmergency: Boolean = false,
    val pinned: Boolean = false
)

@Serializable
@Entity(tableName = "workflows")
data class WorkflowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val triggerSummary: String,
    val actionToolName: String,
    val actionParamsJson: String = "{}",
    val enabled: Boolean = true,
    val lastRunAt: Long? = null,
    val lastStatus: String = "Never run"
)

@Serializable
@Entity(tableName = "event_triggers")
data class EventTriggerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val triggerType: String, // CHARGER_CONNECTED, CHARGER_DISCONNECTED, BATTERY_LOW, BATTERY_FULL, WIFI_CONNECTED, WIFI_DISCONNECTED, BT_CONNECTED, BT_DISCONNECTED, SCREEN_UNLOCK, TIME_DAILY, APP_OPENED
    val conditionValue: String = "", // e.g., "20" for battery %, "08:00" for time, "com.whatsapp" for app
    val actionToolName: String,
    val actionParamsJson: String = "{}",
    val enabled: Boolean = true,
    val lastFiredAt: Long? = null,
    val fireCount: Int = 0
)

@Serializable
@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String, // COMMAND, TRIGGER, WORKFLOW, ACCESSIBILITY, SELF_MGMT, UPDATE
    val action: String,
    val status: String, // SUCCESS, BLOCKED, FAILED, CANCELLED
    val details: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "download_records")
data class DownloadRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val versionName: String,
    val fileName: String,
    val sha256: String,
    val status: String,
    val bytesDownloaded: Long,
    val timestamp: Long = System.currentTimeMillis()
)
