package com.island.phone.ai.prompt

// segment 是 A、B 或 C
data class PromptPart(val segment: String, val title: String, val content: String) {
    val rendered: String get() = "=== $title ===\n$content"
}

data class AssembledPrompt(val parts: List<PromptPart>) {
    val text: String get() = parts.joinToString("\n\n") { it.rendered }
}

// 所有 App 拼系统提示词都走这里：A 静态基础 → B 每轮动态 → C 任务预设
// blocks 是共用读取流程交进来的内容，没有的位置不用传，取不到或是空的块会直接跳过
object PromptAssembler {
    const val TASK_TITLE = "任务指令"

    fun assemble(
        preset: PromptPreset,
        blocks: Map<PromptSlot, String>,
        task: PromptTask?,
    ): AssembledPrompt {
        val parts = ArrayList<PromptPart>()
        val groupA = preset.groupModules(PromptGroup.A)
            .sortedBy { if (it.slot == PromptSlot.WORLD_TOP) 0 else 1 }
        val groupB = preset.groupModules(PromptGroup.B)
        for (m in groupA) addModule(parts, "A", m, blocks)
        for (m in groupB) addModule(parts, "B", m, blocks)
        if (task != null) {
            val raw = preset.tasks[task.key] ?: task.defaultText
            val body = raw.trim().removePrefix("=== $TASK_TITLE ===").trim()
            if (body.isNotEmpty()) parts.add(PromptPart("C", TASK_TITLE, body))
        }
        return AssembledPrompt(parts)
    }

    private fun addModule(
        parts: MutableList<PromptPart>,
        segment: String,
        module: PromptModule,
        blocks: Map<PromptSlot, String>,
    ) {
        if (!module.enabled) return
        val slot = module.slot
        val raw = if (slot == null || slot.hasText) module.text else blocks[slot].orEmpty()
        val body = raw.trim()
        if (body.isEmpty()) return
        parts.add(PromptPart(segment, module.name, body))
    }

    // 预览页用的示例内容，真正聊天时由共用读取流程给出真实内容
    fun sampleBlocks(): Map<PromptSlot, String> =
        PromptSlot.values().filter { !it.hasText }.associateWith { "（示例）${it.label}的内容" }
}
