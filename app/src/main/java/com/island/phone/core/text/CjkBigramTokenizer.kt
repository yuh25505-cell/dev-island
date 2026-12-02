package com.island.phone.core.text

// 中文全文检索用的「两个字一组」切分工具。
// 记忆检索和聊天搜索共用这一个，写入索引和搜索时必须用同一套切法。
// 例：“一起看日出” → “一起 起看 看日 日出”；英文和数字按整词切。
object CjkBigramTokenizer {

    // 把一段文字切成用空格隔开的词，给全文索引存进去
    fun tokenize(text: String): String = tokens(text).joinToString(" ")

    // 把搜索词切成全文检索的查询语句。anyWord 为真时任何一组命中就算，否则要每组都命中
    fun matchQuery(text: String, anyWord: Boolean = false): String {
        val list = tokens(text).distinct()
        if (list.isEmpty()) return ""
        return list.joinToString(if (anyWord) " OR " else " ") { "\"$it\"" }
    }

    fun tokens(text: String): List<String> {
        val result = ArrayList<String>()
        val word = StringBuilder()
        val cjk = StringBuilder()

        fun flushWord() {
            if (word.isNotEmpty()) {
                result.add(word.toString().lowercase())
                word.setLength(0)
            }
        }

        fun flushCjk() {
            if (cjk.isEmpty()) return
            val chars = cjk.toString()
            val points = chars.codePoints().toArray()
            if (points.size == 1) {
                result.add(String(Character.toChars(points[0])))
            } else {
                for (i in 0 until points.size - 1) {
                    val pair = StringBuilder()
                    pair.appendCodePoint(points[i])
                    pair.appendCodePoint(points[i + 1])
                    result.add(pair.toString())
                }
            }
            cjk.setLength(0)
        }

        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            when {
                isCjk(cp) -> {
                    flushWord()
                    cjk.appendCodePoint(cp)
                }
                Character.isLetterOrDigit(cp) -> {
                    flushCjk()
                    word.appendCodePoint(cp)
                }
                else -> {
                    flushWord()
                    flushCjk()
                }
            }
        }
        flushWord()
        flushCjk()
        return result
    }

    private fun isCjk(cp: Int): Boolean {
        val script = Character.UnicodeScript.of(cp)
        return script == Character.UnicodeScript.HAN ||
            script == Character.UnicodeScript.HIRAGANA ||
            script == Character.UnicodeScript.KATAKANA ||
            script == Character.UnicodeScript.HANGUL
    }
}
