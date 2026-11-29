package com.kekestudio.kimchi

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReservationFlowTest {
    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val ctx = object : ContextWrapper(base) {
        override fun getSharedPreferences(name: String, mode: Int) = base.getSharedPreferences("qa-booking-$name", mode)
    }
    private val number = "01000000000"
    private val sent = mutableListOf<String>()
    private fun seed(other: Boolean = false) {
        val peers = JSONArray().put(JSONObject().put("name", "시험 가게").put("number", number).put("status", "문의함"))
        if (other) peers.put(JSONObject().put("name", "두 번째").put("number", "01000000001").put("status", "문의함"))
        val row = JSONObject().put("id", "qa").put("places", peers).put("goal", "금요일 오후 커트")
        ctx.getSharedPreferences("kimchi_prefs", 0).edit().clear().putString("reserve_campaigns", JSONArray().put(row).toString()).commit()
    }
    private fun record(index: Int = 0) = ReserveCampaign.all(ctx).single().getJSONArray("places").getJSONObject(index)
    private fun act(action: String, revision: Int = record().optInt("rev")) =
        ReserveCampaign.act(ctx, "qa", number, revision, action, "토요일 3시") { _, _, body -> sent += body }
    private fun receive(text: String) = ReserveCampaign.incoming(ctx, number, text,
        maxOf(System.currentTimeMillis(), record().optLong("receivedAt") + 1, record().optLong("sentAt") + 1))
    @Test fun changedQuoteAndRecovery() {
        seed(true)
        assertTrue(receive("커트 총 20,000원"))
        val old = record().getInt("rev")
        assertTrue(receive("추가 비용 포함 23,000원"))
        act("확정", old); assertTrue(sent.isEmpty())
        act("확정"); assertEquals(1, sent.size); assertTrue(sent.last().contains("23,000원"))
        act("확정", old); assertEquals(1, sent.size)
        act("회신 확인"); assertEquals("확정 답장 대기", record().getString("status"))
        receive("예약 확정했습니다"); act("회신 확인")
        assertEquals("예약 확인", record().getString("status"))
        assertEquals("취소 답장 대기", record(1).getString("status"))
        act("변경"); receive("토요일 3시는 25,000원입니다"); act("조건 승인")
        assertTrue(sent.last().contains("25,000원"))
        receive("변경했습니다"); act("회신 확인"); act("취소")
        assertEquals("취소 답장 대기", record().getString("status"))
        receive("취소했습니다"); act("회신 확인")
        assertTrue(ReserveCampaign.closed(record()))
    }
    @Test fun previouslyStartedSingleShopChatIsAdoptedOnlyOnceWithoutSending() {
        ctx.getSharedPreferences("kimchi_prefs", 0).edit().clear().commit()
        val chat = JSONObject().put("number", number).put("to", "시험 가게").put("goal", "커트 예약")
            .put("startedAt", 123L).put("active", true)
            .put("log", JSONArray().put(JSONObject().put("me", "커트 예약할 수 있나요?"))
                .put(JSONObject().put("them", "금요일 두 시 20,000원입니다.")))
        val id = ReserveCampaign.adopt(ctx, chat)
        assertTrue(id.isNotBlank()); assertEquals(id, ReserveCampaign.adopt(ctx, chat))
        assertEquals("금요일 두 시 20,000원입니다.", record().getString("reply"))
        assertTrue(record().getBoolean("replyFresh"))
        assertTrue(sent.isEmpty())
    }
    @Test fun cancellationWithNewFeeRequiresSeparateApproval() {
        seed()
        act("취소")
        receive("취소 수수료는 5,000원입니다")
        act("회신 확인")
        assertFalse(ReserveCampaign.closed(record()))
        val old = record().getInt("rev")
        receive("취소 수수료를 3,000원으로 변경했습니다")
        act("조건 승인", old)
        assertEquals(1, sent.size)
        act("조건 승인"); assertTrue(sent.last().contains("3,000원"))
        receive("취소 처리 완료"); act("회신 확인"); assertTrue(ReserveCampaign.closed(record()))
    }
    @Test fun lostTransportResultDoesNotReplayOnReadOrDoubleTap() {
        seed(); receive("최종 10,000원")
        val rev = record().getInt("rev")
        ReserveCampaign.act(ctx, "qa", number, rev, "확정", "") { _, _, _ -> throw IllegalStateException() }
        assertEquals("확정 발송 확인 필요", record().getString("status"))
        act("확정", rev); act("확정"); assertTrue(sent.isEmpty())
        act("상태 조회"); assertEquals(1, sent.size); assertEquals("확정", record().getString("pending"))
    }
}
