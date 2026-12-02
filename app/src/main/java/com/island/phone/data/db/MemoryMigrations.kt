package com.island.phone.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// 数据库版本从 1 升到 2：只新增记忆相关的表和索引，不碰原来的 messages 表，聊天消息一条不会动。
// 这里的建表语句必须和 data/db/memory/ 里的实体完全对得上（列名、类型、是否允许空、索引名），实体改了这里要一起改。
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_records` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`ownerScope` INTEGER NOT NULL, " +
                "`ownerId` INTEGER NOT NULL, " +
                "`visibility` INTEGER NOT NULL, " +
                "`sourceApp` TEXT NOT NULL, " +
                "`sourceType` TEXT NOT NULL, " +
                "`eventTimeStart` INTEGER, " +
                "`eventTimeEnd` INTEGER, " +
                "`recordedAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "`timePrecision` INTEGER NOT NULL, " +
                "`timezone` TEXT NOT NULL, " +
                "`content` TEXT NOT NULL, " +
                "`summary` TEXT NOT NULL, " +
                "`peopleIds` TEXT NOT NULL, " +
                "`placeIds` TEXT NOT NULL, " +
                "`topicTags` TEXT NOT NULL, " +
                "`importance` INTEGER NOT NULL, " +
                "`confidence` REAL NOT NULL, " +
                "`memoryType` INTEGER NOT NULL, " +
                "`status` INTEGER NOT NULL, " +
                "`validFrom` INTEGER, " +
                "`validTo` INTEGER, " +
                "`embeddingModelId` TEXT, " +
                "`embeddingVersion` INTEGER NOT NULL, " +
                "`contentHash` TEXT NOT NULL, " +
                "`supersedesId` INTEGER, " +
                "`relatedMemoryIds` TEXT NOT NULL, " +
                "`editedByUser` INTEGER NOT NULL, " +
                "`version` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_records_ownerScope_ownerId` ON `memory_records` (`ownerScope`, `ownerId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_records_sourceApp` ON `memory_records` (`sourceApp`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_records_eventTimeStart` ON `memory_records` (`eventTimeStart`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_records_status` ON `memory_records` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_records_memoryType` ON `memory_records` (`memoryType`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_records_contentHash` ON `memory_records` (`contentHash`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_embeddings` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`memoryId` INTEGER NOT NULL, " +
                "`modelId` TEXT NOT NULL, " +
                "`dimension` INTEGER NOT NULL, " +
                "`version` INTEGER NOT NULL, " +
                "`vector` BLOB NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`stale` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_memory_embeddings_memoryId_modelId` ON `memory_embeddings` (`memoryId`, `modelId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_embeddings_modelId_stale` ON `memory_embeddings` (`modelId`, `stale`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_sources` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`memoryId` INTEGER NOT NULL, " +
                "`sourceApp` TEXT NOT NULL, " +
                "`sourceRecordId` TEXT NOT NULL, " +
                "`role` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_sources_memoryId` ON `memory_sources` (`memoryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_sources_sourceApp_sourceRecordId` ON `memory_sources` (`sourceApp`, `sourceRecordId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_links` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`fromId` INTEGER NOT NULL, " +
                "`toId` INTEGER NOT NULL, " +
                "`linkType` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_links_fromId` ON `memory_links` (`fromId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_links_toId` ON `memory_links` (`toId`)")

        db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `memory_fts` USING FTS4(`tokens` TEXT NOT NULL)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_summaries` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`ownerScope` INTEGER NOT NULL, " +
                "`ownerId` INTEGER NOT NULL, " +
                "`sourceApp` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`modelText` TEXT NOT NULL, " +
                "`userText` TEXT, " +
                "`confirmed` INTEGER NOT NULL, " +
                "`coverStart` INTEGER, " +
                "`coverEnd` INTEGER, " +
                "`eventMemoryIds` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_summaries_ownerScope_ownerId` ON `memory_summaries` (`ownerScope`, `ownerId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_tasks` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`taskType` INTEGER NOT NULL, " +
                "`payload` TEXT NOT NULL, " +
                "`status` INTEGER NOT NULL, " +
                "`retryCount` INTEGER NOT NULL, " +
                "`nextRetryAt` INTEGER NOT NULL, " +
                "`errorReason` TEXT, " +
                "`rawResponse` TEXT, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_tasks_status_nextRetryAt` ON `memory_tasks` (`status`, `nextRetryAt`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_access_grants` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`ownerScope` INTEGER NOT NULL, " +
                "`ownerId` INTEGER NOT NULL, " +
                "`readerScope` INTEGER NOT NULL, " +
                "`readerId` INTEGER NOT NULL, " +
                "`apps` TEXT NOT NULL, " +
                "`scenes` TEXT NOT NULL, " +
                "`canWriteBack` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_access_grants_ownerScope_ownerId` ON `memory_access_grants` (`ownerScope`, `ownerId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_access_grants_readerScope_readerId` ON `memory_access_grants` (`readerScope`, `readerId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_recall_receipts` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`requestId` TEXT NOT NULL, " +
                "`memoryId` INTEGER NOT NULL, " +
                "`rankNo` INTEGER NOT NULL, " +
                "`score` REAL NOT NULL, " +
                "`picked` INTEGER NOT NULL, " +
                "`reason` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_recall_receipts_requestId` ON `memory_recall_receipts` (`requestId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_recall_receipts_memoryId` ON `memory_recall_receipts` (`memoryId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_watermarks` (" +
                "`sourceKey` TEXT NOT NULL, " +
                "`lastRecordId` INTEGER NOT NULL, " +
                "`lastTime` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`sourceKey`))",
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memory_versions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`memoryId` INTEGER NOT NULL, " +
                "`versionNo` INTEGER NOT NULL, " +
                "`snapshotJson` TEXT NOT NULL, " +
                "`reason` INTEGER NOT NULL, " +
                "`savedAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_versions_memoryId` ON `memory_versions` (`memoryId`)")
    }
}
