package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.Words
import org.junit.Assert.assertEquals
import org.junit.Test

class WordsTest {
    @Test fun openStatusAndCategory() {
        assertEquals("Closed for today", Words.t("금일영업마감", "en"))
        assertEquals("营业中 · 09:00 ~ 21:00", Words.t("영업 중 · 09:00 ~ 21:00", "zh-CN"))
        assertEquals("薬局", Words.t("약국", "ja"))
        assertEquals("藥局", Words.t("약국", "zh-TW"))
    }
    @Test fun namesStayKorean() {
        assertEquals("아름드리약국", Words.t("아름드리약국", "en"))
        assertEquals("한식당 서울", Words.t("한식당 서울", "en"))
        assertEquals("약국", Words.t("약국", "ko"))
    }
    @Test fun movieLine() {
        assertEquals("2019 · Drama·Thriller · 2h 11m", Words.t("2019 · 드라마·스릴러 · 2시간 11분", "en"))
        assertEquals("Director Bong Joon Ho · Cast Song Kang-ho", Words.t("감독 Bong Joon Ho · 출연 Song Kang-ho", "en"))
        assertEquals("Netflix", Words.t("넷플릭스", "ja"))
        assertEquals("租赁", Words.t("대여", "zh-CN"))
    }
    @Test fun route() {
        assertEquals("₩1,200", Words.t("1,200원", "en"))
        assertEquals("arrives in 6 min (4 stops away)", Words.t("6분 뒤 도착 (4정류장 전)", "en"))
        assertEquals("Line 4 → Line 3", Words.t("4호선 → 3호선", "en"))
        assertEquals("Fastest · Least walking", Words.t("최소시간 · 최소도보", "en"))
        assertEquals("toward 회현역", Words.t("회현역 방면", "en"))
        assertEquals("快速换乘 5-1", Words.t("빠른환승 5-1", "zh-CN"))
    }
    @Test fun holidays() {
        assertEquals("Christmas", Words.t("기독탄신일", "en"))
        assertEquals("補假(農曆新年)", Words.t("대체공휴일(설날)", "zh-TW"))
        assertEquals("元日", Words.t("1월1일", "ja"))
    }
    @Test fun properNounsStay() {
        assertEquals("한국천문연구원", Words.t("한국천문연구원", "en"))
        assertEquals("서울역 → 경복궁", Words.t("서울역 → 경복궁", "ja"))
    }
    @Test fun detect() {
        assertEquals("zh-TW", Lang.detect("明天首爾天氣怎麼樣？"))
        assertEquals("zh-CN", Lang.detect("首尔明天天气怎么样？"))
        assertEquals("ja", Lang.detect("明日のソウルの天気は？"))
        assertEquals("en", Lang.detect("What's the weather?"))
        assertEquals("ko", Lang.detect("오늘 날씨 어때"))
    }
}
