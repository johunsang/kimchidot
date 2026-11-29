package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.shop.ClothesMatch
import com.kekestudio.kimchi.tools.shop.ClothesMatch.Item
import com.kekestudio.kimchi.tools.shop.ClothesMatch.Look
import org.junit.Assert.*
import org.junit.Test

/** 비슷한 옷 찾기: 특징 정리·검색어·점수·가격대 */
class ClothesMatchTest {
    private val shirt = Look("남방", listOf("남색", "흰색"), "오버사이즈", "코튼", "캐주얼", listOf("줄무늬"), "여자")

    @Test fun normalizeMapsSynonyms() {
        val n = ClothesMatch.normalize(shirt)
        assertEquals("셔츠", n.item)
        assertEquals(listOf("네이비", "화이트"), n.colors)
        assertEquals("오버핏", n.fit)
        assertEquals("면", n.material)
        assertEquals("스트라이프", n.details.first())
        assertEquals("여성", n.gender)
        assertEquals("베이지", ClothesMatch.normalize(Look("코트", listOf("베이지색"))).colors.first())
        assertEquals(listOf("블랙", "그레이"), ClothesMatch.normalize(Look("니트", listOf("검정/회색", "블랙", ""))).colors)
    }

    @Test fun queriesSharpThenWide() {
        val q = ClothesMatch.queries(shirt)
        assertEquals(listOf("여성 네이비 오버핏 면 셔츠", "여성 캐주얼 셔츠"), q)
        assertTrue(ClothesMatch.queries(Look("")).isEmpty())
        assertEquals(listOf("가디건"), ClothesMatch.queries(Look("가디건")))
        assertEquals("네이비 셔츠", ClothesMatch.queries(Look("셔츠", listOf("네이비"), "레귤러핏"))[0])
        assertEquals("네이비 스트라이프 셔츠", ClothesMatch.queries(Look("셔츠", listOf("네이비"), "레귤러", details = listOf("줄무늬", "카라")))[0])
        // 반팔은 디테일이지 티셔츠가 아니다
        assertEquals("반팔", ClothesMatch.normalize(Look("셔츠", details = listOf("반팔"))).details.first())
        ClothesMatch.normalize(Look("반팔 남방", details = listOf("줄무늬"))).let { assertEquals("셔츠", it.item); assertEquals(listOf("반팔", "스트라이프"), it.details) }
    }

    @Test fun scoreUsesVariantsAndWhy() {
        val (s, why) = ClothesMatch.score("[무료배송] 여성 남색 오버사이즈 코튼 스트라이프 셔츠", shirt)
        assertEquals(3 + 2 + 1.5 + 1.5 + 1.0, s, 0.01)
        assertEquals(listOf("같은 셔츠", "네이비", "오버핏", "면", "스트라이프"), why)
        // 한 글자 말은 다른 말의 일부면 안 친다(겨울·양면)
        assertEquals(0.0, ClothesMatch.score("겨울 양면 코트", Look("코트", material = "울")).first - 3, 0.01)
        assertEquals(1.5, ClothesMatch.score("울 코트", Look("코트", material = "울")).first - 3, 0.01)
        // 남성 옷은 깎는다
        assertTrue(ClothesMatch.score("남성 네이비 셔츠", shirt).first < ClothesMatch.score("네이비 셔츠", shirt).first)
    }

    @Test fun rankFiltersSortsAndBands() {
        val items = listOf(
            Item("네이비 셔츠", 25000, "무신사"),
            Item("여성 네이비 오버핏 셔츠", 59000, "29CM"),
            Item("여성 네이비 오버핏 셔츠", 61000, "지그재그"),   // 같은 이름 → 뺀다
            Item("네이비 니트 조끼", 30000, "쿠팡"),              // 종류가 다름 → 뺀다
            Item("화이트 셔츠", 199000, "네이버쇼핑"),
            Item("네이비 셔츠 원단 좋은", 89000, "에이블리"),
        )
        val r = ClothesMatch.rank(items, shirt)
        assertEquals(listOf("29CM", "무신사", "에이블리", "네이버쇼핑"), r.map { it.item.mall })
        assertEquals(listOf("3~7만원", "3만원 아래", "7~15만원", "15만원 넘게"), r.map { it.band })
        assertEquals(listOf("무신사", "29CM", "에이블리", "네이버쇼핑"), ClothesMatch.byBand(r).map { it.item.mall })
        assertEquals(3, ClothesMatch.rank(items, shirt, budgetMax = 100000).size)
        assertTrue(ClothesMatch.why(r[0], shirt).startsWith("비슷함 ★"))
        assertTrue(ClothesMatch.why(r[0], shirt).contains("같은 셔츠·네이비·오버핏"))
        assertEquals("가격 확인", ClothesMatch.band(0))
    }
}
