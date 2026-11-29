package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test

class OrderCancelTest {
    @Test fun recentOrderDefaultsToCoupang() = assertEquals(OrderCancel.Ask("쿠팡", ""), OrderCancel.parse("방금 주문 취소해줘"))
    @Test fun namedMarketAndProduct() = assertEquals(OrderCancel.Ask("11번가", "콜라"), OrderCancel.parse("11번가에서 주문한 콜라 취소해줘"))
    @Test fun productOnly() = assertEquals(OrderCancel.Ask("쿠팡", "제로 콜라"), OrderCancel.parse("아까 산 거 제로 콜라 주문 취소해 주세요"))
    @Test fun naverAlias() = assertEquals("네이버쇼핑", OrderCancel.parse("네이버페이 결제 취소해줘")?.market)
    @Test fun otherCancellationsAreLeftToTheAssistant() {
        for (text in listOf("미용실 예약 취소해줘", "내일 일정 취소해줘", "알람 취소해줘", "취소해줘", "주문 취소 방법 알려줘", "주문 취소하지 마"))
            assertNull(text, OrderCancel.parse(text))
    }

    @org.junit.Test fun orderHistoryAsk() {
        org.junit.Assert.assertEquals("쿠팡", OrderHistory.parse("쿠팡 주문목록 가져와"))
        org.junit.Assert.assertEquals("쿠팡", OrderHistory.parse("주문 내역 보여줘"))
        org.junit.Assert.assertEquals("11번가", OrderHistory.parse("11번가 주문내역 알려줘"))
        org.junit.Assert.assertNull(OrderHistory.parse("쿠팡 주문 취소해줘"))
        org.junit.Assert.assertNull(OrderHistory.parse("쿠팡에서 콜라 주문해줘"))
        org.junit.Assert.assertNull(OrderHistory.parse("주문목록에서 콜라 다시 주문해줘"))
    }

    @org.junit.Test fun returnAsk() {
        val a = OrderCancel.parse("쿠팡 콜라 주문 반품 신청해줘")!!
        org.junit.Assert.assertTrue(a.returning); org.junit.Assert.assertEquals("쿠팡", a.market); org.junit.Assert.assertEquals("콜라", a.product)
        org.junit.Assert.assertTrue(OrderCancel.parse("모기채 반품해줘")!!.returning)
        org.junit.Assert.assertFalse(OrderCancel.parse("쿠팡 콜라 주문 취소해줘")!!.returning)
        org.junit.Assert.assertNull(OrderCancel.parse("반품 방법 알려줘"))
    }

    @org.junit.Test fun wifiAsk() {
        org.junit.Assert.assertTrue(WifiDesk.parse("와이파이 목록 보여줘") is WifiDesk.Ask.Nearby)
        org.junit.Assert.assertEquals(WifiDesk.Ask.Switch(false), WifiDesk.parse("와이파이 꺼줘"))
        org.junit.Assert.assertEquals(WifiDesk.Ask.Switch(true), WifiDesk.parse("와이파이 켜줘"))
        org.junit.Assert.assertEquals(WifiDesk.Ask.Join("KT_GiGA_1234", ""), WifiDesk.parse("‘KT_GiGA_1234’ 와이파이에 연결해줘"))
        org.junit.Assert.assertEquals(WifiDesk.Ask.Join("우리집", "abcd1234"), WifiDesk.parse("우리집 와이파이 비번 abcd1234로 연결해줘"))
        org.junit.Assert.assertNull(WifiDesk.parse("와이파이가 왜 느려"))
        org.junit.Assert.assertNull(WifiDesk.parse("오늘 날씨 알려줘"))
    }

    @org.junit.Test fun aiCallAsk() {
        org.junit.Assert.assertEquals(AiCallDesk.Ask.Recent, AiCallDesk.parse("AI 전화 기록 보여줘"))
        org.junit.Assert.assertEquals(AiCallDesk.Ask.Recent, AiCallDesk.parse("비서가 대신 받은 전화 누가 왔었어?"))
        org.junit.Assert.assertEquals(AiCallDesk.Ask.Detail(1), AiCallDesk.parse("AI가 전화 받아서 뭐라고 했어?"))
        org.junit.Assert.assertEquals(AiCallDesk.Ask.Detail(2), AiCallDesk.parse("AI 전화 2번 통화 내용 보여줘"))
        org.junit.Assert.assertNull(AiCallDesk.parse("미용실에 AI 전화 걸어줘"))
        org.junit.Assert.assertNull(AiCallDesk.parse("엄마한테 전화해줘"))
        org.junit.Assert.assertNull(AiCallDesk.parse("AI 전화 응답 모드 켜줘"))
    }

    @org.junit.Test fun doFormsAreChoices() {
        val trip = DoForms.slots("기차표 찾아 줘")
        org.junit.Assert.assertTrue(DoForms.suggest("기차표 찾아 줘", trip.first { it.key == "출발" }).contains("서울"))
        org.junit.Assert.assertTrue(DoForms.suggest("항공권 최저가 찾아 줘", DoForms.slots("항공권 최저가 찾아 줘").first { it.key == "도착" }).contains("도쿄"))
        // 날짜·인원·고르기는 미리 골라 두고, 사람·물건은 지어내지 않는다
        val eat = DoForms.slots("식당 예약해 줘")
        org.junit.Assert.assertEquals(listOf("", "내일", "19:00", "2명"), eat.map { DoForms.preset("식당 예약해 줘", it) })
        org.junit.Assert.assertNull(DoForms.preset("쿠팡에서 물건 찾아서 담아 줘", DoForms.slots("쿠팡에서 물건 찾아서 담아 줘")[0]))
        val gov = DoForms.slots("내가 받을 수 있는 정부 혜택 찾아 줘")
        org.junit.Assert.assertEquals("지금 있는 곳", DoForms.preset("x", gov.first { it.key == "사는 곳" }))
        org.junit.Assert.assertEquals("마포구", DoForms.preset("x", gov.first { it.key == "사는 곳" }, "마포구"))
    }

    @org.junit.Test fun bookingMode() {
        org.junit.Assert.assertEquals(BookingModeDesk.Ask.ON, BookingModeDesk.parse("예약 모드 켜줘", false))
        org.junit.Assert.assertEquals(BookingModeDesk.Ask.OFF, BookingModeDesk.parse("예약모드 꺼줘", true))
        org.junit.Assert.assertEquals(BookingModeDesk.Ask.BOARD, BookingModeDesk.parse("오늘 예약 현황 보여줘", true))
        org.junit.Assert.assertNull(BookingModeDesk.parse("오늘 예약 현황 보여줘", false))
        org.junit.Assert.assertNull(BookingModeDesk.parse("미용실 예약해줘", true))
        // 전화 받는 AI 에게 주는 지시문: 가게 이름·찬 시간은 들어가고 손님 번호·이름은 안 들어간다
        val p = org.json.JSONObject().put("name", "봄미용실").put("kind", "미용실").put("open", "10:00").put("close", "12:00").put("slot", 60).put("cap", 1)
        val taken = org.json.JSONObject().put("id", "b1").put("number", "01012345678").put("name", "김손님").put("date", "2026-11-21").put("time", "11:00").put("menu", "").put("status", "ok")
        val text = Shop.callInstruction(p, listOf(taken), "2026-11-20", 9 * 60)
        org.junit.Assert.assertTrue(text.contains("봄미용실")); org.junit.Assert.assertTrue(text.contains("11월 21일(토): 11:00"))
        org.junit.Assert.assertFalse(text.contains("01012345678")); org.junit.Assert.assertFalse(text.contains("김손님"))
    }
}
