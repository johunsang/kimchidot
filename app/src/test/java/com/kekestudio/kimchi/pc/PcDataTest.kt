package com.kekestudio.kimchi.pc

import com.kekestudio.kimchi.DoListData
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PC 화면에 넘기는 자료(대화 기록·해줘·예약 작업·장부) 모양 */
class PcDataTest {
    @Test fun doListUsesKoreanOrTranslatedColumn() {
        val secs = listOf(DoListData.Section("쇼핑", "Shopping", listOf(DoListData.Item("🛒", "최저가", "가격 비교", "최저가 찾아줘", "Lowest price", "Compare", "Find the lowest price"), DoListData.Item("📦", "주문 조회", "배송", "주문 조회해줘", "", "", ""))))
        val ko = PcData.sections(secs, true).getJSONObject(0)
        assertEquals("쇼핑", ko.getString("title")); assertEquals("최저가 찾아줘", ko.getJSONArray("items").getJSONObject(0).getString("a"))
        val en = PcData.sections(secs, false).getJSONObject(0)
        assertEquals("Shopping", en.getString("title")); assertEquals("Find the lowest price", en.getJSONArray("items").getJSONObject(0).getString("a"))
        // 번역이 빈 항목은 한국어로
        assertEquals("주문 조회해줘", en.getJSONArray("items").getJSONObject(1).getString("a"))
    }

    @Test fun ledgerPutsComingFirstThenRecentPast() {
        val a = JSONArray()
        fun b(id: String, d: String, t: String) = a.put(JSONObject().put("id", id).put("date", d).put("time", t).put("name", "손님").put("people", 2).put("status", "confirmed"))
        b("old", "2026-11-01", "10:00"); b("later", "2026-12-05", "13:00"); b("soon", "2026-11-28", "09:00"); b("yest", "2026-11-26", "18:00")
        val out = PcData.ledger(a, "2026-11-27")
        assertEquals(listOf("soon", "later", "yest", "old"), (0 until out.length()).map { out.getJSONObject(it).getString("id") })
        assertTrue(out.getJSONObject(2).getBoolean("past")); assertTrue(!out.getJSONObject(0).getBoolean("past"))
    }

    @Test fun schedulesSortedByNextRun() {
        val out = PcData.schedules(listOf(JSONObject().put("id", "b").put("prompt", "뉴스").put("repeat", "daily").put("next", 200L), JSONObject().put("id", "a").put("prompt", "날씨").put("repeat", "none").put("next", 100L)))
        assertEquals("a", out.getJSONObject(0).getString("id")); assertEquals("daily", out.getJSONObject(1).getString("repeat"))
    }

    @Test fun historyDropsOldCardsThenOldRowsWhenTooBig() {
        val big = "x".repeat(200_000)
        val rows = (0 until 4).map { JSONObject().put("role", "bot").put("text", "t$it").put("cards", JSONArray().put(JSONObject().put("type", "report").put("text", big))) }
        val out = PcData.fit(rows)
        assertTrue(out.toString().length <= 520_000)
        // 가장 최근 것의 카드는 남는다
        assertEquals(1, out.getJSONObject(out.length() - 1).getJSONArray("cards").length())
        assertEquals(0, out.getJSONObject(0).getJSONArray("cards").length())
    }

    @Test fun fileNamesAndTypes() {
        assertEquals("jpg", PcData.ext("image/jpeg")); assertEquals("pdf", PcData.ext("application/pdf")); assertEquals("txt", PcData.ext("text/plain"))
        assertEquals("a_b_c.txt", PcData.safeName("a/b\\c.txt")); assertEquals(80, PcData.safeName("가".repeat(200)).length)
    }
}
