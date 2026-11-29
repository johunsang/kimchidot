package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class TasteTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    @Test fun merge_sameValueAddsWeight_andConfirmsAfterThree() {
        var l = TasteCore.merge(emptyList(), "food", "일식", false, "예약", now)
        l = TasteCore.merge(l, "food", " 일 식 ", false, "길찾기", now + 1)
        assertEquals(1, l.size); assertEquals(2, l[0].n); assertFalse(l[0].sure)
        l = TasteCore.merge(l, "food", "일식", false, "예약", now + 2)
        assertTrue("3번 쌓이면 확정", l[0].sure); assertEquals(3.0, l[0].w, 0.001)
    }

    @Test fun merge_saidDirectlyIsSure_andFlipToDislikeResets() {
        var l = TasteCore.merge(emptyList(), "food", "오이", false, "대화", now)
        l = TasteCore.merge(l, "food", "오이", true, "대화", now, neg = true)
        assertEquals(1, l.size); assertTrue(l[0].neg); assertTrue(l[0].sure); assertEquals(1, l[0].n)
        assertTrue(TasteCore.merge(emptyList(), "brand", "나이키", true, "대화", now)[0].sure)
    }

    @Test fun merge_differentFieldsStaySeparate_andForgetConfirm() {
        var l = TasteCore.merge(emptyList(), "brand", "나이키", false, "", now)
        l = TasteCore.merge(l, "style", "나이키", false, "", now)
        assertEquals(2, l.size)
        l = TasteCore.confirm(l, "brand", "나이키"); assertTrue(l.first { it.field == "brand" }.sure)
        l = TasteCore.forget(l, "brand", "나이키"); assertEquals(listOf("style"), l.map { it.field })
    }

    @Test fun score_recentAndSureRankHigher() {
        val old = TItem("food", "중식", 3.0, false, at = now - 240 * day)
        val fresh = TItem("food", "일식", 1.5, true, at = now)
        assertTrue(TasteCore.score(fresh, now) > TasteCore.score(old, now))
        assertEquals(listOf("일식", "중식"), TasteCore.top(listOf(old, fresh), "food", now).map { it.value })
    }

    @Test fun promptLine_marksGuessesAndDislikes_andIsShort() {
        val l = listOf(TItem("food", "일식", 3.0, true, at = now), TItem("food", "매운맛", 1.0, false, at = now), TItem("food", "오이", 1.0, true, at = now, neg = true))
        val p = TasteCore.promptLine(l, now)
        assertTrue(p, p.contains("일식")); assertTrue(p.contains("매운맛~")); assertTrue(p.contains("✕오이"))
        val many = (1..200).map { TItem("buy", "물건$it", 1.0, at = now) } + (1..200).map { TItem("food", "음식$it", 1.0, at = now) }
        assertTrue(TasteCore.promptLine(many, now).length <= 500)
        assertEquals("", TasteCore.promptLine(emptyList(), now))
    }

    @Test fun field_wordsMapToFields() {
        assertEquals("food", TasteCore.field("식당"))
        assertEquals("movie", TasteCore.field("넷플릭스"))
        assertEquals("life", TasteCore.field("출퇴근"))
        assertEquals("team", TasteCore.field("team"))
    }

    @Test fun brandAndPriceFromProduct() {
        assertEquals("나이키", TasteCore.brandOf("나이키 에어포스 1 07 화이트"))
        assertEquals("삼다수", TasteCore.brandOf("[삼다수] 제주 생수 2L 12병"))
        assertEquals("", TasteCore.brandOf("1+1 특가 생수 2L"))
        assertEquals("", TasteCore.brandOf("남성 반팔 티셔츠"))
        assertEquals("아디다스", TasteCore.brandOf("아무거나", "아디다스"))
        assertEquals("3만원대", TasteCore.priceBand(35_000))
        assertEquals("10만원대", TasteCore.priceBand(129_000))
        assertEquals("1만원 아래", TasteCore.priceBand(8_900))
    }

    @Test fun restockDue_afterUsualGap() {
        val t = listOf(now - 60 * day, now - 30 * day)
        assertTrue(TasteCore.restockDue(t, now - 2 * day))     // 28일 지남 ≥ 30*0.9
        assertFalse(TasteCore.restockDue(t, now - 20 * day))   // 10일
        assertFalse(TasteCore.restockDue(listOf(now - 30 * day), now))
        assertFalse("너무 오래 지나면 안 삼", TasteCore.restockDue(t, now + 100 * day))
    }

    @Test fun memoField_classifiesMemories() {
        assertEquals("top", TasteCore.memoField("상의 사이즈는 L"))
        assertEquals("shoe", TasteCore.memoField("신발 사이즈 265"))
        assertEquals("food", TasteCore.memoField("땅콩 알레르기 있음"))
        assertNull(TasteCore.memoField("🎬 좋아함: 기생충"))
        assertNull(TasteCore.memoField("내 차 번호는 12가 3456"))
    }

    @Test fun memoShort_keepsOnlyTheValue() {
        assertEquals("김치찌개", TasteCore.memoShort("사용자가 좋아하는 음식은 김치찌개다."))
        assertEquals("상의 L", TasteCore.memoShort("상의 사이즈는 L"))
        assertEquals("땅콩", TasteCore.memoShort("알레르기: 땅콩"))
        assertEquals("재즈", TasteCore.memoShort("좋아하는 음악은 재즈야"))
    }

    // ---- 사이즈 ----
    @Test fun sizes_readFromWords() {
        assertEquals(listOf("shoe" to "265"), TasteCore.sizes("신발 265 신어"))
        assertEquals(listOf("shoe" to "265"), TasteCore.sizes("나 운동화 265mm 신어"))
        assertEquals(listOf("shoe" to "나이키 270"), TasteCore.sizes("나이키는 270 신어"))
        assertEquals(listOf("shoe" to "뉴발란스 260"), TasteCore.sizes("뉴발란스 260"))
        assertEquals(listOf("top" to "L"), TasteCore.sizes("상의는 L 입어"))
        assertEquals(listOf("top" to "100"), TasteCore.sizes("티셔츠 100 사이즈"))
        assertEquals(listOf("bottom" to "허리 30"), TasteCore.sizes("바지 허리 30인치"))
        assertEquals(listOf("bottom" to "M"), TasteCore.sizes("하의는 M"))
        assertTrue(TasteCore.sizes("발볼이 넓어").contains("fit" to "발볼 넓음"))
        assertTrue(TasteCore.sizes("옷은 넉넉하게 입어").contains("fit" to "넉넉하게"))
        assertEquals(listOf("fit" to "아디다스 한 치수 크게"), TasteCore.sizes("아디다스 운동화 작았어"))
        assertTrue(TasteCore.sizes("배송 출발 250원").isEmpty())
        assertTrue(TasteCore.sizes("일식 좋아해").isEmpty())
        val all = TasteCore.sizes("상의 L, 하의 허리 32, 신발 270")
        assertTrue(all.containsAll(listOf("top" to "L", "bottom" to "허리 32", "shoe" to "270")))
    }

    @Test fun sizes_onePerSlot_brandSeparate_sureNotOverwrittenByGuess() {
        var l = TasteCore.merge(emptyList(), "shoe", "265", true, "대화", now)
        l = TasteCore.merge(l, "shoe", "나이키 270", true, "대화", now)
        assertEquals(2, l.size)                                     // 브랜드별은 따로
        l = TasteCore.merge(l, "shoe", "260", false, "주문", now)     // 확정 265 를 주문 추정이 덮지 않음
        assertEquals(listOf("265", "나이키 270"), l.map { it.value })
        l = TasteCore.merge(l, "shoe", "270", true, "대화", now)      // 직접 말하면 바꿈
        assertEquals(listOf("270", "나이키 270"), l.map { it.value })
        assertEquals("270", TasteCore.sizeFor(l, "shoe", "아디다스"))
        assertEquals("270", TasteCore.sizeFor(l, "shoe", "나이키 에어포스"))
        l = TasteCore.merge(l, "shoe", "나이키 275", false, "주문", now)  // 확정 나이키 270 유지
        assertEquals("270", TasteCore.sizeFor(l, "shoe", "나이키"))
        var g = TasteCore.merge(emptyList(), "top", "M", false, "주문", now)
        g = TasteCore.merge(g, "top", "L", false, "주문", now)          // 추정끼리는 새 값으로
        assertEquals(listOf("L"), g.map { it.value }); assertFalse(g[0].sure)
        var b = TasteCore.merge(emptyList(), "bottom", "허리 30", true, "", now)
        b = TasteCore.merge(b, "bottom", "M", true, "", now)
        assertEquals(2, b.size)                                      // 허리 인치와 S/M/L 은 다른 칸
    }

    // ---- 먼저 추천 ----
    private fun c(dow: Int, h: Int, m: Int = 0, food: List<String> = listOf("일식"), buys: List<String> = emptyList(), free: Boolean? = null, trip: String? = null, month: Int = 11, dom: Int = 13) =
        NudgeCore.candidates(2026, month, dom, dow, h, m, food, emptyList(), buys, free, trip)

    @Test fun candidates_matchSituations() {
        assertEquals(listOf("lunch"), c(Calendar.FRIDAY, 11, 30).map { it.kind })
        assertTrue(c(Calendar.FRIDAY, 11, 30)[0].ask.contains("일식"))
        assertEquals(listOf("dinner"), c(Calendar.TUESDAY, 18).map { it.kind })
        assertTrue(c(Calendar.TUESDAY, 15).isEmpty())
        assertTrue(c(Calendar.TUESDAY, 15, buys = listOf("생수")).any { it.kind == "restock" })
        assertTrue(c(Calendar.SATURDAY, 10, free = true).any { it.kind == "weekend" })
        assertFalse(c(Calendar.SATURDAY, 10, free = false).any { it.kind == "weekend" })
        assertTrue(c(Calendar.MONDAY, 15, month = 12, dom = 2).any { it.kind == "season" && it.ask.contains("겨울") })
        assertTrue(c(Calendar.MONDAY, 15, trip = "제주 여행").any { it.kind == "trip" })
    }

    @Test fun pick_respectsDailyCap() {
        var st = NudgeState()
        val today = "2026-11-13"
        val lunch = c(Calendar.FRIDAY, 11, 30, buys = listOf("생수"))
        val a = NudgeCore.pick(lunch, st, today, now)!!; assertEquals("restock", a.kind)   // 점수 높은 것 먼저
        st = NudgeCore.fired(st, a, today, now)
        val b = NudgeCore.pick(lunch, st, today, now + 1)!!; assertEquals("lunch", b.kind)  // 같은 열쇠는 다시 안 함
        st = NudgeCore.fired(st, b, today, now + 1)
        assertNull("하루 2번까지", NudgeCore.pick(c(Calendar.FRIDAY, 18), st, today, now + 2))
        assertNotNull("다음 날은 다시", NudgeCore.pick(c(Calendar.SATURDAY, 18), st, "2026-11-14", now + day))
    }

    @Test fun ignoredKindsShrink_andAcceptResets() {
        var st = NudgeState(); var t = now
        fun lunchOn(i: Int) = NudgeCore.candidates(2026, 11, i, Calendar.MONDAY, 11, 30, listOf("일식"), emptyList(), emptyList(), null, null)
        for (i in 1..3) { val n = NudgeCore.pick(lunchOn(i), st, "d$i", t)!!; st = NudgeCore.fired(st, n, "d$i", t); t += day }
        assertEquals(2, st.ignores["lunch"])                    // 앞의 두 번을 열지 않음
        assertEquals(1.0 / 3, NudgeCore.weight(st, "lunch"), 0.001)
        st = NudgeCore.fired(st, NudgeCore.pick(lunchOn(4), st, "d4", t)!!, "d4", t); t += day
        assertEquals(3, st.ignores["lunch"])
        assertNull("3번 무시하면 2주 쉼", NudgeCore.pick(lunchOn(5), st, "d5", t))
        st = NudgeCore.accepted(st, "lunch")
        assertNotNull(NudgeCore.pick(lunchOn(5), st, "d5", t))
        assertEquals(1.0, NudgeCore.weight(st, "lunch"), 0.001)
    }

    @Test fun state_roundTripsJson() {
        val st = NudgeState("2026-11-13", 2, mapOf("lunch" to 1), mapOf("dinner" to 5L), mapOf("lunch:x" to 9L))
        assertEquals(st, NudgeState.of(org.json.JSONObject(st.json().toString())))
        val t = TItem("food", "일식", 2.5, true, "예약", 7L, 2, true)
        assertEquals(t, TItem.of(t.json()))
    }
}
