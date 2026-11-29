package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kekestudio.kimchi.meeting.MeetingActivity
import com.kekestudio.kimchi.meeting.MeetingNotes
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 회의록 화면: 요약 칸·날짜별 카드·찾기, 회의 하나의 세 탭(회의록 · 받아쓰기 · 화자). 시험용 회의 두 건은 끝나면 지운다 */
@RunWith(AndroidJUnit4::class)
class MeetingScreenTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val ids = listOf("t_weekly", "t_design")

    @Before fun seed() {
        val now = System.currentTimeMillis()
        val lines = listOf(MeetingNotes.Line("A", 0.0, 62.0, "다음 주 금요일에 시연하죠."), MeetingNotes.Line("B", 62.0, 95.0, "예약 화면은 수요일까지 끝낼게요."),
            MeetingNotes.Line("C", 95.0, 120.0, "문구는 제가 목요일에 검수할게요."), MeetingNotes.Line("A", 120.0, 150.0, "좋습니다. 그렇게 갑시다."))
        val minutes = "# 주간 회의\n- 11월 20일 · 김부장, 유나, 박대리\n## 요약\n다음 주 금요일 시연으로 정하고 예약 화면과 문구 검수 일정을 나눴다.\n## 결정한 것\n- 시연은 다음 주 금요일\n- 예약 화면을 먼저 끝낸다\n## 할 일\n- [ ] (유나) 예약 화면 · 수요일\n- [ ] (박대리) 문구 검수 · 목요일\n- [ ] (김부장) 시연 준비 · 금요일\n## 주요 발언\n- 김부장: 다음 주 금요일에 시연하죠."
        MeetingNotes.save(ctx, MeetingNotes.Meeting(ids[0], now - 3_600_000L, 2832, "주간 회의", mapOf("A" to "김부장", "B" to "유나", "C" to "박대리"), lines, minutes = minutes))
        MeetingNotes.save(ctx, MeetingNotes.Meeting(ids[1], now - 86_400_000L - 7_200_000L, 905, "디자인 검토", mapOf("A" to "유나"), lines.take(2),
            minutes = "# 디자인 검토\n## 요약\n메뉴 화면 배치를 확인했다.\n## 할 일\n- [ ] (유나) 아이콘 정리"))
    }
    @After fun clean() { ids.forEach { MeetingNotes.delete(ctx, it) } }

    private fun find(text: String, wait: Long = 10000): AccessibilityNodeInfo? {
        val end = SystemClock.elapsedRealtime() + wait
        while (SystemClock.elapsedRealtime() < end) {
            inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)?.firstOrNull { it.text?.toString() == text || it.contentDescription?.toString() == text }?.let { return it }
            SystemClock.sleep(120)
        }
        return null
    }
    private fun visible(text: String) = find(text) ?: throw AssertionError("화면에서 찾지 못함: $text")
    /** 같은 글자가 여러 곳에 있으면(요약 칸의 "전체"와 보기 단추 "전체") 누를 수 있는 쪽을 누른다 */
    private fun tap(text: String) {
        visible(text)
        val hits = inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text).orEmpty().filter { it.text?.toString() == text || it.contentDescription?.toString() == text }
        val target = hits.firstNotNullOfOrNull { n -> var b: AccessibilityNodeInfo? = n; while (b != null && !b.isClickable) b = b.parent; b }
        assertTrue("누를 수 없음: $text", requireNotNull(target).performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }
    private fun shot(name: String) { SystemClock.sleep(600); val bmp = inst.uiAutomation.takeScreenshot() ?: return
        java.io.File(ctx.getExternalFilesDir(null), name).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun listAndDetailTabs() {
        assertEquals(listOf("요약", "결정한 것", "할 일", "주요 발언"), MeetingNotes.sections(MeetingNotes.get(ctx, ids[0])!!.minutes).map { it.first })
        assertEquals(2, MeetingNotes.items(MeetingNotes.get(ctx, ids[0])!!.minutes, MeetingNotes.DECIDED)); assertEquals(3, MeetingNotes.items(MeetingNotes.get(ctx, ids[0])!!.minutes, MeetingNotes.TODO))
        ActivityScenario.launch(MeetingActivity::class.java).use {
            visible("회의록"); visible("녹음 시작"); visible("주간 회의"); visible("디자인 검토"); visible("결정 2"); visible("할 일 3"); visible("어제 · 1건"); shot("d-meet-list.png")
            // 이번 주 보기에서도 둘 다 보이고, 노션에 저장된 것만 보면 없다
            tap("노션에 저장됨"); visible("맞는 회의가 없어요"); tap("전체"); visible("주간 회의")
            // 회의 하나: 요약 칸과 세 탭
            tap("주간 회의"); visible("길이 47:12"); visible("결정 2"); visible("할 일 3"); visible("결정한 것"); shot("d-meet-minutes.png")
            tap("받아쓰기"); visible("예약 화면은 수요일까지 끝낼게요."); assertNull("받아쓰기 탭에 회의록이 섞임", find("결정한 것", 800)); shot("d-meet-script.png")
            tap("화자"); visible("김부장"); visible("유나"); visible("박대리"); visible("발언 2번"); shot("d-meet-people.png")
        }
    }
}
