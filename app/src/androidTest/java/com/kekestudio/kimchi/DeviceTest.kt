package com.kekestudio.kimchi

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kekestudio.kimchi.friends.Friends
import com.kekestudio.kimchi.phone.Highlight
import com.kekestudio.kimchi.phone.VideoEdit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 폰에서만 도는 것(앱을 지우지 않게 am instrument 로 돌린다) */
@RunWith(AndroidJUnit4::class)
class FriendsCryptoTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun self(): Friends.Friend { val (dh, sign) = Friends.myKeysForTest(ctx); return Friends.Friend("self", "나", dh, sign) }

    @Test fun roundTrip() {
        val f = self(); val msg = "내일 7시 성수 🍲 " + "가".repeat(2000)
        val box = Friends.seal(ctx, f, msg)
        assertTrue(box.startsWith("v2.")); assertFalse("평문이 보이면 안 됨", box.contains("성수"))
        assertEquals(msg, Friends.open(ctx, f, box))
    }
    @Test fun eachMessageDifferent() { val f = self(); assertNotEquals(Friends.seal(ctx, f, "같은 말"), Friends.seal(ctx, f, "같은 말")) }
    @Test fun tamperedCipherRejected() {
        val f = self(); val p = Friends.seal(ctx, f, "비밀").split(".").toMutableList()
        val ct = android.util.Base64.decode(p[4], 0); ct[0] = (ct[0].toInt() xor 1).toByte(); p[4] = android.util.Base64.encodeToString(ct, 2)
        assertNull(Friends.open(ctx, f, p.joinToString(".")))
    }
    @Test fun tamperedSignatureRejected() {
        val f = self(); val box = Friends.seal(ctx, f, "비밀")
        assertNull(Friends.open(ctx, f, box.substringBeforeLast(".") + "." + Friends.signForTest(ctx, "다른 글")))
    }
    @Test fun wrongSenderRejected() {
        val other = Friends.list(ctx).firstOrNull() ?: return   // 친구가 있으면: 그 친구가 보낸 척하면 버려야 함
        val box = Friends.seal(ctx, self(), "비밀")
        assertNull(Friends.open(ctx, self().copy(signPub = other.signPub), box))
    }
    @Test fun unknownKeyRejected() {
        val p = Friends.seal(ctx, self(), "비밀").split(".").toMutableList(); p[2] = "00000000"
        assertNull(Friends.open(ctx, self(), p.joinToString(".")))
    }
    @Test fun forgedFriendKeyRefused() {
        val f = self().copy(dhSig = Friends.signForTest(ctx, "kimchi-dh\n" + "가짜"))
        assertThrows(IllegalStateException::class.java) { Friends.seal(ctx, f, "비밀") }
    }
    @Test fun garbageIsNull() { assertNull(Friends.open(ctx, self(), "v2.a.b.c")); assertNull(Friends.open(ctx, self(), "")) }
}

@RunWith(AndroidJUnit4::class)
class VideoDeviceTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    /** 시험 영상: 갤러리 Movies/Kimchi 에 받아 둔 내 영상(없으면 가장 긴 영상) */
    private fun sample(): Uri? {
        val c = ctx.contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DURATION),
            "${MediaStore.Video.Media.DURATION} > 30000", null, "${MediaStore.Video.Media.DATE_ADDED} DESC") ?: return null
        c.use { if (it.moveToFirst()) return ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, it.getLong(0)) }
        return null
    }
    private fun drop(u: Uri?) { if (u != null) runCatching { ctx.contentResolver.delete(u, null, null) } }

    @Test fun pickScenesSane() {
        val u = sample() ?: error("시험 영상 없음(30초 넘는 영상 필요)"); val dur = VideoEdit.durationMs(ctx, u)
        val s = Highlight.pick(ctx, u, 15, 3.0)
        assertTrue("장면 있음", s.isNotEmpty())
        s.forEach { assertTrue(it.startMs >= 0 && it.endMs <= dur && it.lenMs in 800..3000) }
        s.zipWithNext().forEach { (a, b) -> assertTrue("겹침·순서", a.endMs <= b.startMs) }
        assertTrue("총 길이 ≤ 목표+여유", s.sumOf { it.lenMs } <= 18_000)
    }
    @Test fun shortVideoKeptWhole() {
        val u = sample() ?: error("시험 영상 없음(30초 넘는 영상 필요)"); val dur = VideoEdit.durationMs(ctx, u)
        val s = Highlight.pick(ctx, u, (dur / 1000 + 5).toInt())
        assertEquals(listOf(Highlight.Seg(0, dur)), s)
    }
    @Test fun buildHighlight() {
        val u = sample() ?: error("시험 영상 없음(30초 넘는 영상 필요)")
        val segs = listOf(Highlight.Seg(1000, 3000), Highlight.Seg(10000, 12000))
        val r = Highlight.build(ctx, u, segs, height = 480)
        try { assertNotNull(r.message, r.uri); val d = VideoEdit.durationMs(ctx, r.uri!!); assertTrue("길이 ${d}ms", d in 3500..4600) } finally { drop(r.uri) }
    }
    @Test fun trimWithSubs() {
        val u = sample() ?: error("시험 영상 없음(30초 넘는 영상 필요)")
        val r = VideoEdit.run(ctx, u, VideoEdit.Opts(startMs = 0, endMs = 3000, mute = true, height = 360, subs = listOf(VideoEdit.Sub(0.0, 2.0, "시험 자막"))))
        try { assertNotNull(r.message, r.uri); val d = VideoEdit.durationMs(ctx, r.uri!!); assertTrue("길이 ${d}ms", d in 2500..3500); assertEquals(360, VideoEdit.videoHeight(ctx, r.uri!!)) } finally { drop(r.uri) }
    }
    @Test fun emptySegmentsRefused() { assertNull(Highlight.build(ctx, Uri.EMPTY, emptyList()).uri) }
    @Test fun loginGateIgnoresOtherSites() { assertNull(LoginGate.check("https://www.danawa.com/")); assertNull(LoginGate.check("https://m.youtube.com/")) }
}
