package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.MotionEvent
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReservationCheckoutTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private fun waitFor(check: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + 6000
        while (!check() && SystemClock.elapsedRealtime() < until) SystemClock.sleep(100)
        assertTrue(check())
    }

    @Test fun physicalTouchesRequireApprovalAgainWhenTotalChanges() {
        val old = Browser.web
        val busy = Browser.usedByAgent
        ActivityScenario.launch(ReservationActivity::class.java).use { screen ->
            try {
                lateinit var view: WebView
                screen.onActivity {
                    it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    view = WebView(it)
                    it.setContentView(view)
                    Browser.attach(view)
                    Browser.usedByAgent = false
                    view.loadDataWithBaseURL("https://checkout.invalid/", """
                        <meta name="viewport" content="width=device-width,initial-scale=1">
                        <p id="amount">총 결제 금액 20,000원</p>
                        <button id="pay" onclick="window.count++">결제하기</button>
                        <script>window.count=0</script>
                    """.trimIndent(), "text/html", "UTF-8", null)
                }
                fun eval(js: String): String {
                    val latch = java.util.concurrent.CountDownLatch(1)
                    var value = ""
                    inst.runOnMainSync { view.evaluateJavascript(js) { value = org.json.JSONArray("[$it]").optString(0); latch.countDown() } }
                    check(latch.await(3, java.util.concurrent.TimeUnit.SECONDS))
                    return value
                }
                waitFor { eval("String(window.__kimchiCheckout === true && !!document.getElementById('pay'))") == "true" }
                fun press() {
                    val pos = eval("JSON.stringify((()=>{const r=pay.getBoundingClientRect();return [(r.x+r.width/2)/innerWidth,(r.y+r.height/2)/innerHeight]})())")
                    val ratios = org.json.JSONArray(pos)
                    val xy = IntArray(2); var x = 0f; var y = 0f
                    screen.onActivity {
                        view.getLocationOnScreen(xy)
                        x = xy[0] + view.width * ratios.getDouble(0).toFloat()
                        y = xy[1] + view.height * ratios.getDouble(1).toFloat()
                    }
                    val t = SystemClock.uptimeMillis()
                    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                        val e = MotionEvent.obtain(t, SystemClock.uptimeMillis(), action, x, y, 0)
                        e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN; inst.sendPointerSync(e); e.recycle()
                    }
                }
                fun dialog(total: String, accept: Boolean) {
                    waitFor { inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(total)?.isNotEmpty() == true }
                    val id = if (accept) "android:id/button1" else "android:id/button2"
                    val button = inst.uiAutomation.rootInActiveWindow.findAccessibilityNodeInfosByViewId(id).first()
                    assertTrue(button.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
                    inst.waitForIdleSync()
                }
                press(); dialog("20,000원", true)
                waitFor { eval("String(window.count)") == "1" }
                eval("amount.textContent='총 결제 금액 23,000원';'ok'")
                press(); dialog("23,000원", false)
                assertEquals("1", eval("String(window.count)"))
                eval("pay.click();'ok'")
                assertEquals("1", eval("String(window.count)"))
                press(); dialog("23,000원", true)
                waitFor { eval("String(window.count)") == "2" }
                eval("amount.textContent='최종 금액 18,000원';'ok'")
                press(); dialog("18,000원", true)
                waitFor { eval("String(window.count)") == "3" }
                eval("amount.textContent='최종 금액 확인 중';'ok'")
                press()
                assertEquals("3", eval("String(window.count)"))
            } finally { Browser.web = old; Browser.usedByAgent = busy }
        }
    }
}
