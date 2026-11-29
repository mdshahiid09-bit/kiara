package com.flexiblesoftware.kiara.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        ProfileFieldEntity::class,
        MemoryEntity::class,
        NoteEntity::class,
        ReminderTaskEntity::class,
        FavouriteContactEntity::class,
        WorkflowEntity::class,
        EventTriggerEntity::class,
        AuditLogEntity::class,
        DownloadRecordEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class KiaraDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun profileMemoryDao(): ProfileMemoryDao
    abstract fun productivityDao(): ProductivityDao
    abstract fun automationDao(): AutomationDao

    companion object {
        @Volatile
        private var INSTANCE: KiaraDatabase? = null

        fun getInstance(context: Context): KiaraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KiaraDatabase::class.java,
                    "kiara_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
