package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test

/** 문자 인증번호 찾기: 번호만 뽑고, 돈이 움직이는 인증은 넣지 않는다 */
class SmsCodeTest {
    @Test fun plain() = assertEquals("482910", SmsCode.find("[Web발신] [네이버] 인증번호 [482910]를 입력해 주세요."))
    @Test fun afterWord() = assertEquals("7391", SmsCode.find("[캐치테이블] 본인확인 번호는 7391 입니다. 문의 1588-1234"))
    @Test fun english() = assertEquals("204816", SmsCode.find("Your verification code is 204816. Do not share it."))
    @Test fun notCode() = assertNull(SmsCode.find("[Web발신] 택배가 도착했습니다 운송장 123456"))
    @Test fun skipsPhoneAndDate() = assertEquals("5521", SmsCode.find("2026-11-14 고객센터 02-1234-5678 인증번호 5521"))
    @Test fun skipsAmount() = assertEquals("9034", SmsCode.find("인증번호 9034 (결제금액 12000원)"))
    @Test fun moneyBody() = assertTrue(SmsCode.money("[신한카드] 결제 인증번호 123456", "https://shop.example.com/login"))
    @Test fun moneyUrl() = assertTrue(SmsCode.money("인증번호 123456", "https://shop.example.com/checkout/step2"))
    @Test fun loginNotMoney() = assertFalse(SmsCode.money("[네이버] 인증번호 482910", "https://nid.naver.com/login?next=/pay"))
    @Test fun waitsOnlyNew() {
        val got = SmsCode.waitFor(0, System.currentTimeMillis() + 50, { false }) { listOf("광고 문자", "인증번호 112233") }
        assertEquals("112233", got?.first)
        assertNull(SmsCode.waitFor(0, 0, { false }) { emptyList() })
    }
}
