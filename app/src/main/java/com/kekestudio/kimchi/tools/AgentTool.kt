package com.kekestudio.kimchi.tools

import android.content.Context
import androidx.annotation.StringRes
import com.kekestudio.kimchi.Store
import com.kekestudio.kimchi.tr
import org.json.JSONArray
import org.json.JSONObject

/** 에이전트 도구 하나 = 클래스 하나. 이름·설명(스키마)·진행 표시·실행만 가진다 */
interface AgentTool {
    val name: String
    fun schema(): JSONObject
    fun label(a: JSONObject): String
    fun run(env: ToolEnv, a: JSONObject): String
}

/**
 * 도구가 화면에 바로 보이는 글(진행 표시·카드 머리글·버튼)을 고른 앱 언어로 만든다.
 * label(a) 에는 Context 가 없어서 앱 Context 를 붙잡아 둔다(MainActivity 시작 때 DataWatch.schedule·도구 실행 때 bind).
 * 아직 bind 전(단위 시험 등)이면 빈 글.
 */
object ToolText {
    @Volatile var app: Context? = null
    fun bind(c: Context) { if (app == null) app = c.applicationContext }
    fun t(@StringRes id: Int, vararg args: Any): String = app?.let { c -> runCatching { c.tr(id, *args) }.getOrNull() } ?: ""
    /** bind 전이면 null(순수 함수 단위 시험이 한국어 원문을 보게: `tn(..) ?: "한국어"`) */
    fun tn(@StringRes id: Int, vararg args: Any): String? = app?.let { c -> runCatching { c.tr(id, *args) }.getOrNull() }
    /** 화면 글의 날짜·요일 언어 */
    fun locale(): java.util.Locale = app?.let { com.kekestudio.kimchi.Lang.locale(it) } ?: java.util.Locale.KOREA
    fun isKo(): Boolean = app?.let { com.kekestudio.kimchi.Lang.isKo(it) } ?: true

    /** 자료 서버가 한국어로 주는 날씨·대기 낱말을 앱 언어로(외국인 사용자, 2026-11-15). 긴 낱말부터 바꾼다 */
    private val WX = linkedMapOf(
        "매우 나쁨" to listOf("very bad", "非常差", "非常差", "非常に悪い"), "구름 조금" to listOf("partly cloudy", "少云", "少雲", "晴れ時々曇り"),
        "구름 많음" to listOf("mostly cloudy", "多云", "多雲", "曇りがち"), "구름많음" to listOf("mostly cloudy", "多云", "多雲", "曇りがち"),
        "눈 소나기" to listOf("snow showers", "阵雪", "陣雪", "にわか雪"), "진눈깨비" to listOf("sleet", "雨夹雪", "雨夾雪", "みぞれ"),
        "이슬비" to listOf("drizzle", "毛毛雨", "毛毛雨", "霧雨"), "소나기" to listOf("showers", "阵雨", "陣雨", "にわか雨"),
        "맑음" to listOf("clear", "晴", "晴", "晴れ"), "흐림" to listOf("cloudy", "阴", "陰", "曇り"), "안개" to listOf("fog", "雾", "霧", "霧"),
        "뇌우" to listOf("thunderstorm", "雷雨", "雷雨", "雷雨"), "좋음" to listOf("good", "好", "好", "良い"), "보통" to listOf("moderate", "一般", "普通", "普通"),
        "나쁨" to listOf("bad", "差", "差", "悪い"), "비" to listOf("rain", "雨", "雨", "雨"), "눈" to listOf("snow", "雪", "雪", "雪"),
    )
    fun wx(s: String): String {
        val code = app?.let { com.kekestudio.kimchi.Lang.code(it) } ?: "ko"
        val i = listOf("en", "zh-CN", "zh-TW", "ja").indexOf(code); if (i < 0 || s.isEmpty()) return s
        var out = s; WX.forEach { (k, v) -> out = out.replace(k, v[i]) }
        return out
    }
}

/** 도구가 쓰는 환경: 앱·저장소·이번 답에 붙일 카드 */
class ToolEnv(val ctx: Context, val store: Store) {
    internal var shopping: com.kekestudio.kimchi.ShopDecision? = null
    init { ToolText.bind(ctx) }
    var cards = JSONArray()
    var places = JSONArray()
    var placeResults = com.kekestudio.kimchi.tools.map.PlaceResults()
    /** 오래 걸리는 도구가 중간에 찾은 값 한 줄을 화면에 알린다(없으면 아무 일도 없음) */
    @Volatile var onFound: ((String) -> Unit)? = null
    /** 이번 부탁 동안 무엇을 읽었는지(개인정보가 주소에 실려 나가지 않게, tools/Guard.kt) */
    val guard = GuardState()
}

/** 도구 설명(JSON 스키마) 만들기 도우미 */
object ToolKit {
    fun fn(name: String, desc: String, props: JSONObject, req: List<String>) = JSONObject()
        .put("type", "function").put("name", name).put("description", desc)
        .put("parameters", JSONObject().put("type", "object").put("properties", props)
            .put("required", JSONArray(req)).put("additionalProperties", false))
        .put("strict", false)

    fun s(desc: String) = JSONObject().put("type", "string").put("description", desc)
}
