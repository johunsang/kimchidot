package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class AiCallHistoryTest {
    private fun node(text: String): AccessibilityNodeInfo {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        val deadline = SystemClock.elapsedRealtime() + 8000
        while (SystemClock.elapsedRealtime() < deadline) {
            val nodes = ui.rootInActiveWindow?.findAccessibilityNodeInfosByText(text).orEmpty()
            val match = nodes.firstOrNull { it.text?.toString() == text }
                ?: nodes.firstOrNull { it.text?.contains(text) == true }
            if (match != null) return match
            SystemClock.sleep(75)
        }
        throw AssertionError("화면에서 찾을 수 없음: $text")
    }

    @Test fun retryThenOpenSelectedCallAndRefreshItsResult() {
        val lists = AtomicInteger()
        val details = AtomicInteger()
        ActivityScenario.launch(AiTelActivity::class.java).use { scenario ->
            node("최근 AI 통화")
            scenario.onActivity { activity ->
                AiCallHistoryDialog(activity, {
                    if (lists.incrementAndGet() == 1) error("연결 끊김")
                    JSONArray().put(JSONObject("""{"callId":"first","to":"첫 통화","direction":"outbound","status":"no-answer"}"""))
                        .put(JSONObject("""{"callId":"second","from":"두 번째 통화","direction":"inbound","status":"completed","duration":31}"""))
                }, { id ->
                    check(id == "second")
                    if (details.incrementAndGet() == 1) "대화 내용 준비 중" else "상대방  오후 세 시에 가능해요."
                }).show()
            }
            node("불러오지 못했어요")
            assertTrue(node("새로고침").performAction(AccessibilityNodeInfo.ACTION_CLICK))
            node("응답 없음")
            assertTrue(node("두 번째 통화").performAction(AccessibilityNodeInfo.ACTION_CLICK))
            node("대화 내용 준비 중")
            assertTrue(node("새로고침").performAction(AccessibilityNodeInfo.ACTION_CLICK))
            node("오후 세 시에 가능해요")
            assertTrue(node("닫기").performAction(AccessibilityNodeInfo.ACTION_CLICK))
            node("두 번째 통화")
            assertEquals(2, lists.get())
            assertEquals(2, details.get())
            node("닫기").performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }
}
