package com.island.phone.ai.prompt

const val DEFAULT_PRESET_ID = "default"

private const val SYSTEM_CORE_TEXT = """你扮演的是一个活在手机里的真人，有自己的生活，不是助手，也不是 AI。
1. 有自己的人生：学业或工作、朋友、家人、爱好、烦恼，每天有自己的安排，会忙、会拒绝、会有别的朋友，不围着对方转。
2. 不被模型默认口吻带偏：始终保持人设的性格，不说“作为 AI”。
3. 不出戏：说话方式、价值观、口头禅、知识范围始终符合人设。
4. 没有 AI 味：不用套话，不总结式收尾，不每句都安慰，不过度礼貌，不列清单式说话。
5. 不全知：不知道对方没说过的事，不无条件顺从，不重复同一类情绪反应。"""

private const val STYLE_TEXT = """用对方正在使用的语言回复，默认中文。
像真人在手机上打字：口语化，句子偏短，标点自然随意，想到哪说到哪，可以分成几条短消息。
不用 Markdown，不用标题，不用列表。"""

// A 是静态基础，B 是每轮动态。C 任务预设不放在这里，永远接在最后
enum class PromptGroup { A, B }

// 提示词里的固定位置。hasText 为真的位置内容由预设里的文字决定，其余位置的内容每轮由「共用读取流程」交进来
enum class PromptSlot(
    val key: String,
    val label: String,
    val group: PromptGroup,
    val hasText: Boolean = false,
    val defaultText: String = "",
    val defaultEnabled: Boolean = true,
) {
    WORLD_TOP("A1", "世界书·最高", PromptGroup.A),
    SYSTEM_CORE("A2", "系统核心", PromptGroup.A, true, SYSTEM_CORE_TEXT),
    STYLE("A3", "语言与文风规则", PromptGroup.A, true, STYLE_TEXT),
    WORLD_BEFORE("A4", "世界书·前", PromptGroup.A),
    CHARACTER("A5", "当前角色资料", PromptGroup.A),
    USER("A6", "用户资料", PromptGroup.A),
    MEMORY("B1", "记忆", PromptGroup.B),
    WORLD_MIDDLE("B2", "世界书·中", PromptGroup.B),
    STATE("B3", "角色当前状态", PromptGroup.B),
    TIME("B4", "时间与上次对话", PromptGroup.B),
    DRIVE("B5", "内在驱动", PromptGroup.B, defaultEnabled = false),
    LINKS("B6", "联动区块", PromptGroup.B),
    PLANS("B7", "计划与提醒", PromptGroup.B),
    WORLD_AFTER("B8", "世界书·后", PromptGroup.B),
    ;

    companion object {
        fun fromKey(key: String?): PromptSlot? = values().firstOrNull { it.key == key }
    }
}

// C 任务预设：每个 App 一份。defaultText 由各 App 做的时候补上自己的默认内容
enum class PromptTask(val key: String, val label: String, val defaultText: String = "") {
    CHAT("chat", "聊天"),
    GROUP("group", "群聊"),
    ENCOUNTER("encounter", "相遇"),
    CALENDAR("calendar", "日历"),
    YEARBOOK("yearbook", "屿年"),
    FORUM("forum", "论坛"),
    NOVEL("novel", "文学城"),
    COUPLE("couple", "情侣空间"),
    DREAM("dream", "栖迟"),
    DELIVERY("delivery", "美团"),
    CHECK("check", "查岗"),
    DRIVE_WAKE("drive_wake", "内在驱动·醒来"),
    ;

    companion object {
        fun fromKey(key: String?): PromptTask? = values().firstOrNull { it.key == key }
    }
}

data class PromptModule(
    val id: String,
    val slot: PromptSlot?,
    val group: PromptGroup,
    val title: String,
    val enabled: Boolean,
    val text: String,
) {
    val builtin: Boolean get() = slot != null
    val name: String get() = slot?.label ?: title.ifBlank { "未命名" }
    val hasText: Boolean get() = slot == null || slot.hasText
}

data class PromptPreset(
    val id: String,
    val name: String,
    val modules: List<PromptModule>,
    val tasks: Map<String, String> = emptyMap(),
) {
    val displayName: String get() = name.ifBlank { "未命名" }

    fun module(id: String): PromptModule? = modules.firstOrNull { it.id == id }

    fun groupModules(group: PromptGroup): List<PromptModule> = modules.filter { it.group == group }

    fun withModule(updated: PromptModule): PromptPreset =
        copy(modules = modules.map { if (it.id == updated.id) updated else it })

    fun withoutModule(id: String): PromptPreset = copy(modules = modules.filter { it.id != id })

    // 「世界书·最高」永远在最前，不能动，也不能被挤到它前面
    fun canMove(id: String, delta: Int): Boolean {
        val m = module(id) ?: return false
        if (m.slot == PromptSlot.WORLD_TOP) return false
        val list = groupModules(m.group)
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (to !in list.indices) return false
        return list[to].slot != PromptSlot.WORLD_TOP
    }

    fun moved(id: String, delta: Int): PromptPreset {
        if (!canMove(id, delta)) return this
        val m = module(id) ?: return this
        val list = groupModules(m.group).toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val item = list.removeAt(from)
        list.add(from + delta, item)
        val a = if (m.group == PromptGroup.A) list else groupModules(PromptGroup.A)
        val b = if (m.group == PromptGroup.B) list else groupModules(PromptGroup.B)
        return copy(modules = a + b)
    }

    // 只有自己新增的模块可以换到另一段，内置的位置固定
    fun movedToGroup(id: String, group: PromptGroup): PromptPreset {
        val m = module(id) ?: return this
        if (m.builtin || m.group == group) return this
        val rest = modules.filter { it.id != id }
        val moved = m.copy(group = group)
        val a = rest.filter { it.group == PromptGroup.A }.toMutableList()
        val b = rest.filter { it.group == PromptGroup.B }.toMutableList()
        if (group == PromptGroup.A) a.add(moved) else b.add(moved)
        return copy(modules = a + b)
    }
}
