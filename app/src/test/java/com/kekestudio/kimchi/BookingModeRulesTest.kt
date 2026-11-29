package com.kekestudio.kimchi

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** 예약 모드 세부 규칙: 세부 업종 표, 인원 묻기, 주소·오는 방법이 붙는 자리 */
class BookingModeRulesTest {
    private val p = JSONObject().put("name", "봄미용실").put("kind", "미용실").put("open", "10:00").put("close", "20:00").put("slot", 30).put("cap", 1)
        .put("menu", "커트 30분 20000원\n펌 120분 80000원").put("addr", "서울 마포구 양화로 100, 2층").put("way", "홍대입구역 9번 출구 3분")
    private fun ask(intent: String, date: String, time: String, menu: String = "커트", reply: String = "확정 문구") = Shop.Ask(intent, date, time, 1, menu, "", "", reply)
    private fun b(date: String, time: String, number: String, id: String) = JSONObject().put("id", id).put("date", date).put("time", time).put("menu", "커트").put("people", 1).put("number", number).put("status", "ok")

    @Test fun presetsAreComplete() {
        assertTrue(Shop.PRESETS.size >= 40)
        assertEquals("업종 이름이 겹침", Shop.PRESETS.size, Shop.PRESETS.map { it.kind }.toSet().size)
        assertEquals(listOf("미용·뷰티", "음식점", "병원·건강", "운동·레슨", "숙박·공간", "생활 서비스", "그 밖"), Shop.GROUPS)
        Shop.PRESETS.forEach { ps ->
            assertTrue(ps.kind, ps.slot in 10..1440 && ps.cap in 1..99 && ps.ask.isNotBlank())
            ps.menu.lines().filter { it.isNotBlank() }.forEach { l -> assertEquals("메뉴 줄을 못 읽음: ${ps.kind} / $l", 1, Shop.menu(l).size) }
            assertEquals(ps.group, Shop.groupOf(ps.kind))
        }
        assertNull(Shop.groupOf("없는 업종"))
    }

    @Test fun asksPeopleOnlyWhereNeeded() {
        fun kind(k: String) = JSONObject().put("kind", k)
        listOf("식당", "일식·오마카세", "펜션·민박", "파티룸·공간 대여", "필라테스·요가", "마사지·스파").forEach { assertTrue(it, Shop.needsPeople(kind(it))) }
        listOf("미용실", "네일", "치과", "카센터·정비", "꽃집", "그 밖").forEach { assertFalse(it, Shop.needsPeople(kind(it))) }
        // 예전 이름으로 저장된 가게도 그대로 동작한다
        assertTrue(Shop.needsPeople(kind("식당·카페"))); assertTrue(Shop.needsPeople(kind("공방·클래스"))); assertFalse(Shop.needsPeople(kind("네일·속눈썹")))
    }

    @Test fun addressGoesOnlyOnNewBooking() {
        assertEquals("주소: 서울 마포구 양화로 100, 2층\n오시는 길: 홍대입구역 9번 출구 3분", Shop.place(p))
        assertEquals("", Shop.place(JSONObject()))
        assertEquals("주소: 강남", Shop.place(JSONObject().put("addr", " 강남 ").put("way", " ")))
        val book = Shop.decide(p, emptyList(), "01011112222", ask("book", "2026-11-16", "16:00"), "2026-11-14", 600)
        assertEquals("book", book.act); assertTrue(book.reply, book.reply.startsWith("확정 문구\n주소: 서울 마포구")); assertTrue(book.reply.endsWith("오시는 길: 홍대입구역 9번 출구 3분"))
        // AI 가 이미 주소를 썼으면 또 붙이지 않는다
        val twice = Shop.decide(p, emptyList(), "01011112222", ask("book", "2026-11-16", "16:00", reply = "예약되었습니다. 서울 마포구 양화로 100, 2층 입니다."), "2026-11-14", 600)
        assertEquals(1, Regex("양화로 100").findAll(twice.reply).count())
        // 찬 시간·변경·취소·문의 답에는 붙지 않는다
        val has = listOf(b("2026-11-16", "16:00", "01099998888", "b1"))
        assertFalse(Shop.decide(p, has, "01011112222", ask("book", "2026-11-16", "16:00"), "2026-11-14", 600).reply.contains("주소:"))
        val mine = listOf(b("2026-11-17", "11:00", "01011112222", "b9"))
        val change = Shop.decide(p, mine, "01011112222", ask("change", "2026-11-17", "15:00"), "2026-11-14", 600)
        assertEquals("change", change.act); assertFalse(change.reply.contains("주소:"))
        assertFalse(Shop.decide(p, mine, "01011112222", ask("cancel", "", ""), "2026-11-14", 600).reply.contains("주소:"))
        assertFalse(Shop.decide(p, mine, "01011112222", ask("ask", "", "", reply = "주차 가능합니다."), "2026-11-14", 600).reply.contains("주소:"))
        // 주소가 없는 가게는 그대로
        val bare = JSONObject(p.toString()).also { it.remove("addr"); it.remove("way") }
        assertEquals("확정 문구", Shop.decide(bare, emptyList(), "01011112222", ask("book", "2026-11-16", "16:00"), "2026-11-14", 600).reply)
    }

    @Test fun callInstructionCarriesAddress() {
        val t = Shop.callInstruction(p, emptyList(), "2026-11-14", 600)
        assertTrue(t.contains("주소: 서울 마포구 양화로 100, 2층")); assertTrue(t.contains("오는 방법: 홍대입구역 9번 출구 3분"))
        // 가게 주소는 가려지면 안 되고(2026-11-20: 주소 가림 규칙에 걸려 [가림]으로 나가던 것), 계좌번호는 여전히 가린다
        assertFalse(t.contains("[가림]"))
        assertTrue(Shop.callInstruction(JSONObject(p.toString()).put("way", "입금 계좌 110-123-456789"), emptyList(), "2026-11-14", 600).contains("[가림]"))
        assertTrue(Shop.callInstruction(JSONObject(p.toString()).also { it.remove("addr") }, emptyList(), "2026-11-14", 600).contains("주소: (없음)"))
    }

    /** AI 없이 읽기(2026-11-25 원스토어 반려: AI 연결 없는 폰에서 답장·장부가 안 됨) */
    @Test fun guessReadsBookingWithoutAi() {
        val today = "2026-11-25"   // 수요일
        var a = Shop.guess(p, listOf("내일 오후 2시 커트 예약 되나요?"), today, false)
        assertEquals("book", a.intent); assertEquals("2026-11-26", a.date); assertEquals("14:00", a.time); assertEquals("커트", a.menu); assertEquals("", a.missing)
        val d = Shop.decide(p, emptyList(), "01012345678", a, today, 600)
        assertEquals("book", d.act); assertTrue(d.reply, d.reply.contains("11월 26일") && d.reply.contains("오후 2시") && d.reply.contains("예약되었습니다"))
        a = Shop.guess(p, listOf("금요일 3시 반 펌 가능할까요"), today, false)
        assertEquals("2026-11-27", a.date); assertEquals("15:30", a.time); assertEquals("펌", a.menu)
        a = Shop.guess(p, listOf("12월 3일 11시 예약할게요 김민수입니다"), today, false)
        assertEquals("2026-12-03", a.date); assertEquals("11:00", a.time); assertEquals("김민수", a.name)
        a = Shop.guess(p, listOf("예약하고 싶어요"), today, false)
        assertEquals("book", a.intent); assertEquals("날짜와 시간", a.missing)
        assertEquals("none", Shop.decide(p, emptyList(), "01012345678", a, today, 600).act)
        assertTrue(Shop.decide(p, emptyList(), "01012345678", a, today, 600).reply.contains("날짜와 시간"))
        // 앞 문자에서 날짜, 방금 문자에서 시각
        a = Shop.guess(p, listOf("내일 예약 되나요", "4시요"), today, false)
        assertEquals("2026-11-26", a.date); assertEquals("16:00", a.time); assertEquals("", a.missing)
        // 취소
        a = Shop.guess(p, listOf("예약 취소할게요"), today, true); assertEquals("cancel", a.intent)
        val mine = b("2026-11-26", "14:00", "01012345678", "b1").put("status", "ok")
        assertEquals("cancel", Shop.decide(p, listOf(mine), "01012345678", a, today, 600).act)
        // 식당은 인원을 묻는다
        val food = JSONObject(p.toString()).put("kind", "식당")
        assertEquals("인원", Shop.guess(food, listOf("내일 저녁 7시 예약"), today, false).missing)
        assertEquals(4, Shop.guess(food, listOf("내일 저녁 7시 4명 예약"), today, false).people)
        // 찬 시간이면 대안
        val full = Shop.decide(p, listOf(mine), "01099998888", Shop.guess(p, listOf("내일 2시 커트 예약"), today, false), today, 600)
        assertEquals("none", full.act); assertTrue(full.reply, full.reply.contains("예약이 찼습니다"))
    }
}
