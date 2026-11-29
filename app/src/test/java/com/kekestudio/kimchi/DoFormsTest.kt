package com.kekestudio.kimchi

import org.junit.Assert.assertTrue
import org.junit.Test

class DoFormsTest {
    private val asks = DoListData.SECTIONS.flatMap { it.items }.map { it.koAsk }.toSet()

    @Test fun everyFormIsARealItem() {
        val f = DoForms::class.java.getDeclaredField("F").apply { isAccessible = true }.get(DoForms) as Map<*, *>
        f.keys.forEach { assertTrue("입력 창이 있는데 해줘 항목에 없음: $it", it in asks) }
    }

    @Test fun outboundItemsHaveForms() {
        // 남에게 가는 일·예약은 반드시 입력 창
        listOf("병원에 문자로 물어봐 줘", "가게에 문자로 물어봐 줘", "식당 예약해 줘", "미용실 예약해 줘", "아침에 전화로 깨워 줘", "나중에 보낼 문자 예약해 줘", "가게에 대신 전화해서 물어봐 줘")
            .forEach { assertTrue("입력 창 없음: $it", DoForms.has(it)) }
    }

    @Test fun everyItemAsksBeforeStarting() {
        asks.forEach { assertTrue("시작 전 질문이 없음: $it", DoForms.has(it) && DoForms.slots(it).isNotEmpty()) }
    }

    @Test fun blankPlaceSaysUndecided() {
        val s = DoForms.slots("식당 예약해 줘")
        val t = DoForms.compose("식당 예약해 줘", s.map { it to if (it.kind == "place") "" else "x" })
        assertTrue(t.contains("식당: (정하지 않음)"))
    }

    @Test fun noExampleValuesInAsks() {
        val bad = Regex("\\d+시|\\d+명|삼성전자|도쿄|오사카|제주|부산|강남|KE\\d|에어팟|치킨|휴지|세제")
        asks.forEach { assertTrue("부탁 문장에 예시 값: $it", !bad.containsMatchIn(it)) }
    }
}
