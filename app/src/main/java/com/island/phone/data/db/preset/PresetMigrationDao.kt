package com.island.phone.data.db.preset

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction

// 迁移时要写入的一个条目，history 是它的历史正文（从旧到新）
data class PresetItemSeed(
    val item: PresetItemEntity,
    val history: List<String> = emptyList(),
)

// 迁移时要写入的一套预设和它的全部条目
data class PresetSeed(
    val profile: PresetProfileEntity,
    val items: List<PresetItemSeed>,
)

// 旧预设迁移专用的存取：整批一次写入、整批一次清空，都在同一个事务里，要么全成功要么什么都不改。
// 只动预设、条目、历史正文三张表，世界书挂载和发送快照不碰
@Dao
abstract class PresetMigrationDao {

    @Insert
    protected abstract suspend fun insertProfile(profile: PresetProfileEntity): Long

    @Insert
    protected abstract suspend fun insertItem(item: PresetItemEntity): Long

    @Insert
    protected abstract suspend fun insertVersion(version: PresetItemVersionEntity): Long

    @Query("SELECT COUNT(*) FROM preset_profiles")
    abstract suspend fun profileCount(): Int

    @Query("DELETE FROM preset_item_versions")
    protected abstract suspend fun deleteAllVersions()

    @Query("DELETE FROM preset_items")
    protected abstract suspend fun deleteAllItems()

    @Query("DELETE FROM preset_profiles")
    protected abstract suspend fun deleteAllProfiles()

    @Transaction
    open suspend fun writeAll(seeds: List<PresetSeed>, now: Long) {
        seeds.forEach { seed ->
            val presetId = insertProfile(seed.profile.copy(id = 0))
            seed.items.forEach { itemSeed ->
                val itemId = insertItem(itemSeed.item.copy(id = 0, presetId = presetId))
                itemSeed.history.forEachIndexed { index, body ->
                    insertVersion(
                        PresetItemVersionEntity(
                            itemId = itemId,
                            versionNo = index + 1,
                            body = body,
                            savedAt = now,
                        ),
                    )
                }
            }
        }
    }

    @Transaction
    open suspend fun clearAll() {
        deleteAllVersions()
        deleteAllItems()
        deleteAllProfiles()
    }
}
