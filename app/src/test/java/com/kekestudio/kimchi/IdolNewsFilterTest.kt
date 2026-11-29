package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.idol.IdolApi
import com.kekestudio.kimchi.tools.idol.IdolNames
import org.junit.Assert.*
import org.junit.Test

/** 가수 카드에는 그 가수 기사만(다른 가수 기사 본문에 한 번 스친 것은 뺀다) */
class IdolNewsFilterTest {
    private val iu = IdolNames.find("아이유")!!
    @Test fun titleMention() = assertTrue(IdolApi.aboutNews("아이유, 내년 봄 새 앨범 예고", "", iu))
    @Test fun otherArtistArticle() = assertFalse(IdolApi.aboutNews("데이식스 원필, 55억 한강뷰 아파트 현금 매입", "아이유 등이 거주한 것으로 알려진 아파트다", iu))
    @Test fun passingMention() = assertFalse(IdolApi.aboutNews("연말 가요 시상식 라인업 공개", "아이유를 비롯해 여러 가수가 출연한다", iu))
    @Test fun bodyAboutSinger() = assertTrue(IdolApi.aboutNews("데뷔 18주년 맞아 기부", "가수 아이유가 기부했다. 아이유는 매년 기념일마다 기부를 이어 왔다", iu))
    // 제목에 이름이 있어도 "아이유도 살았던", "아이유처럼"처럼 곁들이면 다른 사람 기사
    @Test fun sideMentionInTitle() {
        assertFalse(IdolApi.aboutNews("원필, 아이유도 살았던 그곳 55억 현금 매입", "한강뷰 아파트를 샀다", iu))
        assertFalse(IdolApi.aboutNews("제2의 아이유처럼… 신인 가수 데뷔", "신인이 데뷔했다", iu))
    }
    @Test fun sideMentionButBodyAboutSinger() = assertTrue(IdolApi.aboutNews("아이유도 놀란 무대", "가수 아이유가 직접 무대에 올랐다. 아이유는 관객과 함께 노래했다", iu))
    @Test fun normalTitleStillPasses() {
        assertTrue(IdolApi.aboutNews("아이유, 데뷔 18주년 맞아 팬들에게 편지", "", iu))
        assertTrue(IdolApi.aboutNews("IU 새 앨범 발매", "", iu))
        assertTrue(IdolApi.aboutNews("아이유가 부른 OST 1위", "", iu))
    }
    // 2026-11-20 실제 기사: 이름 나열·피처링으로만 본문에 두 번 나온 남의 기사
    @Test fun listOrFeatInBody() {
        assertFalse(IdolApi.aboutNews("유픽, '2026 다날 에이판 스타 어워즈' 본선 투표 오픈···변우석·허...", "설인아, 아이유, 하지원 등 쟁쟁한 배우들이 본선 진출. 글로벌 스타상 부문은 변우석, 안효섭, 김유정, 장기용, 아이유...", iu))
        assertFalse(IdolApi.aboutNews("'조이♥' 크러쉬, 크리스마스는 팬들과 보낸다..연말 콘서트 티켓 오픈", "아이유)'을 비롯한 다채로운 곡을 라이브 밴드와 함께 선보이며... 아이유)'으로 '음원 강자' 면모를 과시하고 있다", iu))
    }
    // "아이유도 컴백"은 그 가수 기사, "에스파에 안 꿀린"처럼 견주기만 하면 남의 기사
    @Test fun alsoIsStillAbout() = assertTrue(IdolApi.aboutNews("아이유도 컴백, 연말 가요계 달군다", "", iu))
    @Test fun comparedOnly() {
        val ae = IdolNames.find("에스파")!!
        assertFalse(IdolApi.aboutNews("'20대' 에스파에 안 꿀린 40대 배우의 미모", "화보를 공개했다", ae))
        assertFalse(IdolApi.aboutNews("아이브, 블랙핑크·에스파 제쳤다…'마마' 여자 그룹상 수상", "아이브가 수상했다", ae))
        assertTrue(IdolApi.aboutNews("에스파, 블랙핑크 제쳤다…음원 1위", "에스파가 1위", ae))
        assertFalse(IdolApi.aboutNews("아이유 닮은꼴 신인 배우 화제", "신인 배우가 화제다", iu))
    }
}
