package com.kekestudio.kimchi

import com.kekestudio.kimchi.pc.PcComms
import org.junit.Assert.*
import org.junit.Test

/** PC 에서 전화·문자: 한도, 번호 묶기, 대화 묶기 */
class PcCommsTest {
    @Test fun 한_시간_한도를_넘으면_받지_않는다() {
        var t = emptyList<Long>(); val now = 10_000_000L
        repeat(PcComms.SMS_PER_HOUR) { t = PcComms.admit(t, now + it, PcComms.SMS_PER_HOUR)!! }
        assertNull(PcComms.admit(t, now + 100, PcComms.SMS_PER_HOUR))
        // 한 시간이 지나면 다시 된다(옛 기록은 버린다)
        val later = PcComms.admit(t, now + 3_600_000L + 200, PcComms.SMS_PER_HOUR)!!
        assertEquals(1, later.size)
        assertNull(PcComms.admit(listOf(now), now, 1)); assertNotNull(PcComms.admit(listOf(now + 5000), now, 1))   // 미래 시각 기록은 세지 않는다
    }

    @Test fun 같은_번호는_표기가_달라도_한_대화로_묶는다() {
        assertEquals("01055550101", PcComms.key("010-5555-0101")); assertEquals("01055550101", PcComms.key("+82 10-5555-0101"))
        assertEquals("15880000", PcComms.key("1588-0000")); assertEquals("KB국민", PcComms.key(" KB국민 "))
    }

    @Test fun 대화는_새것이_위로_안_읽은_수와_마지막_글() {
        val m = { a: String, b: String, at: Long, mine: Boolean, read: Boolean -> PcComms.Msg(a, b, at, mine, read) }
        val th = PcComms.threads(listOf(
            m("010-5555-0101", "예약 되나요?", 100, true, true), m("+821055550101", "네 가능합니다", 200, false, false), m("01055550101", "몇 시요?", 300, false, false),
            m("010-5555-0102", "감사합니다", 250, true, true), m("1588-0000", "[Web발신] 광고", 50, false, true)))
        assertEquals(listOf("01055550101", "01055550102", "15880000"), th.map { it.getString("key") })
        assertEquals("몇 시요?", th[0].getString("last")); assertEquals(2, th[0].getInt("unread")); assertFalse(th[0].getBoolean("mine"))
        assertTrue(th[1].getBoolean("mine")); assertEquals(0, th[1].getInt("unread"))
        assertEquals(2, PcComms.threads((1..50).map { m("0105555%04d".format(it), "x", it.toLong(), false, true) }, limit = 2).size)
        assertEquals(80, PcComms.threads(listOf(m("010", "가".repeat(500), 1, false, true)))[0].getString("last").length)
    }
}
