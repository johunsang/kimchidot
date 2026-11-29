package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.ToolRegistry
import com.kekestudio.kimchi.tools.bus.BusData
import com.kekestudio.kimchi.tools.bus.BusStep
import com.kekestudio.kimchi.tools.bus.Terminal
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** 고속·시외버스 예매: 터미널 이름 맞추기, 배차 읽기, 날짜·시간대 말, 단계 알기 */
class BusTest {
    private val ex = listOf("서울경부:010", "센트럴시티(서울):021", "동서울:032", "서울남부:050", "대전복합:300", "대전청사(샘머리):305", "유성복합:360",
        "서대전:999", "부산:700", "서부산(사상):703", "동대구:801", "정안(휴)하행:315", "청주고속터미널:400", "청주(센트럴):401")
        .map { Terminal(BusData.EXPRESS, it.substringAfter(":"), it.substringBefore(":")) }

    @Test fun registered() = assertTrue(ToolRegistry.all.any { it.name == "bus_book" })

    @Test fun matchCity() {
        assertEquals(listOf("서울경부", "센트럴시티(서울)", "동서울"), BusData.match(ex, "서울").map { it.name })
        assertEquals("대전복합", BusData.match(ex, "대전").first().name)
        assertEquals("동서울", BusData.match(ex, "동서울 터미널").first().name)
        assertEquals("동대구", BusData.match(ex, "대구").first().name)
        assertEquals("서부산(사상)", BusData.match(ex, "사상").first().name)
        assertEquals("청주고속터미널", BusData.match(ex, "청주").first().name)
        assertTrue(BusData.match(ex, "정안").isEmpty())   // 휴게소는 뺀다
        assertTrue(BusData.match(ex, "  ").isEmpty())
        assertTrue(BusData.match(ex, "제주").isEmpty())
    }

    @Test fun word() {
        assertEquals("서울", BusData.word("서울 고속버스터미널"))
        assertEquals("대전", BusData.word("대전까지"))
    }

    @Test fun kobusParse() {
        val routes = """{"len":2,"rotInfList":[{"deprCd":"010","deprNm":"서울경부","arvlCd":"300","arvlNm":"대전복합"},{"deprCd":"300","deprNm":"대전복합","arvlCd":"010","arvlNm":"서울경부"}]}"""
        val (t, pairs) = BusData.kobusRoutes(routes)
        assertEquals(2, t.size); assertTrue("010>300" in pairs)
        val js = """{"alcnCmnMap":{"TAKE_DRTM":"120"},"alcnAllList":[{"RMN_SATS_NUM":"28","ADLT_FEE":"18100","ARVL_TRML_NO":"300","TOT_SATS_NUM":"28","DEPR_TIME":"180000","BUS_CLS_NM":"우등","DEPR_DT":"20261120","CACM_MN":"(주)동양고속","DEPR_TRML_NO":"010"},
            {"RMN_SATS_NUM":"0","ADLT_FEE":"12500","ARVL_TRML_NO":"300","TOT_SATS_NUM":"45","DEPR_TIME":"173000","BUS_CLS_NM":"일반","DEPR_DT":"20261120","CACM_MN":"금호","DEPR_TRML_NO":"010"}]}"""
        val b = BusData.kobusBuses(js, "서울경부", "대전복합")
        assertEquals(2, b.size)
        assertEquals("18:00", b[0].time); assertEquals(18100, b[0].fare); assertEquals("동양고속", b[0].company); assertEquals(120, b[0].minutes)
        val f = BusData.filter(b, "17:00", "21:00", 1)
        assertEquals(listOf("18:00"), f.map { it.time })   // 매진은 빠짐
        assertEquals("2시간", BusData.dur(120)); assertEquals("1시간 30분", BusData.dur(90)); assertEquals("18,100원", BusData.won(18100))
    }

    @Test fun txParse() {
        val html = """<div class="accordian_table pc_ver"><table><thead><tr><th>출발시각</th></tr></thead><tbody>
            <tr>
            <td><div class="td_wrap1">17:10</div></td>
            <td><div class="td_wrap1"><a href="#" class="info" onclick="rotInfAjax('RT1','1');"><strong>경기고속</strong>1:30 소요 예상</a></div></td>
            <td><div class="td_wrap1">우등<!--동서울발 청주행 1행--></div></td>
            <td><div class="td_wrap1"> 14,000원 </div></td><td><div class="td_wrap1">7,000원</div></td><td><div class="td_wrap1">11,200원</div></td>
            <td><div class="td_wrap1"><a href="#" class="btn_reservation" onclick="readSasFeeInf('RT1','1','20261120','21','0511601','2839701','동서울','청주','171000','C009','IDP','경기고속','우등','1','0','0','25','28','20261120','171000','N'); return false;"><strong>25석<em><span>/총</span>28석</em></strong></a></div></td>
            </tr>
            <tr class="detail"><td colspan="7">노선정보</td></tr>
            </tbody></table></div>"""
        val b = BusData.txBuses(html, "동서울", "청주", "20261120")
        assertEquals(1, b.size)
        with(b[0]) {
            assertEquals("17:10", time); assertEquals("우등", grade); assertEquals("경기고속", company); assertEquals(14000, fare)
            assertEquals(25, rest); assertEquals(28, total); assertEquals(90, minutes); assertEquals("0511601", depCode); assertEquals("2839701", arrCode)
        }
        assertTrue(BusData.txTerminals("""[{"trml_Cd":"0511601","trml_Nm":"동서울"},{"trml_Cd":"1","trml_Nm":"기본정류장"}]""").map { it.name } == listOf("동서울"))
    }

    @Test fun dates() {
        val thu = LocalDate.of(2026, 11, 12)
        assertEquals(LocalDate.of(2026, 11, 13), BusData.weekday("금요일", thu))
        assertEquals(LocalDate.of(2026, 11, 12), BusData.weekday("목요일", thu))
        assertEquals(LocalDate.of(2026, 11, 20), BusData.weekday("다음 주 금요일", thu))
        assertEquals(LocalDate.of(2026, 11, 10), BusData.weekday("이번 주 화요일", thu))
        assertNull(BusData.weekday("내일", thu))
        assertEquals("17:00" to "21:00", BusData.part("금요일 저녁"))
        assertNull(BusData.part("금요일"))
    }

    @Test fun steps() {
        assertEquals("seat", BusStep.step("https://www.kobus.co.kr/mrs/satschc.do", "좌석선택 어른 1"))
        assertEquals("payment", BusStep.step("https://www.kobus.co.kr/mrs/stplcfmpym.do", "결제정보"))
        assertEquals("payment", BusStep.step("https://x/y.do", "결제수단 선택 카드번호"))
        assertEquals("blocked", BusStep.step("https://x/y.do", "자동입력 방지 문자를 입력"))
        assertEquals("other", BusStep.step("https://x/main.do", "배차 조회"))
        assertTrue(BusStep.NEVER.containsMatchIn("결제하기")); assertFalse(BusStep.NEVER.containsMatchIn("선택완료"))
    }
}
