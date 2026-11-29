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

/** 상품·검색 결과 카드의 보기·열기 단추가 브라우저를 열지 않고 대화에 답을 준다(실제 AI·검색을 쓰는 긴 시험) */
@RunWith(AndroidJUnit4::class)
class CardButtonsLiveTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun root() = inst.uiAutomation.rootInActiveWindow
    private fun all(text: String) = root()?.findAccessibilityNodeInfosByText(text).orEmpty()
    private fun exact(text: String) = all(text).filter { it.text?.toString() == text }
    private fun top(): String { var n = ""; inst.runOnMainSync { n = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()?.javaClass?.simpleName.orEmpty() }; return n }
    private fun shot(name: String) { SystemClock.sleep(800); val bmp = inst.uiAutomation.takeScreenshot() ?: return
        java.io.File(inst.targetContext.getExternalFilesDir(null), name).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    private fun idle(ms: Long) { SystemClock.sleep(2500); val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { if (all("동작 중").isEmpty()) { SystemClock.sleep(1500); if (all("동작 중").isEmpty()) return }; SystemClock.sleep(500) }
        throw AssertionError("일이 끝나지 않음") }
    private fun stayedInChat(step: String) { assertEquals("$step: 다른 화면으로 넘어감", "MainActivity", top()); assertTrue("$step: 브라우저 창이 열려 있음", all("미리보기").none { it.isVisibleToUser }) }
    private fun click(n: AccessibilityNodeInfo) { var b: AccessibilityNodeInfo? = n; while (b != null && !b.isClickable) b = b.parent; assertTrue(requireNotNull(b).performAction(AccessibilityNodeInfo.ACTION_CLICK)) }
    private fun ask(text: String): ActivityScenario<MainActivity> =
        ActivityScenario.launch(Intent(inst.targetContext, MainActivity::class.java).putExtra("clear_chat", true).putExtra("ask", text).putExtra("solo", true))
    private fun waitExact(text: String, ms: Long): AccessibilityNodeInfo? { val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { exact(text).firstOrNull()?.let { return it }; SystemClock.sleep(400) }; return null }

    @Test fun productViewAnswersInChat() {
        val sc = ask("무선 이어폰 3만원대로 찾아줘")
        val view = waitExact("보기", 150_000); idle(120_000); stayedInChat("상품 찾기"); shot("c-1-products.png")
        assertNotNull("상품 카드의 보기 단추가 없음", view)
        click(exact("보기").first()); idle(150_000); stayedInChat("상품 보기"); shot("c-2-product-more.png")
        assertTrue("상품 자세히 부탁이 대화에 없음", all("상품을 자세히 알려줘").isNotEmpty())
        assertTrue("답 위에 '실행 결과를 확인하지 못했어요'가 붙음", all("실행 결과를 아직 확인하지 못했어요").isEmpty())
        runCatching { sc.close() }
    }

    @Test fun linkOpenAnswersInChat() {
        val sc = ask("전기차 보조금 2026 뉴스 찾아줘")
        idle(150_000); stayedInChat("뉴스 찾기"); shot("c-3-links.png")
        val open = exact("열기").firstOrNull() ?: exact("자세히 보기").firstOrNull()
        if (open == null) { android.util.Log.i("KimchiTest", "links: 열기·자세히 보기 단추가 없는 답이라 누르기는 건너뜀"); runCatching { sc.close() }; return }
        click(open); idle(150_000); stayedInChat("링크 열기"); shot("c-4-link-read.png")
        assertTrue("읽기 부탁이 대화에 없음", all("핵심만 알려줘").isNotEmpty() || all("더 자세히 알려줘").isNotEmpty())
        assertTrue("답 위에 '실행 결과를 확인하지 못했어요'가 붙음", all("실행 결과를 아직 확인하지 못했어요").isEmpty())
        runCatching { sc.close() }
    }
}
