package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class LiveQueueCheck {
    @Test fun returnsIndependentResultsWhileBrowserCommandWaits() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveQueue") == "true")
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val store = Store(ctx)
        val prefs = ctx.getSharedPreferences("kimchi_prefs", 0)
        val browser = CommandSession()
        val requests = listOf("쿠팡 콜라 사줘", "734 더하기 10의 답을 숫자로만 알려줘", "914 더하기 15의 답을 숫자로만 알려줘")
        // Reserve the single device browser as an active checkout would, without touching a merchant order.
        val oldQueue = WaitingRequests(ctx).snapshot()
        val started = System.currentTimeMillis()
        browser.acquire()
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            val times = mutableListOf<Long>()
            fun waitForResult(i: Int): Msg {
                val end = SystemClock.elapsedRealtime() + 120_000
                do {
                    store.messages().firstOrNull { it.role == "assistant" && it.requestTime == times[i] }?.let { return it }
                    SystemClock.sleep(200)
                } while (SystemClock.elapsedRealtime() < end)
                error("No result for request $i")
            }
            try {
                screen.onActivity { activity ->
                    requests.forEach(activity::send)
                    val active = JSONObject(prefs.getString("running_requests_v1", "{}")!!)
                    requests.forEach { ask ->
                        times += active.keys().asSequence().map(active::getJSONObject).single { it.getString("text") == ask && it.getLong("time") >= started }.getLong("time")
                    }
                    assertEquals(3, times.distinct().size)
                    assertEquals(oldQueue, WaitingRequests(ctx).snapshot())
                    val labels = activity.window.decorView.findViewWithTag<android.widget.LinearLayout>("command_titles")
                    assertEquals(requests, (0 until labels.childCount).map { (labels.getChildAt(it) as android.widget.TextView).text.toString() })
                    val progress = arrayListOf<View>()
                    activity.window.decorView.findViewsWithText(progress, activity.getString(R.string.m_thinking), View.FIND_VIEWS_WITH_TEXT)
                    assertFalse(progress.any { it.isShown })
                }
                assertTrue(waitForResult(1).text.contains("744"))
                assertTrue(waitForResult(2).text.contains("929"))
                assertFalse(store.messages().any { it.role == "assistant" && it.requestTime == times[0] })
            } finally {
                browser.release()
            }
            val products = waitForResult(0)
            assertTrue((0 until products.actions.length()).any { products.actions.getJSONObject(it).optString("type") == "products" })
            screen.onActivity { assertFalse(Browser.web!!.isShown) }
        }
    }
}
