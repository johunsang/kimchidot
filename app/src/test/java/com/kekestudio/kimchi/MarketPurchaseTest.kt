package com.kekestudio.kimchi

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MarketPurchaseTest {
    @Test fun routesOnlyProductOrdersAndRespectsNamedStores() {
        assertEquals("제로 콜라 6캔", MarketPurchase.parse("여러 마켓에서 제로 콜라 6캔을 찾아서 사줘")?.product)
        assertEquals(MarketPurchase.markets, MarketPurchase.parse("콜라 사줘")?.stores)
        assertEquals(listOf("쿠팡", "11번가"), MarketPurchase.parse("쿠팡이랑 11번가에서 콜라 비교해서 사줘")?.stores)
        assertNull(MarketPurchase.parse("쿠팡에서 콜라 사줘"))
        assertNull(MarketPurchase.parse("콜라가 3000원 이하면 사줘"))
        assertNull(MarketPurchase.parse("지난번에 산 콜라 다시 사줘"))
    }
    @Test fun comparesOnlyPurchaseableMatchingOffersFromTheObservedStore() {
        val url = "https://m.11st.co.kr/products/m/123?a=1"
        val row = JSONObject().put("url", url).put("title", "제로 콜라 6캔").put("price", 5000)
        assertTrue(MarketPurchase.eligible("11번가", "제로 콜라", row))
        assertFalse(MarketPurchase.eligible("쿠팡", "콜라", row))
        assertFalse(MarketPurchase.eligible("11번가", "콜라 12캔", row))
        assertFalse(MarketPurchase.eligible("11번가", "콜라", row.put("ad", true)))
        assertTrue(MarketPurchase.sameProduct(url, "https://www.11st.co.kr/products/123"))
        assertFalse(MarketPurchase.sameProduct(url, "https://www.11st.co.kr/products/124"))
        assertNull(MarketPurchase.seller("https://m.11st.co.kr@example.com/products/123"))
        assertNull(MarketPurchase.seller("https://m.11st.co.kr/search"))
    }
}
