package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.tax.Hometax
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** 홈택스: 세금 기한 계산(쉬는 날 미루기)·알림 시각·로그인 화면·가리기·금액 읽기 */
class HometaxTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun due(today: String, id: String) = Hometax.upcoming(d(today), setOf(id)).first().due

    @Test fun businessDayShift() {
        assertEquals(d("2026-06-01"), Hometax.nextBusinessDay(d("2026-05-31")))   // 일요일
        assertEquals(d("2027-05-31"), Hometax.nextBusinessDay(d("2027-05-31")))   // 월요일 그대로
        assertEquals(d("2028-01-28"), Hometax.nextBusinessDay(d("2028-01-25")))   // 설 연휴(1/25~27)
        assertEquals(d("2026-10-06"), Hometax.nextBusinessDay(d("2026-10-03")))   // 개천절(토)·대체공휴일(월) → 화
        assertTrue(Hometax.isHoliday(d("2026-12-25")))
        assertFalse(Hometax.isHoliday(d("2026-11-13")))
    }

    @Test fun deadlinesFromToday() {
        // 2026-11-13 기준: 종소세 중간예납 11/30, 부가세 2기 2027-01-25(월), 종소세 2027-05-31(월)
        assertEquals(d("2026-11-30"), due("2026-11-13", "income_mid"))
        assertEquals(d("2027-01-25"), due("2026-11-13", "vat2"))
        assertEquals(d("2027-05-31"), due("2026-11-13", "income"))
        assertEquals(d("2027-07-26"), due("2026-11-13", "vat1"))   // 2027-07-25 일요일 → 26일
        // 올해 마감이 지났으면 내년
        assertEquals(d("2027-06-30"), due("2026-07-01", "faithful"))
        // 2026 종소세는 5/31(일) → 6/1, 5월 중이면 진행 중
        val inc = Hometax.upcoming(d("2026-05-20"), setOf("income")).first()
        assertEquals(d("2026-06-01"), inc.due); assertTrue(inc.inProgress(d("2026-05-20"))); assertEquals(12L, inc.daysLeft(d("2026-05-20")))
        // 마감 당일은 아직 '다가오는' 기한
        assertEquals(d("2026-06-01"), due("2026-06-01", "income"))
        // 2028 부가세 2기: 1/25 설 연휴 → 1/28
        assertEquals(d("2028-01-28"), due("2027-12-01", "vat2"))
        // 가까운 순 정렬
        val all = Hometax.upcoming(d("2026-11-13"))
        assertEquals(all.sortedBy { it.due }, all)
        assertEquals("income_mid", all.first().id)
    }

    @Test fun taxWords() {
        assertEquals(setOf("income", "income_mid"), Hometax.taxIds("종합소득세"))
        assertTrue(Hometax.taxIds("부가세").containsAll(listOf("vat1", "vat2")))
        assertTrue(Hometax.taxIds("종소세, 부가가치세").containsAll(listOf("income", "vat1")))
        assertEquals(Hometax.taxIds("all"), Hometax.taxIds(""))
    }

    @Test fun remindDayBefore() {
        val inc = Hometax.upcoming(d("2027-05-01"), setOf("income")).first()
        assertEquals("2027-05-30 09:00", Hometax.remindAt(inc, LocalDateTime.of(2027, 5, 1, 10, 0)))
        assertNull(Hometax.remindAt(inc, LocalDateTime.of(2027, 5, 30, 9, 30)))   // 이미 지남
        val v = Hometax.upcoming(d("2027-12-01"), setOf("vat2")).first()
        assertEquals("2028-01-27 09:00", Hometax.remindAt(v, LocalDateTime.of(2027, 12, 1, 0, 0)))
    }

    @Test fun loginPageDetected() {
        assertTrue(Hometax.isLoginPage("https://mob.hometax.go.kr/jsonAction.do?actionId=UTBMPBAA01F001"))
        assertTrue(Hometax.isLoginPage("https://mob.tbht.hometax.go.kr/jsonAction.do?actionId=UTBRMAAC01F001", "조회납부\n알림\n로그인이 필요한 화면입니다.\n로그인 페이지로 이동합니다."))
        assertFalse(Hometax.isLoginPage("https://mob.tbht.hometax.go.kr/jsonAction.do?actionId=UTBRMAAC01F001", "로그아웃\n조회납부\n납부할 세액 120,000원"))
    }

    @Test fun masksPersonalNumbers() {
        val s = Hometax.mask("성명 홍길동 주민등록번호 900101-1234567 / 900101-1****** 전화 010-1234-5678 사업자 123-45-67890")
        assertFalse(s.contains("1234567")); assertFalse(s.contains("900101")); assertFalse(s.contains("5678"))
        assertTrue(s.contains("123-45-67890"))   // 사업자번호(10자리)는 그대로
    }

    @Test fun readsAmounts() {
        val body = "조회납부\n세목\n종합소득세\n납부기한\n2027-05-31\n납부할 세액\n1,234,000원\n가산세 : 0원\n합계 1,234,000원\n신용카드 수수료율 0.8%"
        val a = Hometax.amounts(body)
        assertEquals("납부할 세액" to "1,234,000원", a[0])
        assertEquals("합계" to "1,234,000원", a[1])
        assertEquals(2, a.size)   // 0원 줄은 뺌
        val card = Hometax.amountCard(Hometax.menu("pay_due")!!, body, "납부는 직접")!!
        assertEquals("info", card.optString("type"))
        assertEquals(2, card.optJSONArray("rows")!!.length())
        assertTrue(card.optString("url").startsWith("https://mob.tbht.hometax.go.kr/jsonAction.do?actionId=UTBRMAAC01F001"))
        assertNull(Hometax.amountCard(Hometax.menu("pay_due")!!, "낼 세금이 없습니다", ""))
    }

    @Test fun menusAndCards() {
        assertEquals(Hometax.MENUS.size, Hometax.MENUS.map { it.id }.toSet().size)
        Hometax.MENUS.forEach { assertTrue(it.id, Regex("^https://mob\\.(tb(ht|ys|cr)\\.)?hometax\\.go\\.kr/jsonAction\\.do\\?actionId=UTB[A-Z0-9]+F001").containsMatchIn(it.url)) }
        Hometax.SHORTCUTS.forEach { assertNotNull(it, Hometax.menu(it)) }
        assertEquals("cert_biz", Hometax.certMenu("사업자등록증명")?.id)
        assertEquals("cert_income", Hometax.certMenu("소득금액증명 떼줘")?.id)
        assertEquals("cert_taxpaid", Hometax.certMenu("납세증명서")?.id)
        assertEquals("cert_payhist", Hometax.certMenu("납부내역증명")?.id)
        assertEquals("cert_income", Hometax.certMenu("")?.id)
        val c = Hometax.deadlineCard(d("2026-11-13"), Hometax.upcoming(d("2026-11-13")))
        assertEquals("info", c.optString("type")); assertTrue(c.optJSONArray("rows")!!.length() in 1..6)
        assertEquals("links", Hometax.shortcutsCard().optString("type"))
    }

    @Test fun authLinks() {
        assertTrue(AuthApps.isAuthLink("intent://auth?x=1#Intent;scheme=kakaotalk;package=com.kakao.talk;end"))
        assertTrue(AuthApps.isAuthLink("intent://open#Intent;scheme=supertoss;package=viva.republica.toss;end"))
        assertTrue(AuthApps.isAuthLink("tauthlink://auth?x"))
        assertFalse(AuthApps.isAuthLink("intent://shop#Intent;scheme=coupang;package=com.coupang.mobile;end"))
        assertFalse(AuthApps.isAuthLink("https://mob.hometax.go.kr/"))
    }
}
