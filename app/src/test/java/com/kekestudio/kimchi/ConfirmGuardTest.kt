package com.kekestudio.kimchi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 인증번호를 넣을 사이트와 확정 버튼 검사(2026-11-27 보안 점검 B2·B4) */
class ConfirmGuardTest {
    @Test fun codeGoesOnlyToTheServiceThatSentIt() {
        val naver = "[Web발신] [네이버] 인증번호 [482913] 를 입력해 주세요."
        assertNull(SmsCode.wrongSite(naver, "https://nid.naver.com/user2/help/pwInquiry"))
        assertEquals("네이버", SmsCode.wrongSite(naver, "https://naver-login.evil.example/verify"))
        assertEquals("네이버", SmsCode.wrongSite(naver, "https://nid.naver.com.evil.example/"))
        assertEquals("카카오", SmsCode.wrongSite("[카카오] 인증번호 1234", "https://event.example.com/gift"))
        assertNull(SmsCode.wrongSite("[카카오] 인증번호 1234", "https://accounts.kakao.com/login"))
        assertEquals("국민은행", SmsCode.wrongSite("[국민은행] 본인확인 인증번호 778812", "https://kb-event.example/"))
        // 서비스 이름을 알 수 없는 문자는 예전처럼 넣는다
        assertNull(SmsCode.wrongSite("[예스24] 인증번호 554433 을 입력하세요", "https://www.yes24.com/Member/Join"))
        assertNull(SmsCode.wrongSite("인증번호 554433", "https://some-shop.example/join"))
    }

    @Test fun submitGuardCoversConfirmWords() {
        val strict = Regex(Browser.submitGuard(false), RegexOption.IGNORE_CASE)
        for (w in listOf("결제하기", "송금", "계좌 이체", "회원 탈퇴", "탈퇴하기", "해지 신청", "대출 신청", "카드 등록", "예약 확정", "신청하기", "등록", "보내기", "Transfer", "Delete account"))
            assertTrue(w, strict.containsMatchIn(w))
        for (w in listOf("검색", "다음", "장바구니 담기", "로그인", "Search", "확인")) assertFalse(w, strict.containsMatchIn(w))
        // 사용자가 올려도 된다고 한 뒤에는 게시·저장 낱말만 풀린다
        val loose = Regex(Browser.submitGuard(true), RegexOption.IGNORE_CASE)
        assertFalse(loose.containsMatchIn("등록")); assertFalse(loose.containsMatchIn("보내기"))
        assertTrue(loose.containsMatchIn("결제하기")); assertTrue(loose.containsMatchIn("회원 탈퇴"))
    }

    @Test fun cardShowsTheRealNumberNextToTheName() {
        fun card(vararg kv: Pair<String, String>) = org.json.JSONObject().apply { kv.forEach { put(it.first, it.second) } }
        assertEquals("엄마(010-5555-0000)", Actions.who(card("to" to "엄마", "number" to "010-5555-0000")))
        assertEquals("010-5555-0000", Actions.who(card("number" to "010-5555-0000")))
        assertEquals("010-5555-0000", Actions.who(card("to" to "010-5555-0000", "number" to "01055550000")))
        assertEquals("엄마", Actions.who(card("to" to "엄마")))
        assertTrue(Actions.title(card("type" to "sms", "to" to "엄마", "number" to "060-700-1234", "body" to "x")).contains("060-700-1234"))
        assertEquals("https://evil.example/pay", Actions.detail(card("type" to "link", "title" to "쿠폰 받기", "url" to "https://evil.example/pay")))
    }
}
