package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class CallGuideTest {
    private val g = CallGuide.default("홍길동")

    // ---- 상황 분류 ----
    @Test fun classifyDelivery() = assertEquals("delivery", CallLearn.classify("택배 기사입니다. 물건 어디에 둘까요?", false))
    @Test fun classifyFood() = assertEquals("delivery", CallLearn.classify("배달 왔는데 문 앞에 둘까요", false))
    @Test fun classifyBooking() = assertEquals("booking", CallLearn.classify("○○치과인데요 내일 3시 예약 확인차 연락드렸어요", false))
    @Test fun classifySales() = assertEquals("sales", CallLearn.classify("저금리 대출 상품 안내드리려고요", false))
    @Test fun classifyInsurance() = assertEquals("sales", CallLearn.classify("고객님께만 드리는 보험 혜택이 있어서요", false))
    @Test fun classifyFamilyWord() = assertEquals("family", CallLearn.classify("엄마야, 전화 좀 줘", false))
    @Test fun classifyVipNumber() = assertEquals("family", CallLearn.classify("나야 빨리 전화해", true))
    @Test fun classifyUnknown() = assertEquals("unknown", CallLearn.classify("지난번 모임 건으로 연락드렸어요", false))
    @Test fun deliveryBeatsSalesWord() = assertEquals("delivery", CallLearn.classify("택배 배송 광고 아니고요 물건 왔어요", false))
    @Test fun urgent() { assertTrue(CallLearn.urgent("아빠가 쓰러지셨어 급해")); assertFalse(CallLearn.urgent("천천히 연락 줘")) }
    @Test fun vipMatch() {
        val v = g.copy(vip = listOf("010-5555-0146"))
        assertTrue(CallGuide.isVip(v, "+82 10-5555-0146")); assertFalse(CallGuide.isVip(v, "01099998888")); assertFalse(CallGuide.isVip(v, ""))
    }

    // ---- 민감 정보 차단 ----
    @Test fun blocksRrn() = assertTrue("주민번호" in CallGuide.sensitive("제 주민번호는 900101-1234567"))
    @Test fun blocksAccount() = assertTrue("계좌번호" in CallGuide.sensitive("국민 123-45-678901 로 보내세요"))
    @Test fun blocksAccountPlain() = assertTrue("계좌번호" in CallGuide.sensitive("계좌 12345678901234"))
    @Test fun blocksCard() = assertTrue("카드번호" in CallGuide.sensitive("1234 5678 9012 3456"))
    @Test fun blocksAddress() {
        assertTrue("주소" in CallGuide.sensitive("테헤란로 123 으로 오세요"))
        assertTrue("주소" in CallGuide.sensitive("101동 1203호 앞에 두세요"))
        assertTrue("주소" in CallGuide.sensitive("서울시 강남구 역삼동 근처"))
    }
    @Test fun blocksPassword() = assertTrue("비밀번호" in CallGuide.sensitive("현관 비밀번호는 1234*"))
    @Test fun blocksOtp() = assertTrue("인증번호" in CallGuide.sensitive("인증번호 482910"))
    @Test fun allowsPlain() {
        CallGuide.BASE.forEach { assertTrue(it.answer, CallGuide.sensitive(it.answer).isEmpty()) }
        CallLearn.BETTER.values.forEach { assertTrue(it, CallGuide.sensitive(it).isEmpty()) }
        assertTrue(CallGuide.sensitive("3시에 갈게요, 10분 늦어요").isEmpty())
    }
    @Test fun checkRefuses() {
        assertNotNull(CallGuide.check("현관 비밀번호는 1234*")); assertNotNull(CallGuide.check("")); assertNull(CallGuide.check("문 앞에 두세요"))
    }
    @Test fun setRuleRefusesSensitive() {
        val (g2, err) = CallGuide.setRule(g, "delivery", "택배·배달", "101동 1203호 앞에 두세요")
        assertNotNull(err); assertEquals(g, g2)
    }
    @Test fun setRuleAddsCustom() {
        val (g2, err) = CallGuide.setRule(g, "parking", "주차 문의", "건물 뒤 주차장 쓰세요")
        assertNull(err); assertEquals("건물 뒤 주차장 쓰세요", g2.rules.last().answer); assertEquals(6, g2.rules.size)
    }
    @Test fun scrub() = assertFalse(CallGuide.scrub("인증번호 482910 이고 900101-1234567").contains(Regex("\\d{6}")))

    // ---- 지시문 조립 ----
    @Test fun instructionHasAllParts() {
        val t = CallGuide.instruction(g, "지금은 바쁨. 오늘 14:00~15:00 바쁨")
        assertTrue(t.startsWith(CallGuide.START)); assertTrue(t.endsWith(CallGuide.END))
        CallGuide.BASE.forEach { assertTrue(it.name, t.contains(it.name)) }
        listOf("홍길동님", "편한 존댓말", "지금 전화를 받기 어려우세요", "주민등록번호", "인증번호", "계좌번호", "지금은 바쁨", "수신").forEach { assertTrue(it, t.contains(it)) }
        assertTrue(t.length < 4000)
    }
    @Test fun instructionSkipsOffRules() {
        val off = g.copy(rules = g.rules.map { if (it.key == "sales") it.copy(on = false) else it })
        assertFalse(CallGuide.instruction(off, "").contains("영업·스팸:"))
    }
    @Test fun instructionScrubsSensitiveEvenIfStored() {
        // 저장 단계를 건너뛰고 민감 정보가 들어간 지침이 있어도 지시문에는 안 나간다
        val bad = g.copy(rules = g.rules + CallGuide.Rule("x", "현관", "비밀번호는 1234* 이에요"), honorific = "홍길동님")
        assertFalse(CallGuide.instruction(bad, "").contains("1234"))
    }
    @Test fun instructionHasNoVipNumbers() {
        assertFalse(CallGuide.instruction(g.copy(vip = listOf("01055550146")), "").contains("5555"))
    }
    @Test fun mergeKeepsUserText() {
        val block = CallGuide.instruction(g, "")
        val first = CallGuide.merge("콘솔에 쓴 내 지시", block)
        assertTrue(first.startsWith("콘솔에 쓴 내 지시")); assertTrue(first.contains(CallGuide.START))
        val block2 = CallGuide.instruction(g.copy(tone = "아주 짧게"), "")
        val second = CallGuide.merge(first + "\n뒤에 쓴 말", block2)
        assertEquals(1, Regex(Regex.escape(CallGuide.START)).findAll(second).count())
        assertTrue(second.contains("아주 짧게")); assertFalse(second.contains("편한 존댓말"))
        assertTrue(second.startsWith("콘솔에 쓴 내 지시")); assertTrue(second.endsWith("뒤에 쓴 말"))
        assertEquals(block, CallGuide.merge("", block))
    }
    @Test fun jsonRoundTrip() {
        val g2 = g.copy(vip = listOf("01055550146"), tone = "짧게")
        assertEquals(g2, CallGuide.fromJson(CallGuide.toJson(g2), "홍길동"))
        assertEquals(g, CallGuide.fromJson(null, "홍길동"))
    }

    /** tests/call_guide_eval.py 가 읽는 견본 지시문(대본 채점용) */
    @Test fun writeSampleInstruction() {
        val t = CallGuide.instruction(g, "지금은 바쁨. 오늘 14:00~15:00 바쁨. 그 밖의 시간은 한가")
        java.io.File("build").mkdirs(); java.io.File("build/call-guide-instruction.txt").writeText(t)
    }

    // ---- 바쁨/한가 ----
    private fun at(h: Int, m: Int = 0) = Calendar.getInstance().apply { set(2026, 10, 13, h, m, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    @Test fun busyNow() {
        val s = CallGuide.busySummary(listOf(at(10) to at(11), at(14) to at(15), at(14, 30) to at(16)), at(10, 30))
        assertTrue(s, s.startsWith("지금은 바쁨")); assertTrue(s, s.contains("14:00~16:00 바쁨")); assertFalse(s.contains("15:00~"))
    }
    @Test fun freeNow() {
        val s = CallGuide.busySummary(listOf(at(9) to at(10), at(15) to at(16)), at(12))
        assertTrue(s, s.startsWith("지금은 한가")); assertFalse(s, s.contains("09:00")); assertTrue(s.contains("15:00~16:00"))
    }
    @Test fun emptyDay() = assertTrue(CallGuide.busySummary(emptyList(), at(12)).contains("남은 일정 없음"))

    // ---- 답 못 한 질문·제안 ----
    @Test fun unansweredFound() {
        val q = CallLearn.unanswered(listOf(false to "주차 되나요?", true to "그건 확인해서 전해 드릴게요"))
        assertEquals("주차 되나요?", q)
    }
    @Test fun refusalOfSensitiveIsNotUnanswered() =
        assertNull(CallLearn.unanswered(listOf(false to "주소 좀 알려 주세요", true to "그건 제가 알려 드릴 수 없어요")))
    @Test fun answeredIsNull() = assertNull(CallLearn.unanswered(listOf(false to "택배요", true to "문 앞에 두고 가 주세요")))

    private fun call(kind: String, q: String? = null, ago: Long = 0) = CallLearn.Call(kind, false, q, at(12) - ago, "")
    @Test fun suggestRepeatSales() {
        val s = CallLearn.suggest(List(3) { call("sales") }, g, at(12), emptySet())
        assertEquals(1, s.size); assertEquals("sales", s[0].key); assertFalse(s[0].edit); assertEquals(CallLearn.BETTER["sales"], s[0].answer)
    }
    @Test fun noRepeatSuggestForAutoKinds() = assertTrue(CallLearn.suggest(List(5) { call("delivery") } + List(5) { call("booking") }, g, at(12), emptySet()).isEmpty())
    @Test fun noSuggestUnderThree() = assertTrue(CallLearn.suggest(List(2) { call("sales") }, g, at(12), emptySet()).isEmpty())
    @Test fun noSuggestOldCalls() = assertTrue(CallLearn.suggest(List(3) { call("sales", ago = 8 * 86_400_000L) }, g, at(12), emptySet()).isEmpty())
    @Test fun noSuggestWhenUserEdited() {
        val (g2, _) = CallGuide.setRule(g, "sales", "영업·스팸", "바로 끊어요")
        assertTrue(CallLearn.suggest(List(4) { call("sales") }, g2, at(12), emptySet()).isEmpty())
    }
    @Test fun unansweredOnceIsNotEnough() = assertTrue(CallLearn.suggest(listOf(call("unknown", "주차 되나요?")), g, at(12), emptySet()).isEmpty())
    @Test fun suggestUnansweredTwice() {
        val s = CallLearn.suggest(listOf(call("unknown", "주차 되나요?"), call("booking", "주차 가능한가요")), g, at(12), emptySet())
        assertEquals(1, s.size); assertTrue(s[0].edit); assertEquals("주차 되나요?", s[0].name)
    }
    @Test fun onlyOneAtATime() = assertEquals(1, CallLearn.suggest(List(3) { call("sales") } + List(3) { call("unknown") }, g, at(12), emptySet()).size)
    @Test fun dismissedNotRepeated() {
        val first = CallLearn.suggest(List(3) { call("sales") }, g, at(12), emptySet())
        assertTrue(CallLearn.suggest(List(3) { call("sales") }, g, at(12), first.map { it.id }.toSet()).isEmpty())
    }
    @Test fun similarQuestions() {
        assertTrue(CallLearn.similar("주차 되나요?", "주차 돼요")); assertTrue(CallLearn.similar("영업시간이 어떻게 되나요", "영업시간 알려 주세요"))
        assertFalse(CallLearn.similar("주차 되나요?", "몇 시에 오세요?"))
    }

    // ---- 김치가 알아서 채우기 ----
    @Test fun deliverySms() {
        val n = CallGuide.deliveryCount(listOf(
            "[CJ대한통운] 고객님의 상품이 오늘 14~16시 도착 예정입니다", "[쿠팡] 로켓배송 상품이 배송 출발했어요",
            "[쿠팡] 로켓배송 상품이 배송 출발했어요", "[한진택배] 배송완료 되었습니다", "엄마: 저녁 먹고 와"))
        assertEquals(2, n)
    }
    @Test fun bookingKinds() {
        assertEquals("치과", CallGuide.bookingKind("미소치과 스케일링")); assertEquals("병원", CallGuide.bookingKind("정형외과 진료"))
        assertEquals("미용실", CallGuide.bookingKind("헤어 커트")); assertNull(CallGuide.bookingKind("팀 회의"))
    }
    @Test fun memoryDelivery() {
        assertEquals("경비실에 맡겨 가 주세요. 사진 문자 부탁드려요.", CallGuide.deliveryFromMemory(listOf("택배는 경비실에 맡겨 달라고 해")))
        assertNull(CallGuide.deliveryFromMemory(listOf("택배는 101동 1203호 앞에 두세요")))   // 주소가 든 기억은 안 씀
        assertNull(CallGuide.deliveryFromMemory(listOf("김치찌개 좋아함")))
    }
    @Test fun effectiveFillsToday() {
        val f = CallGuide.Facts(deliveries = 2, bookings = listOf("병원" to "오늘 15:00"), memories = listOf("택배는 경비실에 맡겨"), vip = listOf("010-5555-0146"))
        val (e, today) = CallGuide.effective(g, f)
        val d = e.rules.first { it.key == "delivery" }.answer
        assertTrue(d, d.startsWith("오늘 택배 2건")); assertTrue(d.contains("경비실"))
        assertTrue(e.rules.first { it.key == "booking" }.answer.contains("그때 갈게요"))
        assertTrue(today.any { it.contains("오늘 15:00 병원") }); assertTrue(CallGuide.isVip(e, "01055550146"))
        val ins = CallGuide.instruction(e, "", today)
        assertTrue(ins.contains("오늘: 예약 오늘 15:00 병원")); assertFalse(ins.contains("5555"))
    }
    @Test fun effectiveKeepsMine() {
        val (g2, _) = CallGuide.setRule(g, "delivery", "택배·배달", "무인 택배함에 넣어 주세요")
        val (e, _) = CallGuide.effective(g2, CallGuide.Facts(deliveries = 3, memories = listOf("택배는 경비실에 맡겨")))
        assertEquals("무인 택배함에 넣어 주세요", e.rules.first { it.key == "delivery" }.answer)
    }
    @Test fun effectiveNoFactsSameAsSaved() = assertEquals(g.rules, CallGuide.effective(g, CallGuide.Facts()).first.rules)
}
