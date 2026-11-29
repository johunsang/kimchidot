package com.kekestudio.kimchi.tools

/**
 * 카드에 나오는 한국어 고정 낱말(영업 상태·업종·장르·OTT·길찾기·공휴일)을 쓰는 언어로 바꾼다.
 * 고유명사(가게·역·도시·사람·기관·작품 이름)와 주소, 기사 제목은 번역하지 않는다(2026-11-21 사용자 "고유명사는 전부 번역할 필요가 없어"). 앞뒤가 한글이면 낱말로 보지 않는다.
 * 값 순서: en · zh-CN · zh-TW · ja. 2026-11-21 사용자 지시("각 언어로 대답하는 것을 무조건 다시").
 */
object Words {
    private val LANGS = listOf("en", "zh-CN", "zh-TW", "ja")
    private fun same(s: String) = listOf(s, s, s, s)

    private val DICT: Map<String, List<String>> = linkedMapOf(
        // 영업 상태
        "금일영업마감" to listOf("Closed for today", "今日已打烊", "今日已打烊", "本日の営業終了"),
        "곧 영업 종료" to listOf("Closing soon", "即将打烊", "即將打烊", "まもなく閉店"),
        "24시간 영업" to listOf("Open 24 hours", "24小时营业", "24小時營業", "24時間営業"),
        "24시간 진료" to listOf("Open 24 hours", "24小时接诊", "24小時看診", "24時間診療"),
        "임시 휴업" to listOf("Temporarily closed", "暂停营业", "暫停營業", "臨時休業"),
        "영업 중" to listOf("Open now", "营业中", "營業中", "営業中"), "영업중" to listOf("Open now", "营业中", "營業中", "営業中"),
        "영업 전" to listOf("Not open yet", "尚未营业", "尚未營業", "営業前"), "영업전" to listOf("Not open yet", "尚未营业", "尚未營業", "営業前"),
        "영업 종료" to listOf("Closed", "已打烊", "已打烊", "営業終了"), "영업종료" to listOf("Closed", "已打烊", "已打烊", "営業終了"),
        "진료 중" to listOf("Open now", "接诊中", "看診中", "診療中"), "진료중" to listOf("Open now", "接诊中", "看診中", "診療中"),
        "진료 종료" to listOf("Closed", "已停诊", "已停診", "診療終了"), "진료종료" to listOf("Closed", "已停诊", "已停診", "診療終了"),
        "정기휴무" to listOf("Regular day off", "定期休息", "定期公休", "定休日"), "휴무일" to listOf("Day off", "休息日", "公休日", "定休日"),
        "휴무" to listOf("Day off", "休息", "公休", "休み"), "브레이크타임" to listOf("Break time", "休息时间", "休息時間", "休憩中"),
        "영업시간" to listOf("Hours", "营业时间", "營業時間", "営業時間"),
        // 업종
        "약국" to listOf("Pharmacy", "药店", "藥局", "薬局"), "병원" to listOf("Hospital", "医院", "醫院", "病院"), "의원" to listOf("Clinic", "诊所", "診所", "クリニック"),
        "치과" to listOf("Dentist", "牙科", "牙科", "歯科"), "소아과" to listOf("Pediatrics", "儿科", "小兒科", "小児科"), "내과" to listOf("Internal medicine", "内科", "內科", "内科"),
        "응급실" to listOf("ER", "急诊室", "急診室", "救急外来"), "음식점" to listOf("Restaurant", "餐厅", "餐廳", "レストラン"),
        "한식" to listOf("Korean food", "韩餐", "韓式料理", "韓国料理"), "중식" to listOf("Chinese food", "中餐", "中式料理", "中華料理"),
        "일식" to listOf("Japanese food", "日料", "日式料理", "和食"), "양식" to listOf("Western food", "西餐", "西餐", "洋食"),
        "분식" to listOf("Snack food", "小吃", "小吃", "粉食"), "카페" to listOf("Cafe", "咖啡店", "咖啡廳", "カフェ"),
        "편의점" to listOf("Convenience store", "便利店", "便利商店", "コンビニ"), "주유소" to listOf("Gas station", "加油站", "加油站", "ガソリンスタンド"),
        "마트" to listOf("Supermarket", "超市", "超市", "スーパー"), "은행" to listOf("Bank", "银行", "銀行", "銀行"),
        "주차장" to listOf("Parking", "停车场", "停車場", "駐車場"), "관광명소" to listOf("Attraction", "景点", "景點", "観光名所"),
        "숙박" to listOf("Lodging", "住宿", "住宿", "宿泊"), "베이커리" to listOf("Bakery", "面包店", "麵包店", "ベーカリー"), "술집" to listOf("Bar", "酒吧", "酒吧", "居酒屋"),
        "지하철역" to listOf("Subway station", "地铁站", "地鐵站", "地下鉄駅"),
        // 영화·OTT
        "넷플릭스 오리지널" to listOf("Netflix Original", "Netflix 原创", "Netflix 原創", "Netflix オリジナル"),
        "넷플릭스" to same("Netflix"), "디즈니+" to same("Disney+"), "티빙" to same("TVING"), "쿠팡플레이" to same("Coupang Play"), "웨이브" to same("Wavve"),
        "왓챠" to same("Watcha"), "애플TV" to same("Apple TV"), "프라임 비디오" to same("Prime Video"), "라프텔" to same("Laftel"),
        "감독" to listOf("Director", "导演", "導演", "監督"), "연출" to listOf("Director", "导演", "導演", "演出"), "출연" to listOf("Cast", "主演", "主演", "出演"),
        "부가 채널" to listOf("Add-on", "附加频道", "附加頻道", "追加チャンネル"), "구독" to listOf("Subscription", "订阅", "訂閱", "見放題"),
        "무료" to listOf("Free", "免费", "免費", "無料"), "대여" to listOf("Rent", "租赁", "租借", "レンタル"), "구매" to listOf("Buy", "购买", "購買", "購入"),
        "평점" to listOf("Rating", "评分", "評分", "評価"), "시즌" to listOf("Season", "季", "季", "シーズン"),
        "액션" to listOf("Action", "动作", "動作", "アクション"), "모험" to listOf("Adventure", "冒险", "冒險", "アドベンチャー"), "애니" to listOf("Animation", "动画", "動畫", "アニメ"),
        "코미디" to listOf("Comedy", "喜剧", "喜劇", "コメディ"), "범죄" to listOf("Crime", "犯罪", "犯罪", "犯罪"), "다큐" to listOf("Documentary", "纪录片", "紀錄片", "ドキュメンタリー"),
        "드라마" to listOf("Drama", "剧情", "劇情", "ドラマ"), "가족" to listOf("Family", "家庭", "家庭", "ファミリー"), "판타지" to listOf("Fantasy", "奇幻", "奇幻", "ファンタジー"),
        "역사" to listOf("History", "历史", "歷史", "歴史"), "공포" to listOf("Horror", "恐怖", "恐怖", "ホラー"), "음악" to listOf("Music", "音乐", "音樂", "音楽"),
        "미스터리" to listOf("Mystery", "悬疑", "懸疑", "ミステリー"), "로맨스" to listOf("Romance", "爱情", "愛情", "ロマンス"), "스릴러" to listOf("Thriller", "惊悚", "驚悚", "スリラー"),
        "전쟁" to listOf("War", "战争", "戰爭", "戦争"), "서부" to listOf("Western", "西部", "西部", "西部劇"), "키즈" to listOf("Kids", "儿童", "兒童", "キッズ"),
        "예능" to listOf("Variety", "综艺", "綜藝", "バラエティ"), "토크" to listOf("Talk", "脱口秀", "談話", "トーク"), "리얼리티" to listOf("Reality", "真人秀", "實境", "リアリティ"),
        "뉴스" to listOf("News", "新闻", "新聞", "ニュース"),
        // 길찾기
        "빠른환승" to listOf("Fast transfer", "快速换乘", "快速轉乘", "乗換便利"), "빠른하차" to listOf("Fast exit", "快速出站", "快速出站", "降車便利"),
        "오른쪽" to listOf("right", "右侧", "右側", "右側"), "왼쪽" to listOf("left", "左侧", "左側", "左側"),
        "최적" to listOf("Best", "最佳", "最佳", "最適"), "최소 환승" to listOf("Fewest transfers", "换乘最少", "轉乘最少", "乗換最少"),
        "최소시간" to listOf("Fastest", "时间最短", "時間最短", "最速"), "최소도보" to listOf("Least walking", "步行最少", "步行最少", "徒歩最少"), "최소환승" to listOf("Fewest transfers", "换乘最少", "轉乘最少", "乗換最少"),
        "최소 시간" to listOf("Fastest", "时间最短", "時間最短", "最速"), "최소 도보" to listOf("Least walking", "步行最少", "步行最少", "徒歩最少"),
        "마을" to listOf("Local bus", "社区巴士", "社區巴士", "マウルバス"), "간선" to listOf("Trunk bus", "干线巴士", "幹線巴士", "幹線バス"),
        "지선" to listOf("Branch bus", "支线巴士", "支線巴士", "支線バス"), "광역" to listOf("Express bus", "广域巴士", "廣域巴士", "広域バス"),
        "지하철" to listOf("Subway", "地铁", "地鐵", "地下鉄"), "버스" to listOf("Bus", "巴士", "公車", "バス"), "도보" to listOf("Walk", "步行", "步行", "徒歩"),
        "곧 도착" to listOf("Arriving soon", "即将到站", "即將到站", "まもなく到着"),
        // 공휴일
        "대체공휴일" to listOf("Substitute holiday", "补休日", "補假", "振替休日"), "기독탄신일" to listOf("Christmas", "圣诞节", "聖誕節", "クリスマス"),
        "성탄절" to listOf("Christmas", "圣诞节", "聖誕節", "クリスマス"), "1월1일" to listOf("New Year's Day", "元旦", "元旦", "元日"), "신정" to listOf("New Year's Day", "元旦", "元旦", "元日"),
        "설날" to listOf("Seollal (Lunar New Year)", "春节", "農曆新年", "旧正月(ソルラル)"), "삼일절" to listOf("Independence Movement Day", "三一节", "三一節", "三一節"),
        "노동절" to listOf("Labor Day", "劳动节", "勞動節", "メーデー"), "근로자의 날" to listOf("Labor Day", "劳动节", "勞動節", "メーデー"),
        "어린이날" to listOf("Children's Day", "儿童节", "兒童節", "こどもの日"), "부처님오신날" to listOf("Buddha's Birthday", "佛诞日", "佛誕日", "釈迦誕生日"),
        "현충일" to listOf("Memorial Day", "显忠日", "顯忠日", "顕忠日"), "광복절" to listOf("Liberation Day", "光复节", "光復節", "光復節"),
        "추석" to listOf("Chuseok", "中秋节", "中秋節", "秋夕(チュソク)"), "개천절" to listOf("National Foundation Day", "开天节", "開天節", "開天節"),
        "한글날" to listOf("Hangeul Day", "韩文日", "韓文日", "ハングルの日"), "제헌절" to listOf("Constitution Day", "制宪节", "制憲節", "制憲節"),
        "전국동시지방선거" to listOf("Local elections", "全国地方选举", "全國地方選舉", "全国同時地方選挙"), "선거일" to listOf("Election Day", "选举日", "選舉日", "選挙日"),
    )

    /** 숫자가 들어간 꼴. 낱말 표보다 먼저(①)와 나중(②)으로 나눠 건다 */
    private val NUM1 = listOf(
        Regex("(\\d+)분 뒤 도착") to listOf("arrives in $1 min", "$1分钟后到站", "$1分鐘後到站", "$1分後に到着"),
        Regex("(\\d+)분 뒤 출발") to listOf("departs in $1 min", "$1分钟后出发", "$1分鐘後出發", "$1分後に出発"),
        Regex("(\\d+)정류장 전") to listOf("$1 stops away", "还有$1站", "還有$1站", "$1停留所前"),
        Regex("(\\d+)시간 (\\d+)분") to listOf("$1h $2m", "$1小时$2分钟", "$1小時$2分鐘", "$1時間$2分"),
        Regex("(\\d+)호선") to listOf("Line $1", "$1号线", "$1號線", "$1号線"),
        Regex("([0-9][0-9,]*)원") to listOf("₩$1", "$1韩元", "$1韓元", "$1ウォン"),
        Regex("(\\S+) 방면") to listOf("toward $1", "往$1方向", "往$1方向", "$1方面"),
    )
    private val NUM2 = listOf(
        Regex("(\\d+)시간(?![가-힣])") to listOf("$1h", "$1小时", "$1小時", "$1時間"),
        Regex("(\\d+)분(?![가-힣])") to listOf("$1 min", "$1分钟", "$1分鐘", "$1分"),
        Regex("(\\d+)곳") to listOf("$1 places", "$1处", "$1處", "$1か所"),
    )
    private val TERMS by lazy {
        DICT.entries.sortedByDescending { it.key.length }.map { (k, v) -> Regex("(?<![가-힣])" + Regex.escape(k) + "(?![가-힣])") to v }
    }
    private fun idx(): Int = LANGS.indexOf(ToolText.app?.let { com.kekestudio.kimchi.Lang.code(it) } ?: "ko")

    /** 고정 낱말만 바꾼 글(한국어 사용자는 그대로) */
    fun t(s: String): String = t(s, idx())
    fun t(s: String, code: String): String = t(s, LANGS.indexOf(code))
    private fun t(s: String, i: Int): String {
        if (i < 0 || s.isEmpty() || !HANGUL.containsMatchIn(s)) return s
        var out = s
        NUM1.forEach { (r, v) -> out = r.replace(out, v[i]) }
        TERMS.forEach { (r, v) -> if (HANGUL.containsMatchIn(out)) out = r.replace(out, Regex.escapeReplacement(v[i])) }
        NUM2.forEach { (r, v) -> out = r.replace(out, v[i]) }
        return out
    }
    private val HANGUL = Regex("[가-힣]")
    private val BOUND = Regex("^([가-힣A-Za-z0-9]+)행$")
    private val BOUND_TO = listOf("to $1", "开往$1", "開往$1", "$1行き")
    /** 열차 행선지("진접행") */
    fun head(s: String): String { val i = idx(); return if (i < 0) s else BOUND.replace(s.trim(), BOUND_TO[i]) }

}
