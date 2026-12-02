package com.island.phone.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.island.phone.data.db.memory.MemoryAccessGrantEntity
import com.island.phone.data.db.memory.MemoryAuxDao
import com.island.phone.data.db.memory.MemoryDao
import com.island.phone.data.db.memory.MemoryEmbeddingEntity
import com.island.phone.data.db.memory.MemoryFtsEntity
import com.island.phone.data.db.memory.MemoryLinkEntity
import com.island.phone.data.db.memory.MemoryRecallReceiptEntity
import com.island.phone.data.db.memory.MemoryRecordEntity
import com.island.phone.data.db.memory.MemorySourceEntity
import com.island.phone.data.db.memory.MemorySummaryEntity
import com.island.phone.data.db.memory.MemoryTaskEntity
import com.island.phone.data.db.memory.MemoryVersionEntity
import com.island.phone.data.db.memory.MemoryWatermarkEntity

const val DB_VERSION = 2
const val DB_NAME = "island.db"

@Database(
    entities = [
        MessageEntity::class,
        MemoryRecordEntity::class,
        MemoryEmbeddingEntity::class,
        MemorySourceEntity::class,
        MemoryLinkEntity::class,
        MemoryFtsEntity::class,
        MemorySummaryEntity::class,
        MemoryTaskEntity::class,
        MemoryAccessGrantEntity::class,
        MemoryRecallReceiptEntity::class,
        MemoryWatermarkEntity::class,
        MemoryVersionEntity::class,
    ],
    version = DB_VERSION,
    exportSchema = true,
)
abstract class IslandDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun memoryAuxDao(): MemoryAuxDao

    companion object {
        fun build(context: Context): IslandDatabase =
            Room.databaseBuilder(context.applicationContext, IslandDatabase::class.java, DB_NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
