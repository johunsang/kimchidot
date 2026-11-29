package com.kekestudio.kimchi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 해줘 리스트: 모든 줄이 7칸으로 읽히고(빠지는 항목 없음), 분야마다 항목이 있고, 영어 칸에 한국어가 없다 */
class DoListDataTest {
    @Test fun allLinesParse() {
        val src = java.io.File(listOf("src/main/java", "app/src/main/java").first { java.io.File(it).isDirectory }, "com/kekestudio/kimchi/DoListData.kt").readText()
        val raw = src.substringAfter("RAW = \"\"\"").substringBefore("\"\"\"")
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val secs = DoListData.SECTIONS
        assertEquals("빠진 항목", lines.size, secs.sumOf { it.items.size })
        assertTrue("항목이 너무 적음", lines.size >= 80)
        secs.forEach { s -> assertTrue("${s.ko} 비었음", s.items.isNotEmpty()) }
        val hangul = Regex("[가-힣]")
        secs.flatMap { it.items }.forEach { i -> listOf(i.en, i.enSub, i.enAsk).forEach { assertTrue("영어에 한국어: $it", !hangul.containsMatchIn(it)) } }
        val missing = secs.flatMap { it.items }.filter { !DoListSkills.has(it.koAsk) }.map { it.koAsk }
        assertTrue("절차 없는 항목: $missing", missing.isEmpty())
        println("분야 ${secs.size}개, 항목 ${lines.size}개")
    }
}
