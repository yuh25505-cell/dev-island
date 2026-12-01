package com.island.phone.ai.prompt

// segment 是 A、B 或 C，指这个条目现在放在哪一组；isTask 表示这是任务指令（输出格式在里面）
data class PromptPart(
    val segment: String,
    val title: String,
    val content: String,
    val moduleId: String = "",
    val isTask: Boolean = false,
) {
    // 标题为空（世界书）就原样拼入，不加标题
    val rendered: String get() = if (title.isBlank()) content else "=== $title ===\n$content"
}

data class AssembledPrompt(val parts: List<PromptPart>) {
    val text: String get() = parts.joinToString("\n\n") { it.rendered }
}

// 所有 App 拼系统提示词都走这里：按用户排好的顺序，A 组 → B 组 → C 组，每组里从上到下
// blocks 是共用读取流程交进来的内容，没有的位置不用传，取不到或是空的块会直接跳过
// wordLimits 是各 App 设置里填的字数，按 WordVar.id 给，没填的不用传
// context 是这一次的角色名、用户名、是不是群聊；不传（预览页）就不换名字，{{char}} 原样留着
// family 是用户选的模型属于哪一家，「模型微调」按它挑一段；不传就用「通用」那一段
// stickers 是这一次可以发的表情包清单和识图开没开；聊天、群聊、主动发消息要传，没有表情包就不传，相关的句子会自动消失
object PromptAssembler {
    // 任务指令发给模型的默认标题
    const val TASK_TITLE = "这一次"

    fun assemble(
        preset: PromptPreset,
        blocks: Map<PromptSlot, String>,
        task: PromptTask?,
        wordLimits: Map<String, WordLimit> = emptyMap(),
        context: PromptContext? = null,
        family: ModelFamily? = null,
        stickers: StickerSet = StickerSet.NONE,
    ): AssembledPrompt {
        val parts = ArrayList<PromptPart>()
        val use = family ?: ModelFamily.GENERIC
        for (group in PromptGroup.values()) {
            for (m in preset.groupModules(group)) {
                if (!matchesTask(m, task)) continue
                // 兜底：某一条出了问题，只跳过这一条，其余照常拼，不会整条提示词发不出去
                try {
                    addModule(parts, group.name, m, blocks, wordLimits, context, use, stickers)
                } catch (e: Exception) {
                    continue
                }
            }
        }
        return AssembledPrompt(parts)
    }

    // 没写 task 的条目所有任务都用；写了 task 的只在那个 App 的任务里用
    private fun matchesTask(module: PromptModule, task: PromptTask?): Boolean {
        val key = module.task ?: return true
        return task != null && task.key == key
    }

    private fun addModule(
        parts: MutableList<PromptPart>,
        segment: String,
        module: PromptModule,
        blocks: Map<PromptSlot, String>,
        wordLimits: Map<String, WordLimit>,
        context: PromptContext?,
        family: ModelFamily,
        stickers: StickerSet,
    ) {
        if (!module.enabled) return
        val slot = module.slot
        // 模型微调：整条里有好几段，只挑当前模型的那一段
        val source = if (slot == PromptSlot.MODEL_TUNE) ModelTuning.pick(module.text, family) else module.text
        // 说明（或自己写的内容）在前，读取来的内容在后
        var explain = if (module.hasText) PromptVariables.expand(source, wordLimits, stickers).trim() else ""
        var data = if (module.reads && slot != null) blocks[slot].orEmpty().trim() else ""
        // 读取类取不到内容，说明和内容整块一起跳过
        if (module.reads && data.isEmpty()) return
        var title = module.sendTitle
        if (context != null) {
            explain = PromptNames.apply(explain, context)
            title = PromptNames.applyTitle(title, context)
            // 群聊里每个成员的资料、状态、记忆前面已经标着各自的名字，那里的名字不动
            if (!context.group) data = PromptNames.apply(data, context)
        }
        val body = listOf(explain, data).filter { it.isNotEmpty() }.joinToString("\n\n")
        if (body.isEmpty()) return
        val isTask = module.task != null || module.group == PromptGroup.C
        parts.add(PromptPart(segment, title, body, module.id, isTask))
    }

    // 预览页用的示例内容，真正聊天时由共用读取流程给出真实内容
    fun sampleBlocks(): Map<PromptSlot, String> =
        PromptSlot.values().filter { it.reads }.associateWith { "（示例）${it.label}的内容" }

    // 预览页用的示例表情包，只放一张，预览每次刷新看到的例子才不会变来变去
    fun sampleStickers(): StickerSet = StickerSet(listOf(StickerInfo("开心")), false)
}
