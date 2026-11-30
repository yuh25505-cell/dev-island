package com.island.phone.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.island.phone.ai.prompt.DEFAULT_PRESET_ID
import com.island.phone.ai.prompt.PromptDefaults
import com.island.phone.ai.prompt.PromptPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// 提示词预设池 + 每个功能现在用哪一套。和其他设置存在同一个文件里，跟着备份走
// 默认预设永远存在，不能删除，只能恢复默认
class PromptStore(private val context: Context) {
    private val presetsKey = stringPreferencesKey("prompt_presets")
    private val selectionKey = stringPreferencesKey("prompt_selection")

    val presets: Flow<List<PromptPreset>> = context.settingsDataStore.data.map { decodePresets(it[presetsKey]) }

    val selection: Flow<Map<ApiKind, String>> =
        context.settingsDataStore.data.map { decodeSelection(it[selectionKey]) }

    suspend fun save(preset: PromptPreset) {
        context.settingsDataStore.edit { prefs ->
            val list = decodePresets(prefs[presetsKey]).toMutableList()
            val clean = preset.copy(modules = PromptDefaults.normalize(preset.modules))
            val index = list.indexOfFirst { it.id == clean.id }
            if (index >= 0) list[index] = clean else list.add(clean)
            prefs[presetsKey] = encodePresets(list)
        }
    }

    suspend fun delete(id: String) {
        if (id == DEFAULT_PRESET_ID) return
        context.settingsDataStore.edit { prefs ->
            val list = decodePresets(prefs[presetsKey]).filter { it.id != id }
            prefs[presetsKey] = encodePresets(list)
            val kept = decodeSelection(prefs[selectionKey]).filterValues { it != id }
            prefs[selectionKey] = encodeSelection(kept)
        }
    }

    suspend fun select(kind: ApiKind, presetId: String) {
        context.settingsDataStore.edit { prefs ->
            val map = decodeSelection(prefs[selectionKey]).toMutableMap()
            map[kind] = presetId
            prefs[selectionKey] = encodeSelection(map)
        }
    }

    // 其他功能要拼提示词时，从这里拿到它现在用的那一套。没选或选的被删了，就用默认预设
    suspend fun presetFor(kind: ApiKind): PromptPreset {
        val prefs = context.settingsDataStore.data.first()
        val list = decodePresets(prefs[presetsKey])
        val id = decodeSelection(prefs[selectionKey])[kind]
        return list.firstOrNull { it.id == id } ?: list.first { it.id == DEFAULT_PRESET_ID }
    }

    // 导入的预设一律换新编号加进来，不会覆盖已有的。返回导入的个数
    suspend fun importPresets(imported: List<PromptPreset>): Int {
        context.settingsDataStore.edit { prefs ->
            val list = decodePresets(prefs[presetsKey]).toMutableList()
            imported.forEach { p -> list.add(p.copy(id = UUID.randomUUID().toString())) }
            prefs[presetsKey] = encodePresets(list)
        }
        return imported.size
    }

    private fun decodePresets(raw: String?): List<PromptPreset> {
        val list: List<PromptPreset> = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).map { PromptJson.presetFromJson(array.getJSONObject(it)) }
            }.getOrDefault(emptyList())
        }
        return if (list.any { it.id == DEFAULT_PRESET_ID }) list else listOf(PromptDefaults.preset()) + list
    }

    private fun encodePresets(list: List<PromptPreset>): String {
        val array = JSONArray()
        list.forEach { array.put(PromptJson.presetToJson(it)) }
        return array.toString()
    }

    private fun decodeSelection(raw: String?): Map<ApiKind, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<ApiKind, String>()
            obj.keys().forEach { key ->
                val kind = ApiKind.fromKey(key) ?: return@forEach
                map[kind] = obj.optString(key)
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun encodeSelection(map: Map<ApiKind, String>): String {
        val obj = JSONObject()
        map.forEach { (kind, id) -> obj.put(kind.key, id) }
        return obj.toString()
    }
}
