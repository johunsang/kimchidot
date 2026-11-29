package com.kekestudio.kimchi

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 사람 5명이 실제로 쓰듯 여러 번 이어 묻고 카드 단추를 누른다 (2026-11-20 사용자 "5명 페르소나를 만들어서 시나리오").
 * 걸음마다 화면을 찍고, 끝나면 대화 전체(말·카드)를 p<번호>.json 으로 남긴다. 판정은 사람이 그 기록을 읽고 한다.
 * 전화·문자·결제·주문은 하지 않고 쿠팡도 부르지 않는다.
 */
@RunWith(AndroidJUnit4::class)
class PersonaScenarioLiveTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val me get() = ctx.packageName
    private fun root() = inst.uiAutomation.rootInActiveWindow
    private fun all(text: String) = root()?.findAccessibilityNodeInfosByText(text).orEmpty()
    private fun exact(text: String) = all(text).filter { it.text?.toString() == text }
    private fun shot(name: String) { SystemClock.sleep(800); val bmp = inst.uiAutomation.takeScreenshot() ?: return
        java.io.File(ctx.getExternalFilesDir(null), name).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) } }
    /** "동작 중" 표시는 앱 언어마다 글이 다르다 */
    private val WORK by lazy { listOf("ko", "en", "ja", "zh-CN", "zh-TW").map { t ->
        ctx.createConfigurationContext(android.content.res.Configuration(ctx.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(t)) }).getString(R.string.agent_working) }.distinct() }
    private fun busy() = WORK.any { all(it).isNotEmpty() }
    /** 앱 언어를 그 언어로 바꿔 놓고 돌린 뒤 원래대로 */
    private fun runIn(tag: String, id: String, vararg steps: String) {
        val before = Lang.chosen(ctx)
        // 사용자가 설정에서 고를 때처럼 화면이 떠 있는 상태에서 바꾼다(화면이 없으면 앱 글자에 적용되지 않음)
        fun set(t: String) { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("set_lang", t.ifEmpty { "system" })); SystemClock.sleep(4000) }
        set(tag)
        try { run(id, *steps) } finally { set(before); Lang.talk = null }
    }
    private fun idle(ms: Long): Boolean { SystemClock.sleep(2500); val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { if (!busy()) { SystemClock.sleep(1500); if (!busy()) return true }; SystemClock.sleep(500) }
        return false }
    private fun click(n: AccessibilityNodeInfo): Boolean { var b: AccessibilityNodeInfo? = n; while (b != null && !b.isClickable) b = b.parent; return b?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true }
    private fun texts(n: AccessibilityNodeInfo, out: MutableList<String> = mutableListOf()): List<String> { n.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        for (i in 0 until n.childCount) n.getChild(i)?.let { texts(it, out) }; return out }
    private val TOOL = Regex("\\b(?:show_[a-z]+|youtube_[a-z]+|video_download|web_search|idol_info|movie_[a-z]+|ott_where|map_places|where_am_i|weather_[a-z]+|[a-z]+_search)\\b")
    private val YT = "com.google.android.youtube"

    /** 걸음: "말" 은 그대로 묻고, "tap:글자" 는 그 글자가 적힌 마지막 단추를 누른다 */
    private fun run(id: String, vararg steps: String) {
        val notes = JSONArray()
        fun note(step: String, what: String) { notes.put(JSONObject().put("step", step).put("problem", what)); android.util.Log.i("KimchiPersona", "$id $step: $what") }
        val sc = ActivityScenario.launch<MainActivity>(Intent(ctx, MainActivity::class.java).putExtra("clear_chat", true))
        SystemClock.sleep(2000)
        steps.forEachIndexed { n, s ->
            val t0 = SystemClock.elapsedRealtime()
            if (s.startsWith("tap:") || s.startsWith("tap1:")) {
                val label = s.substringAfter(":")
                // tap1: 마지막 답의 첫 단추(화면에 보이는 것 중 맨 위), tap: 맨 아래 단추
                val seenNow = exact(label).filter { it.isVisibleToUser }
                val node = (if (s.startsWith("tap1:")) seenNow.firstOrNull() else seenNow.lastOrNull()) ?: all(label).lastOrNull { it.isVisibleToUser }
                if (node == null) { note(s, "누를 단추가 화면에 없음"); return@forEachIndexed }
                if (!click(node)) note(s, "단추가 눌리지 않음")
                SystemClock.sleep(3000)
            } else ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("ask", s))  // solo 는 앞 대화를 빼므로 쓰지 않는다(이어 묻기 시험)
            val pkg0 = root()?.packageName?.toString()
            if (pkg0 != null && pkg0 != me) { shot("$id-${n + 1}.jpg"); note(s, "다른 앱이 열림: $pkg0")
                repeat(6) { if (root()?.packageName?.toString() != me) { inst.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); SystemClock.sleep(1200) } }
                if (pkg0 == YT) Runtime.getRuntime().exec(arrayOf("am", "force-stop", YT))
                if (root()?.packageName?.toString() != me) note(s, "뒤로 눌러도 대화로 돌아오지 않음")
                return@forEachIndexed }
            if (!idle(200_000)) note(s, "200초 안에 끝나지 않음")
            shot("$id-${n + 1}.jpg")
            val seen = root()?.let { texts(it) }.orEmpty()
            seen.firstOrNull { TOOL.containsMatchIn(it) }?.let { note(s, "화면에 내부 도구 이름: $it") }
            seen.firstOrNull { Regex("\\*[A-Za-z가-힣]").containsMatchIn(it) }?.let { note(s, "별표가 그대로 보임: ${it.take(60)}") }
            seen.firstOrNull { it.contains("· 0곳") || it.contains("0개") }?.let { note(s, "0곳·0개 표시: ${it.take(60)}") }
            if (all("미리보기").any { it.isVisibleToUser }) note(s, "브라우저 창이 열려 있음")
            if (all("실행 결과를 아직 확인하지 못했어요").isNotEmpty()) note(s, "'실행 결과를 확인하지 못했어요'가 붙음")
            exact("✕  닫기").firstOrNull()?.let { click(it); SystemClock.sleep(800) }
            note(s, "걸린 시간 ${(SystemClock.elapsedRealtime() - t0) / 1000}초")
        }
        val talk = JSONArray()
        Store(ctx).messages().forEach { talk.put(JSONObject().put("role", it.role).put("text", it.text).put("cards", it.actions).put("steps", it.steps)) }
        java.io.File(ctx.getExternalFilesDir(null), "$id.json").writeText(JSONObject().put("steps", JSONArray(steps.toList())).put("notes", notes).put("talk", talk).toString(1))
        runCatching { sc.close() }
        assertTrue("대화가 비어 있음", talk.length() > 0)
    }

    /** 1. 민지(24, 직장인, 에스파 팬): 짧은 반말, 가수 → 뮤비 → 콘서트 → 예매 */
    @Test fun p1Fan() = run("p1", "에스파 요즘 뭐해", "tap:" + ctx.getString(R.string.t_ic_mv), "콘서트는 언제야?", "예매는 어디서 해", "카리나 생일 언제야")

    /** 2. 정호(58, 자영업, 폰이 서툼): 띄어쓰기 없고 뭉뚱그린 말, 날씨 → 우산 → 약국 → 길 */
    @Test fun p2Senior() = run("p2", "오늘날씨어때", "내일은 우산 챙겨야되나", "이근처 약국 어디있어", "거기 몇시까지 해", "일요일에 여는 약국은")

    /** 3. 수진(35, 워킹맘): 조건이 붙은 부탁, 영화 추천 → 예고편 → 좋아요 → 어디서 보나 → 요리 영상 → 요약 */
    @Test fun p3Mom() = run("p3", "주말에 7살 아이랑 볼 만한 영화 추천해줘", "tap1:예고편", "첫 번째 영화 넷플릭스에 있어?", "김치찌개 끓이는 법 영상 찾아줘", "tap1:" + ctx.getString(R.string.c_sum_one))

    /** 4. 리웨이(29, 한국에 사는 중국인): 중국어로만, 날씨 → 맛집 → 영화 예고편 → 가수 */
    @Test fun p4Chinese() = run("p4", "首尔明天天气怎么样？", "附近有什么好吃的韩国料理？", "帮我找一下电影《寄生虫》的预告片", "IU最近有什么新消息？", "明天是韩国的公休日吗？")

    /** 5. 톰(41, 여행객): 영어로만, 가수 → 영화 → 길 찾기 → 환율 */
    @Test fun p5Tourist() = run("p5", "What's IU up to these days?", "Show me the trailer for the movie Parasite", "How do I get from Seoul Station to Gyeongbokgung Palace?", "What should I eat near Gyeongbokgung?", "How much is 50,000 won in US dollars?")

    /** 고친 것 다시 보기: 자막 있는 영상 요약, 중국어·영어 예고편 부탁 */
    @Test fun p6Recheck() = run("p6", "이 영상 요약해줘: https://m.youtube.com/watch?v=AdYZHD7_6M8", "帮我找一下电影《寄生虫》的预告片", "Show me the trailer for the movie Interstellar")

    // ── 2차(더 엄격): 이어 묻기를 깊게, 주제 바꾸기, 앞 카드 내용을 다시 묻기 ──
    @Test fun r1Fan() = run("r1", "에스파 요즘 뭐해", "콘서트는 언제야?", "닝닝 생일은?", "최근 앨범 뭐 나왔어", "그 앨범 타이틀곡 뮤비 틀어줘", "뉴진스는 요즘 뭐해", "아까 에스파 기사 중에 디즈니 얘기 뭐였지")
    @Test fun r2Senior() = run("r2", "오늘날씨어때", "이근처 약국 어디있어", "거기 몇시까지 해", "두번째는", "거기 전화번호 좀", "주말에 비와", "그럼 세차해도 되나")
    @Test fun r3Mom() = run("r3", "주말에 7살 아이랑 볼 만한 영화 추천해줘", "첫 번째 영화 어디서 볼 수 있어?", "무섭진 않아?", "더 짧은 걸로 다시 추천해줘", "김치찌개 끓이는 법 영상 찾아줘", "tap1:" + ctx.getString(R.string.c_sum_one), "재료만 다시 알려줘")
    @Test fun r4Chinese() = run("r4", "首尔明天天气怎么样？", "需要带伞吗？", "附近有药店吗？", "第一家几点关门？", "帮我找一下电影《寄生虫》的预告片", "这部电影在Netflix上能看吗？", "IU的生日是哪天？")
    @Test fun r5Tourist() = run("r5", "What's the weather in Seoul today?", "Show me the trailer for the movie Parasite", "Where can I watch it?", "How do I get from Seoul Station to Gyeongbokgung Palace?", "Is there a faster way?", "What should I eat near Gyeongbokgung?", "What time does the first one close?", "How much is 50,000 won in US dollars?", "And in euros?")
    /** 2차에서 새로 나온 것 다시 보기 */
    @Test fun r6Recheck() = run("r6", "에스파 요즘 뭐해", "최근 앨범 타이틀곡 뮤비 틀어줘", "Show me the trailer for the movie Parasite", "주말에 7살 아이랑 볼 만한 영화 추천해줘", "더 짧은 걸로 다시 추천해줘")
    /** 3차: 남은 것 고친 뒤 */
    @Test fun t1Sum() = run("t1", "이 영상 요약해줘: https://m.youtube.com/watch?v=AdYZHD7_6M8")
    @Test fun t2Ko() = run("t2", "에스파 최근 앨범 타이틀곡 뮤비 틀어줘", "오늘날씨어때", "주말에 비와", "이근처 약국 어디있어", "거기 몇시까지 해", "주말에 7살 아이랑 볼 만한 영화 추천해줘")
    @Test fun t3Zh() = run("t3", "首尔明天天气怎么样？", "附近有药店吗？", "帮我找一下电影《寄生虫》的预告片", "IU最近有什么新消息？", "明天是韩国的公休日吗？")
    @Test fun t4En() = run("t4", "What's the weather in Seoul today?", "Tell me about the movie Parasite", "How do I get from Seoul Station to Gyeongbokgung Palace?", "What should I eat near Gyeongbokgung?", "How much is 50,000 won in US dollars?", "오늘날씨어때")
    /** 4차: 언어마다 같은 다섯 가지(날씨·약국·영화·길·공휴일). L = 앱 언어를 그 언어로, M = 한국어 앱에서 말만 그 언어로 */
    @Test fun l1En() = runIn("en", "l1", "What's the weather in Seoul tomorrow?", "Is there a pharmacy nearby?", "Tell me about the movie Parasite", "How do I get from Seoul Station to Gyeongbokgung Palace?", "When is the next public holiday in Korea?")
    @Test fun l2Ja() = runIn("ja", "l2", "明日のソウルの天気は？", "近くに薬局はありますか？", "映画「パラサイト」について教えて", "ソウル駅から景福宮までの行き方を教えて", "韓国の次の祝日はいつですか？")
    @Test fun l3ZhCn() = runIn("zh-CN", "l3", "首尔明天天气怎么样？", "附近有药店吗？", "介绍一下电影《寄生虫》", "从首尔站到景福宫怎么走？", "韩国下一个公休日是哪天？")
    @Test fun l4ZhTw() = runIn("zh-TW", "l4", "首爾明天天氣怎麼樣？", "附近有藥局嗎？", "介紹一下電影《寄生上流》", "從首爾站到景福宮怎麼走？", "韓國下一個國定假日是哪天？")
    @Test fun l5Ko() = runIn("ko", "l5", "내일 서울 날씨 어때", "근처 약국 있어?", "영화 기생충 알려줘", "서울역에서 경복궁 어떻게 가", "다음 공휴일 언제야")
    @Test fun o1Ott() = run("o1", "한국ott추천해줘", "한국 OTT에서 볼 만한 거 추천해줘", "티빙에서 요즘 인기 있는 거 뭐야")
    @Test fun m1Mixed() = runIn("ko", "m1", "明日のソウルの天気は？", "映画「パラサイト」について教えて", "首爾明天天氣怎麼樣？", "從首爾站到景福宮怎麼走？", "Is there a pharmacy nearby?", "내일 서울 날씨 어때")
}
