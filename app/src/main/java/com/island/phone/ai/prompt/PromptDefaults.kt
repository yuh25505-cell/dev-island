package com.island.phone.ai.prompt

object PromptDefaults {

    fun defaultModule(slot: PromptSlot): PromptModule = PromptModule(
        id = slot.key,
        slot = slot,
        group = slot.group,
        title = slot.label,
        enabled = slot.defaultEnabled,
        text = slot.defaultText,
        task = slot.task,
    )

    fun modules(): List<PromptModule> = PromptSlot.values().map { defaultModule(it) }

    fun preset(): PromptPreset = PromptPreset(DEFAULT_PRESET_ID, "默认预设", modules())

    fun fresh(id: String, name: String): PromptPreset = PromptPreset(id, name, modules())

    // 旧版本留下的简短默认正文。存的文字和它一模一样，说明用户没改过，升级时换成新的完整正文
    private fun legacyText(slot: PromptSlot): String? = when (slot) {
        PromptSlot.SYSTEM_CORE -> LEGACY_SYSTEM_CORE_TEXT
        PromptSlot.STYLE -> LEGACY_STYLE_TEXT
        else -> null
    }

    // 读出来或导入的条目统一整理：去掉重复的内置条目，补上缺的内置条目。
    // 缺的条目放在它默认位置的前一个条目后面（前一个也没有就放在那一组的最前面），旧预设升级后顺序也是对的。
    // 内置条目所在的组和顺序按用户排的保留，不再强行改回默认位置；整体按 A、B、C 三组排好
    fun normalize(input: List<PromptModule>): List<PromptModule> {
        val seen = HashSet<PromptSlot>()
        val cleaned = ArrayList<PromptModule>()
        for (m in input) {
            val slot = m.slot
            if (slot == null) {
                cleaned.add(m)
                continue
            }
            if (!seen.add(slot)) continue
            val text = if (m.text == legacyText(slot)) slot.defaultText else m.text
            cleaned.add(m.copy(id = slot.key, title = slot.label, task = slot.task, text = text))
        }
        val all = PromptSlot.values()
        for (i in all.indices) {
            val slot = all[i]
            if (slot in seen) continue
            var at = -1
            for (k in i - 1 downTo 0) {
                val before = all[k]
                if (before.group != slot.group) continue
                val found = cleaned.indexOfFirst { it.slot == before }
                if (found >= 0) {
                    at = found + 1
                    break
                }
            }
            if (at < 0) {
                val first = cleaned.indexOfFirst { it.group == slot.group }
                at = if (first >= 0) first else cleaned.size
            }
            cleaned.add(at, defaultModule(slot))
        }
        return PromptGroup.values().flatMap { g -> cleaned.filter { it.group == g } }
    }
}
