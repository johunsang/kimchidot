package com.kekestudio.kimchi

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Called in separate instrumentation processes with am force-stop between seed and recover. */
@RunWith(AndroidJUnit4::class)
class ReservationRestartTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val prefs = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private val marker = "kimchi-qa-restart-no-radio"
    private fun withoutFixture() = ReserveCampaign.all(ctx).filter { it.optString("id") != marker }
    @Test fun prepare() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("restartPhase") == "prepare")
        val waiting = WaitingRequests(ctx)
        waiting.finish(marker)
        assertTrue(waiting.begin(WaitingAsk("복구 시험 가게 변경", false, null, "", marker), false, 100L))
        waiting.checkpoint(marker, "변경 문자 회신 대기")
        val p = JSONObject().put("number", "01000000088").put("name", "복구 시험 가게")
            .put("status", "예약 확인").put("winner", true).put("manual", true).put("rev", 11)
        val c = JSONObject().put("id", marker).put("goal", "복구 시험").put("places", JSONArray().put(p))
        assertTrue(prefs.edit().putString("reserve_campaigns", JSONArray(withoutFixture() + c).toString()).commit())
        var sends = 0
        ReserveCampaign.act(ctx, marker, "01000000088", 11, "변경", "토요일 오후 3시") { _, _, _ -> sends++ }
        assertEquals(1, sends)
    }
    @Test fun recover() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("restartPhase") == "recover")
        val seeded = ReserveCampaign.all(ctx).any { it.optString("id") == marker }
        org.junit.Assume.assumeTrue("prepare must be run before the force-stop check", seeded)
        try {
            val interrupted = WaitingRequests(ctx).interrupted().single { it.getString("id") == marker }
            assertEquals("변경 문자 회신 대기", interrupted.getString("step"))
            ActivityScenario.launch(ReservationActivity::class.java).use {
                inst.waitForIdleSync()
                assertTrue(inst.uiAutomation.rootInActiveWindow.findAccessibilityNodeInfosByText("복구 시험 가게 · 변경 답장 대기").isNotEmpty())
                assertTrue(inst.uiAutomation.rootInActiveWindow.findAccessibilityNodeInfosByText("토요일 오후 3시").isNotEmpty())
            }
            val p = ReserveCampaign.all(ctx).single { it.getString("id") == marker }.getJSONArray("places").getJSONObject(0)
            assertEquals(12, p.getInt("rev"))
            assertEquals("변경", p.getString("pending"))
        } finally { WaitingRequests(ctx).finish(marker); prefs.edit().putString("reserve_campaigns", JSONArray(withoutFixture()).toString()).commit() }
    }
}
