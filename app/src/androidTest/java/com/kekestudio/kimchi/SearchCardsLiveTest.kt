package com.kekestudio.kimchi

import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class SearchCardsLiveTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()

    private fun until(label: String, seconds: Int, check: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + seconds * 1000
        do {
            if (check()) return
            SystemClock.sleep(150)
        } while (SystemClock.elapsedRealtime() < end)
        throw AssertionError(label)
    }

    // Read live frames while the HUD is animating. An idle wait can outlast the entire search.
    private fun onFrame(block: () -> Unit) {
        val task = FutureTask { block() }
        Handler(Looper.getMainLooper()).post(task)
        task.get(10, TimeUnit.SECONDS)
    }

    private fun views(v: View): Sequence<View> = sequence {
        yield(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) yieldAll(views(v.getChildAt(i)))
    }

    private fun tap(r: Rect) {
        val t = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val e = MotionEvent.obtain(t, SystemClock.uptimeMillis(), action, r.exactCenterX(), r.exactCenterY(), 0)
            inst.sendPointerSync(e)
            e.recycle()
        }
    }

    private fun capture(name: String) {
        val shot = inst.uiAutomation.takeScreenshot()
        java.io.File(inst.targetContext.cacheDir, "qa-$name.png").outputStream().use {
            shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        shot.recycle()
    }

    @Test fun marketTitleOpensRealPageAndCardsStartInView() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveMarkets") == "true")
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            val ask = "여러 마켓에서 콜라 찾아서 사줘"
            val since = System.currentTimeMillis()
            val store = Store(inst.targetContext)
            lateinit var activity: MainActivity
            screen.onActivity { activity = it; it.send(ask) }
            val bounds = Rect()
            until("expandable title", 20) {
                var found = false
                onFrame {
                    val rows = activity.window.decorView.findViewWithTag<ViewGroup>("command_titles")
                    found = views(rows).firstOrNull { it.contentDescription?.endsWith("크게 보기") == true && it.getGlobalVisibleRect(bounds) && bounds.height() > 0 }?.performClick() == true
                }
                found
            }
            until("visible store content", 40) {
                var visible = false
                onFrame { visible = Browser.web?.isShown == true && Browser.web?.getGlobalVisibleRect(bounds) == true && bounds.height() > 180 }
                visible && Browser.evalJs("['www.coupang.com','msearch.shopping.naver.com','search.11st.co.kr','m.gmarket.co.kr'].includes(location.host) && document.body.innerText.includes('콜라')") == "true"
            }
            capture("market-live")
            until("displayed shopping result", 95) {
                store.messages().lastOrNull()?.let { it.role == "assistant" && it.requestTime >= since && it.actions.optJSONObject(0)?.optString("type") == "products" } == true
            }
            val result = store.messages().last().actions.getJSONObject(0).getJSONArray("items")
            val nav = (0 until result.length()).map(result::getJSONObject).first { it.optString("source") == "네이버쇼핑" && it.optBoolean("comparisonOnly") }
            val anchor = Rect()
            until("Naver title, price, thumbnail and seller button visible", 10) {
                var ok = false
                onFrame {
                    val label = views(activity.window.decorView).filterIsInstance<TextView>().lastOrNull { it.text == "[네이버쇼핑] " + nav.getString("title") }
                    val row = label?.parent?.parent as? ViewGroup ?: return@onFrame
                    ok = label.getGlobalVisibleRect(Rect()) && views(row).any { it is ImageView && it.drawable is android.graphics.drawable.BitmapDrawable && it.getGlobalVisibleRect(Rect()) } &&
                        views(row).any { it is TextView && it.text.startsWith("최저 ") && it.getGlobalVisibleRect(Rect()) } &&
                        views(row).any { it is TextView && it.text == "판매처·배송비 보기" && it.getGlobalVisibleRect(anchor) } &&
                        (Browser.web?.isShown != true || Browser.web?.getGlobalVisibleRect(Rect()) != true)
                }
                ok
            }
            capture("market-cards")
            tap(anchor)
            until("selected Naver catalog page", 25) {
                Browser.currentUrl().substringBefore('?') == nav.getString("url") &&
                    Browser.evalJs("document.body.innerText.includes('판매처') || document.body.innerText.includes('배송비')") == "true"
            }
            assertTrue(Browser.evalJs("document.title").contains("콜라"))
            capture("naver-detail")
        }
    }

    @Test fun mealChoiceOpensPlaceCards() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveMarkets") == "true")
        val store = Store(inst.targetContext)
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            val start = System.currentTimeMillis()
            screen.onActivity { it.send("배고픈데 뭐 뭐 시켜 먹을까") }
            until("meal choices", 12) { store.messages().lastOrNull()?.let { it.ts >= start && it.actions.optJSONObject(0)?.optString("type") == "choices" } == true }
            val r = Rect()
            until("visible cuisine choice", 6) {
                var ok = false
                screen.onActivity { a -> ok = views(a.window.decorView).filterIsInstance<TextView>().lastOrNull { it.text == "일식" }?.getGlobalVisibleRect(r) == true }
                ok
            }
            tap(r)
            until("place cards or area question", 100) {
                val msg = store.messages().last()
                msg.role == "assistant" && (msg.text.startsWith("어느 동네에서 일식") || msg.actions.optJSONObject(0)?.optString("type") == "places")
            }
            if (store.messages().last().text.startsWith("어느 동네")) screen.onActivity { it.send("영통역") }
            until("visible map action for a real restaurant", 120) {
                val items = store.messages().last().actions.optJSONObject(0)?.takeIf { it.optString("type") == "places" }?.optJSONArray("items")
                val name = items?.optJSONObject(0)?.optString("name") ?: return@until false
                var ok = false
                screen.onActivity { a -> ok = views(a.window.decorView).filterIsInstance<TextView>().lastOrNull { it.text == name }?.getGlobalVisibleRect(r) == true }
                ok
            }
            capture("meal-cards")
        }
    }
}
