package com.island.phone.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

data class Ringtone(val id: String, val name: String, val fileName: String)

private val ringtoneListKey = stringPreferencesKey("ringtone_list")
private val ringtoneSelectedKey = stringPreferencesKey("ringtone_selected")

private fun parseRingtones(raw: String?): List<Ringtone> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Ringtone(o.getString("id"), o.getString("name"), o.getString("file"))
        }
    }.getOrDefault(emptyList())
}

private fun encodeRingtones(list: List<Ringtone>): String {
    val array = JSONArray()
    list.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("file", it.fileName)) }
    return array.toString()
}

// 导入的铃声列表和当前选中的铃声，存在设置文件里，跟着备份走。选中为空表示用系统默认
class RingtoneStore(private val context: Context) {

    val ringtones: Flow<List<Ringtone>> =
        context.settingsDataStore.data.map { parseRingtones(it[ringtoneListKey]) }

    val selectedId: Flow<String> =
        context.settingsDataStore.data.map { it[ringtoneSelectedKey].orEmpty() }

    suspend fun add(item: Ringtone) {
        context.settingsDataStore.edit { prefs ->
            prefs[ringtoneListKey] = encodeRingtones(parseRingtones(prefs[ringtoneListKey]) + item)
        }
    }

    suspend fun rename(id: String, name: String) {
        context.settingsDataStore.edit { prefs ->
            val list = parseRingtones(prefs[ringtoneListKey]).map { if (it.id == id) it.copy(name = name) else it }
            prefs[ringtoneListKey] = encodeRingtones(list)
        }
    }

    suspend fun remove(id: String) {
        context.settingsDataStore.edit { prefs ->
            val list = parseRingtones(prefs[ringtoneListKey]).filter { it.id != id }
            prefs[ringtoneListKey] = encodeRingtones(list)
            if (prefs[ringtoneSelectedKey] == id) prefs.remove(ringtoneSelectedKey)
        }
    }

    suspend fun select(id: String) {
        context.settingsDataStore.edit { prefs ->
            if (id.isEmpty()) prefs.remove(ringtoneSelectedKey) else prefs[ringtoneSelectedKey] = id
        }
    }

    companion object {
        // 发通知前同步读一次当前铃声，数据很小，不会卡
        fun selectedRingtone(context: Context): Ringtone? = runBlocking {
            val prefs = context.settingsDataStore.data.first()
            val id = prefs[ringtoneSelectedKey].orEmpty()
            if (id.isEmpty()) null else parseRingtones(prefs[ringtoneListKey]).firstOrNull { it.id == id }
        }
    }
}
