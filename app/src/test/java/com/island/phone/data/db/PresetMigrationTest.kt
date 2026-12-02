package com.island.phone.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.island.phone.data.db.preset.PresetItemEntity
import com.island.phone.data.db.preset.PresetItemSource
import com.island.phone.data.db.preset.PresetItemTag
import com.island.phone.data.db.preset.PresetLimits
import com.island.phone.data.db.preset.PresetProfileEntity
import com.island.phone.data.db.preset.PresetScene
import com.island.phone.data.db.preset.PresetWorldbookSlot
import com.island.phone.data.db.preset.PromptSnapshotEntity
import com.island.phone.data.db.preset.WorldbookMountEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// 模拟从旧版（第 1 版，只有聊天消息表）一路升级到第 3 版，再验证预设相关的表能用。
// 打开数据库时 Room 会自己把迁移后的表结构和实体对一遍，对不上就会报错，所以这个测试同时检查了「迁移语句和实体一致」。
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PresetMigrationTest {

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

    private fun profile(
        scene: String = PresetScene.CHAT,
        name: String = "聊天预设",
        official: Boolean = true,
        inUse: Boolean = false,
    ) = PresetProfileEntity(
        scene = scene,
        name = name,
        official = official,
        inUse = inUse,
        createdAt = 1L,
        updatedAt = 1L,
    )

    private fun item(code: String, order: Long, body: String = "正文$code") = PresetItemEntity(
        presetId = 0,
        stableCode = code,
        displayName = "条目$code",
        promptTitle = "标题$code",
        contentSource = PresetItemSource.FIXED_TEXT,
        body = body,
        defaultBody = body,
        sortOrder = order,
        itemTag = PresetItemTag.GENERAL,
    )

    @Test
    fun oldMessagesAreKeptAfterUpgrade() {
        val database = openMigrated(messageCount = 1000)
        assertEquals(3, DB_VERSION)
        val total = runBlocking { database.messageDao().countByChar(1) }
        assertEquals(1000, total)
    }

    @Test
    fun allPresetTablesAndEarlierTablesExist() {
        val database = openMigrated()
        val expected = listOf(
            "preset_profiles", "preset_items", "preset_item_versions", "worldbook_mounts", "prompt_snapshots",
            "messages", "memory_records", "memory_embeddings", "memory_fts",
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
            "index_preset_profiles_scene" to "SELECT * FROM preset_profiles WHERE scene = 'chat'",
            "index_preset_items_presetId_sortOrder" to "SELECT * FROM preset_items WHERE presetId = 1 ORDER BY sortOrder",
            "index_preset_items_presetId_stableCode" to "SELECT * FROM preset_items WHERE presetId = 1 AND stableCode = 'A1'",
            "index_preset_item_versions_itemId" to "SELECT * FROM preset_item_versions WHERE itemId = 1",
            "index_worldbook_mounts_presetId_slot" to "SELECT * FROM worldbook_mounts WHERE presetId = 1 AND slot = 0",
            "index_worldbook_mounts_worldbookId" to "SELECT * FROM worldbook_mounts WHERE worldbookId = 1",
            "index_prompt_snapshots_requestId" to "SELECT * FROM prompt_snapshots WHERE requestId = 'r'",
            "index_prompt_snapshots_createdAt" to "SELECT * FROM prompt_snapshots WHERE createdAt >= 1",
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
    fun createCopyReorderAndDeleteProfile() {
        val database = openMigrated()
        runBlocking {
            val dao = database.presetDao()
            val a = dao.createProfile(profile(), listOf(item("A1", 1000), item("A2", 2000), item("A3", 3000)))
            dao.insertMount(
                WorldbookMountEntity(
                    scene = PresetScene.CHAT,
                    presetId = a,
                    slot = PresetWorldbookSlot.HIGHEST,
                    worldbookId = 7,
                ),
            )
            val a1 = dao.itemsOf(a).first { it.stableCode == "A1" }
            dao.updateItemWithHistory(a1.copy(body = "改过", version = 2), a1.body, 9L)

            val copyId = dao.copyProfile(a, "副本", 5L)!!
            assertEquals(3, dao.itemsOf(copyId).size)
            assertEquals(1, dao.mountsOf(copyId).size)
            assertEquals(false, dao.profileById(copyId)!!.official)
            assertEquals(false, dao.profileById(copyId)!!.inUse)

            // 把 A3 拖到最前，只改它自己的排序值
            val a3 = dao.itemsOf(a).first { it.stableCode == "A3" }
            dao.moveItem(a, a3.id, 0)
            assertEquals(listOf("A3", "A1", "A2"), dao.itemsOf(a).map { it.stableCode })
            assertEquals(listOf(1000L, 2000L), dao.itemsOf(a).drop(1).map { it.sortOrder })
            // 副本不受影响
            assertEquals(listOf("A1", "A2", "A3"), dao.itemsOf(copyId).map { it.stableCode })

            // 新增的条目放在最后
            dao.appendItem(item("custom_1", 0))
            assertEquals("custom_1", dao.itemsOf(a).last().stableCode)
            assertEquals(4, dao.countItems(a))

            dao.deleteProfile(a)
            assertNull(dao.profileById(a))
            assertEquals(0, dao.itemsOf(a).size)
            assertEquals(0, dao.mountsOf(a).size)
            assertEquals(3, dao.itemsOf(copyId).size)
            assertEquals(1, dao.mountsOf(copyId).size)
        }
        assertEquals(3, count(database, "preset_items"))
        assertEquals(0, count(database, "preset_item_versions"))
        assertEquals(1, count(database, "worldbook_mounts"))
        assertEquals(1, count(database, "preset_profiles"))
    }

    @Test
    fun moveItemRenumbersWhenGapUsedUp() {
        val database = openMigrated()
        runBlocking {
            val dao = database.presetDao()
            val pid = dao.createProfile(profile(), listOf(item("A1", 1000), item("A2", 1001), item("A3", 1002)))
            val a3 = dao.itemsOf(pid).first { it.stableCode == "A3" }
            dao.moveItem(pid, a3.id, 1)
            val after = dao.itemsOf(pid)
            assertEquals(listOf("A1", "A3", "A2"), after.map { it.stableCode })
            assertEquals(listOf(1000L, 2000L, 3000L), after.map { it.sortOrder })
        }
    }

    @Test
    fun onlyOneProfileInUsePerScene() {
        val database = openMigrated()
        runBlocking {
            val dao = database.presetDao()
            val c1 = dao.createProfile(profile(name = "聊天一", inUse = true), emptyList())
            val c2 = dao.createProfile(profile(name = "聊天二"), emptyList())
            val m1 = dao.createProfile(profile(scene = PresetScene.MEET, name = "相遇一", inUse = true), emptyList())

            dao.setInUse(c2)
            assertEquals(c2, dao.inUseOfScene(PresetScene.CHAT)!!.id)
            assertEquals(false, dao.profileById(c1)!!.inUse)
            assertEquals(m1, dao.inUseOfScene(PresetScene.MEET)!!.id)
        }
    }

    @Test
    fun onlyLatestFiveHistoryBodiesAreKept() {
        val database = openMigrated()
        runBlocking {
            val dao = database.presetDao()
            val pid = dao.createProfile(profile(), listOf(item("A1", 1000)))
            var current = dao.itemsOf(pid).first()
            for (i in 1..7) {
                val next = current.copy(body = "第${i}版", version = current.version + 1)
                dao.updateItemWithHistory(next, current.body, 10L + i)
                current = next
            }
            val versions = dao.versionsOf(current.id)
            assertEquals(5, versions.size)
            assertEquals(7, versions.first().versionNo)
            assertEquals("第6版", versions.first().body)

            dao.deleteItem(current.id)
            assertEquals(0, dao.versionsOf(current.id).size)
            assertNull(dao.itemById(current.id))
        }
    }

    @Test
    fun snapshotsKeepOnlyTheRecentOnes() {
        val database = openMigrated()
        runBlocking {
            val dao = database.presetDao()
            for (i in 1..25) {
                dao.saveSnapshot(
                    PromptSnapshotEntity(
                        requestId = "r$i",
                        scene = PresetScene.CHAT,
                        presetId = 1,
                        finalText = "文本$i",
                        createdAt = i.toLong(),
                    ),
                )
            }
            assertEquals(PresetLimits.SNAPSHOT_KEEP, dao.recentSnapshots(100).size)
            assertEquals("r25", dao.recentSnapshots(1).first().requestId)
            assertNull(dao.snapshotOf("r1"))
            assertEquals("文本25", dao.snapshotOf("r25")!!.finalText)
        }
    }

    @Test
    fun deleteWorldbookClearsItsMounts() {
        val database = openMigrated()
        runBlocking {
            val dao = database.presetDao()
            val pid = dao.createProfile(profile(), emptyList())
            dao.insertMount(WorldbookMountEntity(scene = PresetScene.CHAT, presetId = pid, slot = PresetWorldbookSlot.HIGHEST, worldbookId = 7))
            dao.insertMount(WorldbookMountEntity(scene = PresetScene.CHAT, presetId = pid, slot = PresetWorldbookSlot.AFTER, worldbookId = 8))
            assertEquals(1, dao.mountsOfWorldbook(7).size)

            dao.deleteMountsOfWorldbook(7)
            assertEquals(0, dao.mountsOfWorldbook(7).size)
            assertEquals(listOf(8L), dao.mountsOf(pid).map { it.worldbookId })
        }
    }
}
