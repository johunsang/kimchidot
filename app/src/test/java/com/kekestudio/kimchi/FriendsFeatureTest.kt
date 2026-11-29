package com.kekestudio.kimchi

import com.kekestudio.kimchi.friends.Family
import com.kekestudio.kimchi.friends.FriendHub
import com.kekestudio.kimchi.friends.Meet
import com.kekestudio.kimchi.friends.Meet.Slot
import com.kekestudio.kimchi.friends.Perm
import com.kekestudio.kimchi.friends.Skills
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

/** 약속 확정까지: 빈 시간 고르기 */
class MeetTest {
    private val tz = TimeZone.getTimeZone("Asia/Seoul")
    private fun t(s: String) = Meet.parseTime(s, tz)!!
    private val H = 3_600_000L

    @Test fun parse() { assertEquals(t("2026-11-15 00:00"), t("2026-11-15")); assertNull(Meet.parseTime("내일", tz)); assertNull(Meet.parseTime("2026-13-40", tz)) }

    @Test fun avoidsBothBusy() {
        val from = t("2026-11-15 10:00"); val to = t("2026-11-15 21:00")
        val busy = listOf(Slot(t("2026-11-15 10:00"), t("2026-11-15 12:00")), Slot(t("2026-11-15 12:30"), t("2026-11-15 18:00")))
        val r = Meet.freeSlots(busy, from, to, 60, 10, 21, 3, tz)
        assertTrue(r.isNotEmpty())
        r.forEach { s -> assertTrue(busy.none { it.start < s.end && s.start < it.end }); assertEquals(H, s.end - s.start) }
        assertEquals(t("2026-11-15 18:00"), r.first().start)   // 12:00~12:30 은 60분이 안 됨
    }

    @Test fun staysInDayWindow() {
        val r = Meet.freeSlots(emptyList(), t("2026-11-15 00:00"), t("2026-11-18 00:00"), 90, 18, 22, 3, tz)
        assertEquals(3, r.size)
        val c = java.util.Calendar.getInstance(tz)
        r.forEach { c.timeInMillis = it.start; assertTrue(c.get(java.util.Calendar.HOUR_OF_DAY) >= 18); c.timeInMillis = it.end; assertTrue(c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE) <= 22 * 60) }
        // 서로 다른 날로 퍼뜨림
        assertEquals(3, r.map { c.timeInMillis = it.start; c.get(java.util.Calendar.DAY_OF_YEAR) }.toSet().size)
    }

    @Test fun noneWhenFull() = assertTrue(Meet.freeSlots(listOf(Slot(t("2026-11-15 00:00"), t("2026-11-16 00:00"))), t("2026-11-15 09:00"), t("2026-11-15 23:00"), 60, 10, 21, 3, tz).isEmpty())

    @Test fun oneDayGivesSpreadSlots() {
        val r = Meet.freeSlots(emptyList(), t("2026-11-15 10:00"), t("2026-11-15 21:00"), 60, 10, 21, 3, tz)
        assertEquals(3, r.size)
        for (i in 1 until r.size) assertTrue(r[i].start - r[i - 1].start >= H)
    }

    @Test fun roundsStartUp() = assertEquals(t("2026-11-15 11:00"), Meet.freeSlots(emptyList(), t("2026-11-15 10:41"), t("2026-11-15 21:00"), 60, 11, 21, 1, tz).first().start)

    @Test fun slotsJsonRoundTrip() {
        val l = listOf(Slot(1000, 2000), Slot(3000, 4000))
        assertEquals(l, Meet.slotsOf(Meet.slotsJson(l)))
        assertTrue(Meet.slotsOf(JSONArray().put(JSONObject().put("s", 5).put("e", 1))).isEmpty())   // 거꾸로 된 건 버림
    }

    @Test fun labelKorean() = assertEquals("11/15(일) 18:00~19:00", Meet.label(Slot(t("2026-11-15 18:00"), t("2026-11-15 19:00")), tz))
}

/** 친구별 공개 범위 */
class PermTest {
    @Test fun defaults() {
        assertEquals("detail", Perm.defaults("daily", true).cal); assertTrue(Perm.defaults("daily", true).mem)
        assertEquals("busy", Perm.defaults("time", true).cal); assertFalse(Perm.defaults("time", true).mem)
        assertEquals("none", Perm.defaults("hello", true).cal); assertEquals("none", Perm.defaults("daily", false).cal)
    }
    @Test fun parseOverrides() {
        val d = Perm.defaults("daily", true)
        val p = Perm.parse(JSONObject().put("cal", "busy").put("mem", false), d)
        assertEquals("busy", p.cal); assertFalse(p.mem); assertTrue(p.fam)
        assertEquals("detail", Perm.parse(JSONObject().put("cal", "everything"), d).cal)   // 모르는 값은 무시
    }
    @Test fun busyOnlyHidesTitleAndPlace() {
        val r = Perm.busyOnly("2026-11-14 10:00~11:00 치과 @강남역\n2026-11-15 종일 엄마 생신\n(일정 없음)")
        assertEquals("2026-11-14 10:00~11:00 바쁨\n2026-11-15 종일 바쁨", r)
        assertFalse(r.contains("치과")); assertFalse(r.contains("강남"))
    }
    @Test fun factsRespectPerm() {
        val ev = "2026-11-14 10:00~11:00 치과 @강남역"; val mem = listOf("고양이를 키움", "이직 준비 중"); val fam = listOf("🏠 우리집\n🛒 장보기: 계란")
        val none = FriendHub.factsFor(Perm.P("none", false, false), ev, mem, emptyList(), fam)
        assertFalse(none.contains("치과")); assertFalse(none.contains("10:00")); assertFalse(none.contains("고양이")); assertFalse(none.contains("계란"))
        val busy = FriendHub.factsFor(Perm.P("busy", false, true), ev, mem, emptyList(), fam)
        assertTrue(busy.contains("10:00~11:00 바쁨")); assertFalse(busy.contains("치과")); assertFalse(busy.contains("고양이")); assertTrue(busy.contains("계란"))
        val all = FriendHub.factsFor(Perm.P("detail", true, true), ev, mem, listOf("이직"), fam)
        assertTrue(all.contains("치과")); assertTrue(all.contains("고양이")); assertFalse("비밀은 늘 뺀다", all.contains("이직"))
    }
}

/** 가족 김치방 목록 */
class FamilyTest {
    private fun room() = Family.newRoom("r1", "우리집", "A", listOf("A" to "엄마", "B" to "나", "A" to "중복"))
    @Test fun newRoomDedupMembers() { val r = room(); assertEquals(2, r.getJSONArray("members").length()); assertTrue(Family.isMember(r, "B")); assertFalse(Family.isMember(r, "C")) }
    @Test fun addDoneDelClear() {
        var s = room()
        s = Family.apply(s, JSONObject().put("op", "add").put("iid", "i1").put("list", "shop").put("text", "계란").put("by", "엄마"))
        s = Family.apply(s, JSONObject().put("op", "add").put("iid", "i1").put("list", "shop").put("text", "계란"))   // 같은 iid 는 한 번만
        s = Family.apply(s, JSONObject().put("op", "add").put("iid", "i2").put("list", "todo").put("text", "분리수거"))
        s = Family.apply(s, JSONObject().put("op", "add").put("iid", "i3").put("list", "event").put("text", "할머니 생신").put("when", "11/20"))
        assertEquals(3, s.getJSONArray("items").length())
        s = Family.apply(s, JSONObject().put("op", "done").put("iid", "i1").put("done", true))
        assertTrue(Family.findItem(s, "계란")!!.optBoolean("done"))
        val t = Family.text(s); assertTrue(t.contains("✔계란")); assertTrue(t.contains("할머니 생신(11/20)")); assertTrue(t.contains("분리수거"))
        s = Family.apply(s, JSONObject().put("op", "clear"))
        assertNull(Family.findItem(s, "계란")); assertEquals(2, s.getJSONArray("items").length())
        s = Family.apply(s, JSONObject().put("op", "del").put("iid", "i2"))
        assertEquals(1, s.getJSONArray("items").length())
    }
    @Test fun versionGrowsAndOriginalUntouched() {
        val s0 = room(); val s1 = Family.apply(s0, JSONObject().put("op", "add").put("text", "우유"))
        assertEquals(0, s0.getJSONArray("items").length()); assertEquals(1, s1.optInt("ver"))
        assertEquals("shop", s1.getJSONArray("items").getJSONObject(0).optString("list"))   // 목록 안 정하면 장보기
    }
    @Test fun ignoresEmptyAndUnknown() {
        val s = room()
        assertEquals(0, Family.apply(s, JSONObject().put("op", "add").put("text", "  ")).getJSONArray("items").length())
        assertEquals(0, Family.apply(s, JSONObject().put("op", "hack")).optInt("ver"))
    }
    @Test fun findPrefersOpen() {
        var s = room()
        s = Family.apply(s, JSONObject().put("op", "add").put("iid", "a").put("text", "우유"))
        s = Family.apply(s, JSONObject().put("op", "done").put("iid", "a"))
        s = Family.apply(s, JSONObject().put("op", "add").put("iid", "b").put("text", "우유"))
        assertEquals("b", Family.findItem(s, "우유")!!.optString("iid"))
    }
}

/** 스킬 나눠 쓰기 */
class SkillShareTest {
    private fun sk(n: String, g: Int, b: Int, u: Int = 0) = JSONObject().put("name", n).put("good", g).put("bad", b).put("uses", u)
    @Test fun rankByScoreThenUses() {
        val a = JSONArray().put(sk("낮음", 0, 3)).put(sk("높음", 5, 0)).put(sk("새것", 0, 0, 1)).put(sk("새것2", 0, 0, 9))
        assertEquals(listOf("높음", "새것2", "새것", "낮음"), Skills.rank(a).map { it.optString("name") })
    }
    @Test fun scoreSmoothing() { assertEquals(50, Skills.score(sk("x", 0, 0))); assertEquals(86, Skills.score(sk("x", 5, 0))); assertEquals(20, Skills.score(sk("x", 0, 3))) }
    @Test fun privacyBlocks() {
        assertEquals("전화번호", Skills.privacyIssue("010-1234-5678 로 연락"))
        assertEquals("이메일", Skills.privacyIssue("me@example.com 로 보내기"))
        assertEquals("비밀번호", Skills.privacyIssue("비밀번호: hunter22"))
        assertEquals("비밀번호", Skills.privacyIssue("비번은 abcd1234"))
        assertEquals("카드번호", Skills.privacyIssue("1234-5678-9012-3456"))
        assertNull(Skills.privacyIssue("1) 쿠팡 검색 2) 로켓배송만 3) 가격순 정렬. 비밀번호는 사용자가 직접 넣는다"))
    }
}

/** 대신 기다리기 */
class WaitForMeTest {
    private fun w(kind: String, vararg kv: Pair<String, Any>) = JSONObject().put("title", "시험").put("kind", kind).apply { kv.forEach { put(it.first, it.second) } }
    private fun seen(price: Int = 0, sold: Boolean = false, kw: Boolean = false, gone: Boolean = false) = PriceWatch.Seen(price, sold, kw, gone)

    @Test fun priceDrop() {
        val o = w("price", "price" to 10000, "seen" to true)
        assertTrue(PriceWatch.decide(o, seen(9000))!!.contains("가격 하락"))
        assertNull(PriceWatch.decide(o, seen(10000))); assertNull(PriceWatch.decide(o, seen(12000)))
    }
    @Test fun target() = assertTrue(PriceWatch.decide(w("price", "price" to 10000, "target" to 9500), seen(9400))!!.contains("목표가"))
    @Test fun restock() {
        assertTrue(PriceWatch.decide(w("restock", "soldout" to true), seen(5000, false))!!.contains("재입고"))
        assertNull(PriceWatch.decide(w("restock", "soldout" to false, "price" to 6000), seen(5000, false)))   // 재입고만 지켜볼 땐 가격 하락은 안 알림
    }
    @Test fun slotKeywordAppears() {
        val o = w("slot", "keyword" to "예약가능", "gone" to PriceWatch.defaultGone("slot"))
        assertTrue(PriceWatch.decide(o, seen(kw = true))!!.contains("빈자리"))
        o.put("had_kw", true); assertNull("같은 상태면 다시 안 알림", PriceWatch.decide(o, seen(kw = true)))
    }
    @Test fun slotGoneDisappears() {
        val o = w("slot", "gone" to "예약 마감")
        assertNull("처음 확인은 기준만 잡음", PriceWatch.decide(o, seen(gone = false)))
        PriceWatch.remember(o, seen(gone = true))
        assertNull(PriceWatch.decide(o, seen(gone = true)))
        assertTrue(PriceWatch.decide(o, seen(gone = false))!!.contains("빈자리"))
    }
    @Test fun ticketOpens() {
        val o = w("ticket", "gone" to PriceWatch.defaultGone("ticket"))
        PriceWatch.remember(o, seen(gone = true))
        assertTrue(PriceWatch.decide(o, seen(gone = false))!!.contains("티켓"))
    }
    @Test fun containsAny() {
        assertTrue(PriceWatch.containsAny("지금 예약 마감 되었습니다", PriceWatch.defaultGone("slot")))
        assertTrue(PriceWatch.containsAny("COMING SOON", PriceWatch.defaultGone("ticket")))
        assertFalse(PriceWatch.containsAny("예매하기", "")); assertFalse(PriceWatch.containsAny("abc", "|  |"))
    }
}
