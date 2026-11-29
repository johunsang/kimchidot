package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class WorkspaceTextTest {
    private val seoul = TimeZone.getTimeZone("Asia/Seoul")

    @Test fun mailLine() {
        val a = WorkspaceText.line("Thu, 19 Nov 2026 17:43:13 -0800 · Google Events <no-reply-eventsatgoogle@google.com> · *Final Reminder* [YouTube] 크리에이터 클럽", seoul)
        assertEquals("*Final Reminder* [YouTube] 크리에이터 클럽", a.title); assertEquals("Google Events · 11월 20일 10:43", a.sub)
        val b = WorkspaceText.line("Fri, 20 Nov 2026 01:30:09 +0000 · \"호스팅케이알\" <no-reply@hosting.kr> · [호스팅케이알]\n자동연장 결제를 위한 예치금 잔액이 부족합니다.", seoul)
        assertEquals("[호스팅케이알] 자동연장 결제를 위한 예치금 잔액이 부족합니다.", b.title); assertEquals("호스팅케이알 · 11월 20일 10:30", b.sub)
        val c = WorkspaceText.line("Fri, 20 Nov 2026 01:23:49 +0000 (UTC) · <a@b.kr> · 제목", seoul)
        assertEquals("제목", c.title); assertEquals("a@b.kr · 11월 20일 10:23", c.sub)
    }

    @Test fun eventLine() {
        val e = WorkspaceText.line("2026-11-20T14:00:00+09:00  학부모 총회", seoul)
        assertEquals("학부모 총회", e.title); assertEquals("11월 20일 14:00", e.sub)
        assertEquals("11월 20일 14:00", WorkspaceText.line("2026-11-20T05:00:00Z 회의", seoul).sub)
        assertEquals("종일 일정 11월 21일", WorkspaceText.line("종일 일정 2026-11-21", seoul).title)
    }

    @Test fun plainLines() {
        val p = WorkspaceText.line("장보기\n우유, 달걀", seoul)
        assertEquals("장보기", p.title); assertEquals("우유, 달걀", p.sub)
        assertEquals("", WorkspaceText.line("  ", seoul).title)
        assertEquals("전화 02-1234-5678", WorkspaceText.dates("전화 02-1234-5678", seoul))   // 날짜가 아닌 숫자는 그대로
        assertEquals("홍길동", WorkspaceText.sender("\"홍길동\" <a@b.kr>")); assertEquals("a@b.kr", WorkspaceText.sender("a@b.kr"))
    }
}
