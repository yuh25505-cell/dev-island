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

// A 是静态基础，B 是每轮动态，C 是任务指令。三组只是默认的归属，用户可以把任何条目拖到任何一组、任何位置
enum class PromptGroup { A, B, C }

// 提示词里的内置条目。
// hasText：这一条有没有可以编辑的文字（读取类条目里的文字是「说明」，写给模型看这一块怎么用）
// reads：这一条的内容每轮由「共用读取流程」交进来，取不到就整条跳过
// modelTitle：发给模型的标题，和页面上显示的名字分开；空表示不加标题，原样拼入
// task：只在某个 App 的任务里才拼进去，空表示所有任务都拼
enum class PromptSlot(
    val key: String,
    val label: String,
    val group: PromptGroup,
    val modelTitle: String,
    val hasText: Boolean,
    val reads: Boolean,
    val defaultText: String = "",
    val defaultEnabled: Boolean = true,
    val task: String? = null,
) {
    WORLD_TOP("A1", "世界书·最高", PromptGroup.A, "", false, true),
    SYSTEM_CORE("A2", "角色的生活与底线", PromptGroup.A, "{{char}}的人生", true, false, SYSTEM_CORE_TEXT),
    STYLE("A3", "语言与文风规则", PromptGroup.A, "语言", true, false, STYLE_TEXT),
    WORLD_BEFORE("A4", "世界书·前", PromptGroup.A, "", false, true),
    CHARACTER("A5", "当前角色资料", PromptGroup.A, "{{char}}", true, true),
    USER("A6", "用户资料", PromptGroup.A, "{{user}}", true, true),
    MEMORY("B1", "记忆", PromptGroup.B, "{{char}}记得的事", true, true),
    WORLD_MIDDLE("B2", "世界书·中", PromptGroup.B, "", false, true),
    STATE("B3", "角色当前状态", PromptGroup.B, "{{char}}此刻", true, true),
    TIME("B4", "时间与上次对话", PromptGroup.B, "现在", true, true),
    DRIVE("B5", "内在驱动", PromptGroup.B, "{{char}}心里", true, true, defaultEnabled = false),
    LINKS("B6", "联动区块", PromptGroup.B, "最近", true, true),
    PLANS("B7", "计划与提醒", PromptGroup.B, "约好的事", true, true),
    WORLD_AFTER("B8", "世界书·后", PromptGroup.B, "", false, true),
    ;

    // 世界书这类：不加标题，也没有说明，读到什么就原样拼入
    val rawBlock: Boolean get() = reads && !hasText

    companion object {
        fun fromKey(key: String?): PromptSlot? = values().firstOrNull { it.key == key }
    }
}

// 任务指令属于哪个 App。条目里的 task 就是这里的 key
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

// 一个条目。title 是页面上显示的名字（内置条目固定用 slot 的名字），modelTitle 是发给模型的标题，
// 空表示用默认的：内置条目用 slot 里写好的，自己新增的用自己起的名字。
// history 是这一条的文字最近几个旧版本，给「撤销」用
data class PromptModule(
    val id: String,
    val slot: PromptSlot?,
    val group: PromptGroup,
    val title: String,
    val enabled: Boolean,
    val text: String,
    val modelTitle: String? = null,
    val task: String? = null,
    val history: List<String> = emptyList(),
) {
    val builtin: Boolean get() = slot != null
    val name: String get() = slot?.label ?: title.ifBlank { "未命名" }
    val hasText: Boolean get() = slot == null || slot.hasText
    val reads: Boolean get() = slot?.reads == true
    val rawBlock: Boolean get() = slot?.rawBlock == true

    // 发给模型的标题，空表示不加标题
    val sendTitle: String
        get() {
            if (rawBlock) return ""
            val custom = modelTitle
            if (custom != null && custom.isNotBlank()) return custom
            return slot?.modelTitle ?: name
        }

    // 默认的发给模型的标题，用来判断用户有没有改过
    val defaultSendTitle: String get() = slot?.modelTitle ?: name
}

data class PromptPreset(
    val id: String,
    val name: String,
    val modules: List<PromptModule>,
) {
    val displayName: String get() = name.ifBlank { "未命名" }

    fun module(id: String): PromptModule? = modules.firstOrNull { it.id == id }

    fun groupModules(group: PromptGroup): List<PromptModule> = modules.filter { it.group == group }

    fun withModule(updated: PromptModule): PromptPreset =
        copy(modules = modules.map { if (it.id == updated.id) updated else it })

    fun withoutModule(id: String): PromptPreset = copy(modules = modules.filter { it.id != id })

    // 所有条目的位置都由用户自己排，没有固定位置，只受所在这一组的头尾限制
    fun canMove(id: String, delta: Int): Boolean {
        val m = module(id) ?: return false
        val list = groupModules(m.group)
        val from = list.indexOfFirst { it.id == id }
        return from + delta in list.indices
    }

    fun moved(id: String, delta: Int): PromptPreset {
        if (!canMove(id, delta)) return this
        val m = module(id) ?: return this
        val list = groupModules(m.group).toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val item = list.removeAt(from)
        list.add(from + delta, item)
        return withGroupList(m.group, list)
    }

    // 换到另一组，放在那一组的最后。内置条目和自己新增的都可以换
    fun movedToGroup(id: String, group: PromptGroup): PromptPreset {
        val m = module(id) ?: return this
        if (m.group == group) return this
        return placed(id, group, Int.MAX_VALUE)
    }

    // 把一条放到指定的组、指定的第几个位置（位置按「拿掉它之后」的那一组来数），拖动排序用
    fun placed(id: String, group: PromptGroup, index: Int): PromptPreset {
        val m = module(id) ?: return this
        val rest = copy(modules = modules.filter { it.id != id })
        val list = rest.groupModules(group).toMutableList()
        list.add(index.coerceIn(0, list.size), m.copy(group = group))
        return rest.withGroupList(group, list)
    }

    private fun withGroupList(group: PromptGroup, list: List<PromptModule>): PromptPreset =
        copy(modules = PromptGroup.values().flatMap { g -> if (g == group) list else groupModules(g) })
}
