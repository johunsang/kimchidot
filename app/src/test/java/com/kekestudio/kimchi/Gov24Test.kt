package com.kekestudio.kimchi

import com.kekestudio.kimchi.phone.WebDownload
import com.kekestudio.kimchi.tools.gov.Gov24
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** 정부24: 말 → 민원 맞추기, 안내 화면 → 카드 */
class Gov24Test {
    private fun id(s: String) = Gov24.match(s)?.id

    @Test fun matchesCommonRequests() {
        assertEquals("resident_copy", id("주민등록등본 떼줘"))
        assertEquals("resident_copy", id("등본 좀 뽑아줘"))
        assertEquals("resident_copy", id("주민등록 초본 발급해줘"))
        assertEquals("move_in", id("전입신고 어떻게 해"))
        assertEquals("move_in", id("이사했는데 주소 옮기는 거 정부24에서 해줘"))
        assertEquals("family", id("가족관계증명서 떼줘"))
        assertEquals("health_ins", id("건강보험 자격득실 확인서 필요해"))
        assertEquals("income", id("소득금액증명 발급"))
        assertEquals("local_tax", id("지방세 납세증명서 떼줘"))
        assertEquals("national_tax", id("납세증명서 떼줘"))
        assertEquals("passport", id("여권 재발급 어떻게 해"))
        assertEquals("building", id("건축물대장 등본 떼줘"))
        assertEquals("license_renew", id("운전면허 갱신하고 싶어"))
        assertNull(id("오늘 날씨 어때"))
        assertNull(id(""))
    }

    @Test fun catalogCodesAreWellFormed() {
        assertEquals(Gov24.ALL.size, Gov24.ALL.map { it.id }.toSet().size)
        Gov24.ALL.forEach { m ->
            assertTrue("${m.id} 코드", m.code?.let { c -> Regex("^\\d{11}$").matches(c) } ?: true)
            assertTrue("${m.id} 코드 없으면 검색어", m.code != null || m.search.isNotBlank())
        }
        Gov24.SHORTCUTS.forEach { assertNotNull("바로가기 $it", Gov24.byId(it)) }
        assertEquals("https://www.gov.kr/mw/AA020InfoCappView.do?CappBizCD=13100000015", Gov24.guideUrl("13100000015"))
        assertTrue(Gov24.searchUrl("여권 재발급").startsWith("https://plus.gov.kr/search/?srhQuery=%EC%97%AC"))
    }

    @Test fun subKind() {
        assertEquals("초본", Gov24.subKind("초본 떼줘"))
        assertEquals("등본", Gov24.subKind("주민등록등본"))
        assertEquals("", Gov24.subKind("전입신고"))
    }

    @Test fun guideCardFromPage() {
        val raw = JSONObject().put("url", "https://www.gov.kr/mw/AA020InfoCappView.do?CappBizCD=13100000015")
            .put("title", "주민등록표 등본(초본) 발급")
            .put("fields", JSONObject().put("신청방법", "인터넷, 방문, 무인발급기").put("신청자격", "본인 또는 대리인(온라인은 대리인 신청 불가)")
                .put("발급서류", "주민등록표 등본(초본) (주민등록법 시행규칙: 별지 서식 18, 19호)").put("처리기간", "즉시(근무시간 내 3시간)").put("구비서류", "있음 ( 하단 참조 )")
                .put("수수료", "1통(400원) / 인터넷으로 발급받을 때는 무료임"))
            .put("docs", JSONArray(listOf("1. 본인이 신청하는 경우", "신분증 제시 (다음 중 1개: ① 주민등록증(모바일 주민등록증 포함), ② 청소년증)", "2. 대리인이 신청하는 경우", "대리인의 신분증 제시", "위임장(주민등록법 시행규칙 별지 제9호서식) 제출", "※ 관계법령에 따른 소송 경우", "「주민등록법 시행규칙」 별표1 참고")))
            .put("apply", "/main?a=AA040OfferMainFrmApp&capp_biz_cd=13100000015&tp_seq=")
        val c = Gov24.guideCard(raw.toString(), Gov24.byId("resident_copy"), "등본")!!
        assertEquals("info", c.getString("type"))
        assertEquals("주민등록표 등본(초본) 발급", c.getString("title"))
        val rows = c.getJSONArray("rows"); val m = (0 until rows.length()).associate { rows.getJSONObject(it).let { r -> r.getString("label") to r.getString("value") } }
        assertTrue(m["수수료"]!!.contains("무료"))
        assertTrue(m["처리 기간"]!!.contains("즉시"))
        assertTrue(m["필요 서류"]!!, m["필요 서류"]!!.startsWith("본인: 신분증 제시 / 대리인"))
        assertTrue(m["필요 서류"]!!.contains("대리인: "))
        assertFalse(m["필요 서류"]!!, m["필요 서류"]!!.contains("※") || m["필요 서류"]!!.contains("시행규칙"))
        assertEquals("주민등록표 등본(초본)", m["받는 서류"])
        assertTrue(m["고를 것"]!!.contains("등본"))
        assertEquals("https://www.gov.kr/main?a=AA040OfferMainFrmApp&capp_biz_cd=13100000015&tp_seq=", c.getString("url"))
        assertEquals("정부24에서 발급하기", c.getString("url_label"))
        assertTrue(c.getString("note").contains("직접"))
        assertNull(Gov24.guideCard("not json", null))
        assertNull(Gov24.guideCard("{\"fields\":{}}", null))
    }

    @Test fun loginPageDetect() {
        assertTrue(Gov24.isLoginPage("https://plus.gov.kr/login/?awqf=!2f"))
        assertTrue(Gov24.isLoginPage("https://www.gov.kr/mw/AA060UserLogin.do"))
        assertFalse(Gov24.isLoginPage("https://plus.gov.kr/mypage/mbrAplySrvcList/", "서비스 신청 내역 로그아웃"))
        assertTrue(Gov24.isLoginPage("https://plus.gov.kr/mypage/x", "로그인 간편인증 공동인증서"))
    }

    @Test fun pdfDetect() {
        assertTrue(WebDownload.isPdf("application/pdf", "x"))
        assertTrue(WebDownload.isPdf("application/octet-stream", "등본.PDF"))
        assertFalse(WebDownload.isPdf("text/html", "a.html"))
    }
}
