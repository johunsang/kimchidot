package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.movie.Branch
import com.kekestudio.kimchi.tools.movie.MovieData
import com.kekestudio.kimchi.tools.movie.MovieStep
import com.kekestudio.kimchi.tools.movie.SeatPick
import org.junit.Assert.*
import org.junit.Test

class MovieDataTest {
    private val mega = """{"statCd":0,"megaMap":{"movieFormList":[
        {"brchNo":"1372","brchNm":"강남","playSchdlNo":"2611131372169","theabExpoNm":"9층 르 리클라이너 2관[Laser]","playStartTime":"16:30","playEndTime":"18:48","movieNm":"라라랜드","playKindNm":"2D&#40;자막&#41;","bokdAbleAt":"Y","restSeatCnt":41,"totSeatCnt":53,"admisClassCdNm":"12세이상관람가"},
        {"brchNo":"1372","brchNm":"강남","playSchdlNo":"2611131372170","theabExpoNm":"3관","playStartTime":"19:40","playEndTime":"21:58","movieNm":"라라랜드","playKindNm":"2D","bokdAbleAt":"Y","restSeatCnt":1,"totSeatCnt":120},
        {"brchNo":"1372","brchNm":"강남","playSchdlNo":"2611131372171","theabExpoNm":"5관","playStartTime":"20:10","playEndTime":"22:20","movieNm":"주토피아 2","playKindNm":"2D","bokdAbleAt":"N","restSeatCnt":0,"totSeatCnt":100}]}}"""
    private val lotte = """{"PlaySeqs":{"Items":[{"CinemaNameKR":"월드타워","MovieNameKR":"극장판 마법소녀 마도카 마기카 ＜발푸르기스의 회천＞","StartTime":"08:50","EndTime":"10:59","ScreenNameKR":"19관","FilmNameKR":"4D2D","ScreenDivisionNameKR":"수퍼MX4D","BookingSeatCount":203,"TotalSeatCount":220,"ScreenID":101619,"PlaySequence":1,"ViewGradeNameKR":"15","IsBookingYN":"Y"}]}}"""

    @Test fun megaboxShows() {
        val l = MovieData.megaboxShows(mega)
        assertEquals(2, l.size)   // 예매 불가 회차는 뺀다
        assertEquals("2D(자막)", l[0].format); assertEquals(41, l[0].rest); assertEquals("16:30", l[0].start); assertEquals("2611131372169", l[0].id)
    }
    @Test fun lotteShows() {
        val s = MovieData.lotteShows(lotte).single()
        assertEquals("월드타워", s.theater); assertEquals(203, s.rest); assertEquals(220, s.total); assertEquals("4D2D 수퍼MX4D", s.format)
    }
    @Test fun filterTimeMoviePeople() {
        val l = MovieData.megaboxShows(mega)
        assertEquals(listOf("19:40"), MovieData.filter(l, "라라 랜드", "19:00", "", 1).map { it.start })
        assertTrue(MovieData.filter(l, "", "19:00", "", 2).isEmpty())   // 남은 1석이라 2명은 안 됨
        assertEquals(2, MovieData.filter(l, "", "", "", 1).size)
    }
    @Test fun chainAndMatch() {
        assertEquals(MovieData.MEGABOX, MovieData.chainOf("메가박스 코엑스"))
        assertEquals(MovieData.LOTTE, MovieData.chainOf("롯데시네마 월드타워"))
        assertEquals(MovieData.CGV, MovieData.chainOf("CGV 강남"))
        assertNull(MovieData.chainOf("씨네Q 신도림"))
        val b = listOf(Branch("메가박스", "1351", "코엑스"), Branch("메가박스", "1372", "강남"), Branch("메가박스", "1359", "강남대로(씨티)"))
        assertEquals("1372", MovieData.match(b, "메가박스 강남점")!!.id)
        assertEquals("1351", MovieData.match(b, "메가박스 코엑스 (삼성동)")!!.id)
        assertNull(MovieData.match(b, "메가박스"))
    }
    @Test fun branchesFromHtml() {
        val h = """<a href="/theater?brchNo=1372" title="강남 상세보기">강남</a><a href="/theater?brchNo=0041" title="더부티크목동현대백화점 상세보기">x</a>"""
        assertEquals(listOf("강남", "더부티크목동현대백화점"), MovieData.megaboxBranches(h).map { it.name })
        val lc = """{"Cinemas":{"Items":[{"DivisionCode":1,"DetailDivisionCode":"0001","CinemaID":1016,"CinemaNameKR":"월드타워","Latitude":"37.51","Longitude":"127.10"}]}}"""
        assertEquals("1|0001|1016", MovieData.lotteCinemas(lc).single().id)
    }
    @Test fun distance() = assertEquals(1.1, MovieData.km(37.5, 127.0, 37.51, 127.0), 0.05)
}

class SeatPickTest {
    /** 5줄 × 10자리, 간격 30, 줄 간격 30 */
    private fun grid(taken: Set<Pair<Int, Int>> = emptySet()) = (0 until 5).flatMap { r -> (0 until 10).map { c -> Triple(r, c, r * 10 + c) } }
    private fun seats(taken: Set<Pair<Int, Int>>) = grid().filter { (r, c, _) -> (r to c) !in taken }.map { (r, c, i) -> SeatPick.Seat(i, 100.0 + c * 30, 200.0 + r * 30) }
    private val allX = (0 until 10).map { 100.0 + it * 30 }
    private val allY = (0 until 5).map { 200.0 + it * 30 }

    @Test fun twoTogetherCenter() {
        val p = SeatPick.pick(seats(emptySet()), 2, allX, allY)
        assertEquals(2, p.size); assertEquals(p[0].y, p[1].y, 0.0)
        assertEquals(setOf(4, 5), p.map { (it.i % 10) }.toSet())     // 가운데 두 자리
        assertEquals(3, p[0].i / 10)                                 // 앞에서 60% 줄(5줄 중 4번째)
    }
    @Test fun skipsTakenAndGaps() {
        val taken = (0 until 10).map { 3 to it }.toSet() + setOf(2 to 4, 2 to 5)
        val p = SeatPick.pick(seats(taken), 3, allX, allY)
        assertEquals(3, p.size)
        assertTrue(p.zipWithNext().all { (a, b) -> b.x - a.x <= 30.0 })   // 붙어 앉음
        assertFalse(p.any { it.i / 10 == 3 })
    }
    @Test fun notEnough() = assertTrue(SeatPick.pick(seats((0 until 5).flatMap { r -> (0 until 10).filter { it % 2 == 0 }.map { r to it } }.toSet()), 2, allX, allY).isEmpty())
    @Test fun rows() = assertEquals(5, SeatPick.rows(seats(emptySet())).size)
}

class MovieStepTest {
    @Test fun steps() {
        assertEquals("payment", MovieStep.step("예매 정보 확인\n총 결제 금액 28,000원\n결제수단 선택"))
        assertEquals("seat", MovieStep.step("인원 선택 성인 2\nSCREEN\nA1 A2"))
        assertEquals("blocked", MovieStep.step("자동입력 방지 문자를 입력해 주세요"))
        assertEquals("other", MovieStep.step("영화 선택"))
    }
    @Test fun neverClick() { assertTrue(MovieStep.NEVER.containsMatchIn("결제하기")); assertTrue(MovieStep.NEVER.containsMatchIn("약관 전체 동의")); assertFalse(MovieStep.NEVER.containsMatchIn("좌석 선택 완료")) }
}
