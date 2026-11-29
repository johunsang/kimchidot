package com.kekestudio.kimchi

import com.kekestudio.kimchi.cards.CardAsk
import com.kekestudio.kimchi.cards.MapLinks
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** 카드 단추가 대화로 보내는 부탁: 읽기 부탁이어야 한다(실행 부탁으로 잡히면 "실행 결과를 확인하지 못했어요"가 답 위에 붙는다) */
class CardAskTest {
    private val p = JSONObject().put("title", "보조금 동났다…4분기 전기차 구매 절벽").put("name", "프리모바치오바치 홍대본점").put("address", "서울 마포구 와우산로23길 44")
    private val url = "https://example.com/a?b=1"

    @Test fun asksAreLookupsNotActions() {
        val asks = listOf(CardAsk.read(p, url), CardAsk.more("전기차 보조금", url), CardAsk.product(p, url), CardAsk.sellers(p, url), CardAsk.delivery(p, url), CardAsk.ticket(p, url),
            MapLinks.routeAsk(p), MapLinks.mapAsk(p), MapLinks.moreAsk(p, url))
        asks.forEach { a -> assertFalse("실행 부탁으로 잡힘: $a", ExecutionRequest.matches(a.substringBefore("\n- "))); assertTrue(a, a.length < 220) }
        // 진짜 실행 부탁은 여전히 잡힌다
        assertTrue(ExecutionRequest.matches("내일 2시 미용실 예약해줘")); assertTrue(ExecutionRequest.matches("이 상품 주문해줘"))
    }

    @Test fun asksCarryNameAndLink() {
        assertTrue(CardAsk.read(p, url).startsWith("‘보조금 동났다…4분기 전기차 구매 절벽’")); assertTrue(CardAsk.read(p, url).endsWith("($url)"))
        assertTrue(CardAsk.read(JSONObject(), url).startsWith("이 페이지"))
        assertTrue(MapLinks.routeAsk(p).startsWith("‘프리모바치오바치 홍대본점’까지 가는 길 알려줘")); assertTrue(MapLinks.routeAsk(p).contains("주소 서울 마포구"))
        assertEquals("‘가게’까지 가는 길 알려줘", MapLinks.routeAsk(JSONObject().put("name", "가게")))
        assertTrue(CardAsk.isVideo("https://youtu.be/abc")); assertTrue(CardAsk.isVideo("https://www.youtube.com/watch?v=1")); assertFalse(CardAsk.isVideo("https://news.example.com"))
    }
}
