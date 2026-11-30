package com.island.phone.ai.prompt

object PromptDefaults {

    fun defaultModule(slot: PromptSlot): PromptModule = PromptModule(
        id = slot.key,
        slot = slot,
        group = slot.group,
        title = slot.label,
        enabled = slot.defaultEnabled,
        text = slot.defaultText,
    )

    fun modules(): List<PromptModule> = PromptSlot.values().map { defaultModule(it) }

    fun preset(): PromptPreset = PromptPreset(DEFAULT_PRESET_ID, "默认预设", modules(), emptyMap())

    fun fresh(id: String, name: String): PromptPreset = PromptPreset(id, name, modules(), emptyMap())

    // 读出来或导入的模块统一整理：去掉重复和认不出的内置位置，补上缺的内置位置，
    // 静态基础排在前、每轮动态排在后，「世界书·最高」排最前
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
            cleaned.add(m.copy(id = slot.key, group = slot.group, title = slot.label))
        }
        for (slot in PromptSlot.values()) {
            if (slot !in seen) cleaned.add(defaultModule(slot))
        }
        val a = cleaned.filter { it.group == PromptGroup.A }
        val top = a.filter { it.slot == PromptSlot.WORLD_TOP }
        val restA = a.filter { it.slot != PromptSlot.WORLD_TOP }
        val b = cleaned.filter { it.group == PromptGroup.B }
        return top + restA + b
    }
}
