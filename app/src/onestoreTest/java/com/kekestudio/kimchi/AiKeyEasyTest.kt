package com.kekestudio.kimchi

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * AI 키 쉽게 연결(AiKeyAssist)을 실제 화면에서 본다: 설정 화면의 버튼, 키 화면이 열린 뒤 복사하면 뜨는 확인 창,
 * 틀린 키는 예전 키로 되돌리기, 맞는 키는 저장·전환·클립보드 지우기. 폰에 있던 AI 선택·키·모델은 끝나면 되돌린다.
 * 맞는 키 시험은 `-e deepseek_key <키>` 를 줄 때만 돈다(값은 기록하지 않는다).
 */
@RunWith(AndroidJUnit4::class)
class AiKeyEasyTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val cm get() = ctx.getSystemService(ClipboardManager::class.java)!!
    private var keptCur = ""; private val keptKey = HashMap<String, String>(); private val keptModel = HashMap<String, String>()
    private val fakeGemini = "AIza" + "FAKEfakeFAKEfakeFAKEfakeFAKEfake0146"

    @Before fun keep() {
        keptCur = AiProviders.current(ctx)
        listOf("gemini", "deepseek").forEach { keptKey[it] = AiProviders.key(ctx, it); keptModel[it] = AiProviders.model(ctx, it) }
    }
    @After fun restore() {
        keptKey.forEach { (id, k) -> AiProviders.setKey(ctx, id, k) }; keptModel.forEach { (id, m) -> AiProviders.setModel(ctx, id, m) }
        AiProviders.setCurrent(ctx, keptCur)
        inst.runOnMainSync { AiKeyAssist.clearClip(cm) }
    }

    private fun root() = inst.uiAutomation.rootInActiveWindow
    /** 글이 정확히 같은 것만(part=true 면 들어 있기만 해도). 화면에 보이는 것만 */
    private fun find(text: String, wait: Long = 12000, part: Boolean = false): AccessibilityNodeInfo? {
        val end = SystemClock.elapsedRealtime() + wait
        while (SystemClock.elapsedRealtime() < end) {
            root()?.findAccessibilityNodeInfosByText(text)?.firstOrNull { it.isVisibleToUser && (part || it.text?.toString() == text) }?.let { return it }
            SystemClock.sleep(150)
        }
        return null
    }
    private fun visible(text: String, wait: Long = 12000, part: Boolean = false) = find(text, wait, part) ?: throw AssertionError("화면에서 찾지 못함: $text")
    private fun tap(text: String) { var n: AccessibilityNodeInfo? = visible(text)
        while (n != null && !n.isClickable) n = n.parent
        assertTrue("누를 수 없음: $text", n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) }
    private fun copy(text: String) = inst.runOnMainSync { cm.setPrimaryClip(ClipData.newPlainText("key", text)) }
    private fun clip(): String { var s = ""; inst.runOnMainSync { s = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty() }; return s }
    private fun waitFor(ms: Long = 30000, what: () -> Boolean): Boolean { val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { if (what()) return true; SystemClock.sleep(300) }; return false }

    @Test fun 설정_화면에_쉬운_연결_버튼이_있다() {
        AiProviders.setCurrent(ctx, "gemini")
        ActivityScenario.launch(AiModelActivity::class.java).use {
            visible(ctx.tr(R.string.ak_btn)); visible(ctx.tr(R.string.ak_paste))
            // 복사해 둔 키가 없으면 저장된 키를 건드리지 않는다
            inst.runOnMainSync { AiKeyAssist.clearClip(cm) }
            tap(ctx.tr(R.string.ak_paste)); SystemClock.sleep(1500)
            assertEquals(keptKey["gemini"], AiProviders.key(ctx, "gemini"))
        }
        AiProviders.setCurrent(ctx, "exaone")
        ActivityScenario.launch(AiModelActivity::class.java).use {
            visible(ctx.tr(R.string.ex_auto_btn))
            assertNull("엑사원에는 이 버튼이 없다", find(ctx.tr(R.string.ak_btn), 1500))
        }
    }

    @Test fun 키_화면에서_복사하면_묻고_틀린_키는_되돌린다() {
        AiProviders.setCurrent(ctx, keptCur.ifEmpty { "exaone" })
        val before = AiProviders.key(ctx, "gemini")
        ActivityScenario.launch(AiModelActivity::class.java).use { sc ->
            AiProviders.setCurrent(ctx, "gemini")
            sc.onActivity { AiKeyAssist.begin(it, "gemini") }
        }
        // 메인 화면의 브라우저가 키 화면(또는 구글 로그인)을 연다
        assertTrue("키 화면이 열리지 않음: " + Browser.currentUrl(), waitFor { Browser.currentUrl().contains("google.com") })
        AiProviders.setCurrent(ctx, "exaone")
        // 키가 아닌 글을 복사하면 묻지 않는다
        copy("내일 3시에 만나요")
        assertNull(find(ctx.tr(R.string.ak_yes), 2500))
        // 키를 복사하면 끝 4자리와 함께 묻는다
        copy(fakeGemini)
        visible(ctx.tr(R.string.ak_ask_title, "제미나이").takeIf { Lang.code(ctx) == "ko" } ?: ctx.tr(R.string.ak_yes))
        visible(fakeGemini.takeLast(4), part = true)
        assertNull("키 전체를 화면에 보이지 않는다", find(fakeGemini, 800, part = true))
        tap(ctx.tr(R.string.ak_yes))
        // 틀린 키: 예전 키 그대로, AI 도 바뀌지 않는다
        assertTrue(waitFor(40000) { find(ctx.tr(R.string.ak_yes), 300) == null })
        SystemClock.sleep(6000)
        assertEquals(before, AiProviders.key(ctx, "gemini"))
        assertEquals("exaone", AiProviders.current(ctx))
    }

    @Test fun 맞는_키는_저장하고_그_AI로_바꾸고_클립보드를_지운다() {
        val real = InstrumentationRegistry.getArguments().getString("deepseek_key").orEmpty()
        assumeTrue("deepseek_key 를 주지 않아 건너뜀", real.isNotEmpty())
        AiProviders.setCurrent(ctx, "exaone"); AiProviders.setKey(ctx, "deepseek", "")
        ActivityScenario.launch(AiModelActivity::class.java).use { sc ->
            sc.onActivity { AiKeyAssist.begin(it, "deepseek") }
        }
        assertTrue("키 화면이 열리지 않음: " + Browser.currentUrl(), waitFor { Browser.currentUrl().contains("deepseek.com") })
        copy(real)
        visible(real.takeLast(4), part = true); tap(ctx.tr(R.string.ak_yes))
        assertTrue("연결되지 않음", waitFor(40000) { AiProviders.current(ctx) == "deepseek" })
        assertEquals(real, AiProviders.key(ctx, "deepseek"))
        assertTrue("모델이 정해지지 않음", AiProviders.model(ctx, "deepseek").isNotBlank())
        assertTrue("클립보드에 키가 남음", waitFor(5000) { clip() != real })
        // 다시 복사해도 더는 묻지 않는다(기다리기가 끝남)
        copy(real); assertNull(find(ctx.tr(R.string.ak_yes), 2500))
    }

    @Test fun 키가_없는_AI는_연결되지_않은_것으로_보고_예약_작업은_돌리지_않는다() {
        val msgsBefore = Store(ctx).messages().size
        AiProviders.setCurrent(ctx, "gemini"); AiProviders.setKey(ctx, "gemini", "")
        assertFalse(AiProviders.connected(ctx))
        // 브리핑·예약 작업: 대화에 같은 안내를 쌓지 않는다
        val r = Routines.runPrompt(ctx, "☀️", "오늘 날씨 알려 줘", 7399)
        assertEquals(ctx.tr(R.string.ai_need_title), r.say)
        assertEquals("대화에 아무것도 더하지 않는다", msgsBefore, Store(ctx).messages().size)
        Routines.runPrompt(ctx, "☀️", "오늘 날씨 알려 줘", 7399)
        assertEquals(msgsBefore, Store(ctx).messages().size)
        AiProviders.setKey(ctx, "gemini", "AIza" + "x".repeat(35)); assertTrue(AiProviders.connected(ctx))
        inst.targetContext.getSystemService(android.app.NotificationManager::class.java).cancel(7301)
    }
}
