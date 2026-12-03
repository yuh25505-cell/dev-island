package com.island.phone.ai.parse

// 宽进的 JSON 读取器：模型写得不规范也尽量读出来，实在读不出来才返回空。
// 对应《07_输出格式总表》第三部分第 2 节。纯文字进、结构出，不碰界面和数据库。

// repaired：有没有靠容错才读出来；truncated：是不是被中途截断
class ParsedJson(
    val values: List<JsonValue>,
    val repaired: Boolean,
    val truncated: Boolean,
)

object LenientJson {

    // 从文字里找第一个完整的对象或数组读出来。后面紧跟着的「一行一个对象」也一起收下
    fun parse(text: String): ParsedJson? {
        var from = 0
        while (from < text.length) {
            val start = nextOpen(text, from)
            if (start < 0) return null
            val p = Parser(text, start)
            val first = p.parseTop()
            if (first == null) {
                // 这个位置读不出来，往后找下一个开头
                from = start + 1
                continue
            }
            val values = ArrayList<JsonValue>()
            values.add(first)
            while (!p.truncated && p.nextIsObject()) {
                val more = p.parseTop() ?: break
                values.add(more)
                p.repaired = true
            }
            val leading = text.substring(0, start).isNotBlank()
            val trailing = p.pos < text.length && text.substring(p.pos).isNotBlank()
            return ParsedJson(values, p.repaired || p.truncated || leading || trailing, p.truncated)
        }
        return null
    }

    private fun nextOpen(text: String, from: Int): Int {
        for (i in from until text.length) {
            val c = text[i]
            if (c == '{' || c == '[' || c == '｛' || c == '［') return i
        }
        return -1
    }
}

private class BadJson : Exception()

private class Parser(private val s: String, start: Int) {
    var pos: Int = start
    var repaired = false
    var truncated = false

    // 最外层：读不出来返回空；被截断时返回已经读到的部分
    fun parseTop(): JsonValue? = try {
        parseValue(0, true)
    } catch (e: BadJson) {
        null
    }

    // 后面紧跟着（只隔着空白和逗号）另一个对象吗。是的话把位置挪过去
    fun nextIsObject(): Boolean {
        var i = pos
        while (i < s.length && (s[i].isWhitespace() || s[i] == ',' || s[i] == '，')) i++
        if (i < s.length && (s[i] == '{' || s[i] == '｛')) {
            pos = i
            return true
        }
        return false
    }

    private fun skipWs() {
        while (pos < s.length && (s[pos].isWhitespace() || s[pos] == '﻿')) pos++
    }

    private fun isQuote(c: Char): Boolean = c == '"' || c == '“' || c == '”' || c == '\''

    // 被截断时：最外层交出已经读到的部分，里面一层的半截内容整个丢掉
    private fun partial(depth: Int, container: JsonValue): JsonValue? = if (depth == 0) container else null

    // 返回空表示读到结尾还没读完（truncated 已记下）；真正的格式错误抛 BadJson
    private fun parseValue(depth: Int, allowBare: Boolean): JsonValue? {
        if (depth > 100) throw BadJson()
        skipWs()
        if (pos >= s.length) {
            truncated = true
            return null
        }
        val c = s[pos]
        return when {
            c == '{' || c == '｛' -> parseObject(depth)
            c == '[' || c == '［' -> parseArray(depth)
            isQuote(c) -> {
                val str = readString(false)
                if (str == null) null else JsonString(str)
            }
            else -> parseBare(allowBare)
        }
    }

    private fun parseObject(depth: Int): JsonValue? {
        if (s[pos] == '｛') repaired = true
        pos++
        val fields = LinkedHashMap<String, JsonValue>()
        var afterComma = false
        while (true) {
            skipWs()
            if (pos >= s.length) {
                truncated = true
                return partial(depth, JsonObject(fields))
            }
            val c = s[pos]
            if (c == '}' || c == '｝') {
                // 末尾多了逗号、或者结尾用了全角
                if (c == '｝' || afterComma) repaired = true
                pos++
                return JsonObject(fields)
            }
            if (c == ',' || c == '，') {
                // 多余的逗号
                repaired = true
                pos++
                continue
            }
            afterComma = false
            val key = readKey() ?: return partial(depth, JsonObject(fields))
            skipWs()
            if (pos >= s.length) {
                truncated = true
                return partial(depth, JsonObject(fields))
            }
            val colon = s[pos]
            if (colon != ':' && colon != '：') throw BadJson()
            if (colon == '：') repaired = true
            pos++
            val value = parseValue(depth + 1, true) ?: return partial(depth, JsonObject(fields))
            fields[key] = value
            skipWs()
            if (pos >= s.length) {
                truncated = true
                return partial(depth, JsonObject(fields))
            }
            val d = s[pos]
            if (d == ',' || d == '，') {
                if (d == '，') repaired = true
                pos++
                afterComma = true
            } else if (d != '}' && d != '｝') {
                // 项和项之间漏了逗号
                repaired = true
            }
        }
    }

    private fun parseArray(depth: Int): JsonValue? {
        if (s[pos] == '［') repaired = true
        pos++
        val items = ArrayList<JsonValue>()
        var afterComma = false
        while (true) {
            skipWs()
            if (pos >= s.length) {
                truncated = true
                return partial(depth, JsonArray(items))
            }
            val c = s[pos]
            if (c == ']' || c == '］') {
                if (c == '］' || afterComma) repaired = true
                pos++
                return JsonArray(items)
            }
            if (c == ',' || c == '，') {
                repaired = true
                pos++
                continue
            }
            afterComma = false
            val v = parseValue(depth + 1, false) ?: return partial(depth, JsonArray(items))
            items.add(v)
            skipWs()
            if (pos >= s.length) {
                truncated = true
                return partial(depth, JsonArray(items))
            }
            val d = s[pos]
            if (d == ',' || d == '，') {
                if (d == '，') repaired = true
                pos++
                afterComma = true
            } else if (d != ']' && d != '］') {
                repaired = true
            }
        }
    }

    private fun readKey(): String? {
        val c = s[pos]
        if (isQuote(c)) return readString(true)
        // 没写引号的字段名
        val start = pos
        while (pos < s.length && (s[pos].isLetterOrDigit() || s[pos] == '_' || s[pos] == '-' || s[pos] == '$')) pos++
        if (pos == start) throw BadJson()
        repaired = true
        return s.substring(start, pos)
    }

    // 没带引号的值：true、false、null、数字，或者（只在对象里）一个没加引号的词
    private fun parseBare(allowBare: Boolean): JsonValue? {
        val start = pos
        while (pos < s.length) {
            val c = s[pos]
            if (c == ',' || c == '，' || c == '}' || c == '｝' || c == ']' || c == '］' || c == '\n' || c == '\r') break
            pos++
        }
        if (pos >= s.length) {
            truncated = true
            return null
        }
        val token = s.substring(start, pos).trim()
        if (token.isEmpty()) throw BadJson()
        when (token) {
            "true" -> return JsonBool(true)
            "false" -> return JsonBool(false)
            "null" -> return JsonNull
        }
        val n = token.toDoubleOrNull()
        if (n != null) return JsonNumber(n)
        when (token) {
            "True", "TRUE" -> {
                repaired = true
                return JsonBool(true)
            }
            "False", "FALSE" -> {
                repaired = true
                return JsonBool(false)
            }
            "None", "NULL", "Null" -> {
                repaired = true
                return JsonNull
            }
        }
        if (!allowBare) throw BadJson()
        repaired = true
        return JsonString(token)
    }

    // 读一个字符串。碰到引号时看后面跟的是什么：是结构符号就是字符串结束，否则当成文字里的引号
    // （英文双引号换成「」，第一个换「、第二个换」，依次轮换），接着往下读
    private fun readString(isKey: Boolean): String? {
        val open = s[pos]
        if (open != '"') repaired = true
        pos++
        val sb = StringBuilder()
        var literalOpen = true
        while (pos < s.length) {
            val c = s[pos]
            if (c == '\\') {
                if (pos + 1 >= s.length) break
                val n = s[pos + 1]
                pos += 2
                when (n) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    'r' -> sb.append('\r')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'u' -> {
                        val hex = if (pos + 4 <= s.length) s.substring(pos, pos + 4) else ""
                        val code = hex.toIntOrNull(16)
                        if (code != null && hex.length == 4) {
                            sb.append(code.toChar())
                            pos += 4
                        } else {
                            sb.append("\\u")
                            repaired = true
                        }
                    }
                    else -> sb.append(n)
                }
            } else if (isCloser(open, c)) {
                if (endsHere(pos, isKey, open)) {
                    pos++
                    return sb.toString()
                }
                if (c == '"') {
                    repaired = true
                    sb.append(if (literalOpen) '「' else '」')
                    literalOpen = !literalOpen
                } else {
                    sb.append(c)
                }
                pos++
            } else {
                sb.append(c)
                pos++
            }
        }
        truncated = true
        return null
    }

    private fun isCloser(open: Char, c: Char): Boolean = when (open) {
        '"', '“', '”' -> c == '"' || c == '”' || c == '“'
        '\'' -> c == '\''
        else -> false
    }

    // 位置 i 上的引号，是不是这个字符串的结尾
    private fun endsHere(i: Int, isKey: Boolean, open: Char): Boolean {
        var j = i + 1
        var newline = false
        while (j < s.length && s[j].isWhitespace()) {
            if (s[j] == '\n') newline = true
            j++
        }
        if (j >= s.length) return true
        val c = s[j]
        return when {
            c == '}' || c == ']' || c == '｝' || c == '］' -> true
            c == ',' || c == '，' -> followsComma(j + 1, open != '"')
            c == ':' || c == '：' -> isKey
            // 换了行又是新的一项，说明漏了逗号
            newline && (isQuote(c) || c == '{' || c == '[') -> true
            else -> false
        }
    }

    // 逗号后面接的是不是新的一项。loose：单引号写法的字段名可能没加引号，字母开头也算
    private fun followsComma(from: Int, loose: Boolean): Boolean {
        var k = from
        while (k < s.length && s[k].isWhitespace()) k++
        if (k >= s.length) return true
        val d = s[k]
        if (isQuote(d) || d == '{' || d == '[' || d == '｛' || d == '［') return true
        if (d == '}' || d == ']' || d == '｝' || d == '］') return true
        if (d.isDigit() || d == '-') return true
        return loose && (d.isLetter() || d == '_')
    }
}
