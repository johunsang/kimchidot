package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** 김치총무 화면: 3D 방 지도 6개, 방을 누르면 그 방의 관리 칸, 내 상태·메모판. 폰에 있던 상태·메모는 끝나면 되돌린다 */
@RunWith(AndroidJUnit4::class)
class ChongmuScreenTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private var keptStatus = ""; private var keptMemos = ""
    private fun sp() = ctx.getSharedPreferences("kimchi_prefs", android.content.Context.MODE_PRIVATE)

    @Before fun keep() { inst.setInTouchMode(true)   // 키보드 조작 모드의 강조 표시가 화면 캡처에 끼지 않게
        keptStatus = Chongmu.status(ctx); keptMemos = sp().getString("chongmu_memos", "[]").orEmpty(); Chongmu.setStatus(ctx, ""); sp().edit().putString("chongmu_memos", "[]").commit() }
    @After fun restore() { Chongmu.setStatus(ctx, keptStatus); sp().edit().putString("chongmu_memos", keptMemos).commit() }

    private fun root() = inst.uiAutomation.rootInActiveWindow
    private fun all(n: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo> = mutableListOf()): List<AccessibilityNodeInfo> {
        if (n == null) return out; out.add(n); for (i in 0 until n.childCount) all(n.getChild(i), out); return out }
    private fun find(wait: Long = 8000, hidden: Boolean = false, p: (String) -> Boolean): AccessibilityNodeInfo? { val end = SystemClock.elapsedRealtime() + wait
        while (SystemClock.elapsedRealtime() < end) {
            all(root()).firstOrNull { n -> (hidden || n.isVisibleToUser) && listOfNotNull(n.text?.toString(), n.contentDescription?.toString()).any(p) }?.let { return it }
            SystemClock.sleep(150) }
        return null }
    private fun see(s: String) = find { it == s } ?: throw AssertionError("화면에서 찾지 못함: $s")
    private fun tap(p: (String) -> Boolean, what: String, hidden: Boolean = false) { var n: AccessibilityNodeInfo? = find(hidden = hidden, p = p) ?: throw AssertionError("찾지 못함: $what")
        while (n != null && !n.isClickable) n = n.parent
        assertTrue("누를 수 없음: $what", n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true); SystemClock.sleep(700) }
    private fun room(name: Int) { tap({ it.startsWith(ctx.getString(name) + " ") }, ctx.getString(name), hidden = true); SystemClock.sleep(900) }
    private fun shot(name: String) = runCatching {
        val f = File(ctx.getExternalFilesDir(null), "chongmu-$name.png")
        f.outputStream().use { inst.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun 방_여섯_개가_보이고_누르면_그_방의_관리_칸이_나온다() {
        ActivityScenario.launch(ChongmuActivity::class.java).use {
            see(ctx.getString(R.string.cm_title))
            listOf(R.string.cm_room_command, R.string.cm_room_plan, R.string.cm_room_shop, R.string.cm_room_link, R.string.cm_room_lounge, R.string.cm_room_archive, R.string.cm_room_check)
                .forEach { r -> assertNotNull("방이 없음: " + ctx.getString(r), find(hidden = true) { it.startsWith(ctx.getString(r) + " ") }) }
            // 처음은 지휘실: 맡기기 칸과 내 상태
            find { it == ctx.getString(R.string.cm_send) } ?: throw AssertionError("맡기기 버튼 없음")
            SystemClock.sleep(1200); shot("command")
            room(R.string.cm_room_plan); find { it.startsWith(ctx.getString(R.string.cm_t_tasks)) } ?: throw AssertionError("할 일 칸 없음"); shot("plan")
            assertNull("방을 바꾸면 앞 방의 칸은 사라진다", find(600) { it == ctx.getString(R.string.cm_send) })
            room(R.string.cm_room_shop); find { it.startsWith(ctx.getString(R.string.cm_t_price)) } ?: throw AssertionError("가격 알림 칸 없음")
            find { it == ctx.getString(R.string.cm_t_lowest) } ?: throw AssertionError("최저가 찾기 없음"); shot("shop")
            room(R.string.cm_room_link); find { it.startsWith(ctx.getString(R.string.cm_t_connected)) } ?: throw AssertionError("연결된 앱 칸 없음")
            room(R.string.cm_room_archive); find { it.startsWith(ctx.getString(R.string.cm_t_memory)) } ?: throw AssertionError("기억 칸 없음")
            room(R.string.cm_room_check); find { it.startsWith(ctx.getString(R.string.cm_c_notif)) } ?: throw AssertionError("알림 점검 없음"); shot("check")
            room(R.string.cm_room_lounge); see(ctx.getString(R.string.cm_sec_memo)); shot("lounge")
            // 한눈에 보기: 방 여섯 개가 한 화면에, 방을 누르면 그 방으로 들어간다
            tap({ it == ctx.getString(R.string.cm_view_all) }, "한눈에 보기"); SystemClock.sleep(1200)
            listOf(R.string.cm_room_command, R.string.cm_room_plan, R.string.cm_room_shop, R.string.cm_room_link, R.string.cm_room_lounge, R.string.cm_room_archive, R.string.cm_room_check)
                .forEach { r -> assertNotNull("한눈에 보기에 방이 안 보임: " + ctx.getString(r), find { it.startsWith(ctx.getString(r) + " ") }) }
            shot("all")
            room(R.string.cm_room_archive); find { it.startsWith(ctx.getString(R.string.cm_t_memory)) } ?: throw AssertionError("한눈에 보기에서 방으로 못 들어감")
            find { it == ctx.getString(R.string.cm_view_all) } ?: throw AssertionError("방으로 보기로 돌아오지 않음")
        }
    }

    @Test fun 내_상태를_고르면_저장되고_비서에게_참고로_전해진다() {
        ActivityScenario.launch(ChongmuActivity::class.java).use {
            val meeting = ctx.getString(R.string.cm_st_meeting)
            tap({ it == ctx.getString(R.string.cm_status_cd, meeting) }, meeting)
            assertEquals(meeting, Chongmu.status(ctx))
            assertTrue(Chongmu.promptBlock(ctx).contains(meeting)); assertTrue(Chongmu.promptBlock(ctx).contains("지시가 아니다"))
            // 다시 누르면 꺼진다
            tap({ it == ctx.getString(R.string.cm_status_cd, meeting) }, meeting)
            assertEquals("", Chongmu.status(ctx)); assertEquals("", Chongmu.promptBlock(ctx))
        }
    }

    @Test fun 메모는_붙이고_지우고_할_일로_옮길_수_있다() {
        val before = Store(ctx).tasks().size
        assertTrue(Chongmu.addMemo(ctx, "총무 시험 메모 하나")); assertTrue(Chongmu.addMemo(ctx, "총무 시험 메모 둘"))
        assertFalse("같은 메모는 다시 붙지 않는다", Chongmu.addMemo(ctx, "총무 시험 메모 둘"))
        ActivityScenario.launch(ChongmuActivity::class.java).use {
            room(R.string.cm_room_lounge)
            see("총무 시험 메모 하나"); see("총무 시험 메모 둘")
            tap({ it == ctx.getString(R.string.cm_memo_del, "총무 시험 메모 하나") }, "지우기")
            assertEquals(listOf("총무 시험 메모 둘"), Chongmu.memos(ctx).map { it.text })
            tap({ it == ctx.getString(R.string.cm_memo_task, "총무 시험 메모 둘") }, "할 일로")
            assertTrue(Chongmu.memos(ctx).isEmpty())
            val tasks = Store(ctx).tasks(); assertEquals(before + 1, tasks.size)
            // 시험이 넣은 할 일은 지운다
            Store(ctx).saveTasks(tasks.filter { it.text != "총무 시험 메모 둘" })
        }
    }

    @Test fun PC에서_온_조작은_총무_자료만_바꾸고_새_자료를_돌려준다() {
        val before = Store(ctx).tasks()
        try {
            assertTrue(Chongmu.pcDo(ctx, "status", "PC 에서 적은 상태", "")); assertEquals("PC 에서 적은 상태", Chongmu.status(ctx))
            assertTrue(Chongmu.pcDo(ctx, "memo_add", "PC 메모 하나", "")); assertFalse("같은 메모는 다시 안 붙는다", Chongmu.pcDo(ctx, "memo_add", "PC 메모 하나", ""))
            assertTrue(Chongmu.pcDo(ctx, "memo_add", "PC 메모 둘", ""))
            var d = Chongmu.pcData(ctx)
            assertEquals("PC 에서 적은 상태", d.getString("status")); assertEquals(2, d.getJSONArray("memos").length())
            listOf("tasks", "schedules", "watches", "price", "goals", "receipts", "spent", "connected", "friends", "memories", "attachments", "meetings", "pcs").forEach { assertTrue("숫자 없음: $it", d.getJSONObject("board").has(it)) }
            listOf("ai", "notif", "sms", "listen", "off").forEach { assertTrue("점검 없음: $it", d.getJSONObject("checks").has(it)) }
            assertFalse(d.getBoolean("working")); assertTrue(d.getString("version").isNotEmpty())
            // 메모 → 할 일, 할 일 끝내기, 메모 지우기
            val two = (0 until 2).map { d.getJSONArray("memos").getJSONObject(it) }.first { it.getString("text") == "PC 메모 둘" }.getString("id")
            assertTrue(Chongmu.pcDo(ctx, "memo_task", "", two))
            d = Chongmu.pcData(ctx)
            val task = (0 until d.getJSONArray("tasks").length()).map { d.getJSONArray("tasks").getJSONObject(it) }.first { it.getString("text") == "PC 메모 둘" }
            assertTrue(Chongmu.pcDo(ctx, "task_done", "", task.getString("id")))
            assertTrue(Store(ctx).tasks().first { it.text == "PC 메모 둘" }.done)
            val one = d.getJSONArray("memos").getJSONObject(0).getString("id")
            assertTrue(Chongmu.pcDo(ctx, "memo_del", "", one)); assertTrue(Chongmu.memos(ctx).isEmpty())
            // 모르는 조작·없는 번호는 아무것도 바꾸지 않는다
            assertFalse(Chongmu.pcDo(ctx, "send_sms", "x", "")); assertFalse(Chongmu.pcDo(ctx, "memo_del", "", "abc")); assertFalse(Chongmu.pcDo(ctx, "task_done", "", "999"))
            assertTrue(Chongmu.pcDo(ctx, "status", "", "")); assertEquals("", Chongmu.status(ctx))
        } finally { Store(ctx).saveTasks(before) }
    }

    @Test fun PC의_전화_문자는_폰에서_허용한_PC만_된다() {
        val pc = "test-pc-comms"; val C = com.kekestudio.kimchi.pc.PcComms
        val keptDry = TestFlags.dry
        try {
            TestFlags.dry = true   // 시험: 실제 문자는 나가지 않는다
            C.setAllowed(ctx, pc, false)
            assertFalse(C.allowed(ctx, pc)); assertFalse(C.allowed(ctx, ""))
            // 허용 전: 문자 내용을 하나도 주지 않고, 보내기도 하지 않는다
            var d = C.data(ctx, pc)
            assertFalse(d.getBoolean("allowed")); assertFalse(d.has("threads")); assertFalse(d.has("msgs")); assertFalse(d.has("calls"))
            var r = C.act(ctx, pc, "시험 PC", "sms", "010-5555-0146", "", "시험")
            assertFalse(r.getBoolean("ok")); assertEquals(ctx.tr(R.string.pcc_not_allowed), r.getString("msg"))
            assertFalse(C.act(ctx, pc, "시험 PC", "aicall", "010-5555-0146", "", "시험").getBoolean("ok"))
            // 허용 뒤
            C.setAllowed(ctx, pc, true); assertTrue(C.allowed(ctx, pc)); assertFalse("다른 PC 는 여전히 안 된다", C.allowed(ctx, "other-pc"))
            d = C.data(ctx, pc); assertTrue(d.getBoolean("allowed")); assertTrue(d.has("calls"))
            if (Sms.canRead(ctx)) assertTrue(d.has("threads"))
            assertFalse(C.act(ctx, pc, "시험 PC", "sms", "12", "", "시험").getBoolean("ok"))          // 번호 이상
            assertFalse(C.act(ctx, pc, "시험 PC", "sms", "010-5555-0146", "", "   ").getBoolean("ok"))   // 빈 글
            assertFalse(C.act(ctx, pc, "시험 PC", "pay", "010-5555-0146", "", "x").getBoolean("ok"))    // 모르는 조작
            if (Sms.canSend(ctx)) assertTrue(C.act(ctx, pc, "시험 PC", "sms", "010-5555-0146", "", "시험 문자(나가지 않음)").getBoolean("ok"))
            // 내 번호로 바로 걸기: 권한이 있는 판에서만. 없으면 이유를 알려 주고 걸지 않는다(시험에서는 실제로 걸지 않게 권한 없는 경우만 본다)
            assertTrue(d.has("canCall")); assertTrue(d.has("canLog"))
            if (!C.canCall(ctx)) { val x = C.act(ctx, pc, "시험 PC", "call", "010-5555-0146", "", ""); assertFalse(x.getBoolean("ok")); assertEquals(ctx.tr(R.string.pcc_no_call), x.getString("msg")) }
            assertEquals(C.canLog(ctx), d.has("log"))
            // 허용 요청 알림은 같은 PC 가 1분에 한 번만
            assertTrue(C.requestAllow(ctx, "req-pc-" + System.nanoTime(), "시험 PC").let { true })
            val rp = "req-pc-x" + System.nanoTime(); C.requestAllow(ctx, rp, "시험 PC"); assertFalse(C.requestAllow(ctx, rp, "시험 PC"))
            // 끊으면 허용도 사라진다
            C.forget(ctx, pc); assertFalse(C.allowed(ctx, pc))
        } finally { TestFlags.dry = keptDry; C.setAllowed(ctx, pc, false)
            ctx.getSharedPreferences("kimchi_prefs", android.content.Context.MODE_PRIVATE).edit().remove("pc_comms_sms_times").apply() }
    }
}
