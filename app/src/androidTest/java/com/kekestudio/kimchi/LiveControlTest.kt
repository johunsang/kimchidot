package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LiveControlTest {
    @Test fun orderPreviewBlocksUserTouchUntilHandoffAndRestoresTheHudAfterwards() {
        val inst = InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            val page = """<meta name="viewport" content="width=device-width"><style>
                html,body,button{margin:0;width:100%;height:100%}</style>
                <button id="target" onclick="window.clicks++">테스트</button><script>window.clicks=0</script>"""
            lateinit var activity: MainActivity
            screen.onActivity { activity = it }
            inst.runOnMainSync {
                val w = Browser.web!!
                w.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) =
                        WebResourceResponse("text/html", "UTF-8", (if (r.url.host == "checkout.coupang.com")
                            "<span>다른 상품</span><p>수량 2개</p>" else page).byteInputStream())
                }
                activity.prepareProductOrder(JSONObject().put("title", "검수용")
                    .put("url", "https://www.coupang.com/vp/products/1?itemId=2&vendorItemId=3"))
            }
            val deadline = SystemClock.elapsedRealtime() + 8000
            while (Browser.evalJs("String(window.clicks)") != "0" && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100)
            fun checkState(locked: Boolean) = inst.runOnMainSync {
                val wrap = Browser.web!!.parent as ViewGroup
                val overlay = (0 until wrap.childCount).map(wrap::getChildAt).filterIsInstance<WorkHud>().single()
                assertEquals(locked, overlay.isShown)
                assertEquals(locked, wrap.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS)
                assertEquals(locked, Browser.web!!.alpha < 1f)
                if (locked) {
                    val nodes = ArrayList<View>()
                    activity.window.decorView.findViewsWithText(nodes, "에이전트 동작 중", View.FIND_VIEWS_WITH_TEXT)
                    assertTrue(nodes.any { it.isShown && (it as? TextView)?.text?.contains("라이브") == true })
                }
            }
            fun touch() {
                val xy = IntArray(2)
                inst.runOnMainSync {
                    val w = Browser.web!!
                    w.getLocationOnScreen(xy)
                    xy[0] += w.width / 2; xy[1] += w.height / 2
                }
                val now = SystemClock.uptimeMillis()
                for (action in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
                    val event = android.view.MotionEvent.obtain(now, SystemClock.uptimeMillis(), action, xy[0].toFloat(), xy[1].toFloat(), 0)
                    event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                    inst.sendPointerSync(event)
                    event.recycle()
                }
                SystemClock.sleep(200)
            }
            fun togglePreview(action: String) = inst.runOnMainSync {
                val titles = activity.window.decorView.findViewWithTag<android.widget.LinearLayout>("command_titles")
                assertTrue(titles.isShown)
                assertEquals(1, titles.childCount)
                val row = titles.getChildAt(0)
                assertTrue(row.contentDescription.toString().endsWith(action))
                assertTrue(row.performClick())
            }
            fun visibleHeight(): Int {
                val rect = android.graphics.Rect()
                inst.runOnMainSync { if (!Browser.web!!.getGlobalVisibleRect(rect)) rect.setEmpty() }
                return rect.height()
            }
            fun waitForHeight(expanded: Boolean) {
                val end = SystemClock.elapsedRealtime() + 5000
                fun ready() = if (expanded) visibleHeight() > activity.resources.displayMetrics.heightPixels / 4 else visibleHeight() == 0
                while (!ready() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(40)
                assertTrue("Preview height matches expanded=$expanded", ready())
            }
            assertEquals("Only the order title is visible", 0, visibleHeight())
            assertTrue("Coordinates work while compact", Browser.tapElement("document.getElementById('target')"))
            fun awaitClicks(expected: String) {
                val end = SystemClock.elapsedRealtime() + 3000
                while (Browser.evalJs("String(window.clicks)") != expected && SystemClock.elapsedRealtime() < end) SystemClock.sleep(50)
                assertEquals(expected, Browser.evalJs("String(window.clicks)"))
            }
            awaitClicks("1")
            togglePreview("크게 보기")
            waitForHeight(true)
            togglePreview("접기")
            waitForHeight(false)
            togglePreview("크게 보기")
            waitForHeight(true)
            checkState(true)
            touch()
            assertEquals("A user tap must not reach the merchant", "1", Browser.evalJs("String(window.clicks)"))
            assertTrue(Browser.tapElement("document.getElementById('target')"))
            awaitClicks("2")
            inst.runOnMainSync {
                Browser.onHelp?.invoke("검수용 직접 입력")
                activity.finishToolPreview()
                assertTrue("User input stays visible", Browser.web!!.isShown)
            }
            checkState(false)
            touch()
            awaitClicks("3")
            inst.runOnMainSync {
                val buttons = ArrayList<View>()
                activity.window.decorView.findViewsWithText(buttons, activity.getString(R.string.m_resume), View.FIND_VIEWS_WITH_TEXT)
                assertTrue(buttons.first { it.isShown && it.isClickable }.performClick())
            }
            checkState(true)
            touch()
            awaitClicks("3")
            // A mismatched order ends the browser operation without submitting anything.
            inst.runOnMainSync { Browser.web!!.loadUrl("https://checkout.coupang.com/direct/checkout/test") }
            val end = SystemClock.elapsedRealtime() + 8000
            var visible = true
            while (visible && SystemClock.elapsedRealtime() < end) {
                inst.runOnMainSync { visible = Browser.web!!.isShown }
                if (visible) SystemClock.sleep(100)
            }
            assertFalse("Finished order preview closes", visible)
            inst.runOnMainSync {
                activity.openInBrowser("https://example.test/manual")
                activity.finishToolPreview()
                assertTrue("Manually opened page stays visible", Browser.web!!.isShown)
                val titles = activity.window.decorView.findViewWithTag<android.widget.LinearLayout>("command_titles")
                assertEquals(0, titles.childCount)
            }
        }
    }
}
