package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.map.MealLookup
import org.junit.Assert.*
import org.junit.Test

class MealLookupTest {
    @Test fun cuisineReplyBelongsToMealAndNotAstronomy() {
        assertTrue(MealLookup.choosing("배고픈데 뭐 뭐 시켜 먹을까"))
        val meal = listOf(Msg("assistant", "어떤 메뉴가 좋으세요?"))
        assertEquals("일식", MealLookup.request("일식ㄱ", meal)?.cuisine)
        assertNull(MealLookup.request("일식", listOf(Msg("assistant", "태양계에 대해 물어보세요."))))
        assertNull(MealLookup.request("일식 예약해줘", meal))
    }

    @Test fun givenAreaSurvivesFollowup() {
        val first = Msg("user", "수원 영통 일식 맛집 찾아줘")
        assertEquals("수원 영통", MealLookup.request(first.text, emptyList())?.area)
        assertEquals("수원 영통", MealLookup.request("중식", listOf(first, Msg("assistant", "다른 식당을 찾을까요?")))?.area)
        assertEquals("영통역", MealLookup.request("영통역", listOf(Msg("assistant", "어느 동네에서 일식 식당을 찾을까요?")))?.area)
    }
}
