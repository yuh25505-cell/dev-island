package com.island.phone.ai.parse

// 标记文本的救援读取（栖迟梦境、if 线、小剧场、文学城这类『【梦】【选项】』写法）。
// 对应《07_输出格式总表》第三部分第 3 节。纯文字进、结构出，不碰界面和数据库。

// 哪些标记算数。每种任务一份，只认自己任务里写过的标记，免得把正文里的方括号误当成标记
class MarkupSpec(
    val markers: Set<String>,
    // 是不是有「第N章」这种带数字的标记
    val chapter: Boolean = false,
)

object MarkupSpecs {
    val DREAM = MarkupSpec(setOf("梦", "选项", "结局", "醒来"))
    val IF_LINE = MarkupSpec(setOf("番外", "未完", "完"), chapter = true)
    val THEATER = MarkupSpec(setOf("小剧场", "落幕"))
    val NOVEL = MarkupSpec(setOf("书名", "作者", "标签", "简介", "作者有话说", "全文完"), chapter = true)
}

// 一个标记和它后面的内容。
// marker：标记名，章节统一叫「第N章」，数字在 number；
// arg：标记同一行后面跟的字（【结局】后面的「名字｜类型」、【番外】后面的名字）；
// body：下面几行正文，直到下一个标记
class MarkupBlock(val marker: String, val number: Int?, val arg: String, val body: String) {
    // 没有参数的标记（【梦】等）用这个：同一行的字和下面的正文合在一起
    val text: String
        get() = listOf(arg, body).filter { it.isNotEmpty() }.joinToString("\n")
}

// preface：第一个标记前面的字；一个标记都没找到时，整段回复都在这里
class MarkupDoc(val preface: String, val blocks: List<MarkupBlock>) {
    val hasMarkers: Boolean get() = blocks.isNotEmpty()

    fun first(marker: String): MarkupBlock? = blocks.firstOrNull { it.marker == marker }

    fun all(marker: String): List<MarkupBlock> = blocks.filter { it.marker == marker }
}

class MarkupOption(val letter: String, val text: String)

class MarkupEnding(val name: String, val type: String)

object MarkupText {
    // 行首的 Markdown 符号和序号（**【梦】**、# 【梦】、1. 【梦】）
    private val noisePrefix = Regex("""^[\s#*_>`~\-]*(?:\d{1,2}\s*[.、)）]\s*)?""")

    private val chapterName = Regex("""^第\s*([0-9０-９]{1,4}|[零〇一二两三四五六七八九十百]{1,6})\s*章$""")

    // 选项行：A｜内容，也认 A. A、 A: A） （A） 这些写法
    private val optionLine = Regex("""^[\s>*_\-•·]*[（(]?\s*([A-Za-z])\s*[）)]?\s*[｜|.．、:：)）]\s*(.+)$""")

    private val endingSplit = Regex("[｜|丨]")

    fun parse(raw: String, spec: MarkupSpec): ParseOutcome<MarkupDoc> {
        val cleaned = ReplyCleaner.clean(raw)
        if (cleaned.isBlank()) return ParseOutcome.Failed(FailReason.EMPTY)
        if (ReplyCleaner.looksLikeRefusal(cleaned)) return ParseOutcome.Failed(FailReason.REFUSAL)

        var repaired = cleaned != raw.trim()
        // 标记和正文挤在同一行里（后面紧跟另一个标记）：拆开
        val text = inlineMarkers(spec).replace(cleaned) { "\n" + it.groupValues[1] }

        val preface = StringBuilder()
        val blocks = ArrayList<Builder>()
        for (line in text.lines()) {
            val hit = splitMarker(line, spec)
            if (hit != null) {
                if (!hit.clean) repaired = true
                blocks.add(Builder(hit.marker, hit.number, hit.arg))
            } else if (blocks.isEmpty()) {
                preface.appendLine(line)
            } else {
                blocks[blocks.size - 1].body.appendLine(line)
            }
        }

        // 找不到任何标记：整段当正文显示，不显示乱码
        if (blocks.isEmpty()) return ParseOutcome.Ok(MarkupDoc(cleaned, emptyList()), rescued = true)

        val done = blocks.map { MarkupBlock(it.marker, it.number, it.arg, it.body.toString().trim()) }
        return ParseOutcome.Ok(MarkupDoc(preface.toString().trim(), done), rescued = repaired)
    }

    // 从「【选项】」下面的正文里读出选项，统一成「A｜内容」
    fun options(body: String): List<MarkupOption> {
        val out = ArrayList<MarkupOption>()
        for (line in body.lines()) {
            val m = optionLine.find(line) ?: continue
            val text = m.groupValues[2].trim()
            if (text.isEmpty()) continue
            out.add(MarkupOption(m.groupValues[1].uppercase(), text))
        }
        return out
    }

    // 【结局】后面的「结局名｜类型」。类型不在五个里的按「怪梦」算
    fun ending(arg: String): MarkupEnding? {
        val t = arg.trim()
        if (t.isEmpty()) return null
        val parts = t.split(endingSplit, limit = 2)
        val name = parts[0].trim()
        val type = ValueFallback.choiceText(FieldKey.DREAM_ENDING, parts.getOrNull(1)).value.orEmpty()
        return MarkupEnding(name, type)
    }

    private class Builder(val marker: String, val number: Int?, val arg: String) {
        val body = StringBuilder()
    }

    private class Hit(val marker: String, val number: Int?, val arg: String, val clean: Boolean)

    private fun inlineMarkers(spec: MarkupSpec): Regex {
        val parts = spec.markers.map { Regex.escape(it) }.toMutableList()
        if (spec.chapter) parts.add("""第\s*[0-9０-９零〇一二两三四五六七八九十百]{1,6}\s*章""")
        return Regex("""(?<=\S)[ \t　]*(【\s*(?:${parts.joinToString("|")})\s*】)""")
    }

    // 这一行是不是以标记开头。半角方括号、加粗、前面加 # 或序号都认
    private fun splitMarker(line: String, spec: MarkupSpec): Hit? {
        val start = noisePrefix.find(line)?.value?.length ?: 0
        if (start >= line.length) return null
        val open = line[start]
        if (open != '【' && open != '[' && open != '［') return null
        var close = -1
        for (i in start + 1 until line.length) {
            val c = line[i]
            if (c == '】' || c == ']' || c == '］') {
                close = i
                break
            }
        }
        if (close < 0) return null
        val rawName = line.substring(start + 1, close)
        val name = rawName.replace("*", "").replace("_", "").trim()
        val found = recognize(name, spec) ?: return null
        var arg = line.substring(close + 1).trim().trim('*', '_', '`', ' ', '　')
        if (arg.startsWith("：") || arg.startsWith(":")) arg = arg.substring(1).trim()
        val clean = start == 0 && open == '【' && line[close] == '】' && rawName == name
        return Hit(found.first, found.second, arg, clean)
    }

    private fun recognize(name: String, spec: MarkupSpec): Pair<String, Int?>? {
        if (name in spec.markers) return Pair(name, null)
        if (spec.chapter) {
            val m = chapterName.find(name)
            if (m != null) return Pair("第N章", numberOf(m.groupValues[1]))
        }
        return null
    }

    private fun numberOf(s: String): Int? {
        val digits = s.map { if (it in '０'..'９') '0' + (it - '０') else it }.joinToString("")
        val plain = digits.toIntOrNull()
        if (plain != null) return plain
        return chineseNumber(digits)
    }

    // 一、十二、二十一、一百零五
    private fun chineseNumber(s: String): Int? {
        val digit = mapOf(
            '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        )
        var total = 0
        var current = 0
        for (c in s) {
            if (c == '百') {
                total += (if (current == 0) 1 else current) * 100
                current = 0
            } else if (c == '十') {
                total += (if (current == 0) 1 else current) * 10
                current = 0
            } else {
                current = digit[c] ?: return null
            }
        }
        return total + current
    }
}
