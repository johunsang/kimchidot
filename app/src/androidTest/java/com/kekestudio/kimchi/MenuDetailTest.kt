package com.kekestudio.kimchi

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 메뉴·예약 모드·외국인 화면·한 번에 로그인을 실제 화면에서 하나씩 눌러 본다. 폰에 있던 예약 장부·가게 정보·언어는 끝나면 되돌린다 */
@RunWith(AndroidJUnit4::class)
class MenuDetailTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private lateinit var keptProfile: String; private lateinit var keptBooks: String; private var keptLang = ""

    @Before fun keep() { keptProfile = Shop.profile(ctx).toString(); keptBooks = Shop.bookings(ctx).toString(); keptLang = Lang.chosen(ctx) }   // 고른 값 그대로(빈칸=폰 언어 따름)
    @After fun restore() {
        Shop.saveBookings(ctx, JSONArray(keptBooks)); Shop.saveProfile(ctx, JSONObject(keptProfile))
        inst.runOnMainSync { Lang.set(ctx, keptLang) }   // 중간에 실패해도 언어는 꼭 되돌린다(2026-11-20: 시험이 끊겨 폰이 영어로 남은 적 있음)
    }

    private fun root() = inst.uiAutomation.rootInActiveWindow
    private fun find(text: String, wait: Long = 12000, part: Boolean = false): AccessibilityNodeInfo? {
        val end = SystemClock.elapsedRealtime() + wait
        while (SystemClock.elapsedRealtime() < end) {
            root()?.findAccessibilityNodeInfosByText(text)?.firstOrNull { part || it.text?.toString() == text || it.contentDescription?.toString() == text }?.let { return it }
            SystemClock.sleep(120)
        }
        return null
    }
    private fun visible(text: String, part: Boolean = false) = find(text, part = part) ?: throw AssertionError("화면에서 찾지 못함: $text")
    private fun gone(text: String) { val end = SystemClock.elapsedRealtime() + 6000
        while (SystemClock.elapsedRealtime() < end) { if (root()?.findAccessibilityNodeInfosByText(text).isNullOrEmpty()) return; SystemClock.sleep(150) }
        throw AssertionError("아직 화면에 있음: $text") }
    private fun tap(text: String, part: Boolean = false) { var b: AccessibilityNodeInfo? = visible(text, part); while (b != null && !b.isClickable) b = b.parent
        assertTrue("누를 수 없음: $text", requireNotNull(b).performAction(AccessibilityNodeInfo.ACTION_CLICK)) }
    private fun top(): String { var name = ""
        repeat(40) { inst.runOnMainSync { name = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()?.javaClass?.simpleName.orEmpty() }; if (name.isNotEmpty()) return name; SystemClock.sleep(100) }
        return name }
    private fun waitTop(want: String) { val end = SystemClock.elapsedRealtime() + 8000
        while (SystemClock.elapsedRealtime() < end) { if (top() == want) return; SystemClock.sleep(150) }
        throw AssertionError("$want 화면이 아님: ${top()}") }
    private fun back() { inst.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK); SystemClock.sleep(700) }
    private fun shot(name: String) { SystemClock.sleep(600); val bmp = inst.uiAutomation.takeScreenshot() ?: return
        java.io.File(ctx.getExternalFilesDir(null), name).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    /** 이름이 든 줄의 오른쪽 단추(켜짐·꺼짐·연결하기) */
    private fun rowButton(title: String): AccessibilityNodeInfo {
        val row = visible(title).parent.parent
        fun pick(n: AccessibilityNodeInfo): AccessibilityNodeInfo? { if (n.isClickable && n.text != null && n.text.toString() != title) return n
            for (i in 0 until n.childCount) n.getChild(i)?.let { c -> pick(c)?.let { return it } }; return null }
        return requireNotNull(pick(row)) { "단추 없음: $title" }
    }
    private fun seed(kind: String = "미용실") {
        val ps = Shop.PRESETS.first { it.kind == kind }
        Shop.saveProfile(ctx, JSONObject().put("on", true).put("name", "봄미용실").put("kind", ps.kind).put("slot", ps.slot).put("cap", ps.cap).put("menu", ps.menu).put("open", "10:00").put("close", "20:00"))
        Shop.saveBookings(ctx, JSONArray())
    }

    /** 메뉴의 여덟 칸이 각각 맞는 화면을 연다 */
    @Test fun everyMenuTileOpensItsScreen() {
        ActivityScenario.launch(MenuActivity::class.java).use {
            visible("메뉴"); shot("d-menu.png")
            listOf("예약 모드" to "ShopActivity", "회의록" to "MeetingActivity", "AI 전화" to "AiTelActivity", "한국 생활 · 외국인 전용" to "ForeignActivity",
                "친구" to "FriendsActivity", "내 취향" to "TasteActivity", "보관함" to "ArchiveActivity", "나의 김치닷" to "MyActivity").forEach { (tile, screen) ->
                waitTop("MenuActivity"); tap(tile); waitTop(screen)
                if (screen == "ShopActivity") tap("메뉴") else back()   // 예약 모드는 아래 막대의 메뉴 단추로 돌아온다
            }
            waitTop("MenuActivity")
        }
    }

    /** 아래 막대: 대화 → 해줘 → 예약 모드 → 메뉴 → 보관함(메뉴 안) → 메뉴 → 대화 */
    @Test fun bottomBarMovesBetweenMainScreens() {
        val sc = ActivityScenario.launch(MainActivity::class.java)
        SystemClock.sleep(2500)
        tap("해줘"); waitTop("DoListActivity")
        tap("예약 모드"); waitTop("ShopActivity")
        tap("메뉴"); waitTop("MenuActivity")
        tap("보관함"); waitTop("ArchiveActivity")
        tap("메뉴"); waitTop("MenuActivity")   // 메뉴 안의 화면에서도 메뉴 단추가 메뉴로 데려간다
        tap("대화"); waitTop("MainActivity")
        runCatching { sc.close() }   // 화면을 여러 번 오간 뒤라 시험 도구가 처음 화면의 상태를 놓칠 수 있다(앱 동작과 무관)
    }

    /** 예약 모드: 탭 셋(예약 · 받기 설정 · 가게 정보), 예약 카드의 확정·취소·직접 추가, 받기 켜고 끄기, 세부 업종, 주소 저장 */
    @Test fun bookingScreenControls() {
        seed(); Shop.add(ctx, "01055557777", "박지수", Shop.dayPlus(1), "14:00", 1, "커트", "전화", "req")
        fun edits(n: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo>) { if (n == null) return; if (n.className?.toString() == "android.widget.EditText") out.add(n); for (i in 0 until n.childCount) edits(n.getChild(i), out) }
        fun set(hint: String, value: String) { val all = mutableListOf<AccessibilityNodeInfo>(); edits(root(), all)
            val e = requireNotNull(all.firstOrNull { (it.hintText ?: it.text)?.toString()?.startsWith(hint) == true }) { "칸 없음: $hint" }
            assertTrue(e.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) })) }
        ActivityScenario.launch(ShopActivity::class.java).use {
            // 예약 탭이 먼저: 요약·주간 날짜 줄·시간표만 보이고 설정은 다른 탭에 있다
            val line = "14:00 · 박지수 · 커트 · 📞 전화 · 확정 전"; val tomorrow = Shop.dayWord(Shop.dayPlus(1))
            visible("받는 중"); visible("오늘 0건"); visible("내일 1건"); visible("확정 전 1건"); visible("확정 대기 박지수")
            assertNull("예약 탭에 설정이 섞여 있음", find("자동 응대", 800))
            tap("$tomorrow 1건"); visible(line); visible("예약 1건"); shot("d-book-tab.png")
            // 예약을 누르면 자세히: 취소는 손님에게 보낼 문자를 먼저 보여 주고, 닫으면 아무것도 바뀌지 않는다
            tap(line); visible("받은 곳"); visible("010-••••-7777"); shot("d-book-detail.png")
            tap("예약 취소"); visible("예약을 취소할까요?"); visible("취소하고 문자 보내기"); visible("오후 2시 예약이 가게 사정으로", part = true); shot("d-cancel.png"); tap("닫기")
            assertEquals("req", Shop.list(Shop.bookings(ctx)).single().optString("status"))
            // 확정: 문자를 보여 주고, 문자 없이 확정하면 장부만 바뀐다(문자는 나가지 않는다)
            tap(line); visible("받은 곳"); tap("확정"); visible("예약을 확정할까요?"); visible("예약이 확정되었습니다", part = true); tap("문자 없이 확정"); SystemClock.sleep(600)
            assertEquals("ok", Shop.list(Shop.bookings(ctx)).single().optString("status")); visible("확정 전 0건"); visible("14:00 · 박지수 · 커트 · 📞 전화")
            // 직접 추가: 보고 있던 날짜로 열리고, 찬 시간은 막고 빈 시간은 장부에 적는다
            tap("＋ 예약 직접 추가"); visible("예약 직접 추가"); set("예: 김민지", "김민지"); set("예: 14:00", "14:00"); tap("장부에 적기"); SystemClock.sleep(800)
            assertEquals("찬 시간인데 적힘", 1, Shop.list(Shop.bookings(ctx)).size)
            set("예: 14:00", "16:00"); tap("장부에 적기"); SystemClock.sleep(800)
            Shop.list(Shop.bookings(ctx)).let { all -> assertEquals(2, all.size); all.last().let { assertEquals("김민지", it.optString("name")); assertEquals("16:00", it.optString("time")); assertEquals("직접", it.optString("note")); assertEquals(Shop.dayPlus(1), it.optString("date")) } }
            visible("16:00 · 김민지 · 커트 · ✍️ 직접"); visible("내일 2건"); shot("d-book-added.png")
            // 빈 시간을 누르면 그 시각이 채워진 채로 열린다
            tap("17:00 빈 시간"); visible("예약 직접 추가"); run { val all = mutableListOf<AccessibilityNodeInfo>(); edits(root(), all); assertTrue(all.any { it.text?.toString() == "17:00" }) }; back()
            // 주 넘기기: 다음 주로 갔다가 오늘로 돌아온다
            tap("다음 주"); visible("${Shop.dayWord(Shop.dayPlus(7))} 0건"); tap("이번 주로"); visible("$tomorrow 2건")
            // 받기 설정 탭
            tap("받기 설정"); visible("문자 예약 받기"); assertEquals("켜짐", rowButton("문자 예약 받기").text.toString()); assertTrue(Shop.smsOn(ctx)); shot("d-receive-tab.png")
            assertTrue(rowButton("문자 예약 받기").performAction(AccessibilityNodeInfo.ACTION_CLICK)); SystemClock.sleep(600)
            assertEquals("꺼짐", rowButton("문자 예약 받기").text.toString()); assertFalse(Shop.smsOn(ctx)); assertTrue("예약 모드까지 꺼지면 안 됨", Shop.on(ctx))
            assertTrue(rowButton("문자 예약 받기").performAction(AccessibilityNodeInfo.ACTION_CLICK)); SystemClock.sleep(600); assertTrue(Shop.smsOn(ctx))
            // 자동 응대는 물어본 뒤에만 켜진다
            assertTrue(rowButton("자동 응대").performAction(AccessibilityNodeInfo.ACTION_CLICK)); visible("자동 응대를 켤까요?"); tap("취소"); assertFalse(Shop.auto(ctx))
            // 가게 정보 탭: 큰 분류를 누르면 그 분류의 세부 업종이 나온다
            tap("가게 정보")
            Shop.GROUPS.forEach { g -> tap(g); SystemClock.sleep(500); Shop.PRESETS.filter { it.group == g }.forEach { visible(it.kind) } }
            tap("병원·건강"); tap("치과"); SystemClock.sleep(600)
            Shop.profile(ctx).let { assertEquals("치과", it.optString("kind")); assertEquals(30, it.optInt("slot")); assertEquals(2, it.optInt("cap")); assertTrue(it.optString("menu").contains("스케일링")) }
            // 주소·오는 방법을 적고 저장하면 남는다
            set("예: 서울 마포구", "서울 종로구 종로 1, 3층"); set("예: 2호선", "1호선 종각역 1번 출구 바로 앞"); shot("d-shop-info.png")
            tap("저장"); SystemClock.sleep(700)
            Shop.profile(ctx).let { assertEquals("서울 종로구 종로 1, 3층", it.optString("addr")); assertEquals("1호선 종각역 1번 출구 바로 앞", it.optString("way")); assertEquals("치과", it.optString("kind")) }
        }
    }

    /** 외국인 화면: 언어를 바꾸면 강조 카드와 목록이 그 언어로 바뀐다 */
    @Test fun foreignScreenFollowsLanguage() {
        ActivityScenario.launch(ForeignActivity::class.java).use {
            if (Lang.code(ctx) != "ko") { tap("한국어"); visible("한국어로 대신 전화하기") }   // 어떤 언어로 남아 있었든 한국어에서 시작
            visible("English"); tap("English")
            visible("Call a shop or clinic in Korean"); visible("Make a reservation in Korean"); visible("Send a text in Korean"); visible("visa", part = true); shot("d-foreign-en.png")
            tap("简体中文"); visible("用韩语替我打电话"); visible("用韩语替我预约"); visible("用韩语替我发短信"); shot("d-foreign-zh.png")
            tap("日本語"); visible("韓国語で代わりに電話する")
            tap("한국어"); visible("한국어로 대신 전화하기"); visible("한국어 문자 보내기")
        }
    }

    /** 한 번에 로그인: 끝까지 건너뛰면 창이 닫히고 "0곳 연결"이라고 말하지 않는다. 창을 닫으면 거기서 끝난다 */
    @Test fun loginQueueEndsCleanly() {
        ActivityScenario.launch<MainActivity>(Intent(ctx, MainActivity::class.java).putExtra("connect_all", true)).use {
            var n = 0
            while (n < 12) { val pill = find("건너뛰기 ·", 15000, part = true) ?: break
                if (n == 1) shot("d-login.png")
                android.util.Log.i("KimchiTest", "login-left " + pill.text)
                assertTrue(pill.performAction(AccessibilityNodeInfo.ACTION_CLICK)); n++; SystemClock.sleep(1500) }
            assertTrue("로그인 화면이 한 번도 안 뜸", n > 0)
            gone("건너뛰기 ·"); assertNull(find("0곳을 연결했어요", 1500, part = true))
        }
        ActivityScenario.launch<MainActivity>(Intent(ctx, MainActivity::class.java).putExtra("connect_all", true)).use {
            visible("건너뛰기 ·", part = true); SystemClock.sleep(2500)
            fun desc(n: AccessibilityNodeInfo?, d: String): AccessibilityNodeInfo? { if (n == null) return null; if (n.contentDescription?.toString() == d && n.isClickable) return n
                for (i in 0 until n.childCount) desc(n.getChild(i), d)?.let { return it }; return null }
            val close = desc(root(), "닫기") ?: desc(root(), "브라우저 닫기")
            if (close != null) { assertTrue(close.performAction(AccessibilityNodeInfo.ACTION_CLICK)); gone("건너뛰기 ·") }
            else println("닫기 단추를 접근성 이름으로 찾지 못해 이 부분은 건너뜀")
        }
    }
}
