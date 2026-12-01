package com.island.phone.ai.prompt

// 内在驱动的七个驱动
enum class DriveKind(val label: String) {
    ATTACHMENT("依恋"),
    CURIOSITY("好奇"),
    SETTLING("沉淀需求"),
    DUTY("责任感"),
    SOCIAL("社交兴趣"),
    STRESS("压力"),
    FATIGUE("疲劳"),
}

// 内在驱动交给模型之前，数值先换成五档文字，模型只会看到「偏高」「平常」这样的话，看不到数字
// 0–20 很低，21–40 偏低，41–60 平常，61–80 偏高，81–100 很高
object DriveLevels {
    fun level(value: Int): String = when {
        value <= 20 -> "很低"
        value <= 40 -> "偏低"
        value <= 60 -> "平常"
        value <= 80 -> "偏高"
        else -> "很高"
    }

    // 生成「内在驱动」那一块的内容。values 里没有的驱动不写；一个驱动、一个念头都没有就返回空，整块会被跳过
    fun render(values: Map<DriveKind, Int>, thoughts: List<String> = emptyList()): String {
        val lines = ArrayList<String>()
        for (kind in DriveKind.values()) {
            val v = values[kind] ?: continue
            lines.add(kind.label + "：" + level(v))
        }
        val kept = thoughts.map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        if (lines.isNotEmpty()) out.add(lines.joinToString("\n"))
        if (kept.isNotEmpty()) out.add("这阵子放在心上的事：\n" + kept.joinToString("\n") { "· " + it })
        return out.joinToString("\n\n")
    }
}
