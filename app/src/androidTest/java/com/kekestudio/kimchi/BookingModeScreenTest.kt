package com.kekestudio.kimchi

import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 예약 모드 화면: 전화·문자 예약이 구분돼 보이고, 문자 시험이 보내지 않고 답장을 만든다 */
@RunWith(AndroidJUnit4::class)
class BookingModeScreenTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun find(text: String, wait: Long = 12000, part: Boolean = false): AccessibilityNodeInfo? {
        val end = SystemClock.elapsedRealtime() + wait
        while (SystemClock.elapsedRealtime() < end) {
            val node = inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)?.firstOrNull { part || it.text?.toString() == text || it.contentDescription?.toString() == text }
            if (node != null) return node
            SystemClock.sleep(100)
        }
        return null
    }
    private fun visible(text: String, part: Boolean = false) = find(text, part = part) ?: throw AssertionError("화면에서 찾지 못함: $text")

    @Test fun showsCallAndTextBookingsAndPreviewsReply() {
        val ctx = inst.targetContext
        val preset = Shop.PRESETS.first { it.kind == "미용실" }
        Shop.saveProfile(ctx, Shop.profile(ctx).put("on", true).put("name", "봄미용실").put("kind", preset.kind).put("slot", preset.slot).put("cap", preset.cap).put("menu", preset.menu)
            .put("open", "10:00").put("close", "20:00"))
        Shop.saveBookings(ctx, org.json.JSONArray())
        Shop.add(ctx, "01055557777", "박지수", Shop.dayPlus(1), "14:00", 1, "커트", "전화", "req")
        Shop.add(ctx, "01033334444", "이하나", Shop.dayPlus(1), "16:00", 1, "펌", "", "ok")
        ActivityScenario.launch(ShopActivity::class.java).use {
            visible("예약 모드"); visible("확정 대기 박지수")
            var dcell: AccessibilityNodeInfo? = visible("${Shop.dayWord(Shop.dayPlus(1))} 2건"); while (dcell != null && !dcell.isClickable) dcell = dcell.parent
            assertTrue(requireNotNull(dcell).performAction(AccessibilityNodeInfo.ACTION_CLICK))
            visible("14:00 · 박지수 · 커트 · 📞 전화 · 확정 전"); visible("16:00 · 이하나 · 펌 · 💬 문자")
            SystemClock.sleep(1500)
            var t: AccessibilityNodeInfo? = visible("받기 설정"); while (t != null && !t.isClickable) t = t.parent
            assertTrue(requireNotNull(t).performAction(AccessibilityNodeInfo.ACTION_CLICK)); visible("전화 예약 받기"); SystemClock.sleep(800)
            fun firstEdit(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
                if (n == null) return null
                if (n.className?.toString() == "android.widget.EditText") return n
                for (i in 0 until n.childCount) firstEdit(n.getChild(i))?.let { return it }
                return null
            }
            val input = requireNotNull(firstEdit(inst.uiAutomation.rootInActiveWindow)) { "문자 시험 칸이 없음" }
            assertTrue(input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "내일 오후 2시 커트 예약 되나요?") }))
            var b: AccessibilityNodeInfo? = visible("답장 미리 보기"); while (b != null && !b.isClickable) b = b.parent
            assertTrue(requireNotNull(b).performAction(AccessibilityNodeInfo.ACTION_CLICK))
            // 내일 14:00 은 이미 찼으니 다른 시간을 권해야 한다
            assertNotNull("찬 시간에 대안을 권하지 않음", find("예약이 찼습니다", 40000, part = true))
            SystemClock.sleep(4000)
        }
    }

    @Test fun opensFromMainMenu() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val end = SystemClock.elapsedRealtime() + 12000
            var tab: AccessibilityNodeInfo? = null
            while (tab == null && SystemClock.elapsedRealtime() < end) {
                tab = inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText("예약 모드")?.firstOrNull { it.contentDescription?.toString() == "예약 모드" && it.isClickable }
                if (tab == null) SystemClock.sleep(100)
            }
            SystemClock.sleep(2500)
            assertTrue("아래 메뉴에 예약 모드가 없음", requireNotNull(tab).performAction(AccessibilityNodeInfo.ACTION_CLICK))
            tap("받기 설정"); visible("전화 예약 받기"); visible("문자 예약 받기"); visible("자동 응대")
            SystemClock.sleep(3000)
        }
    }

    private fun tap(text: String) { var b: AccessibilityNodeInfo? = visible(text); while (b != null && !b.isClickable) b = b.parent; assertTrue(requireNotNull(b).performAction(AccessibilityNodeInfo.ACTION_CLICK)) }
    private fun shot(name: String) {
        val bmp = inst.uiAutomation.takeScreenshot() ?: return
        java.io.File(inst.targetContext.getExternalFilesDir(null), name).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 세부 업종을 고르고, 주소·오는 방법이 확정 문자에 붙는다 */
    @Test fun picksDetailedKindAndTellsAddress() {
        val ctx = inst.targetContext
        val preset = Shop.PRESETS.first { it.kind == "미용실" }
        Shop.saveProfile(ctx, org.json.JSONObject().put("on", true).put("name", "봄미용실").put("kind", preset.kind).put("slot", preset.slot).put("cap", preset.cap).put("menu", preset.menu)
            .put("open", "10:00").put("close", "20:00").put("addr", "서울 마포구 양화로 100, 2층").put("way", "2호선 홍대입구역 9번 출구에서 걸어서 3분"))
        Shop.saveBookings(ctx, org.json.JSONArray())
        assertTrue(Shop.PRESETS.size >= 40); assertTrue(Shop.place(Shop.profile(ctx)).contains("오시는 길: 2호선"))
        ActivityScenario.launch(ShopActivity::class.java).use {
            visible("예약 모드"); tap("가게 정보")
            fun scroller(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
                if (n == null) return null
                if (n.isScrollable) return n
                for (i in 0 until n.childCount) scroller(n.getChild(i))?.let { return it }
                return null
            }
            SystemClock.sleep(500)
            visible("미용·뷰티"); visible("바버샵"); visible("주소"); visible("서울 마포구 양화로 100, 2층")
            SystemClock.sleep(800); shot("booking-kind-1.png")
            tap("음식점"); visible("일식·오마카세"); tap("일식·오마카세")
            SystemClock.sleep(1200); shot("booking-kind-2.png")
            assertEquals("일식·오마카세", Shop.profile(ctx).optString("kind"))
            assertTrue(Shop.profile(ctx).optString("menu").contains("오마카세")); assertTrue(Shop.needsPeople(Shop.profile(ctx)))
        }
        // 새 예약 확정 문자에 주소·오는 방법이 붙는다
        val p = Shop.profile(ctx)
        val d = Shop.decide(p, emptyList(), "01011112222", Shop.Ask("book", Shop.dayPlus(1), "18:00", 2, "", "김손님", "", "내일 오후 6시 2명 예약되었습니다."), Shop.dayPlus(0), 600)
        assertEquals("book", d.act); assertTrue(d.reply, d.reply.contains("주소: 서울 마포구") && d.reply.contains("오시는 길: 2호선"))
    }

    /** 메뉴 화면: 회의록·한국 생활(외국인)·보관함·나의 김치닷이 묶여 있고, 한국 생활이 열린다 */
    @Test fun menuGroupsFeatures() {
        ActivityScenario.launch(MenuActivity::class.java).use {
            visible("메뉴"); visible("예약 모드"); visible("회의록"); visible("한국 생활 · 외국인 전용"); visible("보관함"); visible("나의 김치닷")
            SystemClock.sleep(800); shot("menu-1.png")
            tap("한국 생활 · 외국인 전용")
            visible("English"); visible("简体中文"); visible("한국어로 대신 전화하기"); visible("한국어로 예약 잡기"); visible("한국어 문자 보내기")
            SystemClock.sleep(800); shot("menu-2.png")
        }
    }
}
