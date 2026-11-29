package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.photo.PhotoRecordTool
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = Calendar.getInstance().apply { set(y, mo - 1, d, h, mi, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

class RoutineTimeTest {
    // 2026-11-12 은 목요일
    private val thu1700 = at(2026, 11, 12, 17, 0)
    @Test fun laterToday() = assertEquals(at(2026, 11, 12, 18, 30), Routines.nextAt("18:30", (1..7).toSet(), thu1700))
    @Test fun passedGoesTomorrow() = assertEquals(at(2026, 11, 13, 8, 0), Routines.nextAt("08:00", (1..7).toSet(), thu1700))
    @Test fun weekdaysSkipWeekend() = assertEquals(at(2026, 11, 16, 18, 30), Routines.nextAt("18:30", (1..5).toSet(), at(2026, 11, 13, 19, 0)))
    @Test fun weekendOnly() = assertEquals(at(2026, 11, 14, 10, 0), Routines.nextAt("10:00", setOf(6, 7), thu1700))
    @Test fun exactNowIsNext() = assertEquals(at(2026, 11, 19, 17, 0), Routines.nextAt("17:00", setOf(4), thu1700))
    @Test fun badTime() = assertNull(Routines.nextAt("", (1..7).toSet(), thu1700))
    @Test fun days() {
        assertEquals((1..5).toSet(), Routines.parseDays("평일"))
        assertEquals(setOf(6, 7), Routines.parseDays("주말"))
        assertEquals(setOf(1, 3, 5), Routines.parseDays("월수금"))
        assertEquals((1..7).toSet(), Routines.parseDays(""))
        assertEquals("평일", Routines.daysLabel("12345")); assertEquals("화목", Routines.daysLabel("24")); assertEquals("매일", Routines.daysLabel(""))
    }
    @Test fun normTime() {
        assertEquals("18:30", Routines.normTime("18:30")); assertEquals("18:30", Routines.normTime("오후 6시 30분"))
        assertEquals("07:00", Routines.normTime("7시")); assertNull(Routines.normTime("25:00")); assertNull(Routines.normTime("퇴근하면"))
    }
}

class WakeWordTest {
    @Test fun alone() = assertEquals("", WakeWord.match("김치야"))
    @Test fun withAsk() = assertEquals("내일 날씨 알려줘", WakeWord.match("김치야 내일 날씨 알려줘"))
    @Test fun spaced() = assertEquals("불 켜 줘", WakeWord.match("김 치 야, 불 켜 줘"))
    @Test fun variants() { assertNotNull(WakeWord.match("김치아")); assertNotNull(WakeWord.match("킴치야 뭐해")) }
    @Test fun notFood() { assertNull(WakeWord.match("김치찌개 끓여 먹자")); assertNull(WakeWord.match("김치 냉장고")); assertNull(WakeWord.match("오늘 김치야채전")) }
    @Test fun battery() {
        assertTrue(WakeWord.shouldListen(true, false, 50)); assertFalse(WakeWord.shouldListen(false, false, 90))
        assertFalse(WakeWord.shouldListen(true, false, 10)); assertTrue(WakeWord.shouldListen(false, true, 5))
    }
    @Test fun backoffGrows() = assertTrue(WakeWord.backoff(0) < WakeWord.backoff(10) && WakeWord.backoff(10) < WakeWord.backoff(50))
}

class ReceiptParseTest {
    private val emart = """
        이마트24 성수점
        사업자번호 123-45-67890 대표 김철수
        서울 성동구 성수이로 100  TEL 02-123-4567
        2026-11-10 19:42:11  POS 01
        삼다수 2L          2    2,400
        신라면 멀티        1    4,980
        바나나우유         1    1,700
        과세물품가액            8,255
        부가세                    825
        합계                    9,080
        신용카드 1234-56**-****-7890
        받은금액              10,000
    """.trimIndent()
    @Test fun store() = assertEquals("이마트24 성수점", PhotoParse.receipt(emart).store)
    @Test fun date() = assertEquals("2026-11-10", PhotoParse.receipt(emart).date)
    @Test fun total() = assertEquals(9080, PhotoParse.receipt(emart).total)
    @Test fun items() {
        val it = PhotoParse.receipt(emart).items
        assertEquals(listOf("삼다수 2L" to 2400, "신라면 멀티" to 4980, "바나나우유" to 1700).map { it.second }, it.map { p -> p.second })
        assertTrue(it[1].first.startsWith("신라면"))
    }
    @Test fun labeledStoreAndShortDate() {
        val r = PhotoParse.receipt("[카드 매출전표]\n가맹점명: 스타벅스 강남R점\n거래일시 26/11/03 08:12\n아메리카노 T 4,700\n결제금액 4,700원")
        assertEquals("스타벅스 강남R점", r.store); assertEquals("2026-11-03", r.date); assertEquals(4700, r.total)
    }
    @Test fun totalOnNextLine() = assertEquals(23000, PhotoParse.receipt("김밥천국\n2026.11.01\n총 결제금액\n23,000원").total)
    @Test fun noTotalWordUsesItems() = assertEquals(5500, PhotoParse.receipt("동네빵집\n소금빵 3000\n우유식빵 2500").total)
    @Test fun card() {
        val c = PhotoRecordTool.cardsFor("receipt", emart, 0).single()
        assertEquals("ledger", c.getString("type")); assertEquals(9080, c.getInt("total")); assertTrue(c.getBoolean("confirm"))
    }
}

class BizCardParseTest {
    private val card = """
        (주)텐마일즈
        홍길동 과장
        사업개발팀
        M. 010 1234 5678
        T. 02-555-1234  F. 02-555-1235
        gildong.hong@tenmiles.ai
        서울특별시 강남구 테헤란로 123, 10층
    """.trimIndent()
    @Test fun all() {
        val c = PhotoParse.card(card)
        assertEquals("홍길동", c.name); assertEquals("과장", c.title); assertEquals("(주)텐마일즈", c.company)
        assertEquals("010-1234-5678", c.mobile); assertEquals("02-555-1234", c.tel); assertEquals("02-555-1235", c.fax)
        assertEquals("gildong.hong@tenmiles.ai", c.email); assertTrue(c.address.startsWith("서울특별시 강남구"))
    }
    @Test fun plusEightyTwoAndSpacedName() {
        val c = PhotoParse.card("팀장 김 영 희\n케이랩 주식회사\nMobile +82 10-9876-5432\nyh@klab.co.kr")
        assertEquals("김영희", c.name); assertEquals("010-9876-5432", c.mobile); assertEquals("케이랩 주식회사", c.company); assertEquals("팀장", c.title)
    }
    @Test fun phoneFormat() { assertEquals("02-123-4567", PhotoParse.phone("021234567")); assertEquals("031-123-4567", PhotoParse.phone("0311234567")) }
    @Test fun contactCard() {
        val c = PhotoRecordTool.cardsFor("card", card, 0).single()
        assertEquals("contact", c.getString("type")); assertEquals("홍길동", c.getString("name")); assertEquals("010-1234-5678", c.getString("mobile"))
    }
}

class DocParseTest {
    private val now = at(2026, 11, 12, 9, 0)
    private val notice = """
        가정통신문 - 겨울 현장체험학습 안내
        1. 일시: 11월 20일(금) 오전 9시 30분 학교 정문 집합
        2. 참가 신청서 제출: 11월 17일까지
        3. 체험비 납부 2026.11.18 까지
    """.trimIndent()
    @Test fun items() {
        val l = PhotoParse.doc(notice, now)
        assertEquals(3, l.size)
        assertEquals(PhotoParse.DocItem("calendar", l[0].text, "2026-11-20", "09:30"), l[0])
        assertTrue(l[0].text.contains("집합"))
        assertEquals("task", l[1].kind); assertEquals("2026-11-17", l[1].date); assertTrue(l[1].text.contains("신청서"))
        assertEquals("task", l[2].kind); assertEquals("2026-11-18", l[2].date)
    }
    @Test fun yearRollsOver() = assertEquals("2027-01-05", PhotoParse.doc("1월 5일 오후 3시 치과", now).single().date)
    @Test fun afternoon() { assertEquals("15:00", PhotoParse.time("오후 3시")); assertEquals("14:30", PhotoParse.time("2시 반 회의")); assertEquals("18:05", PhotoParse.time("18:05")) }
    @Test fun cards() {
        val c = PhotoRecordTool.cardsFor("doc", notice, now)
        assertEquals("calendar", c[0].getString("type")); assertEquals("2026-11-20 09:30", c[0].getString("start")); assertEquals("2026-11-20 10:30", c[0].getString("end"))
        assertEquals("task", c[1].getString("type")); assertEquals("2026-11-17", c[1].getString("due"))
    }
}

class WidgetTasksTest {
    @Test fun todayFirstAndHidesFutureDone() {
        val l = listOf(Task(1, "나중", false, "2026-12-01"), Task(2, "아무때", false, ""), Task(3, "끝남", true, ""),
            Task(4, "오늘", false, "2026-11-12"), Task(5, "어제", false, "2026-11-11"))
        assertEquals(listOf("어제", "오늘", "아무때"), KimchiWidget.todayTasks(l, "2026-11-12").map { it.text })
    }
}
