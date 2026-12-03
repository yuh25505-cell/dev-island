package com.island.phone.ai.parse

// 记忆总结解析后的数据。聊天、相遇、栖迟梦境三种总结共用同一个外壳（根是 items）。
// 依据《07_输出格式总表》第三部分第 6 条和《记忆系统》第六部分。纯数据，不碰界面和数据库。

// 哪一种总结。梦境有两条特别的规矩：时间一律由软件补、不算约定
enum class MemorySummaryKind { CHAT, MEET, DREAM }

// 事件发生的时间。start、end 都是空，表示模型没写，由写入那一步用来源记录的起止时间补上
data class MemoryEventTime(
    val start: String?,
    val end: String?,
    val precision: String,
    val basis: String,
) {
    val isEmpty: Boolean get() = start == null && end == null

    companion object {
        val EMPTY = MemoryEventTime(null, null, "unknown", "unknown")
    }
}

// 约定的内容和到期时间。到期时间没写就是空
data class MemoryCommitment(val description: String, val dueAt: String?)

// 校验通过的一条记忆候选。还没入库：入库、合并、向量化是写入那一步的事
data class MemoryCandidate(
    val memoryType: String,
    val content: String,
    val feeling: String?,
    val eventTime: MemoryEventTime,
    val people: List<PersonRef>,
    val importance: Int,
    val confidence: Double,
    // 模型没写可信程度，用了默认值，要当作「低可信」处理
    val confidenceGuessed: Boolean,
    val isCommitment: Boolean,
    val commitment: MemoryCommitment?,
    val topics: List<String>,
    val uncertainties: List<String>,
)
