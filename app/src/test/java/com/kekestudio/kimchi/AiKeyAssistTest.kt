package com.kekestudio.kimchi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** AI 키 쉽게 연결: 복사한 글에서 기다리는 회사의 키만 알아챈다 */
class AiKeyAssistTest {
    private val gem = "AIza" + "a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6q7R"
    private val cla = "sk-ant-" + "api03-abcDEF123456_ghiJKL7890-mnop"
    private val dee = "sk-" + "0123456789abcdef0123456789abcdef"

    @Test fun 기다리는_회사의_키만_받는다() {
        assertEquals(gem, AiKeyAssist.detect("gemini", gem))
        assertEquals(cla, AiKeyAssist.detect("claude", cla))
        assertEquals(dee, AiKeyAssist.detect("deepseek", dee))
        assertNull(AiKeyAssist.detect("gemini", cla)); assertNull(AiKeyAssist.detect("claude", gem))
        assertNull("클로드 키를 딥시크로 받지 않는다", AiKeyAssist.detect("deepseek", cla))
        assertNull("딥시크 키를 클로드로 받지 않는다", AiKeyAssist.detect("claude", dee))
    }

    @Test fun 앞뒤_공백과_따옴표는_뗀다() {
        assertEquals(gem, AiKeyAssist.detect("gemini", "  $gem\n"))
        assertEquals(gem, AiKeyAssist.detect("gemini", "\"$gem\""))
    }

    @Test fun 키가_아닌_글은_받지_않는다() {
        assertNull(AiKeyAssist.detect("gemini", null)); assertNull(AiKeyAssist.detect("gemini", ""))
        assertNull(AiKeyAssist.detect("gemini", "내일 3시에 만나요"))
        assertNull("문장 속에 든 키는 받지 않는다", AiKeyAssist.detect("gemini", "내 키는 $gem 입니다"))
        assertNull(AiKeyAssist.detect("gemini", "AIza짧음"))
        assertNull(AiKeyAssist.detect("gemini", gem + "x".repeat(400)))
    }

    @Test fun 기다리지_않거나_지원하지_않는_회사는_받지_않는다() {
        assertNull(AiKeyAssist.detect(null, gem))
        assertNull("엑사원은 자동 발급을 쓴다", AiKeyAssist.detect("exaone", dee))
        assertNull("GPT 는 로그인·따로 넣기", AiKeyAssist.detect("openai", dee))
    }
}
