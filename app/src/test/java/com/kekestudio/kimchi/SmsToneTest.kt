package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test

class SmsToneTest {
    @Test fun samples() {
        val s = SmsTone.pickSamples(listOf("ㅇㅇ", "오늘 좀 늦어요~ 먼저 드세요 ㅎㅎ", "[Web발신] 인증번호 123456", "https://a.b/c 여기 봐", "오늘 좀 늦어요~ 먼저 드세요 ㅎㅎ", "넵 알겠습니다!"))
        assertEquals(listOf("오늘 좀 늦어요~ 먼저 드세요 ㅎㅎ", "넵 알겠습니다!"), s)
    }
    @Test fun key() { assertEquals("12345678", SmsTone.key("+82 10-1234-5678")); assertEquals(SmsTone.key("01012345678"), SmsTone.key("010-1234-5678")) }
    @Test fun seen() { assertFalse(SmsTone.fresh("01099990000")); SmsTone.markSeen("010-9999-0000"); assertTrue(SmsTone.fresh("+821099990000")) }
    @Test fun basis() {
        val mine = "사용자가 평소 보낸 문자: · 넵!"
        assertTrue(SmsTone.basisOf("11-14 보냄→ 010: 야 ㅋㅋ\n11-14 받음← 010: ㅇㅇ\n", mine).contains("내가 보낸 문자(보냄→)의 말투"))
        val recvOnly = SmsTone.basisOf("11-14 받음← 010: 안녕하세요 302호입니다\n", mine)
        assertTrue(recvOnly.contains("상대 말투를 흉내 내지 말고")); assertTrue(recvOnly.contains("넵!"))
        assertTrue(SmsTone.basisOf("", mine).contains("처음 연락"))
        assertEquals("", SmsTone.basisOf("", ""))
    }
    @Test fun pricePlausible() {
        assertFalse(PriceWatch.plausible(3000, 220000, 0)); assertTrue(PriceWatch.plausible(199000, 220000, 0))
        assertFalse(PriceWatch.plausible(3000, 180000, 3000))   // 지난번에도 3,000원으로 잘못 읽었던 경우
        assertFalse(PriceWatch.plausible(3000, 0, 250000)); assertTrue(PriceWatch.plausible(9000, 0, 10000)); assertTrue(PriceWatch.plausible(5000, 0, 0))
    }
    @Test fun listUrl() {
        assertTrue(PriceWatch.isListUrl("https://msearch.shopping.naver.com/search/all?query=%EC%97%90&sort=price_asc"))
        assertTrue(PriceWatch.isListUrl("https://search.danawa.com/mobile/dsearch.php?keyword=a"))
        assertTrue(PriceWatch.isListUrl("https://www.coupang.com/np/search?q=a"))
        assertFalse(PriceWatch.isListUrl("https://www.coupang.com/vp/products/9749250492?itemId=1&vendorItemId=2"))
        assertFalse(PriceWatch.isListUrl("https://m.danawa.com/product/product.html?code=28208783"))
        assertFalse(PriceWatch.isListUrl("https://m.smartstore.naver.com/ysh8250/products/13823091190"))
        assertFalse(PriceWatch.isListUrl("https://www.kurly.com/goods/1001072872"))
        assertFalse(PriceWatch.isListUrl("https://kr.trip.com/flights/airport-gmp-pus/"))
    }
    @Test fun pickPrice() {
        assertEquals(289000, PriceWatch.pickPrice(listOf(2500, 289000, 310000), 199900))
        assertEquals(26600, PriceWatch.pickPrice(listOf(38000, 26600), 26600)); assertEquals(24000, PriceWatch.pickPrice(listOf(38000, 24000), 26600))   // 정가와 할인가가 같이 있을 때   // 쿠폰 2,500원을 값으로 읽지 않는다
        assertEquals(2500, PriceWatch.pickPrice(listOf(2500, 3000), 199900))               // 맞는 값이 없으면 첫 값 → decide 가 걸러 낸다
        assertEquals(6480, PriceWatch.pickPrice(listOf(6480, 9900), 0)); assertEquals(0, PriceWatch.pickPrice(emptyList(), 5000))
    }
    @Test fun targetOnce() {
        fun w(told: Int) = org.json.JSONObject().put("title", "시험").put("kind", "price").put("price", 10000).put("target", 9500).put("seen", true).apply { if (told > 0) put("told", told) }
        val seen = PriceWatch.Seen(9400, false, false, false)
        assertNotNull(PriceWatch.decide(w(0), seen)); assertNull(PriceWatch.decide(w(9400), seen))
        assertNotNull("더 내려가면 다시", PriceWatch.decide(w(9400), PriceWatch.Seen(9000, false, false, false)))
    }
}
