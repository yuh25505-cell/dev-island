package com.island.phone.data.preset

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.island.phone.data.db.preset.PresetMigrationDao
import com.island.phone.data.settings.ApiKind
import com.island.phone.data.settings.settingsDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

// 把旧版预设（存在设置文件的 prompt_presets 里）搬进新的预设表。
// 1. 搬之前先做一次完整备份，备份没成功就不搬
// 2. 旧的存档原样留着，另外再抄一份到备份键，回滚时用
// 3. 只搬一次，用「迁移状态」防止重复；状态存在单独的小文件里，不会被导入备份冲掉
// 4. 旧存档读不出来时不搬、不写任何东西，下次启动再试
// 回滚：把备份键里的旧存档放回去，清空新表里搬过来的预设，之后不再自动搬
class PresetMigrator(
    private val context: Context,
    private val dao: PresetMigrationDao,
    private val backup: suspend () -> Boolean,
) {
    enum class Result { SKIPPED, MIGRATED, FAILED }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val presetsKey = stringPreferencesKey("prompt_presets")
    private val selectionKey = stringPreferencesKey("prompt_selection")
    private val presetsBackupKey = stringPreferencesKey("prompt_presets_premigrate")
    private val selectionBackupKey = stringPreferencesKey("prompt_selection_premigrate")

    // 已经搬过、并且还没有回滚
    fun isMigrated(): Boolean = prefs.getString(STATE, "") == STATE_DONE

    suspend fun runIfNeeded(): Result = withContext(Dispatchers.IO) {
        try {
            doRun()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.FAILED
        }
    }

    private suspend fun doRun(): Result {
        if (!prefs.getString(STATE, "").isNullOrEmpty()) return Result.SKIPPED
        if (dao.profileCount() > 0) {
            prefs.edit().putString(STATE, STATE_DONE).apply()
            return Result.SKIPPED
        }

        val data = context.settingsDataStore.data.first()
        val rawPresets = data[presetsKey]
        val rawSelection = data[selectionKey]

        val presets = try {
            OldPresetConverter.parsePresets(rawPresets)
        } catch (e: Exception) {
            return Result.FAILED
        }
        val selection = runCatching { OldPresetConverter.parseSelection(rawSelection) }.getOrDefault(emptyMap())

        if (!backup()) return Result.FAILED

        context.settingsDataStore.edit { p ->
            p[presetsBackupKey] = rawPresets.orEmpty()
            p[selectionBackupKey] = rawSelection.orEmpty()
        }

        val now = System.currentTimeMillis()
        val seeds = OldPresetConverter.convert(presets, selection[ApiKind.CHAT], selection[ApiKind.MEMORY], now)
        dao.writeAll(seeds, now)

        prefs.edit().putString(STATE, STATE_DONE).putLong(AT, now).apply()
        return Result.MIGRATED
    }

    // 恢复到迁移前。成功返回 true；还没搬过或已经回滚过返回 false
    suspend fun rollback(): Boolean = withContext(Dispatchers.IO) {
        if (!isMigrated()) return@withContext false
        val data = context.settingsDataStore.data.first()
        val oldPresets = data[presetsBackupKey].orEmpty()
        val oldSelection = data[selectionBackupKey].orEmpty()
        context.settingsDataStore.edit { p ->
            if (oldPresets.isBlank()) p.remove(presetsKey) else p[presetsKey] = oldPresets
            if (oldSelection.isBlank()) p.remove(selectionKey) else p[selectionKey] = oldSelection
        }
        dao.clearAll()
        prefs.edit().putString(STATE, STATE_ROLLED_BACK).apply()
        true
    }

    companion object {
        private const val PREFS_NAME = "preset_migration"
        private const val STATE = "state"
        private const val AT = "at"
        private const val STATE_DONE = "done"
        private const val STATE_ROLLED_BACK = "rolled_back"

        // 备份导出时记下当前状态（空表示还没搬过）
        fun readState(context: Context): String =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(STATE, "").orEmpty()

        // 覆盖导入时把备份里的状态放回去；空字符串表示清除状态，让下次启动重新判断
        fun writeState(context: Context, state: String) {
            val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            if (state.isEmpty()) editor.remove(STATE) else editor.putString(STATE, state)
            editor.commit()
        }
    }
}
