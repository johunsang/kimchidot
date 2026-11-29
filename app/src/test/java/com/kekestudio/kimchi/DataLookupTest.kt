package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.data.DataFormat
import com.kekestudio.kimchi.tools.data.KimchiData
import com.kekestudio.kimchi.tools.data.DataWatch
import com.kekestudio.kimchi.tools.data.Planes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** data_lookup: 서명·주소·카드 모양 (서버 kimchi/data 와 같은 규칙) */
class DataLookupTest {
    @Test fun signMatchesServer() {
        // 서버(Web Crypto HMAC-SHA256)와 같은 값: node -e "require('crypto').createHmac('sha256','k').update('1\n/q/fx').digest('hex')"
        assertEquals("ca6741fcbd2e335fb2131598e4e612a26458daac8192a0b66f94fb9851bb4335", KimchiData.sign("k", "1", "ab", "dev1", "/q/fx"))   // 서버(Web Crypto)와 같은 값
        assertNotEquals(KimchiData.sign("k", "1", "ab", "dev1", "/q/fx"), KimchiData.sign("k", "1", "ac", "dev1", "/q/fx"))
        val h = KimchiData.authHeaders("/q/fx", "k")
        assertEquals(setOf("X-Kimchi-Ts", "X-Kimchi-Nonce", "X-Kimchi-Dev", "X-Kimchi-Sig", "X-Kimchi-Ver"), h.keys)
        assertTrue(Regex("^[0-9a-f]{32}$").matches(h["X-Kimchi-Nonce"]!!)); assertNotEquals(h["X-Kimchi-Nonce"], KimchiData.authHeaders("/q/fx", "k")["X-Kimchi-Nonce"])
    }

    @Test fun pathEncodesKoreanAndDropsBlank() {
        assertEquals("/q/quotes?query=%EC%82%BC%EC%84%B1%20%EC%A0%84%EC%9E%90", KimchiData.path("quotes", mapOf("query" to "삼성 전자", "city" to "")))
        assertEquals("/q/fx", KimchiData.path("fx", mapOf("cur" to "")))
    }

    @Test fun fxCard() {
        val d = JSONObject("""{"rows":[{"cur":"JPY","name":"일본 엔","unit":100,"krw_unit":834.93,"chg7d_pct":-1.2,"src":"rapidapi:exchangerate-api","at":1000}]}""")
        val c = DataFormat.card("fx", d, now = 1600)!!
        assertEquals("info", c.getString("type"))
        val v = c.getJSONArray("rows").getJSONObject(0)
        assertEquals("일본 엔 100JPY", v.getString("label")); assertTrue(v.getString("value").startsWith("834.93원")); assertTrue(v.getString("value").contains("▼1.20%"))
        assertTrue(c.getString("subtitle").startsWith("10분 전"))
    }

    @Test fun newsCardIsLinks() {
        val d = JSONObject("""{"rows":[{"title":"제목","press":"연합뉴스","url":"https://x","pub":100,"src":"yonhap-rss","at":100}]}""")
        val c = DataFormat.card("news", d, now = 100 + 7200)!!
        assertEquals("links", c.getString("type")); assertEquals("2시간 전", c.getJSONArray("items").getJSONObject(0).getString("time"))
    }

    @Test fun emptyTellsAgentToFallBack() {
        val d = JSONObject("""{"rows":[],"known":["삼성전자","비트코인"]}""")
        assertNull(DataFormat.card("quotes", d))
        val s = DataFormat.summary("quotes", d, null)
        assertTrue(s.contains("삼성전자")); assertTrue(s.contains("다른 도구"))
    }

    @Test fun sportsCards() {
        val g = JSONObject("""{"want":"games","rows":[{"league":"NBA","start":1794445200,"home":"Bucks","away":"Lakers","hs":112,"as":123,"state":"post","src":"espn","at":100}]}""")
        val c = DataFormat.card("sports", g, now = 160)!!
        assertEquals("Bucks vs Lakers", c.getJSONArray("rows").getJSONObject(0).getString("label"))
        assertTrue(c.getJSONArray("rows").getJSONObject(0).getString("value").startsWith("112 : 123 · 종료"))
        val t = JSONObject("""{"want":"table","rows":[{"league":"K리그1","rank":1,"team":"FC Seoul","pts":67,"w":20,"d":7,"l":6,"src":"thesportsdb","at":100}]}""")
        assertEquals("1위 FC Seoul", DataFormat.card("sports", t, now = 160)!!.getJSONArray("rows").getJSONObject(0).getString("label"))
    }

    @Test fun planeCallsign() {
        assertEquals("KAL123", Planes.callsign("ke 123")); assertEquals("JJA1301", Planes.callsign("7C1301"))
        assertEquals("KAL93", Planes.callsign("KAL93")); assertNull(Planes.callsign("서울"))
    }

    @Test fun watchDecide() {
        val st = JSONArray().put(JSONObject("""{"symbol":"005930.KS","name":"삼성전자","price":212500,"pct":-3.4}"""))
        val a = DataWatch.decide("stock", "삼성전자", st, 0, "2026-11-13", emptySet())
        assertEquals(1, a.size); assertTrue(a[0].second.contains("▼3.40%"))
        assertTrue(DataWatch.decide("stock", "삼성전자", st, 0, "2026-11-13", setOf(a[0].first)).isEmpty())   // 하루 한 번
        val now = 1_000_000L
        val games = JSONArray().put(JSONObject().put("home", "LG").put("away", "두산").put("start", now + 1800).put("state", "pre"))
            .put(JSONObject().put("home", "LG").put("away", "KT").put("start", now - 7200).put("state", "post").put("hs", 5).put("as", 3))
        val b = DataWatch.decide("team", "LG", games, now, "", emptySet()).map { it.second }
        assertTrue(b[0].startsWith("⚽ 곧 시작: LG vs 두산")); assertEquals("🏁 LG vs KT 5 : 3 종료", b[1])
    }

    @Test fun planeEnrich() {
        val p = JSONObject().put("flight", "KE35").put("lat", 37.4).put("lon", 126.5).put("alt_m", 600.0).put("speed_kmh", 600).put("on_ground", false)
        val dep = JSONObject().put("code", "ICN").put("name", "Incheon").put("lat", 37.46).put("lon", 126.44)
        val arr = JSONObject().put("code", "NRT").put("name", "Tokyo").put("lat", 35.77).put("lon", 140.39)
        Planes.enrich(p, dep, arr, JSONArray().put(JSONArray().put(37.42).put(126.5)))
        assertTrue(p.getInt("left_km") in 1200..1300); assertTrue(p.getInt("eta_min") in 120..130)
        assertTrue(DataFormat.planeLine(p).contains("ICN→NRT"))
        // 노선이 지나온 경로와 안 맞으면(높이 나는데 출발 공항이 멀다) 버린다
        val q = JSONObject().put("lat", 40.0).put("lon", 150.0).put("alt_m", 11000.0).put("speed_kmh", 900)
        Planes.enrich(q, arr, dep, JSONArray().put(JSONArray().put(37.42).put(126.5)))
        assertFalse(q.has("dep")); assertFalse(q.has("left_km"))
    }

    @Test fun flightWatch() {
        assertEquals(java.time.OffsetDateTime.parse("2026-11-13T11:05+09:00").toEpochSecond(), DataWatch.depAt("2026-11-13 11:05+09:00"))
        val f = JSONObject().put("q", "OZ1135").put("date", "2026-11-13")
        val row = JSONObject().put("status", "Expected").put("dep", JSONObject().put("sched", "2026-11-13 11:05+09:00").put("revised", "2026-11-13 11:40+09:00").put("delay_min", 35).put("gate", "14"))
        val a = DataWatch.flightAlert(f, row, emptySet())!!
        assertTrue(a.second.contains("35분 지연")); assertNull(DataWatch.flightAlert(f, row, setOf(a.first)))
        f.put("last_gate", "12")
        val g = JSONObject().put("status", "Boarding").put("dep", JSONObject().put("sched", "2026-11-13 11:05+09:00").put("delay_min", 0).put("gate", "14"))
        assertTrue(DataWatch.flightAlert(f, g, emptySet())!!.second.contains("게이트 변경 12 → 14"))
        assertTrue(DataFormat.sideText(g.getJSONObject("dep")).contains("게이트 14"))
    }

    @Test fun kmaGrid() {
        assertEquals(60 to 127, com.kekestudio.kimchi.tools.data.PublicKr.grid(37.5665, 126.9780))   // 서울시청
        assertEquals(98 to 76, com.kekestudio.kimchi.tools.data.PublicKr.grid(35.1796, 129.0756))    // 부산시청
    }

    @Test fun proactiveTrips() {
        val t = com.kekestudio.kimchi.tools.data.Proactive.trips("2026-12-20 종일 다낭 가족 여행 @인천공항\n12/21 10:00~11:00 팀 회의\n2026-12-24 종일 제주 휴가\n12/22 19:00~21:00 부산 맛집 모임")
        assertEquals(listOf("다낭" to "베트남", "제주" to null), t.map { it.place to it.country })   // '여행·휴가' 같은 말이 없는 부산 모임은 아님
    }

    @Test fun realtimeAgo() {
        assertEquals("방금 조회", DataFormat.ago(100, 105)); assertEquals("40초 전", DataFormat.ago(100, 140)); assertEquals("3분 전", DataFormat.ago(100, 280))
        val bus = JSONObject("""{"rows":[{"name":"시청","arrivals":[{"route":"472","min":0}],"src":"서울특별시 버스정보"}],"at":1000}""")
        assertTrue(DataFormat.card("bus", bus, now = 1003)!!.getString("subtitle").startsWith("방금 조회"))   // 줄에 at 이 없으면 응답의 at
    }
}
