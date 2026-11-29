package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.ToolRouter
import org.junit.Assert.*
import org.junit.Test

/** 가수라는 낱말 없이 이름만 말해도 가수 도구가 들어간다(2026-11-20: "아이유 요즘 뭐 해?"가 뉴스 검색으로 빠져 엉뚱한 기사를 줬다) */
class IdolRouteTest {
    private val all = listOf("idol_info", "web_search", "show_info")
    @Test fun nameOnly() {
        assertTrue("idol_info" in ToolRouter.pick("아이유 요즘 뭐 해?", "", all))
        assertTrue("idol_info" in ToolRouter.pick("BTS 다음 일정", "", all))
    }
    @Test fun plainWordsDoNotMatch() {
        assertFalse("idol_info" in ToolRouter.pick("아이들 학교 방학 언제야", "", all))
        assertFalse("idol_info" in ToolRouter.pick("내일 날씨 어때", "", all))
    }
    // "영상"이라는 말 없이 예고편만 물어도 영상 찾기 도구가 들어간다
    @Test fun trailerAsksGetVideoTool() {
        for (q in listOf("帮我找一下电影《寄生虫》的预告片", "Show me the trailer for the movie Parasite", "기생충 예고편 보여줘", "그 앨범 타이틀곡 뮤비 틀어줘", "에스파 뮤직비디오 보여줘"))
            assertTrue(q, "youtube_videos" in ToolRouter.pick(q, "", all + "youtube_videos"))
    }
}
