package com.kekestudio.kimchi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AI 서버가 붐빈다는 오류를 알아보는가(2026-11-26: "응답 429: service is busy, too many concurrent requests(600)") */
class AiBusyTest {
    @Test fun busyMessages() {
        assertTrue(AiProviders.busy("응답 429: service is busy, too many concurrent requests(600)"))
        assertTrue(AiProviders.busy("Too Many Concurrent Requests"))
        assertFalse(AiProviders.busy("응답 401: invalid api key"))
        assertFalse(AiProviders.busy("설정에서 엑사원 API 키를 넣어 주세요"))
    }
}
