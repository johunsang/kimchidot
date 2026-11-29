package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.foreign.ForeignInfo
import com.kekestudio.kimchi.tools.foreign.ForeignLifeTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 외국인 생활: 체류 만료 알림 날짜·연장 가능 기간·안내 주제 */
class ForeignLifeTest {
    private val exp = LocalDate.of(2027, 6, 30)

    @Test fun remindersBeforeExpiry() {
        val r = ForeignInfo.reminders(exp, LocalDate.of(2026, 11, 13))
        assertEquals(listOf(LocalDate.of(2027, 2, 28) to "open", LocalDate.of(2027, 5, 31) to "d30", LocalDate.of(2027, 6, 23) to "d7"), r)
        // 이미 지난 알림은 빼고
        assertEquals(listOf("d7"), ForeignInfo.reminders(exp, LocalDate.of(2027, 6, 10)).map { it.second })
        assertTrue(ForeignInfo.reminders(exp, LocalDate.of(2027, 7, 1)).isEmpty())
    }

    @Test fun extendWindowIsFourMonths() {
        assertFalse(ForeignInfo.canExtend(exp, LocalDate.of(2027, 2, 27)))
        assertTrue(ForeignInfo.canExtend(exp, LocalDate.of(2027, 2, 28)))
        assertTrue(ForeignInfo.canExtend(exp, exp))
        assertFalse(ForeignInfo.canExtend(exp, exp.plusDays(1)))
        assertEquals(229L, ForeignInfo.daysLeft(exp, LocalDate.of(2026, 11, 13)))
    }

    @Test fun topicsHaveOfficialContacts() {
        assertEquals(setOf("stay", "arc", "health", "help", "life"), ForeignInfo.TOPICS.keys)
        assertTrue(ForeignInfo.TOPICS["stay"]!!.contains("hikorea.go.kr"))
        assertTrue(ForeignInfo.TOPICS["help"]!!.contains("1345"))
        assertTrue(ForeignInfo.TOPICS["help"]!!.contains("1577-1366"))
        assertTrue(ForeignInfo.TOPICS["health"]!!.contains("nhis.or.kr"))
        val sc = ForeignLifeTool().schema()
        assertEquals("foreign_life", sc.getString("name"))
    }
}
