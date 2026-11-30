package com.island.phone.data.settings

import com.island.phone.ai.prompt.PromptDefaults
import com.island.phone.ai.prompt.PromptGroup
import com.island.phone.ai.prompt.PromptModule
import com.island.phone.ai.prompt.PromptPreset
import com.island.phone.ai.prompt.PromptSlot
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// 预设和文件之间互相转换，存储和导入导出共用这一份
internal object PromptJson {

    fun presetToJson(p: PromptPreset): JSONObject {
        val modules = JSONArray()
        p.modules.forEach { m ->
            modules.put(
                JSONObject()
                    .put("id", m.id)
                    .put("slot", m.slot?.key ?: "")
                    .put("group", m.group.name)
                    .put("title", m.title)
                    .put("enabled", m.enabled)
                    .put("text", m.text),
            )
        }
        val tasks = JSONObject()
        p.tasks.forEach { (k, v) -> tasks.put(k, v) }
        return JSONObject()
            .put("id", p.id)
            .put("name", p.name)
            .put("modules", modules)
            .put("tasks", tasks)
    }

    fun presetFromJson(o: JSONObject): PromptPreset {
        val array = o.optJSONArray("modules") ?: JSONArray()
        val raw = (0 until array.length()).map { i ->
            val m = array.getJSONObject(i)
            val slot = PromptSlot.fromKey(m.optString("slot"))
            val group = when {
                slot != null -> slot.group
                m.optString("group") == PromptGroup.A.name -> PromptGroup.A
                else -> PromptGroup.B
            }
            PromptModule(
                id = m.optString("id").ifBlank { slot?.key ?: UUID.randomUUID().toString() },
                slot = slot,
                group = group,
                title = m.optString("title"),
                enabled = m.optBoolean("enabled", slot?.defaultEnabled ?: true),
                text = if (m.has("text")) m.optString("text") else slot?.defaultText.orEmpty(),
            )
        }
        val tasks = LinkedHashMap<String, String>()
        val taskObject = o.optJSONObject("tasks")
        if (taskObject != null) {
            taskObject.keys().forEach { k -> tasks[k] = taskObject.optString(k) }
        }
        return PromptPreset(
            id = o.getString("id"),
            name = o.optString("name"),
            modules = PromptDefaults.normalize(raw),
            tasks = tasks,
        )
    }
}
