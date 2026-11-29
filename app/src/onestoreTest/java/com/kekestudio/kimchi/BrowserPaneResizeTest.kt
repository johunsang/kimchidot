package com.kekestudio.kimchi

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 아래 브라우저 창 크기 조절: 손잡이를 끌면 커지고, 크게 단추를 누르면 화면 거의 전부가 된다(2026-11-26 테스터 요청) */
@RunWith(AndroidJUnit4::class)
class BrowserPaneResizeTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun nodes(desc: String): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>(); val q = ArrayDeque(listOfNotNull(inst.uiAutomation.rootInActiveWindow))
        while (q.isNotEmpty()) { val x = q.removeFirst(); if (x.contentDescription?.toString() == desc && x.isVisibleToUser) out.add(x); for (i in 0 until x.childCount) x.getChild(i)?.let { q.add(it) } }
        return out
    }
    private fun wait(desc: String, ms: Long = 8000): List<AccessibilityNodeInfo> { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { nodes(desc).takeIf { it.isNotEmpty() }?.let { return it }; Thread.sleep(400) }; return emptyList() }
    private fun bounds(n: AccessibilityNodeInfo) = Rect().also { n.getBoundsInScreen(it) }
    private fun gripTop(): Int = bounds(nodes(ctx.getString(R.string.m_cd_resize)).first { !it.isClickable || bounds(it).width() > 400 }).top
    private fun drag(x: Float, y0: Float, y1: Float) {
        val t0 = SystemClock.uptimeMillis()
        fun ev(a: Int, y: Float, t: Long) = MotionEvent.obtain(t0, t, a, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }.also { inst.uiAutomation.injectInputEvent(it, true); it.recycle() }
        ev(MotionEvent.ACTION_DOWN, y0, t0)
        for (k in 1..12) { ev(MotionEvent.ACTION_MOVE, y0 + (y1 - y0) * k / 12f, t0 + k * 25L); Thread.sleep(25) }
        ev(MotionEvent.ACTION_UP, y1, t0 + 340)
    }

    @Test fun resize() {
        val sp = ctx.getSharedPreferences("kimchi_prefs", android.content.Context.MODE_PRIVATE)
        val before = sp.getFloat("browser_pane_frac", 0f)
        val act = inst.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            Thread.sleep(2500)
            if (nodes(ctx.getString(R.string.m_cd_resize)).isEmpty()) {
                val tab = wait(ctx.getString(R.string.m_tab_browser)).firstOrNull(); assertTrue("브라우저 단추가 없음", tab != null)
                var n: AccessibilityNodeInfo? = tab; while (n != null && !n.isClickable) n = n.parent; n!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            assertTrue("손잡이가 안 보임", wait(ctx.getString(R.string.m_cd_resize)).isNotEmpty()); Thread.sleep(1200)
            val top0 = gripTop()
            val g = bounds(nodes(ctx.getString(R.string.m_cd_resize)).first { bounds(it).width() > 400 })
            drag(g.exactCenterX(), g.exactCenterY(), g.exactCenterY() - 500f); Thread.sleep(900)
            val top1 = gripTop()
            Log.i("PaneResize", "drag: top $top0 -> $top1 saved=${sp.getFloat("browser_pane_frac", 0f)}")
            assertTrue("끌어도 창이 커지지 않음($top0 -> $top1)", top1 < top0 - 300)
            val btn = nodes(ctx.getString(R.string.m_cd_resize)).first { it.isClickable && bounds(it).width() < 400 }
            btn.performAction(AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(900)
            val top2 = gripTop(); val screen = ctx.resources.displayMetrics.heightPixels
            Log.i("PaneResize", "big: top $top1 -> $top2 screen=$screen")
            assertTrue("크게를 눌러도 화면 대부분을 쓰지 않음", top2 < screen * 0.30)
            nodes(ctx.getString(R.string.m_cd_resize)).first { it.isClickable && bounds(it).width() < 400 }.performAction(AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(900)
            val top3 = gripTop(); Log.i("PaneResize", "back: $top3"); assertTrue("다시 눌러도 맞춘 크기로 돌아오지 않음", kotlin.math.abs(top3 - top1) < 40)
        } finally { sp.edit().putFloat("browser_pane_frac", before).apply(); act.finish() }
    }
}
