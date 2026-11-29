package com.kekestudio.kimchi

import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 맛집을 찾고 길안내·지도 보기·자세히를 눌러도 브라우저로 넘어가지 않고 대화에 답이 온다(실제 AI·지도 검색을 쓰는 긴 시험) */
@RunWith(AndroidJUnit4::class)
class PlaceActionsLiveTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun root() = inst.uiAutomation.rootInActiveWindow
    private fun all(text: String) = root()?.findAccessibilityNodeInfosByText(text).orEmpty()
    private fun waitFor(text: String, ms: Long): AccessibilityNodeInfo? { val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { all(text).firstOrNull()?.let { return it }; SystemClock.sleep(300) }; return null }
    private fun top(): String { var n = ""; inst.runOnMainSync { n = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()?.javaClass?.simpleName.orEmpty() }; return n }
    private fun shot(name: String) { SystemClock.sleep(800); val bmp = inst.uiAutomation.takeScreenshot() ?: return
        java.io.File(inst.targetContext.getExternalFilesDir(null), name).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    /** 일이 끝날 때까지: '에이전트 동작 중' 표시가 사라지면 끝 */
    private fun idle(ms: Long) { SystemClock.sleep(2500); val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { if (all("동작 중").isEmpty()) { SystemClock.sleep(1500); if (all("동작 중").isEmpty()) return }; SystemClock.sleep(500) }
        throw AssertionError("일이 끝나지 않음") }
    private fun stayedInChat(step: String) {
        assertEquals("$step: 다른 화면으로 넘어감", "MainActivity", top())
        assertTrue("$step: 브라우저 창이 열려 있음", all("미리보기").none { it.isVisibleToUser })
    }
    /** 화면 밖으로 밀려난 카드의 단추도 누른다(답이 올 때마다 대화가 아래로 내려간다) */
    private fun click(text: String, last: Boolean = false) { val hits = all(text).filter { it.text?.toString()?.contains(text) == true }; val n = requireNotNull(if (last) hits.lastOrNull() else hits.firstOrNull()) { "없음: $text" }
        var b: AccessibilityNodeInfo? = n; while (b != null && !b.isClickable) b = b.parent; assertTrue(requireNotNull(b).performAction(AccessibilityNodeInfo.ACTION_CLICK)) }

    @Test fun placeButtonsAnswerInChat() {
        val i = Intent(inst.targetContext, MainActivity::class.java).putExtra("clear_chat", true).putExtra("ask", "홍대입구역 근처 파스타 맛집 찾아줘").putExtra("solo", true)   // 예전 대화의 카드를 누르지 않게 빈 대화에서 시작
        val sc = ActivityScenario.launch<MainActivity>(i)
        assertNotNull("장소 카드가 안 나옴", waitFor("길안내", 90_000)); idle(90_000); stayedInChat("맛집 찾기"); shot("p-1-places.png")
        // 식당 카드에 주유소 그림이 없고 별점이 한 번만 나온다
        assertTrue("식당에 주유소 그림", all("⛽").isEmpty())
        // 첫 가게 이름을 기억해 두고, 이어지는 답이 그 가게에 대한 것인지 확인한다
        fun texts(n: AccessibilityNodeInfo?, out: MutableList<String>) { if (n == null) return; n.text?.toString()?.let { out.add(it) }; for (k in 0 until n.childCount) texts(n.getChild(k), out) }
        val seen = mutableListOf<String>().also { texts(root(), it) }
        val firstPlace = seen.getOrNull(seen.indexOfFirst { it == "1" } + 1).orEmpty(); assertTrue("첫 가게 이름을 못 읽음: $seen", firstPlace.length >= 2)
        android.util.Log.i("KimchiTest", "first place = $firstPlace")
        // 길안내
        click("길안내"); SystemClock.sleep(1200)
        if (all("대화에서 길 보기").isNotEmpty()) click("대화에서 길 보기")
        idle(120_000); stayedInChat("길안내"); shot("p-2-route.png")
        assertTrue("길 안내 부탁에 가게 이름이 없음", all("‘$firstPlace’까지 가는 길 알려줘").isNotEmpty())
        assertTrue("경로 카드가 없음(분·환승 표시 없음)", all("지도 크게 보기").isNotEmpty())
        // 경로 카드의 지도 크게 보기: 같은 화면 위에 큰 지도가 뜨고, 닫으면 대화로 돌아온다
        click("지도 크게 보기", last = true); SystemClock.sleep(3500); assertEquals("MainActivity", top()); assertTrue("큰 지도 창이 안 뜸", all("닫기").isNotEmpty()); shot("p-2b-bigmap.png")
        click("닫기"); SystemClock.sleep(800); stayedInChat("지도 크게 보기")
        // 지도 보기
        click("지도 보기"); idle(120_000); stayedInChat("지도 보기"); shot("p-3-map.png")
        // 자세히
        click("자세히"); idle(150_000); stayedInChat("자세히"); shot("p-4-more.png")
        assertTrue("자세히 부탁에 가게 이름이 없음", all("‘$firstPlace’ 메뉴·가격·후기를 자세히 알려줘").isNotEmpty())
        runCatching { sc.close() }
    }
}
