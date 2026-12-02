package com.island.phone.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.island.phone.core.text.CjkBigramTokenizer
import com.island.phone.data.db.memory.MemoryEmbeddingEntity
import com.island.phone.data.db.memory.MemoryLinkEntity
import com.island.phone.data.db.memory.MemoryLinkType
import com.island.phone.data.db.memory.MemoryOwnerScope
import com.island.phone.data.db.memory.MemoryRecordEntity
import com.island.phone.data.db.memory.MemorySourceEntity
import com.island.phone.data.db.memory.MemoryType
import com.island.phone.data.db.memory.MemoryVersionReason
import com.island.phone.data.db.memory.MemoryVisibility
import com.island.phone.data.db.memory.TimePrecision
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// 模拟从旧版（第 1 版，只有聊天消息表）升级到新版，再验证记忆相关的表能用。
// 打开数据库时 Room 会自己把迁移后的表结构和实体对一遍，对不上就会报错，所以这个测试同时检查了「迁移语句和实体一致」。
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MemoryMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var db: IslandDatabase? = null

    @After
    fun cleanup() {
        db?.close()
        context.deleteDatabase(DB_NAME)
    }

    // 用原始语句造一个第 1 版的数据库，里面放 messageCount 条聊天消息
    private fun createV1Database(messageCount: Int) {
        val file = context.getDatabasePath(DB_NAME)
        file.parentFile?.mkdirs()
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `messages` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`charId` INTEGER NOT NULL, " +
                "`sessionId` INTEGER NOT NULL, " +
                "`senderType` INTEGER NOT NULL, " +
                "`kind` INTEGER NOT NULL, " +
                "`content` TEXT NOT NULL, " +
                "`filePath` TEXT, " +
                "`createdAt` INTEGER NOT NULL)",
        )
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_charId_createdAt_id` ON `messages` (`charId`, `createdAt`, `id`)")
        raw.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_sessionId_createdAt_id` ON `messages` (`sessionId`, `createdAt`, `id`)")
        raw.beginTransaction()
        try {
            for (i in 1..messageCount) {
                raw.execSQL(
                    "INSERT INTO messages (charId, sessionId, senderType, kind, content, filePath, createdAt) " +
                        "VALUES (1, 1, 0, 0, 'm$i', NULL, $i)",
                )
            }
            raw.setTransactionSuccessful()
        } finally {
            raw.endTransaction()
        }
        raw.version = 1
        raw.close()
    }

    private fun openMigrated(messageCount: Int = 0): IslandDatabase {
        createV1Database(messageCount)
        val opened = IslandDatabase.build(context)
        db = opened
        // 触发真正打开，迁移在这里执行
        opened.openHelper.writableDatabase
        return opened
    }

    private fun count(database: IslandDatabase, table: String): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }

    private fun record(
        ownerId: Long = 1,
        content: String = "一起看日出",
        hash: String = "hash-1",
    ) = MemoryRecordEntity(
        ownerScope = MemoryOwnerScope.CHARACTER,
        ownerId = ownerId,
        visibility = MemoryVisibility.PRIVATE,
        sourceApp = "chat",
        sourceType = "chat",
        eventTimeStart = 1000L,
        recordedAt = 2000L,
        updatedAt = 2000L,
        timePrecision = TimePrecision.DAY,
        timezone = "Asia/Shanghai",
        content = content,
        summary = content,
        importance = 3,
        confidence = 0.9,
        memoryType = MemoryType.EVENT,
        contentHash = hash,
    )

    private fun addWithChildren(database: IslandDatabase, rec: MemoryRecordEntity): Long = runBlocking {
        val dao = database.memoryDao()
        val id = dao.insertRecordWithIndex(rec)
        dao.saveEmbedding(
            MemoryEmbeddingEntity(
                memoryId = id,
                modelId = "m1",
                dimension = 2,
                version = 1,
                vector = byteArrayOf(1, 2, 3, 4),
                createdAt = 1L,
            ),
        )
        dao.insertSources(listOf(MemorySourceEntity(memoryId = id, sourceApp = "chat", sourceRecordId = "5")))
        id
    }

    @Test
    fun oldMessagesAreKeptAfterUpgrade() {
        val database = openMigrated(messageCount = 1000)
        val total = runBlocking { database.messageDao().countByChar(1) }
        assertEquals(1000, total)
    }

    @Test
    fun allNewTablesExist() {
        val database = openMigrated()
        val expected = listOf(
            "memory_records", "memory_embeddings", "memory_sources", "memory_links", "memory_fts",
            "memory_summaries", "memory_tasks", "memory_access_grants", "memory_recall_receipts",
            "memory_watermarks", "memory_versions",
        )
        val names = database.openHelper.readableDatabase.query("SELECT name FROM sqlite_master").use {
            val list = ArrayList<String>()
            while (it.moveToNext()) list.add(it.getString(0))
            list
        }
        expected.forEach { assertTrue("缺少表 $it", names.contains(it)) }
    }

    @Test
    fun everyRequiredIndexIsUsedByItsQuery() {
        val database = openMigrated()
        val checks = mapOf(
            "index_memory_records_ownerScope_ownerId" to "SELECT * FROM memory_records WHERE ownerScope = 0 AND ownerId = 1",
            "index_memory_records_sourceApp" to "SELECT * FROM memory_records WHERE sourceApp = 'chat'",
            "index_memory_records_eventTimeStart" to "SELECT * FROM memory_records WHERE eventTimeStart >= 1 AND eventTimeStart < 2",
            "index_memory_records_status" to "SELECT * FROM memory_records WHERE status = 0",
            "index_memory_records_memoryType" to "SELECT * FROM memory_records WHERE memoryType = 0",
            "index_memory_records_contentHash" to "SELECT * FROM memory_records WHERE contentHash = 'x'",
        )
        checks.forEach { (indexName, sql) ->
            val plan = database.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN $sql").use {
                val text = StringBuilder()
                while (it.moveToNext()) text.append(it.getString(it.getColumnCount() - 1)).append(' ')
                text.toString()
            }
            assertTrue("查询没有用到索引 $indexName，实际计划：$plan", plan.contains(indexName))
        }
    }

    @Test
    fun writeSearchAndDeleteOneMemory() {
        val database = openMigrated()
        val id = addWithChildren(database, record())
        runBlocking {
            val dao = database.memoryDao()
            dao.insertLinks(listOf(MemoryLinkEntity(fromId = id, toId = 999, linkType = MemoryLinkType.SAME_EVENT)))
            val found = dao.searchIds(CjkBigramTokenizer.matchQuery("日出"), 10)
            assertEquals(listOf(id), found)
            assertEquals(emptyList<Long>(), dao.searchIds(CjkBigramTokenizer.matchQuery("爱情"), 10))

            dao.deleteMemory(id)
        }
        listOf(
            "memory_records", "memory_embeddings", "memory_sources", "memory_links", "memory_fts",
            "memory_versions", "memory_recall_receipts",
        ).forEach { assertEquals("$it 没有清干净", 0, count(database, it)) }
    }

    @Test
    fun deleteOneOwnerKeepsOthers() {
        val database = openMigrated()
        val a = addWithChildren(database, record(ownerId = 1, hash = "a"))
        val b = addWithChildren(database, record(ownerId = 2, content = "海边散步", hash = "b"))
        runBlocking {
            val dao = database.memoryDao()
            dao.deleteOwnerData(MemoryOwnerScope.CHARACTER, 1, "chat:1:")
            assertEquals(null, dao.recordById(a))
            assertTrue(dao.recordById(b) != null)
            assertEquals(1, dao.embeddingsOf(b).size)
            assertEquals(1, dao.sourcesOf(b).size)
            assertEquals(listOf(b), dao.searchIds(CjkBigramTokenizer.matchQuery("散步"), 10))
            assertEquals(emptyList<Long>(), dao.searchIds(CjkBigramTokenizer.matchQuery("日出"), 10))
        }
        assertEquals(1, count(database, "memory_embeddings"))
        assertEquals(1, count(database, "memory_sources"))
    }

    @Test
    fun onlyLatestFiveOldVersionsAreKept() {
        val database = openMigrated()
        val id = addWithChildren(database, record())
        runBlocking {
            val dao = database.memoryDao()
            var current = dao.recordById(id)!!
            for (i in 1..7) {
                val text = "第${i}次修改"
                val next = current.copy(
                    content = text,
                    summary = text,
                    version = current.version + 1,
                    editedByUser = true,
                )
                dao.updateRecordWithIndex(next, "{\"v\":${current.version}}", MemoryVersionReason.EDIT, 10L + i)
                current = next
            }
            val versions = dao.versionsOf(id)
            assertEquals(5, versions.size)
            assertEquals(7, versions.first().versionNo)
            assertEquals(listOf(id), dao.searchIds(CjkBigramTokenizer.matchQuery("修改"), 10))
            assertEquals(emptyList<Long>(), dao.searchIds(CjkBigramTokenizer.matchQuery("日出"), 10))
        }
    }
}
