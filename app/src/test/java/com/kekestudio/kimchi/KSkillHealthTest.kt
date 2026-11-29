package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.kskill.KSkillHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KSkillHealthTest {
    private val health = """{"ok":true,"upstreams":{"airKoreaConfigured":true,"seoulOpenApiConfigured":false,"kopisConfigured":false,"evChargerConfigured":true}}"""
    @Test fun offKeys() = assertEquals(setOf("seoulOpenApi", "kopis"), KSkillHealth.offFrom(health))
    @Test fun hidesOnlyMissing() {
        val off = KSkillHealth.offFrom(health)
        assertFalse(KSkillHealth.available("seoul-subway-arrival", off))
        assertFalse(KSkillHealth.available("kopis-performance-search", off))
        assertTrue(KSkillHealth.available("korean-law-search", off))   // 이 응답에는 꺼졌다는 말이 없다
        assertTrue(KSkillHealth.available("ev-charger-nearby", off))    // 키가 필요 없는 스킬
        assertTrue(KSkillHealth.available("cheap-gas-nearby", off))     // 오피넷 키가 없어도 지도 가격으로 된다
    }
    @Test fun brokenAnswerHidesKnownMissing() = assertFalse(KSkillHealth.available("seoul-bike", KSkillHealth.offFrom("not json")))
    /** 대응표의 스킬 이름이 실제 설명서에 있어야 한다 */
    @Test fun needNamesExist() {
        val dir = listOf("src/main/assets/kskill", "app/src/main/assets/kskill").map { java.io.File(it) }.first { it.isDirectory }
        KSkillHealth.NEED.keys.forEach { assertTrue("설명서 없음: $it", java.io.File(dir, "$it.md").exists()) }
    }
}
