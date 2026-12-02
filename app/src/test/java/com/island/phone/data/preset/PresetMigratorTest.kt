package com.island.phone.data.preset

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.island.phone.ai.prompt.PromptDefaults
import com.island.phone.ai.prompt.PromptGroup
import com.island.phone.ai.prompt.PromptModule
import com.island.phone.ai.prompt.PromptSlot
import com.island.phone.data.db.DB_NAME
import com.island.phone.data.db.IslandDatabase
import com.island.phone.data.db.preset.PresetItemTag
import com.island.phone.data.db.preset.PresetLimits
import com.island.phone.data.db.preset.PresetScene
import com.island.phone.data.db.preset.PresetSeed
import com.island.phone.data.settings.PromptJson
import com.island.phone.data.settings.settingsDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// 旧预设搬进新表：拆成每个场景一套、条目正文开关顺序历史一个不丢、每个场景只有一套使用中、搬一次、能回滚
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PresetMigratorTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var db: IslandDatabase? = null
    private val presetsKey = stringPreferencesKey("prompt_presets")

    @After
    fun cleanup() {
        db?.close()
        context.deleteDatabase(DB_NAME)
        context.getSharedPreferences("preset_migration", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking { context.settingsDataStore.edit { it.clear() } }
    }

    private fun convertDefault(): List<PresetSeed> =
        OldPresetConverter.convert(listOf(PromptDefaults.preset()), null, null, 1L)

    private fun scene(seeds: List<PresetSeed>, scene: String): PresetSeed =
        seeds.first { it.profile.scene == scene }

    private fun codes(seed: PresetSeed): List<String> = seed.items.map { it.item.stableCode }

    @Test
    fun defaultPresetBecomesFourOfficialProfiles() {
        val seeds = convertDefault()
        assertEquals(
            listOf(PresetScene.CHAT, PresetScene.MEET, PresetScene.DREAM, PresetScene.MEMORY_SUMMARY),
            seeds.map { it.profile.scene },
        )
        assertEquals(listOf("聊天预设", "相遇预设", "栖迟预设", "记忆总结工具"), seeds.map { it.profile.name })
        assertTrue(seeds.all { it.profile.official && it.profile.inUse })
    }

    @Test
    fun noBuiltinItemIsLost() {
        val all = convertDefault().flatMap { codes(it) }.toSet()
        assertEquals(PromptSlot.values().map { it.name }.toSet(), all)
    }

    @Test
    fun chatSceneHasGeneralItemsAndChatTasksOnly() {
        val chatTasks = setOf("chat", "group", "chat_active")
        val expected = PromptSlot.values().filter { it.task == null || it.task in chatTasks }.map { it.name }
        assertEquals(expected, codes(scene(convertDefault(), PresetScene.CHAT)))
    }

    @Test
    fun memorySummaryHoldsOnlyWorldTopAndTheTwoSummaries() {
        assertEquals(
            setOf("WORLD_TOP", "ENC_SUMMARY", "DREAM_SUMMARY"),
            codes(scene(convertDefault(), PresetScene.MEMORY_SUMMARY)).toSet(),
        )
    }

    @Test
    fun userOrderIsKeptAndRenumbered() {
        val moved = PromptDefaults.preset().placed(PromptSlot.STYLE.key, PromptGroup.A, 0)
        val seeds = OldPresetConverter.convert(listOf(moved), null, null, 1L)
        val chat = scene(seeds, PresetScene.CHAT)
        assertEquals("STYLE", codes(chat).first())
        assertEquals(
            chat.items.indices.map { (it + 1).toLong() * PresetLimits.SORT_GAP },
            chat.items.map { it.item.sortOrder },
        )
    }

    @Test
    fun editedTextSwitchAndHistoryAreKept() {
        val base = PromptDefaults.preset()
        val style = base.module(PromptSlot.STYLE.key)!!
        val edited = base.withModule(style.copy(text = "我改过的", enabled = false, history = listOf("旧一", "旧二")))
        val seeds = OldPresetConverter.convert(listOf(edited), null, null, 1L)
        listOf(PresetScene.CHAT, PresetScene.MEET, PresetScene.DREAM).forEach { name ->
            val seed = scene(seeds, name).items.first { it.item.stableCode == "STYLE" }
            assertEquals("我改过的", seed.item.body)
            assertFalse(seed.item.enabled)
            assertEquals(PromptSlot.STYLE.defaultText, seed.item.defaultBody)
            assertEquals(listOf("旧一", "旧二"), seed.history)
            assertEquals(3, seed.item.version)
        }
    }

    @Test
    fun customTaskItemGoesToItsOwnSceneOnly() {
        val base = PromptDefaults.preset()
        val custom = PromptModule(
            id = "task_calendar",
            slot = null,
            group = PromptGroup.C,
            title = "日历任务指令",
            enabled = true,
            text = "日历怎么写",
            modelTitle = "这一次",
            task = "calendar",
        )
        val seeds = OldPresetConverter.convert(listOf(base.copy(modules = base.modules + custom)), null, null, 1L)
        val calendar = scene(seeds, "calendar")
        val item = calendar.items.first { it.item.stableCode == "custom_task_calendar" }
        assertTrue(item.item.deletable)
        assertEquals(PresetItemTag.CUSTOM, item.item.itemTag)
        assertEquals("[\"calendar\"]", item.item.taskLimit)
        assertTrue(calendar.profile.inUse)
        assertFalse(codes(scene(seeds, PresetScene.CHAT)).contains("custom_task_calendar"))
    }

    @Test
    fun eachSceneHasExactlyOneInUseFollowingOldSelection() {
        val a = PromptDefaults.preset()
        val b = PromptDefaults.fresh("p2", "我的预设")
        val seeds = OldPresetConverter.convert(listOf(a, b), "p2", null, 1L)
        fun inUse(name: String) = seeds.first { it.profile.name == name }.profile.inUse
        assertTrue(inUse("我的预设·聊天"))
        assertFalse(inUse("聊天预设"))
        assertTrue(inUse("记忆总结工具"))
        assertFalse(inUse("我的预设·记忆总结"))
        PromptSlotScenes.all.forEach { name ->
            assertEquals(1, seeds.count { it.profile.scene == name && it.profile.inUse })
        }
    }

    private object PromptSlotScenes {
        val all = listOf(PresetScene.CHAT, PresetScene.MEET, PresetScene.DREAM, PresetScene.MEMORY_SUMMARY)
    }

    private fun openDb(): IslandDatabase {
        val opened = IslandDatabase.build(context)
        db = opened
        opened.openHelper.writableDatabase
        return opened
    }

    private fun oldJson(): String {
        val base = PromptDefaults.preset()
        val style = base.module(PromptSlot.STYLE.key)!!
        val edited = base.withModule(style.copy(text = "我改过的", history = listOf("旧一")))
        return JSONArray().put(PromptJson.presetToJson(edited)).toString()
    }

    @Test
    fun migratesOnlyOnceAndKeepsOldSave() {
        runBlocking {
            val database = openDb()
            var backups = 0
            val migrator = PresetMigrator(context, database.presetMigrationDao()) {
                backups++
                true
            }
            val raw = oldJson()
            context.settingsDataStore.edit { it[presetsKey] = raw }

            assertEquals(PresetMigrator.Result.MIGRATED, migrator.runIfNeeded())
            assertTrue(migrator.isMigrated())
            assertEquals(4, database.presetDao().allProfiles().size)
            val chat = database.presetDao().inUseOfScene(PresetScene.CHAT)
            assertNotNull(chat)
            val style = database.presetDao().itemsOf(chat!!.id).first { it.stableCode == "STYLE" }
            assertEquals("我改过的", style.body)
            assertEquals(listOf("旧一"), database.presetDao().versionsOf(style.id).map { it.body })

            assertEquals(PresetMigrator.Result.SKIPPED, migrator.runIfNeeded())
            assertEquals(4, database.presetDao().allProfiles().size)
            assertEquals(1, backups)
            assertEquals(raw, context.settingsDataStore.data.first()[presetsKey])
        }
    }

    @Test
    fun brokenOldSaveIsNotMigratedAndNothingIsWritten() {
        runBlocking {
            val database = openDb()
            var backups = 0
            val migrator = PresetMigrator(context, database.presetMigrationDao()) {
                backups++
                true
            }
            context.settingsDataStore.edit { it[presetsKey] = "这不是预设" }
            assertEquals(PresetMigrator.Result.FAILED, migrator.runIfNeeded())
            assertFalse(migrator.isMigrated())
            assertEquals(0, database.presetMigrationDao().profileCount())
            assertEquals(0, backups)
        }
    }

    @Test
    fun failedBackupStopsMigration() {
        runBlocking {
            val database = openDb()
            val migrator = PresetMigrator(context, database.presetMigrationDao()) { false }
            assertEquals(PresetMigrator.Result.FAILED, migrator.runIfNeeded())
            assertEquals(0, database.presetMigrationDao().profileCount())
            assertFalse(migrator.isMigrated())
        }
    }

    @Test
    fun rollbackPutsOldSaveBackAndStopsAutoMigration() {
        runBlocking {
            val database = openDb()
            val migrator = PresetMigrator(context, database.presetMigrationDao()) { true }
            val raw = oldJson()
            context.settingsDataStore.edit { it[presetsKey] = raw }
            migrator.runIfNeeded()
            context.settingsDataStore.edit { it[presetsKey] = "迁移后又改乱了" }

            assertTrue(migrator.rollback())
            assertEquals(raw, context.settingsDataStore.data.first()[presetsKey])
            assertEquals(0, database.presetMigrationDao().profileCount())
            assertFalse(migrator.isMigrated())
            assertFalse(migrator.rollback())
            assertEquals(PresetMigrator.Result.SKIPPED, migrator.runIfNeeded())
            assertEquals(0, database.presetMigrationDao().profileCount())
        }
    }
}
