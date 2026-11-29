package com.kekestudio.kimchi

import org.junit.Assert.assertTrue
import org.junit.Test

/** '지금 AI 로 안 되는 해줘' 목록의 문장이 실제 해줘 항목에 있어야 한다(항목 문장이 바뀌면 설명이 조용히 빠지던 것을 막음) */
class CapabilityTest {
    @Test fun itemsExist() {
        val asks = DoListData.SECTIONS.flatMap { it.items }.map { it.koAsk }.toSet()
        (Capability.VISION + Capability.AUDIO + Capability.DRAW).forEach { assertTrue("해줘에 없음: $it", it in asks) }
    }
}
