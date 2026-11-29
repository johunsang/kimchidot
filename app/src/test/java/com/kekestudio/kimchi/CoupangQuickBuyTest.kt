package com.kekestudio.kimchi

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CoupangQuickBuyTest {
    @Test fun shortOrdersKeepTheirProductOptionsAndOtherRequestsKeepTheirUsualFlow() {
        assertEquals("콜라", CoupangQuickBuy.query("쿠팡 콜라사줘"))
        assertEquals("제로 콜라 6캔", CoupangQuickBuy.query("쿠팡에서 제로 콜라 6캔을 사 주세요."))
        assertNull(CoupangQuickBuy.query("쿠팡에서 콜라 말고 물 사줘"))
        assertNull(CoupangQuickBuy.query("쿠팡 주문 취소해줘"))
        assertNull(CoupangQuickBuy.query("쿠팡에서 콜라 5천원 이하면 사줘"))
    }

    @Test fun rankingChecksOfferUrlAndOmitsAdsBeforeChoosingThree() {
        fun product(id: Int, reviews: String, rating: String, price: Int) = JSONObject()
            .put("title", "콜라 ${id}개").put("url", "https://www.coupang.com/vp/products/7?itemId=$id")
            .put("reviews", reviews).put("rating", rating).put("price", price)
        val a = product(1, "12,340", "5", 8000)
        val b = product(2, "12,340", "5", 10000)
        val c = product(3, "12,340", "4.5", 4500)
        val rows = JSONArray(listOf(b, c, product(4, "3", "5", 1000), a, JSONObject(a.toString()),
            product(5,"20,000","5",5000).put("ad",true),
            product(6,"30,000","5",8000).put("url","https://example.com/vp/products/7")))
        assertEquals(listOf(a,b,c), CoupangQuickBuy.shortlist("콜라", rows))
    }
}
