package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MarketCheckoutTest {
    @Test fun selectedElevenStreetCardOpensOrderAndNeedsOneApproval() = checkout("11번가", true)
    @Test fun differentProductOnGmarketOrderStopsBeforeApproval() = checkout("G마켓", false)

    @Test fun liveTwoMarketLookupAndProductDetail() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("liveMarkets") == "true")
        val store = Store(InstrumentationRegistry.getInstrumentation().targetContext)
        val ask = "쿠팡이랑 11번가에서 콜라 비교해서 사줘"
        val since = System.currentTimeMillis()
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            screen.onActivity { it.send(ask) }
            fun card(): JSONObject? {
                val history = store.messages()
                val request = history.lastOrNull { it.ts >= since && it.role == "user" && it.text == ask } ?: return null
                return history.firstOrNull { it.requestTime == request.ts }?.actions?.optJSONObject(0)
            }
            val end = SystemClock.elapsedRealtime() + 90000
            while (card() == null && SystemClock.elapsedRealtime() < end) SystemClock.sleep(200)
            val result = card() ?: error("Missing purchase offers")
            assertTrue(result.optBoolean("marketPurchase"))
            val rows = result.getJSONArray("items")
            val offers = (0 until rows.length()).map(rows::getJSONObject)
            assertEquals(setOf("11번가", "쿠팡"), offers.map { it.getString("source") }.toSet())
            val product = offers.first { it.optString("source") == "11번가" }
            screen.onActivity { it.openInBrowser(MarketPurchase.productUrl(product.getString("url"))) }
            var detail = ""
            val ready = SystemClock.elapsedRealtime() + 18000
            while (SystemClock.elapsedRealtime() < ready) {
                detail = Browser.evalJs("(${MarketCheckout.productButton})?.innerText?.trim() || ''")
                if (detail.contains("구매")) break
                SystemClock.sleep(350)
            }
            assertTrue(MarketPurchase.sameProduct(product.getString("url"), Browser.currentUrl()))
            android.util.Log.i("MarketQA", "offers=${offers.size} purchaseControl=$detail")
            assertTrue("Purchase control on actual product page: $detail", detail.contains("구매"))
        }
    }

    private fun checkout(seller: String, matches: Boolean) {
        val inst = InstrumentationRegistry.getInstrumentation()
        val store = Store(inst.targetContext)
        val start = System.currentTimeMillis()
        val product = if (seller == "11번가") "https://m.11st.co.kr/products/m/12345" else "https://item.gmarket.co.kr/Item?goodscode=12345"
        val order = if (seller == "11번가") "https://order.11st.co.kr/test-order" else "https://buy.gmarket.co.kr/test-order"
        val title = "검수용 콜라 6캔"
        val heading = "검수 상품 선택 $start"
        val row = JSONObject().put("source", seller).put("title", title).put("url", product).put("price", 5000).put("orderable", true)
        val rows = JSONArray().put(row).put(JSONObject(row.toString()).put("title", "검수용 대안"))
        val selection = JSONObject().put("type", "products").put("title", heading).put("marketPurchase", matches).put("items", rows)
        store.saveMessages(store.messages() + Msg("assistant", "", JSONArray().put(selection)))
        fun nodes(root: View, label: String) = arrayListOf<View>().also {
            root.findViewsWithText(it, label, View.FIND_VIEWS_WITH_TEXT)
        }
        fun card(activity: MainActivity) = nodes(activity.window.decorView, "🛒 $heading").single().parent as View
        lateinit var oldOrderButton: View
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            screen.onActivity { activity ->
                Browser.web!!.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse {
                        val html = if (r.url.toString() == order) """
                            <main><h1>주문 확인</h1><div class="productName">${if (matches) title else "다른 상품"}</div>
                            <p>수량 1개</p><p>최종 결제 금액 5,900원</p>
                            <button onclick="window.paid=(window.paid||0)+1;document.querySelector('h1').textContent='주문 완료';document.querySelector('main').insertAdjacentHTML('beforeend','<p>주문번호 1234567890</p>')">결제하기</button></main>"""
                        else """<main><h1>$title</h1><a href="$order">바로구매</a></main>"""
                        return WebResourceResponse("text/html", "UTF-8", ("<meta name='viewport' content='width=device-width'>"+html).byteInputStream())
                    }
                }
                val view = card(activity)
                val buttons = nodes(view, "이 상품 주문하기")
                assertEquals(2, buttons.size)
                oldOrderButton = buttons.first()
                assertTrue(oldOrderButton.performClick())
                assertTrue(nodes(view, "이 상품 주문하기").isEmpty())
                assertEquals(1, nodes(view, "주문서 요청됨").size)
                buttons.last().performClick()
                val saved = store.messages().mapNotNull { it.actions.optJSONObject(0) }.single { it.optString("title") == heading }
                assertEquals(1, saved.getInt("orderChoice"))
            }
            if (matches) {
                var approved = false
                val timeout = SystemClock.elapsedRealtime() + 25000
                while (!approved && SystemClock.elapsedRealtime() < timeout) {
                    val button = inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText("5,900원 구매하기")
                        ?.firstOrNull { it.viewIdResourceName?.startsWith("android:id/button") == true }
                    if (button == null) SystemClock.sleep(150)
                    else approved = button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                assertTrue("Final merchant total must be approved", approved)
            }
            val end = SystemClock.elapsedRealtime() + 18000
            val expected = if (matches) "주문 완료와 주문번호" else "선택과 대조할 수 없어"
            fun finished() = store.messages().any { it.ts >= start && expected in it.text }
            while (!finished() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(150)
            assertTrue("Expected merchant result: $expected", finished())
            assertEquals(if (matches) "1" else "0", Browser.evalJs("String(window.paid||0)"))
            screen.onActivity {
                oldOrderButton.performClick()
                assertFalse(Browser.web!!.isShown)
            }
            screen.recreate()
            screen.onActivity { activity ->
                assertTrue(nodes(card(activity), "이 상품 주문하기").isEmpty())
                assertEquals(1, nodes(card(activity), "주문서 요청됨").size)
            }
        }
    }
}
