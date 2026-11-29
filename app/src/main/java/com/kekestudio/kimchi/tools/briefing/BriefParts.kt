package com.kekestudio.kimchi.tools.briefing

/** 브리핑 판단(미세먼지 등급·우산). 안드로이드 없이 단위 테스트한다 */
object BriefParts {
    /** 환경부 기준: PM10 0~30 좋음 · ~80 보통 · ~150 나쁨 · 151~ 매우나쁨 */
    fun pm10Grade(v: Double) = when { v < 0 -> "모름"; v <= 30 -> "좋음"; v <= 80 -> "보통"; v <= 150 -> "나쁨"; else -> "매우나쁨" }
    /** PM2.5 0~15 좋음 · ~35 보통 · ~75 나쁨 · 76~ 매우나쁨 */
    fun pm25Grade(v: Double) = when { v < 0 -> "모름"; v <= 15 -> "좋음"; v <= 35 -> "보통"; v <= 75 -> "나쁨"; else -> "매우나쁨" }

    private val ORDER = listOf("좋음", "보통", "나쁨", "매우나쁨")
    /** 둘 중 나쁜 쪽 */
    fun worse(a: String, b: String) = if (ORDER.indexOf(a) >= ORDER.indexOf(b)) a else b

    fun maskTip(grade: String) = when (grade) { "나쁨" -> "마스크 챙기기"; "매우나쁨" -> "마스크 꼭, 바깥 운동 쉬기"; else -> "" }

    /** 우산: 오늘 비 확률 50% 이상이거나 지금 비·눈 */
    fun umbrella(rainProb: Int, nowWeather: String): Boolean = rainProb >= 50 || Regex("비|눈|소나기|뇌우|이슬비").containsMatchIn(nowWeather)

    /** 날씨 도구 글자에서 오늘 줄의 비 확률(없으면 -1) */
    fun rainProbToday(weatherText: String): Int =
        weatherText.lines().firstOrNull { Regex("^\\d{4}-\\d{2}-\\d{2}:").containsMatchIn(it) }
            ?.let { Regex("비 확률 (\\d+)%").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: -1

    fun nowWeather(weatherText: String): String = weatherText.lines().firstOrNull().orEmpty()
}
