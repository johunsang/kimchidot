package com.kekestudio.kimchi

import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AiCallRecordTest {
    @Test fun missedInboundShowsLocalTimeAndNeverSuggestsAnOutcome() {
        val call = JSONObject("""{"direction":"inbound","from":null,"status":"no-answer","dateCreated":"2026-11-18T03:28:11.267Z"}""")
        assertEquals("받은 전화 · 번호 미표시\n11월 18일 12:28 · 응답 없음", AiCallRecord.label(call, ZoneId.of("Asia/Seoul")))
        assertFalse(AiCallRecord.detail(call, null, null).contains("통화 요약"))
    }

    @Test fun completedCallCanShowBothSidesBeforeSummaryIsRequested() {
        val call = JSONObject("""{"direction":"outbound","to":"시험 상대","status":"completed","duration":31}""")
        val segments = JSONArray("""[{"speaker":"speaker_0","text":"세 시 가능한가요?"},{"speaker":"speaker_1","text":"네."},{"speaker":"unknown","text":"감사합니다."},{"speaker":"speaker_1","text":null}]""")
        val transcript = JSONObject().put("segments", segments).put("status", "completed")
        val result = AiCallRecord.detail(call, JSONObject().put("status", "not_requested"), transcript)
        assertTrue(result.contains("통화 종료 · 31초"))
        assertTrue(result.contains("생성 요청 전"))
        assertTrue(result.contains("AI  세 시 가능한가요?\n\n상대방  네.\n\n화자 미확인  감사합니다."))
        assertFalse(result.contains("null"))
    }

    @Test fun summarySurvivesMissingTranscriptAndPendingIsDistinctFromFailure() {
        val call = JSONObject().put("status", "completed")
        val summary = JSONObject().put("resultJson", JSONObject().put("coreSummary", "예약 가능 시간 문의"))
        assertTrue(AiCallRecord.detail(call, summary, null).contains("예약 가능 시간 문의"))
        assertTrue(AiCallRecord.detail(call, summary, null).endsWith("조회할 수 없어요"))
        assertTrue(AiCallRecord.detail(call, summary, JSONObject().put("status", "processing")).endsWith("준비 중"))
    }
}
