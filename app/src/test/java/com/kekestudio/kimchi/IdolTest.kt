package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.idol.IdolAlert
import com.kekestudio.kimchi.tools.idol.IdolApi
import com.kekestudio.kimchi.tools.idol.IdolEvent
import com.kekestudio.kimchi.tools.idol.IdolNames
import com.kekestudio.kimchi.tools.idol.IdolSchedule
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class IdolTest {
    private val today = LocalDate.of(2026, 11, 13)   // 금요일

    // ---- 이름 매칭 ----
    @Test fun groupKoreanEnglishAlias() {
        assertEquals("에스파", IdolNames.find("에스파")!!.label)
        assertEquals("에스파", IdolNames.find("aespa")!!.label)
        assertEquals("에스파", IdolNames.find("AESPA")!!.label)
        assertEquals("방탄소년단", IdolNames.find("BTS")!!.label)
        assertEquals("방탄소년단", IdolNames.find("방탄")!!.label)
        assertEquals("스트레이 키즈", IdolNames.find("스트레이키즈")!!.label)
        assertEquals("스트레이 키즈", IdolNames.find("스키즈")!!.label)
        assertEquals("아이들", IdolNames.find("(여자)아이들")!!.label)
        assertEquals("르세라핌", IdolNames.find("LE SSERAFIM")!!.label)
    }

    @Test fun memberNames() {
        val k = IdolNames.find("카리나")!!
        assertEquals("에스파", k.idol!!.ko); assertEquals("카리나(에스파)", k.label); assertEquals("에스파 카리나", k.newsQuery)
        assertEquals("정국(방탄소년단)", IdolNames.find("BTS 정국")!!.label)
        assertEquals("정국(방탄소년단)", IdolNames.find("jungkook")!!.label)
        assertEquals("윈터(에스파)", IdolNames.find("aespa winter")!!.label)
        assertEquals("장원영(아이브)", IdolNames.find("장원영")!!.label)
        // 두 팀에 같은 이름(재현: NCT 127·보이넥스트도어)은 팀 없이 못 정한다
        assertNull(IdolNames.find("재현"))
        assertEquals("재현(엔시티 127)", IdolNames.find("엔시티127 재현")!!.label)
    }

    @Test fun soloAndUnknown() {
        val iu = IdolNames.find("아이유")!!
        assertEquals("아이유", iu.label); assertEquals("IU", iu.musicQuery)
        assertNull(IdolNames.find("없는가수이름"))
        assertEquals("새로운밴드", IdolNames.findOrRaw("새로운밴드").label)
    }

    @Test fun favoriteFromSpeech() {
        assertEquals("에스파", IdolNames.favoriteFrom("좋아하는 아이돌은 에스파야")!!.label)
        assertEquals("뉴진스", IdolNames.favoriteFrom("나 요즘 뉴진스 팬이야")!!.label)
        assertEquals("카리나(에스파)", IdolNames.favoriteFrom("최애는 카리나")!!.label)
        assertEquals("방탄소년단", IdolNames.favoriteFrom("BTS 좋아해")!!.label)
        assertNull(IdolNames.favoriteFrom("에스파 별로 안 좋아해"))
        assertNull(IdolNames.favoriteFrom("내일 날씨 어때"))
    }

    @Test fun commonWordsNotIdols() {
        // '아이들'(어린이)·'있지'(있다)는 글에서 뽑지 않는다
        assertTrue(IdolNames.mentioned("아이들과 함께 있지 않았다").isEmpty())
        assertEquals(listOf("에스파", "아이브"), IdolNames.mentioned("이번 주 뮤직뱅크 라인업: 에스파, IVE 출연").map { it.ko })
        assertTrue(IdolNames.about("ITZY 컴백 무대", IdolNames.find("있지")!!))
        assertFalse(IdolNames.about("할 말이 있지", IdolNames.find("있지")!!))
    }

    // ---- 날짜·종류 ----
    @Test fun parseDatesAndTimes() {
        val d = IdolSchedule.dates("12월 5일 오후 6시 발매", today)
        assertEquals(LocalDate.of(2026, 12, 5), d[0].first); assertEquals(LocalTime.of(18, 0), d[0].second)
        assertEquals(LocalDate.of(2027, 1, 10), IdolSchedule.dates("1월 10일 공연", today)[0].first)
        assertEquals(LocalTime.of(20, 0), IdolSchedule.dates("11월 20일 오후 8시 티켓 오픈", today)[0].second)
        assertEquals(LocalTime.of(14, 30), IdolSchedule.dates("2026.11.20 14:30", today)[0].second)
        assertEquals(LocalTime.of(18, 0), IdolSchedule.timeIn("6시 공개"))
        assertEquals(LocalDate.of(2026, 11, 20), IdolSchedule.dates("11월 20일(금) 오후 8시", today)[0].first)
        assertEquals(LocalTime.of(20, 0), IdolSchedule.dates("11월 20일(금) 오후 8시", today)[0].second)
    }

    @Test fun kindsFromNews() {
        val c = IdolSchedule.fromNews("에스파, 12월 5일 오후 6시 컴백 확정", "정규 2집", "https://n/1", today, "에스파")
        assertEquals("comeback", c.kind); assertEquals(LocalDate.of(2026, 12, 5), c.date); assertEquals(LocalTime.of(18, 0), c.time)
        val t = IdolSchedule.fromNews("에스파 단독 콘서트 1월 10일 KSPO DOME", "티켓 오픈은 11월 20일 오후 8시 멜론티켓", "https://n/2", today, "에스파")
        assertEquals("ticket", t.kind); assertEquals(LocalDate.of(2026, 11, 20), t.date); assertEquals(LocalTime.of(20, 0), t.time)
        val con = IdolSchedule.fromNews("에스파 월드 투어 서울 1월 10일 개최", "KSPO DOME", "https://n/3", today, "에스파")
        assertEquals("concert", con.kind); assertEquals("KSPO DOME", con.place)
        val s = IdolSchedule.fromNews("이번 주 인기가요 라인업 에스파 출연", "", "https://n/4", today, "에스파")
        assertEquals("show", s.kind); assertEquals(LocalDate.of(2026, 11, 15), s.date)   // 다음 일요일
        assertEquals("news", IdolSchedule.fromNews("에스파 카리나 화보 공개", "", "", today, "에스파").kind)
        // '투어스'는 투어(공연)가 아니다
        assertEquals("release", IdolSchedule.kindOf("투어스 미니 3집 컴백"))
    }

    // ---- 일정 정리 ----
    @Test fun tidyDedupeAndSort() {
        val a = IdolEvent("show", "에스파", "인기가요(SBS)", LocalDate.of(2026, 11, 15))
        val b = IdolEvent("show", "에스파", "인기가요(SBS)", LocalDate.of(2026, 11, 15), image = "x")
        val c = IdolEvent("ticket", "에스파", "콘서트 티켓", LocalDate.of(2026, 11, 14), LocalTime.of(20, 0))
        val old = IdolEvent("release", "에스파", "옛 앨범", LocalDate.of(2026, 10, 1))
        val n = IdolEvent("news", "에스파", "소식", LocalDate.of(2026, 11, 12))
        val out = IdolSchedule.tidy(listOf(a, b, c, old, n), today)
        assertEquals(listOf("ticket", "show", "news"), out.map { it.kind })
        assertEquals("x", out[1].image)
    }

    @Test fun weekAndAnniversaries() {
        val ev = listOf(IdolEvent("show", "a", "x", LocalDate.of(2026, 11, 15)), IdolEvent("show", "a", "y", LocalDate.of(2026, 11, 22)))
        assertEquals(1, IdolSchedule.thisWeek(ev, today).size)
        val bts = IdolNames.find("BTS")!!.idol!!
        val an = IdolSchedule.anniversaries(bts, LocalDate.of(2026, 6, 10), 7)
        assertTrue(an.any { it.kind == "anniversary" && it.title.contains("13주년") })
        assertTrue(IdolSchedule.anniversaries(bts, LocalDate.of(2026, 8, 30), 7).any { it.title == "정국 생일" && it.date == LocalDate.of(2026, 9, 1) })
        // 해를 넘김: 12/30 뷔, 1/3 지수
        assertTrue(IdolSchedule.anniversaries(IdolNames.find("블랙핑크")!!.idol!!, LocalDate.of(2026, 12, 30), 7).any { it.date == LocalDate.of(2027, 1, 3) })
    }

    @Test fun ticketTimes() {
        val e = IdolEvent("ticket", "에스파", "티켓", LocalDate.of(2026, 11, 20), LocalTime.of(20, 0))
        val t = IdolSchedule.ticketTimes(e)
        assertEquals(LocalDate.of(2026, 11, 19).atTime(20, 0), t[0].first)
        assertEquals(LocalDate.of(2026, 11, 20).atTime(19, 50), t[1].first)
        assertEquals(1, IdolSchedule.ticketTimes(e.copy(time = null)).size)
    }

    // ---- 알림 ----
    @Test fun alertsOnlyNewOrToday() {
        val ev = listOf(
            IdolEvent("release", "에스파", "새 앨범", today),
            IdolEvent("concert", "에스파", "콘서트", today.plusDays(50)),
            IdolEvent("comeback", "에스파", "컴백", today.plusDays(20)),
            IdolEvent("show", "에스파", "뮤직뱅크(KBS2)", today),
        )
        val known = setOf(ev[2].key)
        val al = IdolSchedule.alerts(ev, today, emptySet(), known)
        assertEquals(3, al.size)                  // 이미 아는 컴백은 다시 안 알림
        assertTrue(IdolSchedule.alerts(ev, today, al.map { it.key }.toSet(), known).isEmpty())   // 보낸 건 다시 안 함
    }

    @Test fun dailyCap() {
        val cands = (1..6).map { IdolAlert("k$it", "t", "x", rank = it) }
        assertEquals(IdolSchedule.CAP - 1, IdolSchedule.pick(cands, 0).size)      // 보통 알림은 한 자리 남긴다
        assertEquals(listOf("k1", "k2"), IdolSchedule.pick(cands, 1).map { it.key })
        assertTrue(IdolSchedule.pick(cands, IdolSchedule.CAP - 1).isEmpty())
        // 급한 것(티켓 10분 전)은 마지막 자리까지
        assertTrue(IdolSchedule.allow(IdolSchedule.CAP - 1, urgent = true))
        assertFalse(IdolSchedule.allow(IdolSchedule.CAP, urgent = true))
        val mix = cands + IdolAlert("u", "t", "x", urgent = true, rank = 9)
        assertEquals("u", IdolSchedule.pick(mix, 0).first().key)
    }

    @Test fun briefLineToday() {
        val ev = listOf(IdolEvent("show", "에스파", "인기가요(SBS)", today), IdolEvent("birthday", "에스파", "윈터 생일", today), IdolEvent("news", "에스파", "소식", today))
        assertEquals("에스파: 📺 인기가요(SBS) 출연, 🎂 윈터 생일", IdolSchedule.briefLine(ev, today))
        assertEquals("", IdolSchedule.briefLine(emptyList(), today))
    }

    // ---- 출처 파싱 ----
    @Test fun albumsFromItunesOnlyThatArtist() {
        val raw = JSONObject().put("results", JSONArray()
            .put(JSONObject().put("artistName", "aespa").put("collectionName", "LEMONADE - The 2nd Album").put("releaseDate", "2026-10-20T07:00:00Z").put("artworkUrl100", "https://a/100x100bb.jpg").put("collectionViewUrl", "https://music.apple.com/x?uo=4"))
            .put(JSONObject().put("artistName", "aespa").put("collectionName", "LEMONADE - The 2nd Album (Remixes)").put("releaseDate", "2026-10-25T07:00:00Z").put("artworkUrl100", ""))
            .put(JSONObject().put("artistName", "Someone").put("collectionName", "Other").put("releaseDate", "2026-11-01T07:00:00Z")))
        val al = IdolApi.parseAlbums(IdolApi.onlyArtist(raw, "aespa", "에스파"))
        assertEquals(1, al.size)
        assertEquals("https://a/600x600bb.jpg", al[0].image); assertEquals("https://music.apple.com/x", al[0].link); assertEquals("iTunes", al[0].src)
    }

    @Test fun newsFilteredToArtist() {
        val o = JSONObject().put("rows", JSONArray()
            .put(JSONObject().put("title", "<b>에스파</b>, 12월 5일 컴백 확정").put("desc", "").put("link", "https://n/1").put("date", "2026-11-13"))
            .put(JSONObject().put("title", "다른 가수 컴백").put("desc", "").put("link", "https://n/2").put("date", "2026-11-13")))
        val ev = IdolApi.parseNews(o, IdolNames.find("에스파")!!)
        assertEquals(1, ev.size); assertEquals("comeback", ev[0].kind); assertEquals("에스파, 12월 5일 컴백 확정", ev[0].title)
    }

    @Test fun lineupFromArticles() {
        val rows = IdolApi.lineupFrom(listOf("인기가요 라인업 에스파·IVE·르세라핌 출연", "뮤직뱅크 출연진 공개 BTS 컴백 무대", "날씨 뉴스"), today)
        assertEquals("뮤직뱅크", rows[0].first.name)   // 금요일이 먼저
        assertEquals(listOf("에스파", "아이브", "르세라핌"), rows.first { it.first.name == "인기가요" }.second)
    }
}
