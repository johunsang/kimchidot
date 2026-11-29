package com.kekestudio.kimchi

import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 메뉴 > 정부·공공 정보 출처 화면, 예약 모드 받기 설정의 문자 경고가 실제 화면에 보이는지(스토어 빌드) */
@RunWith(AndroidJUnit4::class)
class StoreSourcesScreenTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun find(t: String, ms: Long = 8000): AccessibilityNodeInfo? {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(t)?.firstOrNull { it.isVisibleToUser }?.let { return it }
            Thread.sleep(400)
        }
        return null
    }
    private fun tap(t: String) { var n = find(t); while (n != null && !n.isClickable) n = n.parent; assertTrue("누를 수 없음: $t", n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) }

    @Test fun a_sources() {
        val act = inst.startActivitySync(Intent(ctx, MyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            var row = find(ctx.getString(R.string.m_my_sources), 2500); var n = 0
            while (row == null && n++ < 8) {
                var sc = inst.uiAutomation.rootInActiveWindow; val q = ArrayDeque(listOfNotNull(sc)); sc = null
                while (q.isNotEmpty()) { val x = q.removeFirst(); if (x.isScrollable) { sc = x; break }; for (i in 0 until x.childCount) x.getChild(i)?.let { q.add(it) } }
                sc?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD); row = find(ctx.getString(R.string.m_my_sources), 1500)
            }
            assertTrue("메뉴에 정보 출처가 없음", row != null)
            tap(ctx.getString(R.string.m_my_sources))
            assertTrue("정부24 줄이 없음", find("정부24") != null); assertTrue("gov.kr 주소가 없음", find("www.gov.kr") != null)
            assertTrue("정부 기관 아님 안내가 없음", find(ctx.getString(R.string.m_my_sources_note)) != null)
            Log.i("SrcScreen", "sources ok")
        } finally { act.finish() }
    }

    @Test fun b_bookingWarning() {
        val before = Shop.profile(ctx).toString()
        Shop.saveProfile(ctx, org.json.JSONObject(before).put("on", true).put("sms", true))
        val act = inst.startActivitySync(Intent(ctx, ShopActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            tap("받기 설정"); assertTrue(find("문자 예약 받기") != null)
            val granted = listOf(android.Manifest.permission.RECEIVE_SMS, android.Manifest.permission.SEND_SMS, android.Manifest.permission.READ_SMS).all { ctx.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }
            val ready = Sms.allowed(ctx) && granted
            val warn = find("문자 예약을 받을 수 있어요", 2500) != null
            Log.i("SrcScreen", "assistant=${Sms.isAssistant(ctx)} granted=$granted warn=$warn")
            assertTrue("문자를 못 받는 상태인데 경고가 없거나, 받을 수 있는데 경고가 있음", warn == !ready)
        } finally { act.finish(); ctx.getSharedPreferences("kimchi_prefs", android.content.Context.MODE_PRIVATE).edit().putString("shop_profile", before).apply() }
    }
}
