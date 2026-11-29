package com.kekestudio.kimchi.tools.spam

/** 모르는 번호: 공개 검색 결과 글자에서 신고 건수·종류를 뽑는다. 안드로이드 없이 단위 테스트한다 */
object SpamCheck {
    data class Result(val number: String, val reports: Int, val kinds: List<String>, val official: String, val verdict: String) {
        fun line(): String = "$number · $verdict" +
            (if (kinds.isNotEmpty()) " · ${kinds.joinToString("·")}" else "") +
            (if (reports > 0) " 신고 ${reports}건" else "") + (if (official.isNotEmpty()) " · $official" else "")
    }

    val KINDS = linkedMapOf(
        "보이스피싱" to listOf("보이스피싱", "피싱", "사기", "스미싱", "사칭"),
        "대출 광고" to listOf("대출", "저금리", "햇살론", "대환"),
        "보험 권유" to listOf("보험"),
        "텔레마케팅" to listOf("텔레마케팅", "판촉", "영업", "가입 권유", "통신사 변경", "인터넷 가입", "휴대폰 개통"),
        "주식·리딩방" to listOf("리딩방", "주식", "코인", "투자"),
        "도박·불법" to listOf("도박", "카지노", "토토", "불법"),
        "광고" to listOf("광고", "홍보", "분양"),
        "여론조사" to listOf("여론조사", "설문"),
        "택배·배송" to listOf("택배", "배송"),
    )

    /** 하이픈 넣은 모양: 01012345678 → 010-1234-5678, 0212345678 → 02-1234-5678, 15885000 → 1588-5000 */
    fun format(raw: String): String {
        val d = raw.filter { it.isDigit() }.let { if (it.startsWith("82") && it.length >= 11) "0" + it.substring(2) else it }
        return when {
            d.length == 8 && Regex("^1[5-9]\\d{2}").containsMatchIn(d) -> "${d.take(4)}-${d.drop(4)}"
            d.startsWith("02") && d.length in 9..10 -> "02-${d.substring(2, d.length - 4)}-${d.takeLast(4)}"
            d.length == 11 -> "${d.take(3)}-${d.substring(3, 7)}-${d.takeLast(4)}"
            d.length == 10 -> "${d.take(3)}-${d.substring(3, 6)}-${d.takeLast(4)}"
            d.length == 12 && d.startsWith("0507") -> "${d.take(4)}-${d.substring(4, 8)}-${d.takeLast(4)}"
            else -> d
        }
    }

    /** 검색 결과 글자를 읽어 판단. 번호 둘레(앞뒤 200자) 글자만 본다 */
    fun analyze(number: String, page: String): Result {
        val f = format(number); val digits = f.filter { it.isDigit() }
        val t = page.replace(Regex("\\s+"), " ")
        // 번호가 나온 곳 둘레만(다른 광고 글이 섞이지 않게). 번호가 없으면 정보 없음
        val spots = Regex(Regex.escape(f) + "|" + digits).findAll(t).map { t.substring(maxOf(0, it.range.first - 200), minOf(t.length, it.range.last + 200)) }.toList()
        if (spots.isEmpty()) return Result(f, 0, emptyList(), "", "정보 없음")
        val near = spots.joinToString(" ")
        val reports = Regex("(?:신고|스팸|차단)\\s*(?:수|건수|횟수)?\\s*[:：]?\\s*(\\d{1,6})\\s*(?:건|회|명)|(\\d{1,6})\\s*(?:건|회|명)(?:의)?\\s*(?:신고|스팸|차단)")
            .findAll(near).mapNotNull { (it.groupValues[1].ifEmpty { it.groupValues[2] }).toIntOrNull() }.maxOrNull() ?: 0
        val kinds = KINDS.filter { (_, keys) -> keys.any { near.contains(it) } }.keys.toMutableList()
        // '사칭 주의'처럼 공식 번호 안내에 붙는 말은 종류로 세지 않는다
        val official = Regex("([가-힣A-Za-z]{2,15})\\s*(공식|대표번호|고객센터|콜센터)").find(near)?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }.orEmpty()
        val isOfficial = official.isNotEmpty() && Regex("공식 확인|공식 고객센터|대표번호|고객센터").containsMatchIn(near) && reports < 5
        if (isOfficial) kinds.remove("보이스피싱")
        val verdict = when {
            isOfficial -> "공식 번호로 보임"
            kinds.contains("보이스피싱") -> "위험(사기 의심)"
            reports >= 3 || kinds.any { it != "택배·배송" && it != "여론조사" } && Regex("스팸|신고|차단").containsMatchIn(near) -> "주의(스팸 신고 있음)"
            kinds.isNotEmpty() -> "참고"
            else -> "정보 없음"
        }
        return Result(f, reports, if (isOfficial) emptyList() else kinds.take(3), official, verdict)
    }

    fun searchUrl(number: String) = "https://m.search.naver.com/search.naver?query=" + java.net.URLEncoder.encode("${format(number)} 스팸", "UTF-8")
}
