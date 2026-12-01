package com.island.phone.data.settings

import com.island.phone.ai.prompt.PromptPreset
import org.json.JSONArray
import org.json.JSONObject

private const val PROMPT_FILE_FORMAT = "island-prompt"

// 提示词预设的导出、导入。版本 1 是旧结构（任务按 App 存），导入时自动升级；版本 2 是现在的结构
object PromptTransfer {

    // 导出不带「撤销」的旧版本
    fun export(preset: PromptPreset): String =
        JSONObject()
            .put("format", PROMPT_FILE_FORMAT)
            .put("version", 2)
            .put("presets", JSONArray().put(PromptJson.presetToJson(preset, withHistory = false)))
            .toString(2)

    // 文件不对返回 null
    fun parse(raw: String): List<PromptPreset>? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (root.optString("format") != PROMPT_FILE_FORMAT) return null
        val array = root.optJSONArray("presets") ?: return null
        return runCatching {
            (0 until array.length()).map { PromptJson.presetFromJson(array.getJSONObject(it)) }
        }.getOrNull()
    }
}
