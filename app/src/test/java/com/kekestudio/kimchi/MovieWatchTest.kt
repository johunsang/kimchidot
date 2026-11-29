package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.movie.MovieWatch
import com.kekestudio.kimchi.tools.movie.Ott
import com.kekestudio.kimchi.tools.movie.RecoAsk
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** 김치가 먼저 챙기는 영화·OTT 소식: 무엇을 언제 알릴지 */
class MovieWatchTest {
    private fun show(id: String, title: String, genres: List<String>, rating: Int, orig: String = title) = JSONObject(
        """{"id":"$id","showType":"movie","title":"$title","originalTitle":"$orig","rating":$rating,
            "genres":[${genres.joinToString(",") { "{\"id\":\"$it\"}" }}],"imageSet":{"verticalPoster":{"w360":"https://p/$id.jpg"}}}""")

    @Test fun pickNewByTaste() {
        val l = listOf(show("1", "Funny One", listOf("comedy"), 60), show("2", "Great Drama", listOf("drama"), 82),
            show("3", "Meh Horror", listOf("horror"), 55), show("4", "Seen Comedy", listOf("comedy"), 70))
        val r = MovieWatch.pickNew(l, setOf(35), listOf("Seen Comedy"), setOf())
        assertEquals(listOf("1", "2"), r.map { it.getString("id") })      // 좋아한 장르 먼저, 평점 높은 것, 본 것·별로인 것 빼기
        assertTrue(MovieWatch.pickNew(l, setOf(35), emptyList(), setOf("new:1", "new:4")).none { it.getString("id") in setOf("1", "4") })   // 알린 것 다시 안 알림
    }

    @Test fun dueWaitsOnReleaseDay() {
        val today = LocalDate.of(2026, 11, 26)
        val w = listOf(JSONObject().put("title", "주토피아 2").put("date", "2026-11-26"), JSONObject().put("title", "아바타 3").put("date", "2026-12-17"),
            JSONObject().put("title", "하얼빈").put("date", ""), JSONObject().put("title", "옛날 영화").put("date", "2026-01-01"))
        assertEquals(listOf("주토피아 2"), MovieWatch.dueWaits(w, today, emptyList(), setOf()).map { it.getString("title") })
        assertEquals(listOf("주토피아 2", "하얼빈"), MovieWatch.dueWaits(w, today, listOf("하얼빈"), setOf()).map { it.getString("title") })   // 박스오피스에 오르면
        assertTrue(MovieWatch.dueWaits(w, today, emptyList(), setOf("wait:주토피아2")).isEmpty())
    }

    @Test fun seasonsAndWeekend() {
        val s = listOf(show("9", "Squid Game", listOf("drama"), 80, "오징어 게임").put("seasonCount", 3))
        assertEquals(1, MovieWatch.newSeasons(s, listOf("오징어 게임"), setOf()).size)
        assertTrue(MovieWatch.newSeasons(s, listOf("오징어 게임"), setOf("season:9:3")).isEmpty())
        assertEquals(listOf("오징어 게임", "더 글로리"), MovieWatch.watching(listOf("집은 강남", "🎬 보는 중: 오징어 게임", "🎬 보는 중 : 더 글로리")))
        val fri = LocalDateTime.of(2026, 11, 13, 18, 0)   // 금요일
        assertTrue(MovieWatch.weekendTime(fri, setOf()))
        assertFalse(MovieWatch.weekendTime(fri.withHour(10), setOf()))
        assertFalse(MovieWatch.weekendTime(fri.plusDays(1), setOf()))
        assertFalse(MovieWatch.weekendTime(fri, setOf("weekend:46")))   // 이번 주 이미 보냄
    }

    @Test fun myOttMemory() {
        assertEquals(listOf("티빙", "쿠팡플레이"), Ott.words("티빙이랑 쿠팡플레이만 있어").map { it.name })
        assertEquals(listOf("넷플릭스", "라프텔"), Ott.words("넷플이랑 라프텔, 네이버 시리즈온").map { it.name })   // 시리즈온은 판매 종료라 없음
        val t = RecoAsk.taste(listOf("📺 내 OTT: 넷플릭스", "🎬 좋아함: 기생충", RecoAsk.myOttMemo(listOf("티빙", "쿠팡플레이"))))
        assertEquals(listOf("티빙", "쿠팡플레이"), t.myOtt)   // 마지막 줄이 지금 것
        assertTrue(RecoAsk.taste(listOf("집은 강남")).myOtt.isEmpty())
        assertEquals("com.coupang.mobile.play", Ott.get("쿠팡플레이")!!.pkg)
        assertTrue(Ott.get("티빙")!!.search("오징어 게임").startsWith("https://www.tving.com/search?keyword=%EC%98%A4"))
        assertEquals("넷플릭스", Ott.fromProvider("Netflix basic with Ads")?.name); assertNull(Ott.fromSa("tving"))
    }
}
