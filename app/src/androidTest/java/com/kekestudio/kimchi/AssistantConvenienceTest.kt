package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssistantConvenienceTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()

    private fun visible(text: String): AccessibilityNodeInfo {
        val end = SystemClock.elapsedRealtime() + 12000
        while (SystemClock.elapsedRealtime() < end) {
            val node = inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)
                ?.firstOrNull { it.text?.toString() == text || it.contentDescription?.toString() == text }
            if (node != null) return node
            SystemClock.sleep(80)
        }
        throw AssertionError("화면에서 찾지 못함: $text")
    }

    @Test fun archiveSearchAndDateFilterOpenFromNormalTab() {
        ActivityScenario.launch(ArchiveActivity::class.java).use {
            assertTrue(visible("대화 검색").performAction(AccessibilityNodeInfo.ACTION_CLICK))
            assertTrue(visible("날짜 선택").performAction(AccessibilityNodeInfo.ACTION_CLICK))
            val dialogEnd = SystemClock.elapsedRealtime() + 6000
            var ok: AccessibilityNodeInfo? = null
            while (SystemClock.elapsedRealtime() < dialogEnd && ok == null) {
                ok = inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByViewId("android:id/button1")?.firstOrNull()
                if (ok == null) SystemClock.sleep(80)
            }
            assertTrue(requireNotNull(ok).performAction(AccessibilityNodeInfo.ACTION_CLICK))
            visible(java.time.LocalDate.now().toString() + " 해제")
            visible("닫기").performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }

    @Test fun newQueueReaderClaimsEachRequestOnlyOnce() {
        val base = inst.targetContext
        val name = "request-qa-" + java.util.UUID.randomUUID()
        val isolated = object : android.content.ContextWrapper(base) {
            override fun getSharedPreferences(ignored: String, mode: Int) = base.getSharedPreferences(name, mode)
        }
        try {
            val first = WaitingRequests(isolated)
            val task = WaitingAsk("체크리스트", true, "문서 작성", "지난 부탁")
            first.add(task)
            val resumed = WaitingRequests(isolated)
            assertEquals(task, resumed.snapshot().single())
            assertTrue(resumed.edit(task.id, "수정한 체크리스트"))
            val edited = first.snapshot().single()
            assertEquals("수정한 체크리스트", edited.message)
            assertTrue(first.begin(edited, true, 100L))
            assertFalse(resumed.begin(edited, true, 101L))
            first.release(edited.id)
            assertEquals(edited.message, resumed.interrupted().single().getString("text"))
            assertTrue(resumed.finish(edited.id))
            assertTrue(first.snapshot().isEmpty())
        } finally { base.deleteSharedPreferences(name) }
    }

    @Test fun interruptedRequestsStayInTasksAcrossRecreation() {
        val ctx = inst.targetContext
        val waiting = WaitingRequests(ctx)
        val stamp = System.currentTimeMillis()
        val samples = listOf(WaitingAsk("복구 UI 검수 A $stamp", false, null, ""), WaitingAsk("복구 UI 검수 B $stamp", false, null, ""))
        fun click(label: String) {
            var node = visible(label)
            while (!node.isClickable) node = requireNotNull(node.parent)
            assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        }
        try {
            samples.forEachIndexed { i, sample ->
                assertTrue(waiting.begin(sample, false, stamp + i))
                waiting.release(sample.id)
            }
            ActivityScenario.launch(MainActivity::class.java).use { screen ->
                repeat(2) { pass ->
                    if (pass > 0) screen.recreate()
                    screen.onActivity { a ->
                        val found = arrayListOf<android.view.View>()
                        a.window.decorView.findViewsWithText(found, "중단된 부탁", android.view.View.FIND_VIEWS_WITH_TEXT)
                        assertTrue(found.isEmpty())
                    }
                }
                click(ctx.getString(R.string.m_cd_more))
                click(ctx.getString(R.string.m_cd_tasks))
                val count = waiting.interrupted().size
                click(ctx.getString(R.string.interrupted_count, count))
                visible(samples[0].message)
                click(samples[1].message)
                click(ctx.getString(R.string.interrupted_remove))
                visible(ctx.getString(R.string.interrupted_count, count - 1))
                assertTrue(waiting.interrupted().any { it.getString("id") == samples[0].id })
                assertFalse(waiting.interrupted().any { it.getString("id") == samples[1].id })
            }
        } finally {
            samples.forEach { waiting.finish(it.id) }
        }
    }

    @Test fun clearingRecoveryOnlyRemovesListedInterruptedRequests() {
        val base = inst.targetContext
        val name = "recovery-qa-" + java.util.UUID.randomUUID()
        val isolated = object : android.content.ContextWrapper(base) {
            override fun getSharedPreferences(ignored: String, mode: Int) = base.getSharedPreferences(name, mode)
        }
        val waiting = WaitingRequests(isolated)
        val requests = (1..5).map { WaitingAsk("검수 $it", false, null, "") }
        try {
            waiting.add(requests[4])
            requests.take(4).forEachIndexed { i, item -> assertTrue(waiting.begin(item, false, i + 1L)) }
            requests.take(2).forEach { waiting.release(it.id) }
            val shown = waiting.interrupted(setOf(2L))
            assertEquals(listOf(requests[0].id), shown.map { it.getString("id") })
            waiting.release(requests[2].id)
            waiting.dismissInterrupted(listOf(requests[0].id, requests[3].id))
            assertEquals(listOf(requests[2].id), waiting.interrupted().map { it.getString("id") })
            waiting.release(requests[3].id)
            assertEquals(listOf(requests[3].id, requests[2].id), waiting.interrupted().map { it.getString("id") })
            assertEquals(listOf(requests[4]), waiting.snapshot())
        } finally {
            requests.forEach { waiting.release(it.id) }
            base.deleteSharedPreferences(name)
        }
    }

    @Test fun pauseAndResumePreserveRoutineAndSkipDeletedJobCompletion() {
        val ctx = inst.targetContext
        val name = "시험 루틴 " + System.currentTimeMillis()
        Routines.save(ctx, name, "체크리스트 보여 줘", "18:30", "매주 수요일")
        val id = requireNotNull(Routines.find(ctx, name)).getString("id")
        try {
            Routines.setPaused(ctx, id, true)
            assertTrue(requireNotNull(Routines.find(ctx, id)).getBoolean("paused"))
            Routines.setPaused(ctx, id, false)
            assertFalse(requireNotNull(Routines.find(ctx, id)).getBoolean("paused"))
        } finally { Routines.delete(ctx, id) }
        Routines.completed(ctx, id)
        assertNull(Routines.find(ctx, id))
    }
}
