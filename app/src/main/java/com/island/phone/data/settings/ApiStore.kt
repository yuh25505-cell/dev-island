package com.island.phone.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.island.phone.net.ApiConfig
import com.island.phone.net.ApiFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

enum class ApiKind(val key: String, val label: String, val chatLike: Boolean) {
    CHAT("chat", "聊天", true),
    MEMORY("memory", "记忆总结", true),
    VECTOR("vector", "向量记忆", false),
    RERANK("rerank", "重排", false),
    VISION("vision", "识图", true),
    MINIMAX("minimax", "MiniMax 语音", false),
    FISH("fish", "Fish Audio 语音", false),
    STT("stt", "语音转文字", false),
    IMAGE("image", "生图", false),
    ;

    companion object {
        fun fromKey(key: String?): ApiKind? = values().firstOrNull { it.key == key }
    }
}

data class ApiPreset(
    val id: String,
    val name: String,
    val format: ApiFormat,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
)

data class ApiBinding(val presetId: String, val stream: Boolean)

// 共用预设池 + 每个功能各自选哪个预设、是否流式。和其他设置存在同一个文件里，跟着备份走
class ApiStore(private val context: Context) {
    private val presetsKey = stringPreferencesKey("api_presets")
    private val bindingsKey = stringPreferencesKey("api_bindings")

    val presets: Flow<List<ApiPreset>> = context.settingsDataStore.data.map { decodePresets(it[presetsKey]) }

    val bindings: Flow<Map<ApiKind, ApiBinding>> =
        context.settingsDataStore.data.map { decodeBindings(it[bindingsKey]) }

    suspend fun savePreset(preset: ApiPreset) {
        context.settingsDataStore.edit { prefs ->
            val list = decodePresets(prefs[presetsKey]).toMutableList()
            val index = list.indexOfFirst { it.id == preset.id }
            if (index >= 0) list[index] = preset else list.add(preset)
            prefs[presetsKey] = encodePresets(list)
        }
    }

    suspend fun deletePreset(id: String) {
        context.settingsDataStore.edit { prefs ->
            val list = decodePresets(prefs[presetsKey]).filter { it.id != id }
            prefs[presetsKey] = encodePresets(list)
            val kept = decodeBindings(prefs[bindingsKey]).filterValues { it.presetId != id }
            prefs[bindingsKey] = encodeBindings(kept)
        }
    }

    suspend fun bind(kind: ApiKind, presetId: String) {
        context.settingsDataStore.edit { prefs ->
            val map = decodeBindings(prefs[bindingsKey]).toMutableMap()
            val stream = map[kind]?.stream ?: kind.chatLike
            map[kind] = ApiBinding(presetId, stream)
            prefs[bindingsKey] = encodeBindings(map)
        }
    }

    suspend fun unbind(kind: ApiKind) {
        context.settingsDataStore.edit { prefs ->
            val map = decodeBindings(prefs[bindingsKey]).toMutableMap()
            map.remove(kind)
            prefs[bindingsKey] = encodeBindings(map)
        }
    }

    suspend fun setStream(kind: ApiKind, stream: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val map = decodeBindings(prefs[bindingsKey]).toMutableMap()
            val old = map[kind] ?: return@edit
            map[kind] = old.copy(stream = stream)
            prefs[bindingsKey] = encodeBindings(map)
        }
    }

    // 其他功能要调用接口时，从这里拿到可直接使用的配置
    suspend fun configFor(kind: ApiKind): ApiConfig? {
        val prefs = context.settingsDataStore.data.first()
        val binding = decodeBindings(prefs[bindingsKey])[kind] ?: return null
        val preset = decodePresets(prefs[presetsKey]).firstOrNull { it.id == binding.presetId } ?: return null
        return ApiConfig(
            format = preset.format,
            baseUrl = preset.baseUrl.trim(),
            apiKey = preset.apiKey.trim(),
            model = preset.model.trim(),
            stream = binding.stream,
        )
    }

    private fun decodePresets(raw: String?): List<ApiPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                ApiPreset(
                    id = o.getString("id"),
                    name = o.optString("name"),
                    format = runCatching { ApiFormat.valueOf(o.optString("format")) }.getOrDefault(ApiFormat.OPENAI),
                    baseUrl = o.optString("baseUrl"),
                    apiKey = o.optString("apiKey"),
                    model = o.optString("model"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePresets(list: List<ApiPreset>): String {
        val array = JSONArray()
        list.forEach { p ->
            array.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("format", p.format.name)
                    .put("baseUrl", p.baseUrl)
                    .put("apiKey", p.apiKey)
                    .put("model", p.model),
            )
        }
        return array.toString()
    }

    private fun decodeBindings(raw: String?): Map<ApiKind, ApiBinding> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<ApiKind, ApiBinding>()
            obj.keys().forEach { key ->
                val kind = ApiKind.fromKey(key) ?: return@forEach
                val item = obj.getJSONObject(key)
                map[kind] = ApiBinding(item.getString("presetId"), item.optBoolean("stream", kind.chatLike))
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun encodeBindings(map: Map<ApiKind, ApiBinding>): String {
        val obj = JSONObject()
        map.forEach { (kind, binding) ->
            obj.put(kind.key, JSONObject().put("presetId", binding.presetId).put("stream", binding.stream))
        }
        return obj.toString()
    }
}
