package com.kekestudio.kimchi

import com.kekestudio.kimchi.friends.Skills
import com.kekestudio.kimchi.services.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** 맞을 때만 넣기: 서비스 안내와 내 스킬을 부탁 글·주소로 고른다 */
class WhenPickTest {
    @Test fun alwaysOn() {
        val p = ServiceRegistry.pick("안녕", "")
        assertTrue(CommonRulesService in p); assertFalse(NaverService in p); assertFalse(PhoneService in p)
        assertTrue(NaverService in ServiceRegistry.pick("네이버에서 찾아 줘", "")); assertTrue(PhoneService in ServiceRegistry.pick("방금 찍은 사진 보여 줘", ""))
        assertFalse(CoupangService in p); assertFalse(TrainService in p)
    }
    @Test fun byWord() {
        val p = ServiceRegistry.pick("부산 가는 KTX 빈자리 봐 줘", "")
        assertTrue(TrainService in p); assertFalse(NotionService in p); assertFalse(TelecomService in p)
    }
    @Test fun byUrl() {
        assertTrue(CoupangService in ServiceRegistry.pick("이거 봐 줘", "https://www.coupang.com/vp/products/1"))
        assertTrue(NotionService in ServiceRegistry.forUrl("https://www.notion.so/abc"))
        assertTrue(ServiceRegistry.forUrl("").isEmpty())
    }
    @Test fun smallerThanAll() {
        val all = ServiceRegistry.text(); val some = ServiceRegistry.text(ServiceRegistry.pick("내일 날씨 어때", ""))
        assertTrue("줄지 않음 ${some.length}/${all.length}", some.length < all.length / 3)
        assertTrue(some.contains("more_tools")); assertTrue(some.contains("쿠팡"))
        assertEquals(all, ServiceRegistry.text(null))
    }
    @Test fun everyGuideListed() = ServiceRegistry.all.forEach { assertTrue(it.title, it.guide.isNotBlank()) }

    private fun sk(name: String, desc: String, w: String = "") = JSONObject().put("name", name).put("desc", desc).put("when", w).put("good", 0).put("bad", 0)
    @Test fun keywords() {
        val k = Skills.keywords("쿠팡에서 최저가를 찾아줘")
        assertTrue(k.toString(), "쿠팡" in k && "최저가" in k); assertFalse("찾아줘" in k)
    }
    @Test fun matchByWhenOrName() {
        assertEquals(2, Skills.match(sk("x", "", "쿠팡,재입고"), "쿠팡 재입고 알려줘"))
        assertEquals(1, Skills.match(sk("기차표 보기", "KTX 빈자리"), "기차표 있나 봐 줘"))
        assertEquals(0, Skills.match(sk("기차표 보기", "KTX 빈자리"), "날씨 어때"))
    }
    @Test fun promptFew() { val p = Skills.promptOf(listOf(sk("가", "설명1"), sk("나", "설명2")), "아무 말"); assertTrue(p.contains("설명1") && p.contains("설명2")) }
    @Test fun promptManyOnlyMatched() {
        val l = (1..12).map { sk("스킬$it", "설명$it", "낱말$it") }
        val p = Skills.promptOf(l, "낱말7 해 줘")
        assertTrue(p.contains("설명7")); assertFalse(p.contains("설명3")); assertTrue(p.contains("스킬3"))
    }
}
