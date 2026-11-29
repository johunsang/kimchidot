package com.kekestudio.kimchi

import com.kekestudio.kimchi.meeting.MeetingNotes
import com.kekestudio.kimchi.meeting.MeetingNotes.Line
import org.junit.Assert.*
import org.junit.Test

/** 회의록 화자 구분: 엔진 답 읽기·화자 다시 붙이기·이어 말한 줄 합치기 */
class MeetingNotesTest {
    @Test fun openAiDiarized() {
        val body = """{"text":"x","segments":[{"type":"transcript.text.segment","id":"seg_0","start":0.0,"end":2.0,"text":"안녕하세요","speaker":"A"},
            {"id":"seg_1","start":2.3,"end":4.0,"text":"오늘 안건은","speaker":"A"},{"id":"seg_2","start":4.5,"end":6.0,"text":"네 좋아요","speaker":"B"}]}"""
        val l = MeetingNotes.merge(MeetingNotes.relabel(MeetingNotes.parseOpenAi(body)))
        assertEquals(2, l.size)
        assertEquals("A", l[0].sp); assertEquals("안녕하세요 오늘 안건은", l[0].text); assertEquals(4.0, l[0].end, 0.01)
        assertEquals("B", l[1].sp)
    }

    @Test fun geminiJsonWithFenceAndClock() {
        val t = "```json\n[{\"speaker\":\"Speaker 2\",\"start\":\"0:05\",\"text\":\"시작할게요\"},{\"speaker\":\"Speaker 1\",\"start\":\"0:09\",\"end\":\"0:12\",\"text\":\"네\"}]\n```"
        val l = MeetingNotes.relabel(MeetingNotes.parseGemini(t))
        assertEquals(listOf("A", "B"), l.map { it.sp })   // 처음 말한 사람이 A
        assertEquals(5.0, l[0].start, 0.01); assertEquals(9.0, l[0].end, 0.01)   // end 없으면 다음 줄 시작
        assertEquals(12.0, l[1].end, 0.01)
        assertTrue(MeetingNotes.parseGemini("죄송해요 못 들었어요").isEmpty())
    }

    @Test fun namesShareTranscript() {
        val m = MeetingNotes.Meeting("1", 0, 75, "회의", mapOf("A" to "김부장"), listOf(Line("A", 0.0, 30.0, "예산 줄입시다"), Line("B", 31.0, 41.0, "동의합니다")))
        assertEquals("[0:00] 김부장: 예산 줄입시다\n[0:31] 화자 B: 동의합니다", MeetingNotes.transcript(m))
        assertEquals(30.0, MeetingNotes.share(m)["A"]!!.first, 0.01)
        assertEquals("1:01:05", MeetingNotes.clock(3665.0))
        val back = MeetingNotes.fromJson(MeetingNotes.toJson(m.copy(minutes = "# 예산 회의")))
        assertEquals("김부장", back.names["A"]); assertEquals(2, back.lines.size); assertEquals("예산 회의", MeetingNotes.titleOf(back.minutes, "x"))
    }

    @Test fun notionLinks() {
        assertTrue(MeetingNotes.looksNotion("https://www.notion.so/team/회의록-abc123"))
        assertTrue(MeetingNotes.looksNotion("https://app.notion.com/p/41973edb17e98077943bf3edc812b2be"))
        assertTrue(MeetingNotes.looksNotion("https://myteam.notion.site/Meetings-1"))
        assertFalse(MeetingNotes.looksNotion("https://notion.evil.com/x"))
        assertFalse(MeetingNotes.looksNotion("notion.so/abc"))
    }
}
