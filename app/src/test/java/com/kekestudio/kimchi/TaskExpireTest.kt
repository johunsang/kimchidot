package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test

class TaskExpireTest {
    private val today = "2026-11-12"
    @Test fun pastDeleted() { assertTrue(Store.expired("2026-11-11", today)); assertTrue(Store.expired("2025-12-31 09:00", today)) }
    @Test fun todayKept() = assertFalse(Store.expired("2026-11-12", today))
    @Test fun futureKept() { assertFalse(Store.expired("2026-11-13", today)); assertFalse(Store.expired("2027-01-01", today)) }
    @Test fun noDateKept() { assertFalse(Store.expired("", today)); assertFalse(Store.expired("내일", today)) }
    @Test fun otherFormats() { assertTrue(Store.expired("2026.11.1", today)); assertFalse(Store.expired("2026/12/1", today)) }
}
