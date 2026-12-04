package com.kekestudio.kimchi

import org.junit.Assert.*
import org.junit.Test

class RepeatGuardTest {
    @Test fun firstCallAndChangedResultGetNoNote() {
        val g = RepeatGuard()
        assertEquals("", g.note("browser_scroll", "{}", "글 3개"))
        assertEquals("", g.note("browser_scroll", "{}", "글 5개"))          // 결과가 달라졌으면 통하고 있는 것
        assertEquals("", g.note("browser_scroll", "{\"n\":2}", "글 5개"))   // 값이 다르면 다른 방법
    }
    @Test fun sameResultTwiceTellsToChangeMethod() {
        val g = RepeatGuard()
        g.note("browser_scroll", "{}", "글 3개")
        assertTrue(g.note("browser_scroll", "{}", "글 3개").contains("다른 방법"))
        assertTrue(g.note("browser_scroll", "{}", "글 3개").contains("3번"))
        assertEquals("", g.note("browser_scroll", "{}", "글 4개"))          // 달라지면 다시 처음부터
        assertTrue(g.note("browser_scroll", "{}", "글 4개").contains("다른 방법"))
    }

    @org.junit.Test fun hitsCountOnlyStuckRepeatsAndReset() {
        val g = RepeatGuard()
        g.note("a", "{}", "x"); g.note("a", "{}", "x"); org.junit.Assert.assertEquals(0, g.takeHits())
        g.note("a", "{}", "x"); org.junit.Assert.assertEquals(1, g.takeHits()); org.junit.Assert.assertEquals(0, g.takeHits())
    }
}
