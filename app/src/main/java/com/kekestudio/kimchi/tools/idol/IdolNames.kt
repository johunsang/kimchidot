package com.kekestudio.kimchi.tools.idol

/** 멤버 한 명: 한글·영문 이름, 생일(공개 프로필, 모르면 빈칸) */
data class Member(val ko: String, val en: String, val birth: String = "")

/** 가수·그룹 한 팀. debut 는 공식 데뷔일(공개 정보) */
data class Idol(
    val ko: String, val en: String, val alias: List<String> = emptyList(),
    val members: List<Member> = emptyList(), val debut: String = "", val solo: Boolean = false,
) {
    /** 검색어: 뉴스는 한글, 음원(앨범)은 영문 */
    val newsQuery get() = ko
    val musicQuery get() = en
}

/** 찾은 결과: 팀(모르는 가수면 null)·멤버(멤버 이름으로 불렀으면) */
data class IdolHit(val idol: Idol?, val member: Member?, val raw: String) {
    /** 화면에 쓸 이름: "카리나(에스파)" / "에스파" / 모르는 가수는 들은 그대로 */
    val label get() = when {
        idol == null -> raw
        member != null && !idol.solo -> "${member.ko}(${idol.ko})"
        else -> idol.ko
    }
    /** 취향에 저장할 정식 이름: 팀 이름(멤버면 "카리나(에스파)") */
    val saveName get() = label
    val newsQuery get() = if (member != null && idol != null && !idol.solo) "${idol.ko} ${member.ko}" else idol?.ko ?: raw
    val musicQuery get() = idol?.en ?: raw
}

/**
 * 가수 이름 맞추기(안드로이드 없이 시험): 그룹·멤버·영문·한글·띄어쓰기·대소문자·별명.
 * 이름표에 없는 가수도 들은 이름 그대로 찾는다(idol=null).
 */
object IdolNames {
    private fun m(vararg p: String): List<Member> = p.map { s -> s.split("|").let { Member(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) } }

    val DB: List<Idol> = listOf(
        Idol("방탄소년단", "BTS", listOf("방탄", "bangtan"), m("RM|RM|1994-09-12", "진|Jin|1992-12-04", "슈가|Suga|1993-03-09", "제이홉|j-hope|1994-02-18",
            "지민|Jimin|1995-10-13", "뷔|V|1995-12-30", "정국|Jungkook|1997-09-01"), "2013-06-13"),
        Idol("블랙핑크", "BLACKPINK", listOf("블핑"), m("지수|Jisoo|1995-01-03", "제니|Jennie|1996-01-16", "로제|Rosé|1997-02-11", "리사|Lisa|1997-03-27"), "2016-08-08"),
        Idol("에스파", "aespa", emptyList(), m("카리나|Karina|2000-04-11", "지젤|Giselle|2000-10-30", "윈터|Winter|2001-01-01", "닝닝|Ningning|2002-10-23"), "2020-11-17"),
        Idol("뉴진스", "NewJeans", listOf("njz"), m("민지|Minji|2004-05-07", "하니|Hanni|2004-10-06", "다니엘|Danielle|2005-04-11", "해린|Haerin|2006-05-15", "혜인|Hyein|2008-04-21"), "2022-07-22"),
        Idol("아이브", "IVE", emptyList(), m("안유진|Yujin|2003-09-01", "가을|Gaeul", "레이|Rei", "장원영|Wonyoung|2004-08-31", "리즈|Liz", "이서|Leeseo"), "2021-12-01"),
        Idol("르세라핌", "LE SSERAFIM", listOf("르세라", "lesserafim"), m("김채원|Chaewon", "사쿠라|Sakura", "허윤진|Yunjin", "카즈하|Kazuha", "홍은채|Eunchae"), "2022-05-02"),
        Idol("트와이스", "TWICE", emptyList(), m("나연|Nayeon", "정연|Jeongyeon", "모모|Momo", "사나|Sana", "지효|Jihyo", "미나|Mina", "다현|Dahyun", "채영|Chaeyoung", "쯔위|Tzuyu"), "2015-10-20"),
        Idol("아이들", "i-dle", listOf("(여자)아이들", "여자아이들", "(g)i-dle", "gidle", "idle"), m("미연|Miyeon", "민니|Minnie", "소연|Soyeon", "우기|Yuqi", "슈화|Shuhua"), "2018-05-02"),
        Idol("세븐틴", "SEVENTEEN", listOf("세봉", "svt"), m("에스쿱스|S.Coups", "정한|Jeonghan", "조슈아|Joshua", "준|Jun", "호시|Hoshi", "원우|Wonwoo", "우지|Woozi",
            "디에잇|The8", "민규|Mingyu", "도겸|DK", "승관|Seungkwan", "버논|Vernon", "디노|Dino"), "2015-05-26"),
        Idol("스트레이 키즈", "Stray Kids", listOf("스키즈", "skz"), m("방찬|Bang Chan", "리노|Lee Know", "창빈|Changbin", "현진|Hyunjin", "한|Han", "필릭스|Felix", "승민|Seungmin", "아이엔|I.N"), "2018-03-25"),
        Idol("엔하이픈", "ENHYPEN", listOf("엔하"), m("정원|Jungwon", "희승|Heeseung", "제이|Jay", "제이크|Jake", "성훈|Sunghoon", "선우|Sunoo", "니키|Ni-ki"), "2020-11-30"),
        Idol("투모로우바이투게더", "TOMORROW X TOGETHER", listOf("투바투", "txt"), m("연준|Yeonjun", "수빈|Soobin", "범규|Beomgyu", "태현|Taehyun", "휴닝카이|Hueningkai"), "2019-03-04"),
        Idol("있지", "ITZY", emptyList(), m("예지|Yeji", "리아|Lia", "류진|Ryujin", "채령|Chaeryeong", "유나|Yuna"), "2019-02-12"),
        Idol("레드벨벳", "Red Velvet", listOf("레벨"), m("아이린|Irene", "슬기|Seulgi", "웬디|Wendy", "조이|Joy", "예리|Yeri"), "2014-08-01"),
        Idol("엑소", "EXO", emptyList(), m("수호|Suho", "시우민|Xiumin", "백현|Baekhyun", "찬열|Chanyeol", "디오|D.O.", "카이|Kai", "세훈|Sehun", "첸|Chen", "레이|Lay"), "2012-04-08"),
        Idol("엔시티 127", "NCT 127", listOf("nct127", "엔시티127"), m("태용|Taeyong", "도영|Doyoung", "재현|Jaehyun", "마크|Mark", "해찬|Haechan", "정우|Jungwoo", "쟈니|Johnny", "유타|Yuta"), "2016-07-07"),
        Idol("엔시티 드림", "NCT DREAM", listOf("엔드림", "nctdream"), m("런쥔|Renjun", "제노|Jeno", "재민|Jaemin", "지성|Jisung", "천러|Chenle"), "2016-08-25"),
        Idol("엔시티 위시", "NCT WISH", listOf("nctwish"), m("시온|Sion", "리쿠|Riku", "유우시|Yushi", "재희|Jaehee", "료|Ryo", "사쿠야|Sakuya"), "2024-02-21"),
        Idol("라이즈", "RIIZE", emptyList(), m("쇼타로|Shotaro", "은석|Eunseok", "성찬|Sungchan", "원빈|Wonbin", "소희|Sohee", "앤톤|Anton"), "2023-09-04"),
        Idol("제로베이스원", "ZEROBASEONE", listOf("제베원", "zb1"), m("성한빈|Hanbin", "김지웅|Jiwoong", "장하오|Zhang Hao", "석매튜|Matthew", "김태래|Taerae", "리키|Ricky", "김규빈|Gyuvin", "박건욱|Gunwook", "한유진|Yujin"), "2023-07-10"),
        Idol("보이넥스트도어", "BOYNEXTDOOR", listOf("보넥도"), m("성호|Sungho", "리우|Riwoo", "재현|Jaehyun", "태산|Taesan", "이한|Leehan", "운학|Woonhak"), "2023-05-30"),
        Idol("투어스", "TWS", emptyList(), m("신유|Shinyu", "도훈|Dohoon", "영재|Youngjae", "한진|Hanjin", "지훈|Jihoon", "경민|Kyungmin"), "2024-01-22"),
        Idol("아일릿", "ILLIT", emptyList(), m("윤아|Yunah", "민주|Minju", "모카|Moka", "원희|Wonhee", "이로하|Iroha"), "2024-03-25"),
        Idol("베이비몬스터", "BABYMONSTER", listOf("베몬"), m("루카|Ruka", "파리타|Pharita", "아사|Asa", "아현|Ahyeon", "라미|Rami", "로라|Rora", "치키타|Chiquita"), "2024-04-01"),
        Idol("엔믹스", "NMIXX", emptyList(), m("릴리|Lily", "해원|Haewon", "설윤|Sullyoon", "배이|Bae", "지우|Jiwoo", "규진|Kyujin"), "2022-02-22"),
        Idol("키스오브라이프", "KISS OF LIFE", listOf("키오프"), m("쥴리|Julie", "나띠|Natty", "벨|Belle", "하늘|Haneul"), "2023-07-05"),
        Idol("에이티즈", "ATEEZ", emptyList(), m("홍중|Hongjoong", "성화|Seonghwa", "윤호|Yunho", "여상|Yeosang", "산|San", "민기|Mingi", "우영|Wooyoung", "종호|Jongho"), "2018-10-24"),
        Idol("데이식스", "DAY6", emptyList(), m("성진|Sungjin", "영케이|Young K", "원필|Wonpil", "도운|Dowoon"), "2015-09-07"),
        Idol("샤이니", "SHINee", emptyList(), m("온유|Onew", "키|Key", "민호|Minho", "태민|Taemin"), "2008-05-25"),
        Idol("소녀시대", "Girls' Generation", listOf("소시", "snsd"), m("태연|Taeyeon", "써니|Sunny", "티파니|Tiffany", "효연|Hyoyeon", "유리|Yuri", "수영|Sooyoung", "윤아|Yoona", "서현|Seohyun"), "2007-08-05"),
        Idol("빅뱅", "BIGBANG", emptyList(), m("지드래곤|G-Dragon", "태양|Taeyang", "대성|Daesung"), "2006-08-19"),
        Idol("플레이브", "PLAVE", emptyList(), m("예준|Yejun", "노아|Noah", "밤비|Bamby", "은호|Eunho", "하민|Hamin"), "2023-03-12"),
        Idol("큐더블유이알", "QWER", listOf("qwer"), m("쵸단|Chodan", "마젠타|Magenta", "히나|Hina", "시연|Siyeon"), "2023-10-18"),
        Idol("하츠투하츠", "Hearts2Hearts", listOf("하투하"), emptyList(), "2025-02-24"),
        Idol("아이유", "IU", listOf("이지은"), listOf(Member("아이유", "IU", "1993-05-16")), "2008-09-18", solo = true),
        Idol("임영웅", "Lim Young Woong", listOf("영웅"), listOf(Member("임영웅", "Lim Young Woong")), solo = true),
        Idol("태연", "TAEYEON", emptyList(), listOf(Member("태연", "Taeyeon")), solo = true),
        Idol("지드래곤", "G-DRAGON", listOf("gd", "권지용"), listOf(Member("지드래곤", "G-Dragon")), solo = true),
    )

    /** 이름 비교용: 소문자, 띄어쓰기·기호 없앰 */
    fun norm(s: String) = s.lowercase().replace(Regex("[\\s·.,'’()\\[\\]_-]+"), "")

    private fun teamKeys(i: Idol) = (listOf(i.ko, i.en) + i.alias).map(::norm).filter { it.isNotEmpty() }

    /**
     * 한 이름 찾기. 순서: 팀 이름·별명 → "팀 멤버" → 멤버 이름(여러 팀에 같은 이름이면 팀 이름이 같이 나와야 함).
     * 솔로 가수는 멤버 이름이 곧 팀 이름.
     */
    fun find(q: String): IdolHit? {
        val n = norm(q); if (n.length < 1) return null
        DB.firstOrNull { n in teamKeys(it) }?.let { return IdolHit(it, if (it.solo) it.members.firstOrNull() else null, q.trim()) }
        // "에스파 카리나", "카리나 에스파", "aespa karina"
        for (i in DB) for (k in teamKeys(i)) if (k.length >= 2 && n.contains(k)) {
            val rest = n.replace(k, "")
            i.members.firstOrNull { norm(it.ko) == rest || (it.en.isNotEmpty() && norm(it.en) == rest) }?.let { return IdolHit(i, it, q.trim()) }
        }
        val byMember = DB.flatMap { i -> i.members.filter { norm(it.ko) == n || (it.en.length >= 3 && norm(it.en) == n) }.map { i to it } }
        if (byMember.size == 1) return byMember[0].let { (i, mm) -> IdolHit(i, mm, q.trim()) }
        return null
    }

    /** 이름표에 없으면 들은 그대로(모르는 가수) */
    fun findOrRaw(q: String): IdolHit = find(q) ?: IdolHit(null, null, q.trim())

    /** 글 안에 나온 이름표 가수들(뉴스 제목·라인업에서 뽑기). 2글자 이상 팀 이름·별명만, 겹치면 긴 이름 먼저 */
    fun mentioned(text: String): List<Idol> {
        val t = norm(text)
        return DB.filter { i -> teamKeys(i).any { k -> k.length >= 2 && k !in COMMON && t.contains(k) } }
    }

    /** 보통 낱말과 같은 이름(아이들=어린이, 있지=있다). 글에서 뽑을 땐 영문·다른 별명으로만 */
    private val COMMON = setOf("아이들", "idle", "있지", "진", "영웅", "gd")

    /** 이 글이 그 가수 이야기인가(뉴스 거르기). 이름표에 없으면 들은 이름이 들어 있는지 */
    fun about(text: String, hit: IdolHit): Boolean {
        val t = norm(text)
        val keys = hit.idol?.let { teamKeys(it) } ?: listOf(norm(hit.raw))
        val mk = hit.member?.let { listOf(norm(it.ko), norm(it.en)).filter { k -> k.length >= 2 } }.orEmpty()
        val strong = keys.filter { it.length >= 2 && it !in COMMON }.ifEmpty { keys }
        return strong.any { it.length >= 2 && t.contains(it) } || mk.any { it !in COMMON && t.contains(it) }
    }

    private val LIKE = listOf(
        Regex("(?:좋아하는|제일 좋아하는|요즘 빠진|덕질하는|최애)\\s*(?:아이돌|가수|그룹|멤버|밴드)?(?:은|는|이|가)?\\s*([^,.!?~\\n]{1,24}?)(?:이야|야|예요|이에요|임|입니다|이다|다|요)?\\s*(?:[,.!?~]|$)"),
        Regex("([^,.!?~\\s]{1,16}(?:\\s[^,.!?~\\s]{1,10})?)\\s*(?:팬이야|팬이에요|팬임|팬입니다|덕후야|덕질 중|좋아해|좋아함|좋아합니다|최애야)"),
        Regex("최애\\s*(?:는|은)?\\s*([^,.!?~\\n]{1,24}?)\\s*(?:이야|야|예요|이에요|임)?\\s*(?:[,.!?~]|$)"),
    )

    /**
     * 사용자 말에서 '좋아하는 가수' 알아채기(묻지 않고 저장할 것). 이름표에 있는 이름만 확정으로 돌려준다
     * (모르는 이름은 모델이 idol_info(like) 로 넣는다 — 오탐 방지).
     */
    fun favoriteFrom(text: String): IdolHit? {
        if (Regex("싫어|별로|안 좋아|관심 없").containsMatchIn(text)) return null
        for (re in LIKE) for (mt in re.findAll(text)) {
            val cand = mt.groupValues[1].trim().trimEnd('은', '는', '이', '가').trim()
            find(cand)?.let { return it }
            // "나 에스파 카리나 팬이야" 처럼 앞에 말이 더 붙은 경우: 뒤에서부터 낱말 묶음
            val w = cand.split(Regex("\\s+"))
            for (k in w.indices) find(w.drop(k).joinToString(" "))?.let { return it }
        }
        return null
    }
}
