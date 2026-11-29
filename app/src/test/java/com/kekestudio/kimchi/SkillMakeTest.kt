package com.kekestudio.kimchi

import com.kekestudio.kimchi.friends.Skills
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** 스킬 만들기: 방법 글 → 화면 단계 줄, 개인정보 거르기 */
class SkillMakeTest {
    @Test fun stepLinesStripsNumbersAndBullets() {
        assertEquals(listOf("지그재그 장바구니 열기", "상품·가격 읽기", "합계 카드로 보여 주기"),
            Skills.stepLines("1. 지그재그 장바구니 열기\n2) 상품·가격 읽기\n- 합계 카드로 보여 주기\n\n"))
    }
    @Test fun stepLinesSplitsArrows() {
        assertEquals(listOf("browser_open 장바구니", "browser_read", "show_info"), Skills.stepLines("browser_open 장바구니 → browser_read → show_info"))
    }
    @Test fun privacyIsCaught() {
        assertNotNull(Skills.privacyIssue("010-1234-5678 로 문자"))
        assertNull(Skills.privacyIssue("가게 번호는 부탁에서 받기"))
    }
    @Test fun marketSanitizeDropsAskLineQueryAndLongNumbers() {
        val out = com.kekestudio.kimchi.friends.Market.sanitize("부탁: 내 장바구니 보여줘\n🌐 https://shop.example/cart?user=abc123&t=9\n주문 12345678 확인")
        assertEquals("🌐 https://shop.example/cart\n주문 … 확인", out)
    }
}
