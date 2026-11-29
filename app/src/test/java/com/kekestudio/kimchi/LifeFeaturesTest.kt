package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.bills.BillParse
import com.kekestudio.kimchi.tools.ledger.EventParse
import com.kekestudio.kimchi.tools.ledger.Ledger
import com.kekestudio.kimchi.tools.life.LifeDates
import com.kekestudio.kimchi.tools.medical.Medical
import com.kekestudio.kimchi.tools.realestate.RealEstateParse
import com.kekestudio.kimchi.tools.school.Neis
import com.kekestudio.kimchi.tools.train.TrainOpen
import com.kekestudio.kimchi.tools.trash.TrashPlan
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class NeisTest {
    private val meal = """{"mealServiceDietInfo":[{"head":[{"list_total_count":1}]},{"row":[{"MMEAL_SC_NM":"중식","MLSV_YMD":"20261110","DDISH_NM":"차수수밥 <br/>청국장찌개 (5.6.9)<br/>돼지고기장조림* (1.5.6.10.13)<br/>우유 (2)","CAL_INFO":"612.3 Kcal"}]}]}"""
    @Test fun meals() {
        val m = Neis.meals(meal).single()
        assertEquals("2026-11-10", m.date); assertEquals("중식", m.type)
        assertEquals(listOf("차수수밥", "청국장찌개", "돼지고기장조림", "우유"), m.dishes)
    }
    @Test fun eventsSkipSaturdayAndDedupe() {
        val j = """{"SchoolSchedule":[{"head":[]},{"row":[{"AA_YMD":"20261107","EVENT_NM":"토요휴업일"},{"AA_YMD":"20261119","EVENT_NM":"2학기 기말고사"},{"AA_YMD":"20261119","EVENT_NM":"2학기 기말고사"},{"AA_YMD":"20261224","EVENT_NM":"겨울방학식"}]}]}"""
        assertEquals(listOf(Neis.Event("2026-11-19", "2학기 기말고사"), Neis.Event("2026-12-24", "겨울방학식")), Neis.events(j))
    }
    @Test fun schools() {
        val j = """{"schoolInfo":[{"head":[]},{"row":[{"ATPT_OFCDC_SC_CODE":"B10","SD_SCHUL_CODE":"7091380","SCHUL_NM":"서울대치초등학교","SCHUL_KND_SC_NM":"초등학교","ORG_RDNMA":"서울특별시 강남구 양재천로 363"}]}]}"""
        assertEquals("7091380", Neis.schools(j).single().code)
    }
    @Test fun noData() { assertTrue(Neis.meals("""{"RESULT":{"CODE":"INFO-200","MESSAGE":"해당하는 데이터가 없습니다."}}""").isEmpty()); assertEquals("해당하는 데이터가 없습니다.", Neis.error("""{"RESULT":{"CODE":"INFO-200","MESSAGE":"해당하는 데이터가 없습니다."}}""")) }
    @Test fun dates() {
        val t = LocalDate.of(2026, 11, 12)
        assertEquals(LocalDate.of(2026, 11, 13), LifeDates.parse("내일", t))
        assertEquals(LocalDate.of(2026, 12, 3), LifeDates.parse("2026-12-03", t))
        assertEquals(LocalDate.of(2027, 1, 5), LifeDates.parse("1월 5일", t))
        assertNull(LifeDates.parse("", t))
    }
}

class MedicalTest {
    @Test fun queries() {
        assertEquals("망원동 심야약국", Medical.query("망원동", "약국", "night"))
        assertEquals("분당 달빛어린이병원", Medical.query("분당", "소아과", "night"))
        assertEquals("강남역 소아과", Medical.query("강남역", "소아과", "now"))
        assertEquals("수원 응급실", Medical.query("수원", "응급실", "now"))
    }
    @Test fun openFilter() {
        val j = JSONObject().put("places", JSONArray()
            .put(JSONObject().put("name", "가약국").put("open", "영업중"))
            .put(JSONObject().put("name", "나약국").put("open", "영업종료"))
            .put(JSONObject().put("name", "다약국").put("open", "").put("hours", "24시간 영업"))).toString()
        val r = Medical.filter(j, true)
        assertEquals(2, r.getInt("count")); assertEquals(3, r.getInt("total_seen"))
        assertTrue(r.getJSONArray("places").getJSONObject(0).getString("booking_search").startsWith("https://m.search.naver.com/"))
        assertEquals(3, Medical.filter(j, false).getInt("count"))
    }
    @Test fun closedOrUnknownPlacesStayOutOfOpenNowResults() {
        assertFalse(Medical.isOpen("금일영업마감", "24시간 영업"))
        assertFalse(Medical.isOpen("임시 휴업", "24시간"))
        assertFalse(Medical.isOpen("", "14:00 ~ 01:00"))
        assertTrue(Medical.currentLookup("강남역 근처에서 이 시간에 문 연 약국을 찾아줘"))
        assertFalse(Medical.currentLookup("내일 병원에 전화해서 예약해줘"))
    }
    @Test fun badJson() = assertEquals(0, Medical.filter("지도 화면이 없음", true).getInt("count"))
}

class EventLedgerTest {
    private val rec = LocalDate.of(2026, 11, 2)
    @Test fun wedding() {
        val i = EventParse.parse("[Web발신]\n김민수♡이지영 결혼합니다\n일시: 11월 21일 토요일 오후 1시 30분\n장소: 더채플앳청담 3층 그랜드홀\n마음 전하실 곳: 신한 110-123-456789 김민수", rec)!!
        assertEquals("결혼", i.kind); assertEquals("김민수♡이지영", i.who); assertEquals("2026-11-21", i.date); assertEquals("13:30", i.time)
        assertEquals("더채플앳청담 3층 그랜드홀", i.place); assertTrue(i.account.startsWith("신한 110-123-456789"))
    }
    @Test fun funeral() {
        val i = EventParse.parse("[부고] 박지훈님 부친상\n故 박영수님께서 11월 3일 별세하셨기에 알려드립니다.\n빈소: 서울아산병원 장례식장 12호실\n발인: 11월 5일 오전 7시", rec)!!
        assertEquals("부고", i.kind); assertEquals("故 박영수", i.who); assertEquals("2026-11-03", i.date); assertEquals("2026-11-05", i.until)
        assertEquals("서울아산병원 장례식장 12호실", i.place)
    }
    @Test fun yearRollover() = assertEquals("2027-01-09", EventParse.parse("청첩장 보내드려요 1/9 낮 12시 라온웨딩홀", LocalDate.of(2026, 12, 20))!!.date)
    @Test fun notEvent() = assertNull(EventParse.parse("오늘 점심 뭐 먹을래?", rec))
    @Test fun amounts() { assertEquals(100000, Ledger.amount("10만원")); assertEquals(50000, Ledger.amount("50,000")); assertEquals(55000, Ledger.amount("5.5만")) }
    @Test fun search() {
        val l = listOf(JSONObject().put("person", "김민수").put("kind", "결혼").put("amount", 100000).put("dir", "냄"),
            JSONObject().put("person", "박지훈").put("kind", "부고").put("amount", 50000).put("dir", "냄"),
            JSONObject().put("person", "김민수").put("kind", "돌잔치").put("amount", 30000).put("dir", "받음"))
        assertEquals(1, l.count { Ledger.matches(it, "민수 결혼") })
        assertEquals("낸 돈 합계 150,000원 · 받은 돈 합계 30,000원 · 3건", Ledger.summary(l))
    }
}

class BillsTest {
    private fun d(m: Int, day: Int) = LocalDate.of(2026, m, day)
    @Test fun knownSubscription() {
        val b = BillParse.parse("[Web발신]\n신한카드(1234)승인 홍*동 17,000원(일시불)11/03 12:10 NETFLIX.COM 누적1,234,000원", d(11, 3))!!
        assertEquals("넷플릭스", b.merchant); assertEquals(17000, b.amount); assertEquals("구독", b.category)
    }
    @Test fun cardShopLine() {
        val b = BillParse.parse("KB국민카드1234승인\n홍*동\n13,900원 일시불\n11/05 09:12\n헬스클럽강남\n누적500,000원", d(11, 5))!!
        assertEquals("헬스클럽강남", b.merchant); assertEquals(13900, b.amount)
    }
    @Test fun autoTransferTelecom() = assertEquals("SKT", BillParse.parse("[KB]11/25 자동이체 SK텔레콤 55,000원 출금", d(11, 25))!!.merchant)
    @Test fun skipCancelAndOtp() {
        assertNull(BillParse.parse("신한카드 승인취소 17,000원 NETFLIX", d(11, 3)))
        assertNull(BillParse.parse("[인증번호 123456] 결제 확인", d(11, 3)))
        assertNull(BillParse.parse("KTX 승차권 결제 안내", d(11, 3)))
    }
    @Test fun recurringNeedsTwoMonthsUnlessSubscription() {
        val l = listOf(BillParse.Bill("헬스클럽강남", 13900, "카드", d(10, 5)), BillParse.Bill("헬스클럽강남", 13900, "카드", d(11, 6)),
            BillParse.Bill("동네빵집", 8000, "카드", d(11, 1)), BillParse.Bill("넷플릭스", 17000, "구독", d(11, 3)))
        val r = BillParse.recurring(l)
        assertEquals(listOf("넷플릭스", "헬스클럽강남"), r.map { it.merchant })
        assertEquals(2, r.first { it.merchant == "헬스클럽강남" }.months)
    }
    @Test fun nextDue() {
        assertEquals(d(11, 25), BillParse.nextDue(25, d(11, 12)))
        assertEquals(d(12, 3), BillParse.nextDue(3, d(11, 12)))
        assertEquals(LocalDate.of(2027, 2, 28), BillParse.nextDue(31, LocalDate.of(2027, 1, 31)))
    }
}

class TrashTest {
    @Test fun days() {
        assertEquals(setOf(1, 3, 5), TrashPlan.days("월수금"))
        assertEquals(setOf(2), TrashPlan.days("화요일"))
        assertEquals((1..7).toSet(), TrashPlan.days("매일"))
        assertEquals(setOf(1, 2, 3, 4, 5), TrashPlan.days("평일"))
    }
    @Test fun eveningBefore() {
        val e = TrashPlan.eveningsBefore(mapOf("일반" to setOf(1, 3), "재활용" to setOf(2)))
        assertEquals(listOf("재활용"), e[1]); assertEquals(listOf("일반"), e[2]); assertEquals(listOf("일반"), e[7])
    }
    @Test fun nextDate() {
        assertEquals(LocalDate.of(2026, 11, 12), TrashPlan.nextDate(4, LocalDate.of(2026, 11, 12)))   // 목요일 당일
        assertEquals(LocalDate.of(2026, 11, 16), TrashPlan.nextDate(1, LocalDate.of(2026, 11, 12)))
    }
}

class RealEstateTest {
    private val html = """<tbody><tr data-pbno="2026000576" data-hmno="2026000576" data-honm="아르뮤제자이">
        <td>경기</td><td>민영</td><td>분양주택</td><td class="txt_l"><a href="#b"><b>아르뮤제자이<img src="x.png" alt="NEW"/></b></a></td>
        <td class="word_cut">지에스건설(주)</td><td><a href="tel:1833-3367" class="btn_org">☎ 1833-3367</a></td>
        <td>2026-11-12</td><td>2026-11-23 ~ 2026-11-25</td><td>2026-12-01</td><td><button>신청현황</button></td></tr></tbody>"""
    @Test fun notices() {
        val n = RealEstateParse.notices(html).single()
        assertEquals("2026000576", n.id); assertEquals("경기", n.region); assertEquals("아르뮤제자이", n.name)
        assertEquals("1833-3367", n.phone); assertEquals("2026-11-23 ~ 2026-11-25", n.receipt); assertEquals("2026-12-01", n.announce)
    }
    @Test fun trades() {
        val xml = "<response><body><items><item><aptNm>래미안대치팰리스</aptNm><dealAmount>   325,000</dealAmount><dealYear>2026</dealYear><dealMonth>10</dealMonth><dealDay>7</dealDay><excluUseAr>84.97</excluUseAr><floor>12</floor><umdNm>대치동</umdNm></item></items></body></response>"
        val t = RealEstateParse.trades(xml).single()
        assertEquals(325000, t.price); assertEquals("2026-10-07", t.date); assertEquals("32억 5,000만", RealEstateParse.won(t.price))
        assertEquals(25.7, RealEstateParse.pyeong(t.area), 0.01)
    }
    @Test fun won() { assertEquals("9,500만", RealEstateParse.won(9500)); assertEquals("10억", RealEstateParse.won(100000)) }
}

class TrainOpenTest {
    @Test fun regular() = assertEquals(LocalDateTime.of(2026, 11, 20, 7, 0), TrainOpen.regularOpen(LocalDate.of(2026, 12, 20)))
    @Test fun monthEnd() = assertEquals(LocalDateTime.of(2027, 2, 28, 7, 0), TrainOpen.regularOpen(LocalDate.of(2027, 3, 31)))
    @Test fun alert() {
        val now = LocalDateTime.of(2026, 11, 12, 10, 0)
        assertEquals(LocalDateTime.of(2026, 11, 20, 6, 50), TrainOpen.alertAt(LocalDateTime.of(2026, 11, 20, 7, 0), now))
        assertEquals(now.plusMinutes(1), TrainOpen.alertAt(now.plusMinutes(5), now))
        assertNull(TrainOpen.alertAt(now.minusMinutes(1), now))
    }
    @Test fun urls() { assertEquals(TrainOpen.SRT, TrainOpen.url("SRT")); assertEquals(TrainOpen.KORAIL, TrainOpen.url("korail")) }
}
