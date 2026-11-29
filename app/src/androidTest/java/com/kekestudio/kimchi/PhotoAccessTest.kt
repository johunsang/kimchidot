package com.kekestudio.kimchi

import android.Manifest
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kekestudio.kimchi.phone.Att
import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.PhoneActions
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 사진 권한·첨부(2026-11-30 사용자 의견): 이 판에 없는 권한은 요구하지 않는다, 선택창에서 고르면 붙고 취소하면 이유를 안다,
 * 끝난 일의 첨부는 새로 고를 때 비운다. 폰에 있던 첨부는 끝나면 되돌린다.
 */
@RunWith(AndroidJUnit4::class)
class PhotoAccessTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private var kept: List<Att> = emptyList()

    @Before fun keep() { kept = Attachments.list(ctx); Attachments.clear(ctx) }
    @After fun restore() { Attachments.clear(ctx); if (kept.isNotEmpty()) Attachments.add(ctx, kept); Attachments.freshForAi = false }

    private fun att(n: Int) = Att("content://kimchi.test/photo/$n", "image/jpeg", "p$n.jpg")
    private fun names() = Attachments.list(ctx).map { it.name }

    @Test fun 이_판에_없는_권한은_요구하지_않는다() {
        val gallery = Perms.declared(ctx, Manifest.permission.READ_MEDIA_IMAGES) && Perms.declared(ctx, Manifest.permission.READ_MEDIA_VIDEO)
        assertEquals(gallery, Perms.galleryReadable(ctx))
        val tools = listOf("photo_look", "photo_record", "attach_photos", "photo_edit", "video_edit", "video_highlight", "files_list", "gifticon", "similar_clothes")
        tools.forEach { t ->
            if (gallery) assertNotNull("$t: 권한이 있는 판에서는 그대로 묻는다", Perms.forTool(ctx, t))
            else assertNull("$t: 없는 권한을 요구하면 영원히 막힌다", Perms.forTool(ctx, t))
        }
        // 다른 권한은 그대로
        assertNotNull(Perms.forTool(ctx, "contacts_list")); assertNotNull(Perms.forTool(ctx, "where_am_i"))
        assertTrue(Perms.declared(ctx, Manifest.permission.READ_CONTACTS))
        assertFalse(Perms.declared(ctx, "android.permission.NOT_A_REAL_ONE"))
        // 갤러리를 못 읽는 판에서는 없는 권한을 묻느라 기다리지 않고 바로 "없음"
        if (!gallery) {
            val t0 = SystemClock.elapsedRealtime()
            assertFalse(com.kekestudio.kimchi.phone.PhoneHub.ensure(ctx, com.kekestudio.kimchi.phone.PhoneFiles.permsFor("images")))
            assertTrue("묻는 창을 띄우지 않는다", SystemClock.elapsedRealtime() - t0 < 1000)
        }
    }

    @Test fun 끝난_일의_첨부는_새로_고르면_비우고_일하는_중에는_쌓는다() {
        Attachments.add(ctx, listOf(att(1), att(2)), newBatch = true)
        assertEquals(listOf("p1.jpg", "p2.jpg"), names())
        // 아직 AI 가 안 본 첨부에 더 고르면 같이 쌓인다
        Attachments.add(ctx, listOf(att(3)), newBatch = true)
        assertEquals(listOf("p1.jpg", "p2.jpg", "p3.jpg"), names())
        // AI 가 본 뒤(일이 끝남) 도구가 붙이는 결과물은 그대로 더한다
        assertEquals(3, Attachments.takeFresh(ctx).size)
        Attachments.add(ctx, listOf(att(4)))
        assertEquals(listOf("p1.jpg", "p2.jpg", "p3.jpg", "p4.jpg"), names())
        // 다시 본 뒤 사용자가 새로 고르면 지난 것은 비운다
        Attachments.takeFresh(ctx)
        Attachments.add(ctx, listOf(att(5)), newBatch = true)
        assertEquals(listOf("p5.jpg"), names())
        // 하나씩 빼기·모두 비우기
        Attachments.add(ctx, listOf(att(6))); Attachments.remove(ctx, att(5).uri)
        assertEquals(listOf("p6.jpg"), names())
        Attachments.clear(ctx); assertTrue(names().isEmpty())
    }

    // ---------- 실제 사진 선택창 ----------
    private fun root() = inst.uiAutomation.rootInActiveWindow
    private fun pickerOpen(wait: Long = 15000): Boolean { val end = SystemClock.elapsedRealtime() + wait
        while (SystemClock.elapsedRealtime() < end) { val p = root()?.packageName?.toString().orEmpty()
            if (p.isNotEmpty() && p != ctx.packageName) return true; SystemClock.sleep(200) }
        return false }
    private fun all(n: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo> = mutableListOf()): List<AccessibilityNodeInfo> {
        if (n == null) return out; out.add(n); for (i in 0 until n.childCount) all(n.getChild(i), out); return out }

    @Test fun 선택창을_그냥_닫으면_취소로_알려_준다() {
        ActivityScenario.launch(MainActivity::class.java).use {
            SystemClock.sleep(2500)
            var got: List<Att>? = null
            val t = Thread { got = PhoneActions.pickMedia(ctx, "images", 1, byUser = true) }.apply { start() }
            assertTrue("선택창이 열리지 않음", pickerOpen())
            SystemClock.sleep(1500)
            inst.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            t.join(20000)
            assertEquals(emptyList<Att>(), got)
            assertEquals(PhoneActions.Pick.CANCELLED, PhoneActions.lastPick)
            assertEquals(ctx.getString(R.string.p_pick_cancelled), PhoneActions.pickNote(ctx))
            assertTrue(PhoneActions.pickReason().contains("권한 문제가 아님"))
            assertTrue(Attachments.list(ctx).isEmpty())
        }
    }

    @Test fun 선택창에서_사진을_고르면_권한_없이_첨부된다() {
        ActivityScenario.launch(MainActivity::class.java).use {
            SystemClock.sleep(2500)
            var got: List<Att>? = null
            val t = Thread { got = PhoneActions.pickMedia(ctx, "images", 1, byUser = true) }.apply { start() }
            assertTrue("선택창이 열리지 않음", pickerOpen())
            // 선택창의 첫 사진을 누른다(좌표가 아니라 접근성 노드로)
            var clicked = false; val end = SystemClock.elapsedRealtime() + 15000
            while (!clicked && SystemClock.elapsedRealtime() < end) {
                // 시스템 사진 선택창(com.google.android.photopicker)의 사진 칸: 이름 없는 정사각형 칸
                val photo = all(root()).firstOrNull { n ->
                    val r = android.graphics.Rect().also(n::getBoundsInScreen)
                    n.isClickable && n.isVisibleToUser && n.packageName != ctx.packageName && n.text == null && n.contentDescription == null &&
                        r.width() in 250..700 && r.height() in 250..700 && r.width() * 10 in (r.height() * 8)..(r.height() * 12) }
                if (photo != null) {
                    // 누르기가 안 먹는 선택창이 있어, 초점을 준 뒤 확인 키도 보낸다(좌표 탭은 쓰지 않는다)
                    clicked = photo.performAction(AccessibilityNodeInfo.ACTION_CLICK); SystemClock.sleep(1500)
                    if (t.isAlive) { photo.performAction(AccessibilityNodeInfo.ACTION_FOCUS); SystemClock.sleep(400)
                        val now = SystemClock.uptimeMillis()
                        for (act in intArrayOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP))
                            inst.uiAutomation.injectInputEvent(android.view.KeyEvent(now, now, act, android.view.KeyEvent.KEYCODE_ENTER, 0), true) }
                } else SystemClock.sleep(400)
            }
            val seen = if (clicked) "" else all(root()).filter { it.isClickable && it.isVisibleToUser }.take(25).joinToString(" ; ") {
                "${it.text ?: it.contentDescription ?: ""}${android.graphics.Rect().also(it::getBoundsInScreen).toShortString()}" }
            if (!clicked) inst.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            org.junit.Assume.assumeTrue("선택창에서 누를 사진을 찾지 못함(갤러리가 비었거나 선택창 모양이 다름): pkg=${root()?.packageName} $seen", clicked)
            t.join(6000)
            // 고른 뒤 확인 버튼이 따로 있는 선택창이면 그것까지 누른다
            var state = ""
            if (t.isAlive) {
                state = "pkg=${root()?.packageName} " + all(root()).filter { it.isVisibleToUser && (it.isClickable || it.text != null) }.take(30).joinToString(" ; ") {
                    "${it.className?.toString()?.substringAfterLast('.')}|${it.text}|${it.contentDescription}|c=${it.isClickable}" }
                all(root()).firstOrNull { n -> val x = (n.text ?: n.contentDescription)?.toString().orEmpty()
                    n.isVisibleToUser && Regex("^(추가|완료|선택|Add|Done|Select)( \\(\\d+\\))?$").matches(x.trim()) }?.let { b ->
                    var c: AccessibilityNodeInfo? = b; while (c != null && !c.isClickable) c = c.parent
                    c?.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
                t.join(15000)
            }
            assertEquals("고른 사진 1장이 붙어야 한다: " + PhoneActions.lastPick + " / " + state, 1, got?.size)
            assertEquals(PhoneActions.Pick.OK, PhoneActions.lastPick); assertNull(PhoneActions.pickNote(ctx))
            val a = Attachments.list(ctx).single()
            assertTrue(a.isImage)
            // 권한 없이도 고른 사진은 실제로 읽힌다
            assertNotNull("고른 사진을 읽지 못함", com.kekestudio.kimchi.phone.MediaIo.loadBitmap(ctx, android.net.Uri.parse(a.uri), 256))
            assertTrue("새로 붙인 사진은 다음 부탁 때 AI 가 본다", Attachments.freshForAi)
        }
    }
}
