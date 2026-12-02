package com.kekestudio.kimchi

import com.kekestudio.kimchi.friends.MiniApps
import org.junit.Assert.*
import org.junit.Test

class MiniAppsTest {
    private val page = "<!doctype html><html><body><div id=a></div><script>KimchiApp.save('1')</script></body></html>"

    @Test fun cleanStripsCodeFence() {
        assertEquals(page, MiniApps.clean("```html\n$page\n```"))
        assertEquals(page, MiniApps.clean("  $page  "))
    }

    @Test fun problemRejectsBadInput() {
        assertNull(MiniApps.problem("물 기록", page))
        assertNotNull(MiniApps.problem("", page))
        assertNotNull(MiniApps.problem("물 기록", "물 마시기 앱입니다. 버튼을 누르면 기록됩니다. 설명만 있는 글이에요."))
        assertNotNull(MiniApps.problem("물 기록", "<div>" + "x".repeat(MiniApps.MAX_HTML) + "</div>"))
    }

    @Test fun pickPrefersExactName() {
        val names = listOf("장보기 목록", "장보기", "물 기록")
        assertEquals("장보기", MiniApps.pick(names, "장보기"))
        assertEquals("물 기록", MiniApps.pick(names, "물"))
        assertEquals("물 기록", MiniApps.pick(names, "물 기록 앱"))
        assertNull(MiniApps.pick(names, "정산")); assertNull(MiniApps.pick(names, " "))
    }

    @Test fun sharedValueNewerWinsButNotFromFuture() {
        val now = 1_000_000_000_000L
        assertTrue(MiniApps.newer(now - 5, now - 10, now))
        assertFalse(MiniApps.newer(now - 10, now - 5, now))
        assertFalse(MiniApps.newer(now - 5, now - 5, now))
        assertFalse(MiniApps.newer(now + 3_600_000, now, now))   // 한 시간 앞선 시각으로 영영 이기려는 값은 버림
    }

    @Test fun wrapPutsSecurityHeadFirst() {
        val w = MiniAppActivity.wrap("<!DOCTYPE html><html><head><meta http-equiv=\"Content-Security-Policy\" content=\"default-src *\"></head></html>")
        assertTrue(w.startsWith("<!doctype html><meta charset"))
        assertTrue(w.indexOf("connect-src 'none'") in 0 until w.indexOf("default-src *"))
        assertEquals(1, Regex("(?i)<!doctype").findAll(w).count())
    }

    @Test fun routerOpensSkillToolForMiniAppAsks() {
        val all = com.kekestudio.kimchi.tools.ToolRegistry.names
        for (ask in listOf("미니앱 만들어 줘: 물 마시기 기록", "Make a mini app: Habit tracker", "ミニアプリを作って: 習慣チェック", "做一个小程序：喝水记录", "做一個迷你應用：喝水記錄", "가계부 앱 하나 만들어줘"))
            assertTrue(ask, "skill" in com.kekestudio.kimchi.tools.ToolRouter.pick(ask, "", all))
    }
}
