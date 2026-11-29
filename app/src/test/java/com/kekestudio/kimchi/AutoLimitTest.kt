package com.kekestudio.kimchi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 자동으로 나가는 답의 횟수 한도(2026-11-27 보안 점검 C1·C3) */
class AutoLimitTest {
    private val now = 1_800_000_000_000L
    private fun ago(vararg minutes: Int) = minutes.map { now - it * 60_000L }

    @Test fun hourAndDayLimits() {
        assertTrue(AutoLimit.allow(emptyList(), now, 8, 20))
        assertTrue(AutoLimit.allow(ago(1, 2, 3, 4, 5, 6, 7), now, 8, 20))
        assertFalse(AutoLimit.allow(ago(1, 2, 3, 4, 5, 6, 7, 8), now, 8, 20))
        // 한 시간이 지난 것은 시간 한도에서 빠진다
        assertTrue(AutoLimit.allow(ago(61, 62, 63, 64, 65, 66, 67, 68), now, 8, 20))
        // 하루 한도
        assertFalse(AutoLimit.allow((1..20).map { now - it * 70 * 60_000L }.filter { now - it < 86_400_000L }.let { it + ago(100, 200, 300, 400, 500, 600) }.take(20), now, 8, 20))
        assertTrue(AutoLimit.allow((1..19).map { now - it * 70 * 60_000L }, now, 8, 20))
    }
}
