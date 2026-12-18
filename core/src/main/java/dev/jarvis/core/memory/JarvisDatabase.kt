package dev.jarvis.core.memory

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ChatThread::class, ChatMessage::class, UserPreference::class, VoiceTrigger::class],
    version = 1,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun memoryDao(): MemoryDao

    companion object {
        fun create(context: Context): JarvisDatabase =
            Room.databaseBuilder(context, JarvisDatabase::class.java, "jarvis-memory.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        super.onCreate(db)
                        db.execSQL(
                            "INSERT OR IGNORE INTO voice_triggers (phrase, response) " +
                                "VALUES ('drop my needle', 'Voice trigger matched: drop my needle.')"
                        )
                    }
                })
                .build()
    }
}
