package com.kekestudio.kimchi

import android.os.SystemClock
import android.webkit.WebView
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class CoupangDecisionTest {
    @Test fun localOrderSheetSubmitsOnceAfterTheNativeDecision() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val saved = Browser.web
        val scope = CoroutineScope(Dispatchers.Main)
        val output = ArrayBlockingQueue<String>(1)
        ActivityScenario.launch(ReservationActivity::class.java).use { screen ->
            try {
                screen.onActivity { activity ->
                    val view = WebView(activity)
                    activity.setContentView(view)
                    Browser.attach(view)
                    activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    val row = JSONObject().put("title", "검수용 음료, 215ml, 6개")
                        .put("url", "https://www.coupang.com/vp/products/1?itemId=2&vendorItemId=3")
                    scope.launch {
                        output.offer(CoupangCheckout.prepare(view, row, open = {
                            val page = """
                              <meta name="viewport" content="width=device-width">
                              <h1>주문서</h1><span>검수용 음료, 215ml, 6개</span><p>수량 1개</p>
                              <p>총 결제 금액 4,890원</p><button onclick="window.count++;document.querySelector('h1').textContent=window.count===1?'주문 완료':'중복 요청'">결제하기</button>
                              <script>window.count=0</script>
                            """.trimIndent()
                            view.webViewClient = object : android.webkit.WebViewClient() {
                                override fun shouldInterceptRequest(w: WebView, req: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse {
                                    return android.webkit.WebResourceResponse("text/html", "UTF-8", page.byteInputStream())
                                }
                            }
                            view.loadUrl("https://checkout.coupang.com/direct/checkout/test")
                        }, history = { null }))
                    }
                }
                val deadline = SystemClock.elapsedRealtime() + 18000
                var tapped = false
                while (!tapped && SystemClock.elapsedRealtime() < deadline) {
                    val root = inst.uiAutomation.rootInActiveWindow
                    val button = root?.findAccessibilityNodeInfosByText("4,890원 구매하기")?.firstOrNull()
                    if (button != null) tapped = button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    else SystemClock.sleep(125)
                }
                assertTrue("Native amount-specific decision is required; result=" + output.peek(), tapped)
                assertEquals(CoupangCheckout.COMPLETE, output.poll(10, TimeUnit.SECONDS))
            } finally { scope.cancel(); Browser.web = saved }
        }
    }
}
