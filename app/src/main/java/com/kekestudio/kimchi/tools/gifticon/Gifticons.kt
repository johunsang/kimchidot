package com.kekestudio.kimchi.tools.gifticon

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * 기프티콘 지갑: 사진에서 읽은 글자로 브랜드·상품·만료일·바코드를 뽑아 폰(kimchi_prefs)에만 보관.
 * 만료 3일·1일 전 오전 10시에 알림. 파싱 함수는 안드로이드 없이 단위 테스트한다.
 */
object Gifticons {
    private const val KEY = "gifticons"

    /** 줄임말·영문 → 정식 브랜드 이름 */
    val BRANDS = linkedMapOf(
        "스타벅스" to listOf("스타벅스", "스벅", "starbucks"),
        "투썸플레이스" to listOf("투썸", "twosome"),
        "메가커피" to listOf("메가커피", "메가mgc", "mega coffee", "메가엠지씨"),
        "이디야" to listOf("이디야", "ediya"),
        "빽다방" to listOf("빽다방"),
        "컴포즈커피" to listOf("컴포즈"),
        "배스킨라빈스" to listOf("배스킨", "베스킨", "베라", "baskin"),
        "던킨" to listOf("던킨", "dunkin"),
        "파리바게뜨" to listOf("파리바게뜨", "파바", "paris baguette"),
        "뚜레쥬르" to listOf("뚜레쥬르"),
        "CU" to listOf("cu", "씨유"),
        "GS25" to listOf("gs25", "지에스25"),
        "세븐일레븐" to listOf("세븐일레븐", "7-eleven", "7eleven"),
        "이마트24" to listOf("이마트24", "emart24"),
        "맥도날드" to listOf("맥도날드", "맥날", "mcdonald"),
        "버거킹" to listOf("버거킹", "burger king"),
        "롯데리아" to listOf("롯데리아"),
        "BBQ" to listOf("bbq", "비비큐"),
        "BHC" to listOf("bhc", "비에이치씨"),
        "교촌치킨" to listOf("교촌"),
        "올리브영" to listOf("올리브영", "olive young"),
        "배달의민족" to listOf("배달의민족", "배민"),
        "공차" to listOf("공차", "gong cha"),
        "설빙" to listOf("설빙"),
        "CGV" to listOf("cgv"),
        "메가박스" to listOf("메가박스"),
        "롯데시네마" to listOf("롯데시네마"),
        "다이소" to listOf("다이소"),
        "신세계상품권" to listOf("신세계"),
        "컬쳐랜드" to listOf("컬쳐랜드", "문화상품권"),
    )

    private val DATE = Regex("""(20\d{2}|\d{2})\s*[.\-/년]\s*(\d{1,2})\s*[.\-/월]\s*(\d{1,2})\s*일?""")
    private val KEYWORD = Regex("유효\\s*기간|교환\\s*기한|사용\\s*기한|사용\\s*기간|만료|까지|유효기한|기한")

    /** 글자에서 만료일 yyyy-MM-dd. 유효기간 글자 뒤의 날짜를 먼저, 기간(A~B)이면 늦은 날 */
    fun parseExpiry(text: String): String? {
        val t = text.replace('\n', ' ')
        val k = KEYWORD.find(t)
        // '까지'는 날짜 뒤에 붙으니 키워드 앞 20자부터 본다
        val from = k?.let { maxOf(0, if (it.value == "까지") it.range.first - 20 else it.range.first) } ?: 0
        val cands = DATE.findAll(t, from).mapNotNull { norm(it) }.toList().ifEmpty { DATE.findAll(t).mapNotNull { norm(it) }.toList() }
        return cands.maxOrNull()
    }

    private fun norm(m: MatchResult): String? {
        var y = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt(); val d = m.groupValues[3].toInt()
        if (y < 100) y += 2000
        if (mo !in 1..12 || d !in 1..31 || y !in 2020..2099) return null
        return String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
    }

    fun parseBrand(text: String): String? {
        val low = text.lowercase(Locale.ROOT)
        for ((name, keys) in BRANDS) for (k in keys) {
            val kk = k.lowercase(Locale.ROOT)
            // 'cu'·'bbq' 같은 짧은 영문은 단어로만
            val hit = if (kk.length <= 3 && kk.all { it in 'a'..'z' || it.isDigit() }) Regex("(?<![a-z])${Regex.escape(kk)}(?![a-z])").containsMatchIn(low) else low.contains(kk)
            if (hit) return name
        }
        return null
    }

    /** 바코드·쿠폰 번호: 숫자 12~16자리(띄어쓰기·- 허용) */
    fun parseCode(text: String): String? =
        Regex("""(?<!\d)(\d{4}[\s\-]?\d{4}[\s\-]?\d{4}(?:[\s\-]?\d{1,4})?)(?!\d)""").find(text)?.value?.filter { it.isDigit() }

    /** 상품 이름: 브랜드·날짜·바코드·안내 글이 아닌 첫 줄 */
    fun parseItem(text: String, brand: String?): String? = text.lines().map { it.trim() }.firstOrNull { l ->
        l.length in 2..40 && !DATE.containsMatchIn(l) && !KEYWORD.containsMatchIn(l) && parseCode(l) == null &&
            !Regex("kakao|카카오톡|선물하기|교환처|주문번호|바코드|선물|님이|보냈|쿠폰번호|사용처", RegexOption.IGNORE_CASE).containsMatchIn(l) &&
            (brand == null || l.replace(" ", "") != brand.replace(" ", "")) && l.any { it.isLetter() }
    }

    fun daysLeft(expires: String, now: Long = System.currentTimeMillis()): Int {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.KOREA)
        val end = runCatching { f.parse(expires)!!.time }.getOrNull() ?: return 9999
        val today = f.parse(f.format(java.util.Date(now)))!!.time
        return Math.round((end - today) / 86_400_000.0).toInt()
    }

    /** 이름(브랜드·상품) 찾기: 줄임말도 맞춘다 */
    fun matches(o: JSONObject, q: String): Boolean {
        if (q.isBlank()) return true
        val brand = parseBrand(q)
        val hay = (o.optString("brand") + " " + o.optString("item")).lowercase(Locale.ROOT)
        return (brand != null && o.optString("brand") == brand) || hay.contains(q.lowercase(Locale.ROOT).trim())
    }

    // ---- 보관 ----
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun all(ctx: Context): JSONArray = runCatching { JSONArray(sp(ctx).getString(KEY, "[]")) }.getOrDefault(JSONArray())
    fun save(ctx: Context, a: JSONArray) = sp(ctx).edit().putString(KEY, a.toString()).apply()

    fun add(ctx: Context, o: JSONObject): JSONObject {
        val a = all(ctx)
        // 같은 바코드는 겹치지 않게
        val code = o.optString("code")
        if (code.isNotEmpty()) for (i in 0 until a.length()) if (a.getJSONObject(i).optString("code") == code) return a.getJSONObject(i)
        o.put("id", "g" + (System.currentTimeMillis() % 1_000_000)).put("used", false).put("added", System.currentTimeMillis())
        a.put(o); save(ctx, a)
        o.optString("expires").takeIf { it.isNotEmpty() }?.let { scheduleAlerts(ctx, o) }
        return o
    }

    /** 만료 3일·1일 전 오전 10시 알림(ReminderReceiver 재사용) */
    fun scheduleAlerts(ctx: Context, o: JSONObject) {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.KOREA)
        val end = runCatching { f.parse(o.optString("expires"))!!.time }.getOrNull() ?: return
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        for (d in listOf(3, 1)) {
            val at = Calendar.getInstance().apply { timeInMillis = end; add(Calendar.DAY_OF_MONTH, -d); set(Calendar.HOUR_OF_DAY, 10); set(Calendar.MINUTE, 0) }.timeInMillis
            if (at < System.currentTimeMillis()) continue
            val text = "🎁 ${o.optString("brand")} ${o.optString("item")} 기프티콘이 ${d}일 뒤(${o.optString("expires")}) 만료돼요"
            val pi = PendingIntent.getBroadcast(ctx, (o.optString("id") + d).hashCode(),
                Intent(ctx, com.kekestudio.kimchi.ReminderReceiver::class.java).putExtra("text", text),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
        }
    }

    /** 브리핑용: 남은 날이 days 이하인 안 쓴 기프티콘 */
    fun expiringSoon(ctx: Context, days: Int): List<JSONObject> {
        val a = all(ctx); val out = ArrayList<JSONObject>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            if (o.optBoolean("used")) continue
            val left = daysLeft(o.optString("expires"))
            if (left in 0..days) out.add(o)
        }
        return out.sortedBy { it.optString("expires") }
    }
}
