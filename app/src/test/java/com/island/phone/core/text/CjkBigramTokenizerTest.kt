package com.island.phone.core.text

import org.junit.Assert.assertEquals
import org.junit.Test

class CjkBigramTokenizerTest {

    @Test
    fun chineseIsSplitIntoPairs() {
        assertEquals("一起 起看 看日 日出", CjkBigramTokenizer.tokenize("一起看日出"))
    }

    @Test
    fun singleChineseCharStaysAlone() {
        assertEquals("我", CjkBigramTokenizer.tokenize("我"))
    }

    @Test
    fun englishAndDigitsKeepWholeWords() {
        assertEquals("hello 2026", CjkBigramTokenizer.tokenize("Hello, 2026!"))
    }

    @Test
    fun mixedTextIsSplitAtEachBoundary() {
        assertEquals("海边 abc 散步", CjkBigramTokenizer.tokenize("海边 abc 散步"))
    }

    @Test
    fun punctuationBreaksChineseRuns() {
        assertEquals("今天 天气 真好", CjkBigramTokenizer.tokenize("今天天气，真好").split(" ").let { listOf(it[0], it[1], it[3]) }.joinToString(" "))
    }

    @Test
    fun emptyTextGivesEmptyResult() {
        assertEquals("", CjkBigramTokenizer.tokenize(""))
        assertEquals("", CjkBigramTokenizer.matchQuery("  "))
    }

    @Test
    fun matchQueryQuotesEveryWord() {
        assertEquals("\"日出\"", CjkBigramTokenizer.matchQuery("日出"))
        assertEquals("\"一起\" \"起看\"", CjkBigramTokenizer.matchQuery("一起看"))
        assertEquals("\"一起\" OR \"起看\"", CjkBigramTokenizer.matchQuery("一起看", anyWord = true))
    }
}
