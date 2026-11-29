package com.island.phone.data.settings

import com.island.phone.net.ApiFormat
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private const val API_FILE_FORMAT = "island-api"

// API 预设池和各功能选择的导出、导入。导出文件里密钥是明文，要自己保管好
object ApiTransfer {

    suspend fun export(store: ApiStore): String {
        val presets = store.presets.first()
        val bindings = store.bindings.first()
        val presetArray = JSONArray()
        presets.forEach { p ->
            presetArray.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("format", p.format.name)
                    .put("baseUrl", p.baseUrl)
                    .put("apiKey", p.apiKey)
                    .put("model", p.model),
            )
        }
        val bindingObject = JSONObject()
        bindings.forEach { (kind, b) ->
            bindingObject.put(kind.key, JSONObject().put("presetId", b.presetId).put("stream", b.stream))
        }
        return JSONObject()
            .put("format", API_FILE_FORMAT)
            .put("version", 1)
            .put("presets", presetArray)
            .put("bindings", bindingObject)
            .toString(2)
    }

    // 返回导入的预设个数，文件不对返回 -1
    suspend fun import(store: ApiStore, raw: String, overwrite: Boolean): Int {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return -1
        if (root.optString("format") != API_FILE_FORMAT) return -1
        val array = root.optJSONArray("presets") ?: return -1
        val list = runCatching {
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                ApiPreset(
                    id = o.getString("id"),
                    name = o.optString("name"),
                    format = runCatching { ApiFormat.valueOf(o.optString("format")) }
                        .getOrDefault(ApiFormat.OPENAI),
                    baseUrl = o.optString("baseUrl"),
                    apiKey = o.optString("apiKey"),
                    model = o.optString("model"),
                )
            }
        }.getOrNull() ?: return -1

        if (overwrite) {
            store.presets.first().forEach { store.deletePreset(it.id) }
        }
        list.forEach { store.savePreset(it) }

        val alreadyBound = store.bindings.first().keys
        val bindings = root.optJSONObject("bindings")
        if (bindings != null) {
            bindings.keys().forEach { key ->
                val kind = ApiKind.fromKey(key) ?: return@forEach
                if (kind in alreadyBound) return@forEach
                val item = bindings.optJSONObject(key) ?: return@forEach
                val presetId = item.optString("presetId")
                if (list.none { it.id == presetId }) return@forEach
                store.bind(kind, presetId)
                store.setStream(kind, item.optBoolean("stream", kind.chatLike))
            }
        }
        return list.size
    }
}
