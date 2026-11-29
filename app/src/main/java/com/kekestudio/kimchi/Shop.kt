package com.kekestudio.kimchi

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 가게 모드 — 문자 예약 비서(자영업자용, 2026-11-14 사용자 지시: "문자로 예약 받고, 예약을 전송해 주고, 예약을 관리. 문자로만").
 * 손님이 가게 폰 번호로 문자를 보내면: 무슨 예약인지 알아듣고 → 빈 시간을 확인하고 → 확정·대안·취소 답장을 쓰고 → 예약 장부에 적는다.
 * 전날에는 안내 문자를 보낸다. 미용실·네일·식당·병원·공방·펜션·스튜디오·카센터처럼 업종이 달라도 가게 정보만 바꾸면 된다.
 *
 * 문자를 스스로 보내는 것은 사장님이 "자동 응대"를 켰을 때만. 꺼져 있으면 답장 초안 카드만 만들고 사장님이 눌러야 나간다.
 * 예약 장부와 손님 번호는 폰 안에만 둔다(서버 없음). 빈 시간 판단은 AI 가 아니라 앱이 한다(겹침·영업시간·정원).
 */
object Shop {
    private const val KEY = "shop_profile"; private const val BOOK = "shop_bookings"; private const val TALK = "shop_talks"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private val DAY = SimpleDateFormat("yyyy-MM-dd", Locale.KOREA)
    val WEEK = listOf("일", "월", "화", "수", "목", "금", "토")

    // ───────── 가게 정보 ─────────
    fun profile(ctx: Context): JSONObject = runCatching { JSONObject(sp(ctx).getString(KEY, "{}")) }.getOrDefault(JSONObject())
    fun saveProfile(ctx: Context, p: JSONObject) { sp(ctx).edit().putString(KEY, p.toString()).apply(); if (p.optBoolean("on")) schedule(ctx) }
    fun on(ctx: Context) = profile(ctx).optBoolean("on")
    fun auto(ctx: Context) = profile(ctx).optBoolean("auto")
    /** 문자로도 예약을 받는가(2026-11-20 사용자 "예약은 문자도 가능하게"): 예약 모드가 켜져 있고 문자 받기를 끄지 않았을 때 */
    fun smsOn(ctx: Context) = on(ctx) && profile(ctx).optBoolean("sms", true)

    /** 업종별 기본값(고르기만 하면 바로 쓸 수 있게). group=큰 분류, people=인원을 묻는 업종 */
    data class Preset(val group: String, val kind: String, val slot: Int, val cap: Int, val menu: String, val ask: String, val people: Boolean = false)
    val PRESETS = listOf(
        Preset("미용·뷰티", "미용실", 30, 1, "커트 30분 20000원\n펌 120분 80000원\n염색 90분 70000원", "시술 종류"),
        Preset("미용·뷰티", "바버샵", 40, 1, "커트 40분 25000원\n면도 20분 15000원", "시술 종류"),
        Preset("미용·뷰티", "네일", 60, 1, "젤네일 60분 50000원\n젤 제거 30분 10000원\n패디 70분 60000원", "시술 종류"),
        Preset("미용·뷰티", "속눈썹·왁싱", 60, 1, "속눈썹 연장 90분 60000원\n속눈썹 펌 60분 40000원\n왁싱 30분 30000원", "시술 종류"),
        Preset("미용·뷰티", "피부관리", 60, 1, "기본 관리 60분 60000원\n스페셜 관리 90분 100000원", "관리 종류"),
        Preset("미용·뷰티", "마사지·스파", 60, 2, "전신 60분 70000원\n전신 90분 100000원\n발 40분 40000원", "코스·인원", true),
        Preset("미용·뷰티", "반영구·타투", 120, 1, "눈썹 반영구 120분 200000원\n리터치 60분 50000원", "시술 종류"),
        Preset("미용·뷰티", "메이크업", 60, 1, "메이크업 60분 80000원\n헤어·메이크업 90분 130000원", "행사 종류"),
        Preset("음식점", "식당", 30, 4, "", "인원", true),
        Preset("음식점", "고깃집·회식", 30, 4, "", "인원·룸 여부", true),
        Preset("음식점", "일식·오마카세", 120, 1, "런치 오마카세 90분 60000원\n디너 오마카세 120분 120000원", "인원·코스", true),
        Preset("음식점", "카페·디저트", 30, 4, "", "인원", true),
        Preset("음식점", "술집·바", 30, 4, "", "인원", true),
        Preset("음식점", "케이크·주문 제작", 30, 3, "레터링 케이크 1호 35000원\n레터링 케이크 2호 45000원", "크기·문구·찾는 시각"),
        Preset("음식점", "단체·도시락", 60, 2, "도시락 9000원\n단체 뷔페 1인 15000원", "수량·받는 곳", true),
        Preset("병원·건강", "의원·내과", 15, 2, "진료 15분", "증상"),
        Preset("병원·건강", "치과", 30, 2, "검진 30분\n스케일링 30분\n치료 60분", "증상·치료 내용"),
        Preset("병원·건강", "한의원", 30, 2, "진료·침 30분\n추나 30분", "증상"),
        Preset("병원·건강", "피부과·성형", 30, 2, "상담 30분\n시술 60분", "상담·시술 종류"),
        Preset("병원·건강", "동물병원", 20, 2, "진료 20분\n예방접종 15분\n건강검진 60분", "동물 종류·증상"),
        Preset("병원·건강", "심리상담", 50, 1, "개인 상담 50분 80000원", "상담 내용"),
        Preset("병원·건강", "약국·검진", 15, 2, "", "용건"),
        Preset("운동·레슨", "필라테스·요가", 50, 6, "그룹 수업 50분\n개인 레슨 50분 70000원", "수업 종류", true),
        Preset("운동·레슨", "헬스·PT", 50, 1, "PT 50분 60000원\n체험 PT 50분 30000원", "운동 목적"),
        Preset("운동·레슨", "골프·스크린", 60, 4, "스크린 18홀 120분\n레슨 30분 40000원", "인원·종류", true),
        Preset("운동·레슨", "수영·테니스", 50, 4, "개인 레슨 50분 60000원", "레슨 종류", true),
        Preset("운동·레슨", "학원·과외", 60, 1, "상담 30분\n체험 수업 60분", "학년·과목"),
        Preset("운동·레슨", "음악·댄스 레슨", 60, 1, "개인 레슨 60분 50000원", "악기·종목"),
        Preset("운동·레슨", "공방·원데이 클래스", 120, 6, "원데이 클래스 120분 45000원", "인원", true),
        Preset("숙박·공간", "펜션·민박", 1440, 1, "", "인원·박 수", true),
        Preset("숙박·공간", "캠핑·글램핑", 1440, 4, "", "인원·박 수", true),
        Preset("숙박·공간", "파티룸·공간 대여", 60, 1, "2시간 60000원\n4시간 100000원", "인원·쓰는 시간", true),
        Preset("숙박·공간", "스터디룸·회의실", 60, 3, "4인실 60분 8000원\n8인실 60분 15000원", "인원·쓰는 시간", true),
        Preset("숙박·공간", "연습실·스튜디오 대여", 60, 2, "연습실 60분 10000원", "인원·쓰는 시간", true),
        Preset("숙박·공간", "노래방·방탈출·키즈카페", 60, 3, "", "인원", true),
        Preset("생활 서비스", "사진·스튜디오", 60, 1, "프로필 촬영 60분 150000원\n증명사진 20분 20000원\n가족사진 60분 200000원", "촬영 종류"),
        Preset("생활 서비스", "카센터·정비", 60, 2, "엔진오일 30분\n타이어 교체 60분\n점검 30분", "차종·수리 내용"),
        Preset("생활 서비스", "세차·디테일링", 60, 2, "손세차 60분 40000원\n실내 클리닝 120분 100000원", "차종"),
        Preset("생활 서비스", "반려동물 미용", 120, 2, "소형견 미용 120분 50000원\n목욕 60분 30000원", "견종·몸무게"),
        Preset("생활 서비스", "반려동물 호텔·유치원", 1440, 6, "", "견종·맡기는 기간"),
        Preset("생활 서비스", "청소·이사", 240, 1, "", "주소·평수"),
        Preset("생활 서비스", "수리·설치", 60, 2, "", "고장 내용·주소"),
        Preset("생활 서비스", "세탁·수선", 30, 3, "", "맡길 옷"),
        Preset("생활 서비스", "꽃집", 30, 3, "꽃다발 30000원\n꽃바구니 50000원", "용도·찾는 시각"),
        Preset("생활 서비스", "부동산·상담", 30, 1, "", "상담 내용"),
        Preset("그 밖", "그 밖", 60, 1, "", "용건"),
    )
    val GROUPS get() = PRESETS.map { it.group }.distinct()
    fun groupOf(kind: String) = PRESETS.firstOrNull { it.kind == kind }?.group

    /** 주소·오는 방법(있는 것만) */
    fun place(p: JSONObject) = listOfNotNull(p.optString("addr").trim().takeIf { it.isNotEmpty() }?.let { "주소: $it" },
        p.optString("way").trim().takeIf { it.isNotEmpty() }?.let { "오시는 길: $it" }).joinToString("\n")

    /** 메뉴 글(한 줄에 "이름 60분 50000원") → 목록 */
    data class Item(val name: String, val min: Int, val price: Int)
    fun menu(text: String): List<Item> = text.lines().mapNotNull { l ->
        val t = l.trim(); if (t.isEmpty()) return@mapNotNull null
        val min = Regex("(\\d+)\\s*분").find(t)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val price = Regex("(\\d[\\d,]*)\\s*원").find(t)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() ?: 0
        val name = t.replace(Regex("\\d+\\s*분|\\d[\\d,]*\\s*원"), "").trim().ifEmpty { return@mapNotNull null }
        Item(name, min, price)
    }

    // ───────── 예약 장부 ─────────
    fun bookings(ctx: Context): JSONArray = runCatching { JSONArray(sp(ctx).getString(BOOK, "[]")) }.getOrDefault(JSONArray())
    fun saveBookings(ctx: Context, a: JSONArray) {
        sp(ctx).edit().putString(BOOK, a.toString()).apply()
        // 찬 시간이 바뀌었으니 전화 받는 AI 에게도 알려 준다(같으면 네트워크를 쓰지 않는다)
        if (callOn(ctx)) runCatching { CallGuideSync.pushAsync(ctx) }
    }
    fun list(a: JSONArray): List<JSONObject> = (0 until a.length()).map { a.getJSONObject(it) }
    fun tail(n: String) = n.filter { it.isDigit() }.takeLast(8)

    fun add(ctx: Context, number: String, name: String, date: String, time: String, people: Int, item: String, note: String, status: String): JSONObject {
        val a = bookings(ctx)
        val o = JSONObject().put("id", "b" + System.currentTimeMillis()).put("number", number).put("name", name).put("date", date).put("time", time)
            .put("people", people).put("menu", item).put("note", note).put("status", status).put("at", System.currentTimeMillis())
        a.put(o); saveBookings(ctx, a); return o
    }
    fun setStatus(ctx: Context, id: String, status: String) { val a = bookings(ctx); list(a).firstOrNull { it.optString("id") == id }?.put("status", status); saveBookings(ctx, a) }
    /** 이 손님의 살아 있는 예약(가장 가까운 것) */
    fun openOf(all: List<JSONObject>, number: String, today: String): JSONObject? =
        all.filter { tail(it.optString("number")) == tail(number) && it.optString("status") in setOf("ok", "req") && it.optString("date") >= today }.minByOrNull { it.optString("date") + it.optString("time") }

    // ───────── 빈 시간(앱이 판단) ─────────
    fun mins(hm: String): Int? = Regex("^(\\d{1,2}):(\\d{2})$").find(hm.trim())?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
    fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
    fun weekday(date: String): Int? = runCatching { Calendar.getInstance().apply { time = DAY.parse(date)!! }.get(Calendar.DAY_OF_WEEK) - 1 }.getOrNull()
    fun duration(p: JSONObject, item: String): Int = menu(p.optString("menu")).firstOrNull { item.isNotBlank() && (it.name.contains(item) || item.contains(it.name)) }?.min?.takeIf { it > 0 } ?: p.optInt("slot", 60)

    /** 그 날 그 시각에 받을 수 있나. 안 되면 까닭을 돌려준다(null = 가능) */
    fun why(p: JSONObject, all: List<JSONObject>, date: String, time: String, item: String, people: Int, today: String, nowMin: Int, skipId: String = ""): String? {
        val wd = weekday(date) ?: return "날짜를 알 수 없음"
        if (date < today || (date == today && (mins(time) ?: 0) <= nowMin)) return "지난 시각"
        if (p.optString("closed").contains(WEEK[wd])) return "휴무일(${WEEK[wd]}요일)"
        val open = mins(p.optString("open", "10:00")) ?: 600; val close = mins(p.optString("close", "20:00")) ?: 1200
        val start = mins(time) ?: return "시각을 알 수 없음"; val dur = duration(p, item)
        if (start < open || start + minOf(dur, 24 * 60) > close && dur < 24 * 60) return "영업시간(${hm(open)}~${hm(close)}) 밖"
        val cap = p.optInt("cap", 1).coerceAtLeast(1)
        val busy = all.filter { it.optString("date") == date && it.optString("status") in setOf("ok", "req") && it.optString("id") != skipId }.count { b ->
            val s = mins(b.optString("time")) ?: return@count false; val d = duration(p, b.optString("menu")); start < s + d && s < start + dur }
        // 식당처럼 정원이 사람 수인 곳: 정원(cap)을 "동시에 받는 팀 수"로 본다
        return if (busy >= cap) "예약이 찼음" else null
    }

    /** 그 날 가능한 시각들(원하는 시각에서 가까운 순) */
    fun free(p: JSONObject, all: List<JSONObject>, date: String, item: String, people: Int, today: String, nowMin: Int, near: String = "", n: Int = 3, skipId: String = ""): List<String> {
        val open = mins(p.optString("open", "10:00")) ?: 600; val close = mins(p.optString("close", "20:00")) ?: 1200; val step = p.optInt("slot", 60).coerceIn(10, 240)
        val want = mins(near) ?: open
        return generateSequence(open) { it + step }.takeWhile { it < close }.map { hm(it) }
            .filter { why(p, all, date, it, item, people, today, nowMin, skipId) == null }.sortedBy { kotlin.math.abs((mins(it) ?: 0) - want) }.take(n).sorted().toList()
    }

    // ───────── 어떤 문자를 예약 문자로 볼까 ─────────
    private val NOT = Regex("인증번호|인증\\s*코드|OTP|본인확인|\\(광고\\)|\\[광고\\]|수신거부|Web발신|국제발신|승인\\s|입금|출금|결제\\s*완료|택배|배송|운송장")
    private val YES = Regex("예약|가능|자리|되나요|될까요|할 수 있|몇\\s*시|언제|오늘|내일|모레|이번\\s*주|다음\\s*주|\\d+\\s*시|\\d+\\s*명|\\d+\\s*월|취소|변경|미뤄|당겨|문의|영업|주차|가격|얼마")
    fun isMobile(n: String) = Regex("^(\\+?82)?0?1[016789]\\d{7,8}$").matches(n.filter { it.isDigit() || it == '+' })
    /** 처음 온 문자면 예약 낱말이 있어야 하고, 이미 이야기 중인 손님이면 무엇이든 받는다. 기계가 보낸 문자·대표 번호는 받지 않는다 */
    fun wants(body: String, from: String, talking: Boolean): Boolean {
        if (NOT.containsMatchIn(body) || !isMobile(from)) return false
        return talking || YES.containsMatchIn(body)
    }

    // ───────── 손님과 나눈 문자(번호별, 폰 안) ─────────
    fun talks(ctx: Context): JSONObject = runCatching { JSONObject(sp(ctx).getString(TALK, "{}")) }.getOrDefault(JSONObject())
    fun talkOf(ctx: Context, number: String): JSONArray = talks(ctx).optJSONArray(tail(number)) ?: JSONArray()
    fun talking(ctx: Context, number: String): Boolean { val t = talkOf(ctx, number); return t.length() > 0 && System.currentTimeMillis() - t.getJSONObject(t.length() - 1).optLong("at") < 48 * 3_600_000L }
    /** 이 번호와 나눈 문자 기록을 지운다(시험용 번호 정리) */
    fun forget(ctx: Context, number: String) { val all = talks(ctx); all.remove(tail(number)); sp(ctx).edit().putString(TALK, all.toString()).apply() }
    fun say(ctx: Context, number: String, who: String, text: String) {
        val all = talks(ctx); val t = all.optJSONArray(tail(number)) ?: JSONArray()
        t.put(JSONObject().put("who", who).put("text", text).put("at", System.currentTimeMillis())); while (t.length() > 30) t.remove(0)
        all.put(tail(number), t); sp(ctx).edit().putString(TALK, all.toString()).apply()
    }

    /** 인원을 물어야 하는 업종인가(식당·공방·펜션처럼 사람 수로 자리가 정해지는 곳) */
    fun needsPeople(p: JSONObject) = PRESETS.firstOrNull { it.kind == p.optString("kind") }?.people ?: Regex("식당|카페|공방|클래스|펜션|숙박").containsMatchIn(p.optString("kind"))

    // ───────── AI 에게 물을 말과 답 읽기 ─────────
    fun prompt(p: JSONObject, all: List<JSONObject>, number: String, today: String, nowHm: String, tone: String = ""): String {
        val wd = weekday(today)?.let { WEEK[it] } ?: ""
        val mine = openOf(all, number, today)
        return """
            너는 '${p.optString("name", "가게")}'(${p.optString("kind", "가게")})의 문자 예약 담당이다. 손님 문자를 읽고 아래 JSON 한 개만 출력한다. 다른 글은 쓰지 않는다.
            오늘: $today(${wd}요일) 지금 $nowHm
            영업: ${p.optString("open", "10:00")}~${p.optString("close", "20:00")}, 휴무: ${p.optString("closed").ifBlank { "없음" }}, 예약 간격 ${p.optInt("slot", 60)}분
            메뉴·서비스: ${p.optString("menu").ifBlank { "(따로 없음)" }.replace("\n", " / ")}
            주소: ${p.optString("addr").ifBlank { "(없음)" }} / 오는 방법: ${p.optString("way").ifBlank { "(없음)" }}
            안내 사항: ${p.optString("rules").ifBlank { "(없음)" }}
            이 손님의 지금 예약: ${mine?.let { "${it.optString("date")} ${it.optString("time")} ${it.optString("menu")} ${it.optInt("people")}명 (${it.optString("status")})" } ?: "없음"}
            출력 형식: {"intent":"book|change|cancel|ask|other","date":"yyyy-MM-dd","time":"HH:mm","people":숫자,"menu":"메뉴 이름","name":"손님 이름","missing":"모자란 것 한 가지 또는 빈칸","reply":"손님에게 보낼 문자"}
            규칙:
            - 날짜·시각은 손님 말에서 정확히 옮긴다("내일 2시"=오후 2시로 보고 14:00, 영업시간 밖이 되는 쪽은 고르지 않는다). 손님이 말하지 않은 값은 지어내지 말고 빈칸("" 또는 0)으로 둔다.
            - 예약에 꼭 필요한 것: 날짜, 시각${if (menu(p.optString("menu")).size > 1) ", 메뉴" else ""}${if (needsPeople(p)) ", 인원" else ""}. ${if (needsPeople(p)) "" else "이 가게는 인원을 묻지 않는다(한 사람으로 본다). "}하나라도 모자라면 intent 는 그대로 두고 missing 에 적고, reply 는 그것 하나만 묻는다.
            - 빈 시간인지는 네가 판단하지 않는다(가게 시스템이 확인한다). reply 에는 "확인해 보겠습니다" 같은 말 대신, 예약이 된다고 가정한 확정 문구를 쓴다: 날짜(요일)·시각·메뉴·인원을 넣고 한두 문장.
            - 가격·주차·위치·영업시간 질문(ask)은 위 정보로만 답한다. 정보에 없으면 "확인 후 다시 연락드리겠습니다"라고 한다. 할인·환불·예약금 같은 약속을 지어내지 않는다.
            - 말투: 공손한 존댓말, 짧게. 가게 이름으로 인사하지 않고 바로 용건.${tone.let { if (it.isEmpty()) " 이모티콘 없이." else " 사장님이 평소 쓰는 맺음말·이모티콘 습관은 따르되 공손함은 지킨다.\n              " + it.replace("\n", "\n              ") }}
            - "제일 늦은(이른) 시간이 언제예요"처럼 가능한 시간을 물으면 영업시간과 메뉴 소요 시간으로 계산해 시각을 말한다(예: 20:00 마감, 커트 30분이면 마지막 예약은 19:30). 메뉴를 모르면 가장 짧은 메뉴 기준으로 말하고 메뉴를 묻는다. 손님이 "그 시간으로"라고 하면 방금 안내한 시각이다.
            - 예약과 상관없는 문자(other)는 reply 를 빈칸으로 둔다.
        """.trimIndent()
    }

    data class Ask(val intent: String, val date: String, val time: String, val people: Int, val menu: String, val name: String, val missing: String, val reply: String)
    fun parse(out: String): Ask? = runCatching {
        val o = JSONObject(out.substring(out.indexOf('{'), out.lastIndexOf('}') + 1))
        Ask(o.optString("intent", "other"), o.optString("date"), o.optString("time"), o.optInt("people", 0), o.optString("menu"), o.optString("name"), o.optString("missing"), o.optString("reply").trim())
    }.getOrNull()

    internal fun dayWord(date: String) = runCatching { val c = Calendar.getInstance().apply { time = DAY.parse(date)!! }; "${c.get(Calendar.MONTH) + 1}월 ${c.get(Calendar.DAY_OF_MONTH)}일(${WEEK[c.get(Calendar.DAY_OF_WEEK) - 1]})" }.getOrDefault(date)
    internal fun timeWord(t: String) = mins(t)?.let { m -> (if (m < 720) "오전" else "오후") + " ${if (m / 60 % 12 == 0) 12 else m / 60 % 12}시" + if (m % 60 > 0) " ${m % 60}분" else "" } ?: t

    /** 결정: 무엇을 장부에 하고 무슨 문자를 보낼지. AI 의 뜻(Ask)을 받아 빈 시간은 앱이 확인한다 */
    data class Decision(val reply: String, val act: String, val date: String = "", val time: String = "", val bookingId: String = "", val note: String = "")
    fun decide(p: JSONObject, all: List<JSONObject>, number: String, a: Ask, today: String, nowMin: Int): Decision {
        val mine = openOf(all, number, today)
        when (a.intent) {
            "other" -> return Decision("", "none")
            "ask" -> return Decision(a.reply, "none")
            "cancel" -> return if (mine == null) Decision("예약 내역을 찾지 못했습니다. 예약하신 날짜와 성함을 알려 주시겠어요?", "none")
                else Decision("${dayWord(mine.optString("date"))} ${timeWord(mine.optString("time"))} 예약을 취소해 드렸습니다. 다음에 또 찾아 주세요.", "cancel", bookingId = mine.optString("id"))
        }
        // AI 가 필요 없는 것(인원)을 되물으려 하면 무시한다: 날짜·시각이 있으면 그대로 진행
        val missing = if (!needsPeople(p) && Regex("인원|몇\\s*분|몇\\s*명").containsMatchIn(a.missing) && a.date.isNotBlank() && a.time.isNotBlank()) "" else a.missing
        if (missing.isNotBlank() || a.date.isBlank() || a.time.isBlank()) return Decision(a.reply.ifBlank { "원하시는 날짜와 시간을 알려 주시겠어요?" }, "none", note = "모자람: ${a.missing}")
        val skip = if (a.intent == "change") mine?.optString("id").orEmpty() else ""
        val no = why(p, all, a.date, a.time, a.menu, a.people, today, nowMin, skip)
        if (no != null) {
            val alt = free(p, all, a.date, a.menu, a.people, today, nowMin, a.time, 3, skip)
            val head = when { no.startsWith("휴무") -> "${dayWord(a.date)}은 쉬는 날입니다."; no.startsWith("영업시간") -> "그 시간은 영업시간이 아닙니다."; no == "지난 시각" -> "이미 지난 시간입니다."; else -> "죄송합니다. ${dayWord(a.date)} ${timeWord(a.time)}은 예약이 찼습니다." }
            return Decision(head + if (alt.isEmpty()) " 다른 날짜를 알려 주시겠어요?" else " 같은 날 ${alt.joinToString(", ") { timeWord(it) }}는 가능합니다. 어떠세요?", "none", note = no)
        }
        // 되묻는 글이 답장에 남아 있으면(모자란 것을 무시한 경우) 앱이 확정 문구를 쓴다
        val reply = a.reply.takeIf { it.isNotBlank() && !(missing != a.missing) } ?: ("${dayWord(a.date)} ${timeWord(a.time)}" + (if (a.menu.isNotBlank()) " ${a.menu}" else "") + " 예약되었습니다. 감사합니다.")
        // 새 예약 확정 문자에는 주소·오는 방법을 붙인다(2026-11-20 사용자 "주소랑 오는 방법도 알려줘")
        val where = place(p).takeIf { it.isNotEmpty() && !reply.contains(p.optString("addr").trim().ifEmpty { "\u0000" }) }
        return if (a.intent == "change" && mine != null) Decision(reply, "change", a.date, a.time, mine.optString("id")) else Decision(reply + (where?.let { "\n$it" } ?: ""), "book", a.date, a.time)
    }

    // ───────── 전화 예약(예약 모드, 2026-11-20 사용자 "예약 전화나 문자를 받으면 전부 예약을 받고 예약 화면에 정리") ─────────
    /** 전화로도 예약을 받는가: 예약 모드가 켜져 있고 전화 받기를 끄지 않았을 때(전화는 070 AI 비서가 받는다) */
    fun callOn(ctx: Context) = on(ctx) && profile(ctx).optBoolean("call", true)

    /** 앞으로 며칠 동안 이미 찬 시각(손님 이름·번호 없이 시각만) */
    fun fullSlots(p: JSONObject, all: List<JSONObject>, today: String, nowMin: Int, days: Int = 7): List<Pair<String, List<String>>> {
        val open = mins(p.optString("open", "10:00")) ?: 600; val close = mins(p.optString("close", "20:00")) ?: 1200; val step = p.optInt("slot", 60).coerceIn(10, 240)
        val base = runCatching { DAY.parse(today)!!.time }.getOrDefault(System.currentTimeMillis())
        return (0 until days).map { DAY.format(Date(base + it * 86_400_000L)) }.mapNotNull { day ->
            val full = generateSequence(open) { it + step }.takeWhile { it < close }.map { hm(it) }.filter { why(p, all, day, it, "", 1, today, nowMin) == "예약이 찼음" }.toList()
            if (full.isEmpty()) null else day to full
        }
    }

    /** 070 AI 비서에 넣는 가게 예약 전화 응대 지시문 */
    fun callInstruction(p: JSONObject, all: List<JSONObject>, today: String, nowMin: Int): String {
        val name = CallGuide.scrub(p.optString("name").ifBlank { "가게" })
        val need = listOfNotNull("날짜", "시각", "메뉴".takeIf { menu(p.optString("menu")).size > 1 }, "인원".takeIf { needsPeople(p) }, "성함").joinToString(", ")
        val full = fullSlots(p, all, today, nowMin).joinToString("\n") { (d, t) -> "  · ${dayWord(d)}: ${t.joinToString(", ")}" }
        return """
            [가게 예약 전화 — 아래 내용이 위의 개인 응대보다 먼저다]
            이 번호로 온 전화는 '$name'(${CallGuide.scrub(p.optString("kind", "가게"))}) 예약 전화로 받는다. 첫마디는 "안녕하세요, ${name}입니다. 예약 도와드릴까요?"로 한다.
            - 오늘은 ${dayWord(today)}이다. 영업 ${p.optString("open", "10:00")}~${p.optString("close", "20:00")}, 쉬는 날: ${p.optString("closed").ifBlank { "없음" }}, 예약은 ${p.optInt("slot", 60)}분 간격.
            - 메뉴·서비스: ${CallGuide.scrub(p.optString("menu").ifBlank { "(따로 없음)" }.replace("\n", " / "))}
            - 주소: ${CallGuide.scrubKeepAddress(p.optString("addr").ifBlank { "(없음)" })} / 오는 방법: ${CallGuide.scrubKeepAddress(p.optString("way").ifBlank { "(없음)" })}. 손님이 위치·오는 길을 물으면 이대로 알려 준다.
            - 안내 사항: ${CallGuide.scrub(p.optString("rules").ifBlank { "(없음)" })}
            - 예약에 받을 것: $need. 한 번에 하나씩 묻고, 다 받으면 "○월 ○일 ○요일 ○시 … 맞으시죠?"라고 복창해 확인받는다.
            - 이미 찬 시간(받지 않는다):
            ${full.ifBlank { "  · 없음" }}
            - 찬 시간·쉬는 날·영업시간 밖이면 안 된다고 하고 같은 날 가까운 다른 시간을 권한다.
            - 확인받으면 "예약 접수해 드렸습니다. 확인 문자 보내 드릴게요."라고 한다. 변경·취소도 받는다(성함과 원래 예약 날짜를 받는다).
            - 할인·환불·예약금 같은 약속은 하지 않는다. 위에 없는 것을 물으면 "사장님께 확인 후 연락드리겠습니다"라고 한다.
            - 예약과 상관없는 전화(택배·영업 등)는 위의 개인 응대대로 받는다.
        """.trimIndent().lines().map { it.trim() }.filter { it.isNotBlank() }.joinToString("\n")
    }

    /** 통화 기록(요약 + 받아쓰기) → AI 가 읽을 글 */
    fun callText(summary: String, lines: List<Pair<Boolean, String>>) =
        "[가게 AI 가 받은 전화 통화 기록]\n" + (if (summary.isNotBlank()) "요약: $summary\n" else "") + lines.filter { it.second.isNotBlank() }.joinToString("\n") { (if (it.first) "가게 AI: " else "손님: ") + it.second }

    private const val CALL_RULE = """
            - 지금 입력은 문자가 아니라 가게 AI 가 받은 전화 통화 기록이다. 통화에서 손님과 정한 예약을 그대로 옮긴다(손님이 확인한 날짜·시각·메뉴·인원·성함).
            - reply 는 통화가 끝난 뒤 손님에게 보낼 확인 문자다. 통화에서 예약이 정해지지 않았으면(문의만 했거나 중간에 끊김) intent 는 ask 또는 other 로 하고 reply 는 빈칸으로 둔다."""

    /** 전화 한 통 처리: 통화 기록에서 예약을 읽어 장부에 적고, 손님에게 보낼 확인 문자를 돌려준다. dry=true 면 장부를 건드리지 않는다 */
    fun handleCall(ctx: Context, number: String, summary: String, lines: List<Pair<Boolean, String>>, dry: Boolean): Decision {
        val p = profile(ctx); val all = list(bookings(ctx)); val today = today()
        val hist = JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray().put(JSONObject().put("type", "input_text").put("text", callText(summary, lines)))))
        val out = Agent(ctx, Store(ctx)).text(prompt(p, all, number, today, hm(nowMin())) + CALL_RULE.trimIndent().let { "\n" + it }, hist)
        val ask = parse(out) ?: return Decision("", "none", note = "답을 읽지 못함")
        if (ask.intent == "ask" || ask.intent == "other") return Decision("", "none", note = "예약 없음")
        val d = decide(p, all, number, ask, today, nowMin())
        if (dry) return d
        when (d.act) {
            "book" -> add(ctx, number, ask.name, d.date, d.time, ask.people.coerceAtLeast(1), ask.menu, "전화", if (auto(ctx)) "ok" else "req")
            "change" -> { val a = bookings(ctx); list(a).firstOrNull { it.optString("id") == d.bookingId }?.put("date", d.date)?.put("time", d.time)?.put("reminded", false); saveBookings(ctx, a) }
            "cancel" -> if (auto(ctx)) setStatus(ctx, d.bookingId, "cancel")
        }
        return d
    }

    /** AI 가 받은 전화가 끝나면(AiTel.handleInbound) 뒤에서 장부에 적고 대화창에 알린다 */
    fun onCall(ctx: Context, from: String, summary: String, lines: List<Pair<Boolean, String>>) {
        val app = ctx.applicationContext
        Thread {
            val d = runCatching { handleCall(app, from, summary, lines, dry = false) }.getOrNull() ?: return@Thread
            if (d.act == "none" && d.reply.isBlank()) return@Thread
            val store = Store(app); val msgs = store.messages(); val who = "손님 " + from.takeLast(4)
            val what = when (d.act) { "book" -> "전화 예약"; "change" -> "전화 예약 변경"; "cancel" -> "전화 예약 취소"; else -> "전화 예약 문의" }
            val whenText = if (d.date.isNotBlank()) " · ${dayWord(d.date)} ${timeWord(d.time)}" else ""
            val canText = isMobile(from) && d.reply.isNotBlank()
            if (auto(app) && canText) {
                Sms.send(app, from, d.reply); say(app, from, "me", d.reply)
                msgs.add(Msg("assistant", "🏪 $who $what$whenText · 장부에 적고 확인 문자를 보냈어요\n보냄: ${d.reply}"))
            } else if (canText) {
                val card = JSONObject().put("type", "sms").put("number", from).put("to", who).put("body", d.reply).put("shop", d.act).put("booking", d.bookingId)
                msgs.add(Msg("assistant", "🏪 $who $what$whenText · 장부에 적었어요. 확인 문자 초안이에요" + if (d.note.isNotBlank()) "\n(${d.note})" else "", JSONArray().put(card)))
            } else msgs.add(Msg("assistant", "🏪 $who $what$whenText · 장부에 적었어요" + if (d.note.isNotBlank()) " (${d.note})" else ""))
            store.saveMessages(msgs)
            SmsChat.notify(app, "🏪 $what · $who", if (d.date.isNotBlank()) "${d.date} ${d.time}" else d.reply.take(60))
        }.start()
    }

    /** 대화에 보여 줄 예약 현황(오늘·내일·그 뒤) */
    fun board(ctx: Context): String {
        val all = list(bookings(ctx)).filter { it.optString("status") in setOf("ok", "req") }; val today = today(); val tomorrow = dayPlus(1)
        fun rows(pick: (JSONObject) -> Boolean, withDate: Boolean) = all.filter(pick).sortedBy { it.optString("date") + it.optString("time") }.take(12).joinToString("\n") {
            "· " + (if (withDate) it.optString("date").substring(5) + " " else "") + line(it) + (if (it.optString("note") == "전화") " · 📞" else "") + if (it.optString("status") == "req") " · 확정 전" else "" }
        val t = rows({ it.optString("date") == today }, false); val n = rows({ it.optString("date") == tomorrow }, false); val l = rows({ it.optString("date") > tomorrow }, true)
        return listOf("오늘" to t, "내일" to n, "그 뒤" to l).joinToString("\n\n") { (h, body) -> "$h\n" + body.ifBlank { "· 예약 없음" } }
    }

    // ───────── 전날 안내 ─────────
    fun dueReminders(all: List<JSONObject>, tomorrow: String): List<JSONObject> = all.filter { it.optString("status") == "ok" && it.optString("date") == tomorrow && !it.optBoolean("reminded") }
    fun remindText(p: JSONObject, b: JSONObject) = "[${p.optString("name", "예약 안내")}] 내일 ${timeWord(b.optString("time"))} 예약 안내드립니다." +
        (if (b.optString("menu").isNotBlank()) " (${b.optString("menu")})" else "") + " 변경·취소는 이 번호로 문자 주세요."
    fun today() = DAY.format(Date()); fun dayPlus(n: Int) = DAY.format(Date(System.currentTimeMillis() + n * 86_400_000L))
    fun nowMin() = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
    fun line(b: JSONObject) = "${b.optString("time")} · ${b.optString("name").ifBlank { "손님 " + b.optString("number").takeLast(4) }}" +
        (if (b.optString("menu").isNotBlank()) " · ${b.optString("menu")}" else "") + (if (b.optInt("people") > 1) " · ${b.optInt("people")}명" else "")

    fun schedule(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("shop-remind", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<ShopRemindWorker>(1, TimeUnit.HOURS).build())
    }
    /**
     * 손님 문자가 왔다: 바로 처리한다. 일꾼(WorkManager) 줄에만 세우면 다른 예약 작업들 뒤에서 몇 분씩 밀려 답장이 늦는다(2026-11-25 실기 확인 2분 30초).
     * 그래서 받자마자 별도 스레드로 처리하고, 그 사이 앱이 꺼지는 경우에 대비해 일꾼도 25초 뒤로 걸어 둔다. 같은 문자를 두 번 처리하지 않게 key 로 막는다.
     */
    @Synchronized fun onIncoming(ctx: Context, from: String, body: String) {
        val app = ctx.applicationContext
        // 같은 문자가 수신 신호와 문자 앱 알림 두 길로 올 수 있다: 방금(90초 안) 같은 글을 받았으면 한 번만 처리한다
        talkOf(app, from).let { t -> if (t.length() > 0) (t.length() - 1 downTo maxOf(0, t.length() - 3)).map { t.getJSONObject(it) }
            .firstOrNull { it.optString("who") == "them" }?.let { if (it.optString("text") == body && System.currentTimeMillis() - it.optLong("at") < 90_000) return } }
        say(app, from, "them", body)
        val key = tail(from) + ":" + body.hashCode() + ":" + System.currentTimeMillis() / 1000
        Thread { runCatching { process(app, from, body, key) } }.start()
        runCatching { WorkManager.getInstance(app).enqueue(OneTimeWorkRequestBuilder<ShopWorker>().setInitialDelay(25, TimeUnit.SECONDS)
            .setInputData(workDataOf("number" to from, "body" to body, "key" to key)).build()) }
    }
    private val running = java.util.Collections.synchronizedSet(HashSet<String>())
    private fun doneKeys(ctx: Context) = sp(ctx).getString("shop_done", "").orEmpty().split("|").filter { it.isNotEmpty() }
    /** 문자 한 통을 끝까지: 뜻 읽기 → 장부 → 답장(자동 응대면 바로 보내고, 아니면 사장님에게 초안 카드). 이미 했거나 하는 중이면 false */
    fun process(ctx: Context, number: String, body: String, key: String): Boolean {
        if (key.isNotEmpty()) { if (key in doneKeys(ctx) || !running.add(key)) return false }
        try {
            val d = handle(ctx, number, body, dry = false)
            if (key.isNotEmpty()) sp(ctx).edit().putString("shop_done", (doneKeys(ctx) + key).takeLast(40).joinToString("|")).apply()
            if (d.reply.isBlank()) return true
            val store = Store(ctx); val who = "손님 " + number.takeLast(4)
            val what = when (d.act) { "book" -> "예약"; "change" -> "예약 변경"; "cancel" -> "예약 취소"; else -> "문의" }
            // 자동 답장은 한도 안에서만, 그리고 방금 보낸 것과 똑같은 답을 또 보내지 않는다(자동응답끼리 끝없이 주고받는 것 방지). 넘으면 사장님에게 초안으로 넘긴다
            val lastMine = talkOf(ctx, number).let { t -> (t.length() - 1 downTo maxOf(0, t.length() - 4)).map { t.getJSONObject(it) }.firstOrNull { it.optString("who") == "me" } }
            val repeat = lastMine != null && lastMine.optString("text") == d.reply && System.currentTimeMillis() - lastMine.optLong("at") < 30 * 60_000
            if (auto(ctx) && !repeat && AutoLimit.take(ctx, "shop", tail(number), AutoLimit.SHOP_HOUR, AutoLimit.SHOP_DAY, AutoLimit.SHOP_ALL_DAY)) {
                Sms.send(ctx, number, d.reply); say(ctx, number, "me", d.reply)
                store.messages().let { it.add(Msg("assistant", "🏪 $who $what · 자동 답장\n받음: $body\n보냄: ${d.reply}")); store.saveMessages(it) }
                SmsChat.notify(ctx, "🏪 $what · $who", if (d.date.isNotBlank()) "${d.date} ${d.time}" else d.reply.take(60))
            } else {
                val card = JSONObject().put("type", "sms").put("number", number).put("to", who).put("body", d.reply).put("shop", d.act).put("booking", d.bookingId)
                store.messages().let { it.add(Msg("assistant", "🏪 $who $what · 답장 초안\n받음: $body", JSONArray().put(card))); store.saveMessages(it) }
                SmsChat.notify(ctx, "🏪 $what 문자 · $who", "답장 초안이 준비됐어요")
            }
            return true
        } finally { running.remove(key) }
    }

    /**
     * AI 없이 손님 문자에서 예약을 읽는다(AI 연결 전·AI 오류 때 쓰는 기본 읽기). said = 이 손님이 보낸 문자들(오래된 것부터), 마지막이 방금 온 문자.
     * 날짜·시각은 방금 온 문자에 없으면 앞 문자에서 찾는다. 답장 글은 비워 두고 decide 가 확정·되묻기 문구를 쓴다.
     */
    fun guess(p: JSONObject, said: List<String>, today: String, hasBooking: Boolean): Ask {
        val last = said.lastOrNull().orEmpty()
        val open = mins(p.optString("open", "10:00")) ?: 600; val close = mins(p.optString("close", "20:00")) ?: 1200
        fun dateIn(t: String): String {
            val base = runCatching { Calendar.getInstance().apply { time = DAY.parse(today)!! } }.getOrNull() ?: return ""
            fun plus(n: Int) = DAY.format((base.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, n) }.time)
            Regex("(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일").find(t)?.let { m -> return md(base, m.groupValues[1].toInt(), m.groupValues[2].toInt()) }
            Regex("(?<!\\d)(\\d{1,2})/(\\d{1,2})(?!\\d)").find(t)?.let { m -> return md(base, m.groupValues[1].toInt(), m.groupValues[2].toInt()) }
            if (t.contains("글피")) return plus(3); if (t.contains("모레")) return plus(2); if (t.contains("내일")) return plus(1); if (t.contains("오늘")) return plus(0)
            Regex("([월화수목금토일])요일").find(t)?.let { m ->
                val want = WEEK.indexOf(m.groupValues[1]); val now = base.get(Calendar.DAY_OF_WEEK) - 1
                var d = (want - now + 7) % 7; if (t.contains("다음 주") || t.contains("다음주")) d += if (d == 0 || want > now) 7 else 0
                return plus(d)
            }
            Regex("(?<!\\d)(\\d{1,2})\\s*일(?!\\s*전)").find(t)?.let { m -> return md(base, base.get(Calendar.MONTH) + 1, m.groupValues[1].toInt()) }
            return ""
        }
        fun timeIn(t: String): String {
            Regex("(?<!\\d)(\\d{1,2}):(\\d{2})(?!\\d)").find(t)?.let { m -> val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toInt(); if (h < 24 && mi < 60) return hm(h * 60 + mi) }
            val m = Regex("(오전|오후|아침|낮|점심|저녁|밤)?\\s*(\\d{1,2})\\s*시\\s*(반|(\\d{1,2})\\s*분)?").find(t) ?: return ""
            var h = m.groupValues[2].toInt(); if (h > 24) return ""
            val mi = if (m.groupValues[3] == "반") 30 else m.groupValues[4].toIntOrNull() ?: 0
            when (m.groupValues[1]) {
                "오후", "저녁", "밤" -> if (h < 12) h += 12
                "오전", "아침" -> if (h == 12) h = 0
                "낮", "점심" -> if (h < 6) h += 12
                else -> if (h < 12 && h * 60 + mi < open && (h + 12) * 60 + mi < close.coerceAtLeast(open + 1)) h += 12   // "2시" = 영업시간 안쪽(오후 2시)
            }
            return hm((h % 24) * 60 + mi)
        }
        val date = said.asReversed().firstNotNullOfOrNull { dateIn(it).takeIf { d -> d.isNotEmpty() } }.orEmpty()
        val time = said.asReversed().firstNotNullOfOrNull { timeIn(it).takeIf { d -> d.isNotEmpty() } }.orEmpty()
        val people = said.asReversed().firstNotNullOfOrNull { Regex("(\\d{1,2})\\s*(명|분(?!\\s*전)|인)").find(it)?.groupValues?.get(1)?.toIntOrNull() }
            ?: said.asReversed().firstNotNullOfOrNull { t -> listOf("한" to 1, "두" to 2, "세" to 3, "네" to 4, "다섯" to 5, "여섯" to 6).firstOrNull { (w, _) -> Regex("$w\\s*(명|사람)").containsMatchIn(t) }?.second } ?: 0
        val item = menu(p.optString("menu")).map { it.name }.sortedByDescending { it.length }.let { names -> said.asReversed().firstNotNullOfOrNull { t -> names.firstOrNull { n -> t.contains(n) } } }.orEmpty()
        val name = Regex("([가-힣]{2,4})\\s*(입니다|이에요|예요|이라고 합니다|라고 합니다)").find(last)?.groupValues?.get(1).orEmpty()
        val intent = when {
            Regex("취소").containsMatchIn(last) -> "cancel"
            hasBooking && Regex("변경|바꿔|바꾸|미뤄|미루|당겨|옮겨").containsMatchIn(last) -> "change"
            date.isNotEmpty() || time.isNotEmpty() || Regex("예약|자리|가능|되나요|될까요").containsMatchIn(last) -> "book"
            else -> "ask"
        }
        if (intent == "ask") return Ask("ask", "", "", 0, "", name, "", "문자 감사합니다. 확인 후 다시 연락드리겠습니다.")
        val missing = when {
            intent == "cancel" -> ""
            date.isEmpty() && time.isEmpty() -> "날짜와 시간"; date.isEmpty() -> "날짜"; time.isEmpty() -> "시간"
            needsPeople(p) && people == 0 -> "인원"
            else -> ""
        }
        val reply = when (missing) { "" -> ""; "인원" -> "몇 분이 오시는지 알려 주시겠어요?"; "날짜" -> "원하시는 날짜를 알려 주시겠어요?"; "시간" -> "원하시는 시간을 알려 주시겠어요?"; else -> "원하시는 날짜와 시간을 알려 주시겠어요?" }
        return Ask(intent, date, time, people, item, name, missing, reply)
    }
    /** 올해의 M월 D일(이미 지났으면 내년) */
    private fun md(base: Calendar, m: Int, d: Int): String {
        if (m !in 1..12 || d !in 1..31) return ""
        val c = (base.clone() as Calendar).apply { set(Calendar.MONTH, m - 1); set(Calendar.DAY_OF_MONTH, d) }
        if (c.get(Calendar.MONTH) != m - 1) return ""
        if (c.before(base)) c.add(Calendar.YEAR, 1)
        return DAY.format(c.time)
    }

    /** 문자 한 통 처리(시험 상자도 이것을 쓴다): AI 로 뜻을 읽고 → 앱이 결정. dry=true 면 장부·문자를 건드리지 않고 결정만 돌려준다 */
    fun handle(ctx: Context, number: String, body: String, dry: Boolean): Decision {
        val p = profile(ctx); val all = list(bookings(ctx)); val today = today()
        val hist = JSONArray(); val t = talkOf(ctx, number)
        for (i in maxOf(0, t.length() - 8) until t.length()) t.getJSONObject(i).let { m ->
            val user = m.optString("who") == "them"
            hist.put(JSONObject().put("role", if (user) "user" else "assistant").put("content", JSONArray().put(JSONObject().put("type", if (user) "input_text" else "output_text").put("text", m.optString("text")))))
        }
        if (dry || hist.length() == 0) hist.put(JSONObject().put("role", "user").put("content", JSONArray().put(JSONObject().put("type", "input_text").put("text", body))))
        // AI 가 연결돼 있지 않거나 답을 못 받아도 예약은 받는다: 그때는 앱이 날짜·시각·인원을 직접 읽는다(2026-11-25 원스토어 검증 반려 "답장·장부 안 됨")
        val out = if (TestFlags.noAi) "" else runCatching { Agent(ctx, Store(ctx)).text(prompt(p, all, number, today, hm(nowMin()), runCatching { SmsTone.mine(ctx) }.getOrDefault("")), hist) }.getOrDefault("")
        val said = (0 until hist.length()).map { hist.getJSONObject(it) }.filter { it.optString("role") == "user" }.map { it.getJSONArray("content").getJSONObject(0).optString("text") }
        val ask = parse(out) ?: guess(p, said.ifEmpty { listOf(body) }, today, openOf(all, number, today) != null)
        val d = decide(p, all, number, ask, today, nowMin())
        if (dry) return d
        when (d.act) {
            "book" -> add(ctx, number, ask.name, d.date, d.time, ask.people.coerceAtLeast(1), ask.menu, "", if (auto(ctx)) "ok" else "req")
            "change" -> { val a = bookings(ctx); list(a).firstOrNull { it.optString("id") == d.bookingId }?.put("date", d.date)?.put("time", d.time)?.put("reminded", false); saveBookings(ctx, a) }
            "cancel" -> if (auto(ctx)) setStatus(ctx, d.bookingId, "cancel")
        }
        return d
    }
}

/** 손님 문자 처리의 뒷받침: 받자마자 한 처리(Shop.process)가 앱이 꺼져 끝나지 못했을 때만 여기서 한다 */
class ShopWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val number = inputData.getString("number") ?: return Result.failure(); val body = inputData.getString("body").orEmpty()
        return runCatching { Shop.process(applicationContext, number, body, inputData.getString("key").orEmpty()); Result.success() }
            .getOrElse { if (runAttemptCount < 2) Result.retry() else Result.failure() }
    }
}

/** 한 시간마다: 내일 예약 손님에게 안내 문자(자동 응대일 때만 보낸다. 아니면 사장님에게 알림) */
class ShopRemindWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext; if (!Shop.on(ctx)) return Result.success()
        if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) !in 10..20) return Result.success()   // 밤·이른 아침에는 보내지 않는다
        val a = Shop.bookings(ctx); val due = Shop.dueReminders(Shop.list(a), Shop.dayPlus(1)); if (due.isEmpty()) return Result.success()
        val p = Shop.profile(ctx)
        if (Shop.auto(ctx)) due.forEach { b -> val t = Shop.remindText(p, b); Sms.send(ctx, b.optString("number"), t); Shop.say(ctx, b.optString("number"), "me", t); b.put("reminded", true) }
        else { due.forEach { it.put("reminded", true) }; SmsChat.notify(ctx, "🏪 내일 예약 ${due.size}건", "가게 화면에서 안내 문자를 보낼 수 있어요") }
        Shop.saveBookings(ctx, a)
        return Result.success()
    }
}
