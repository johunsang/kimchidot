package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 해줘 입력 창: 주관식 없이 미리 고른 값으로 바로 확인 화면, 못 정하는 칸만 보기로 묻는다 */
@RunWith(AndroidJUnit4::class)
class DoFormChoiceTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()

    private fun find(text: String, wait: Long = 12000): AccessibilityNodeInfo? {
        val end = SystemClock.elapsedRealtime() + wait
        while (SystemClock.elapsedRealtime() < end) {
            val node = inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)?.firstOrNull { it.text?.toString() == text }
            if (node != null) return node
            SystemClock.sleep(100)
        }
        return null
    }
    private fun visible(text: String) = find(text) ?: throw AssertionError("화면에서 찾지 못함: $text")
    private fun tap(text: String) {
        var n: AccessibilityNodeInfo? = visible(text)
        while (n != null && !n.isClickable) n = n.parent
        assertTrue("누를 수 없음: $text", requireNotNull(n).performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    @Test fun wakeCallStartsOnConfirmWithPresets() {
        ActivityScenario.launch(DoListActivity::class.java).use {
            tap("아침에 전화로 깨워 드릴게요"); tap("해줘")
            visible("이대로 할까요?"); visible("06:00"); visible("내일 한 번")
            assertNull("주관식 필수 안내가 남아 있음", find("꼭 적어 주세요", 500))
            SystemClock.sleep(3500)
            tap("시각"); tap("07:00")
            visible("이대로 할까요?"); visible("07:00")
        }
    }

    @Test fun companyIsAskedWithChoices() {
        ActivityScenario.launch(DoListActivity::class.java).use {
            tap("고객센터에 대신 전화해 드릴게요"); tap("해줘")
            visible("회사 선택"); visible("✏️ 직접 적기"); visible("남은 질문 2")
            SystemClock.sleep(3500)
            tap("KT")
            visible("용건 선택"); tap("요금 문의")
            visible("이대로 할까요?"); visible("KT"); visible("요금 문의")
            SystemClock.sleep(3500)
        }
    }
}
