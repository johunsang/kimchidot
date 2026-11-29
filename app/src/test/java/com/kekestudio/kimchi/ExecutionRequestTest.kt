package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test

class ExecutionRequestTest {
    @Test fun searchesCanBeFinalForQuestionsButNotForRequestedActions() {
        assertTrue(ExecutionRequest.matches("찾은 내용으로 PDF 만들어줘"))
        assertTrue(ExecutionRequest.matches("가능한 미용실 찾아서 예약해 줘"))
        assertTrue(ExecutionRequest.matches("저렴한 걸 장바구니에 담아주세요"))
        assertFalse(ExecutionRequest.matches("예약 가능한 미용실 검색해줘"))
        assertFalse(ExecutionRequest.matches("PDF 만드는 방법 알려줘"))
        assertTrue(ExecutionRequest.isLookup("web_search"))
        assertTrue(ExecutionRequest.isLookup("show_info"))
        assertFalse(ExecutionRequest.isLookup("make_report"))
        assertFalse(ExecutionRequest.isLookup("ask_choices"))
    }
}
