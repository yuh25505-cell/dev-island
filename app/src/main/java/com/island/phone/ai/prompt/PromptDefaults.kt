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

    // 读出来或导入的条目统一整理：去掉重复的内置条目，补上缺的内置条目（放在它默认那一组的最后）。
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
            cleaned.add(m.copy(id = slot.key, title = slot.label, task = slot.task))
        }
        for (slot in PromptSlot.values()) {
            if (slot !in seen) cleaned.add(defaultModule(slot))
        }
        return PromptGroup.values().flatMap { g -> cleaned.filter { it.group == g } }
    }
}
