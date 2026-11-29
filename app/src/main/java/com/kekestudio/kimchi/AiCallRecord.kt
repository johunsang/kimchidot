package com.kekestudio.kimchi

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object AiCallRecord {
    private fun JSONObject.value(key: String) = if (isNull(key)) "" else optString(key).trim()

    fun status(raw: String) = when (raw) {
        "initiated", "queued" -> "발신 대기"
        "ringing" -> "연결 중"
        "in-progress" -> "통화 중"
        "completed" -> "통화 종료"
        "no-answer" -> "응답 없음"
        "busy" -> "상대방 통화 중"
        "failed" -> "연결 실패"
        "canceled" -> "통화 취소"
        else -> "상태 확인 중"
    }

    fun label(call: JSONObject, zone: ZoneId = ZoneId.systemDefault()): String {
        val who = when (call.value("direction")) {
            "inbound" -> "받은 전화 · " + call.value("from").ifEmpty { "번호 미표시" }
            "outbound" -> "건 전화 · " + call.value("to").ifEmpty { "번호 미표시" }
            else -> "AI 전화"
        }
        val time = runCatching {
            DateTimeFormatter.ofPattern("M월 d일 HH:mm", Locale.KOREA).withZone(zone)
                .format(Instant.parse(call.value("dateCreated")))
        }.getOrNull()
        val seconds = call.optInt("duration").takeIf { it > 0 }?.let { "${it}초" }
        return who + "\n" + listOfNotNull(time, status(call.value("status")), seconds).joinToString(" · ")
    }

    private fun availability(record: JSONObject?): String = when (record?.value("status")) {
        "not_requested" -> "생성 요청 전"
        "pending", "queued", "processing", "in_progress", "in-progress" -> "준비 중"
        "completed" -> "내용 없음"
        "failed" -> "생성 실패"
        else -> "조회할 수 없어요"
    }

    fun detail(call: JSONObject, summary: JSONObject?, transcript: JSONObject?): String = buildString {
        append(label(call))
        if (call.value("status") != "completed") return@buildString
        val brief = summary?.optJSONObject("resultJson")?.value("coreSummary").orEmpty()
        append("\n\n통화 요약\n").append(brief.ifEmpty { availability(summary) })
        append("\n\n대화 내용\n")
        val segments = transcript?.optJSONArray("segments")
        val lines = (0 until (segments?.length() ?: 0)).mapNotNull { i ->
            val segment = segments?.optJSONObject(i) ?: return@mapNotNull null
            val words = segment.value("text").ifEmpty { return@mapNotNull null }
            val speaker = when (segment.value("speaker")) {
                "speaker_0" -> "AI"
                "speaker_1" -> "상대방"
                else -> "화자 미확인"
            }
            "$speaker  $words"
        }
        append(if (lines.isEmpty()) availability(transcript) else lines.joinToString("\n\n"))
    }
}
