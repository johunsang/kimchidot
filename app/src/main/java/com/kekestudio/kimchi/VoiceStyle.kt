package com.kekestudio.kimchi

import android.content.Context
import android.speech.tts.TextToSpeech
import com.kekestudio.kimchi.Prefs.ttsStyle
import com.kekestudio.kimchi.Prefs.ttsVoice
import java.util.Locale

/** 목소리 고르기: 폰에 깔린 한국어 목소리 + 높낮이 스타일(남자·여자·아이·차분) */
object VoiceStyle {
    /** 이름 to (높낮이, 빠르기) */
    val STYLES = linkedMapOf(
        "기본" to (1.0f to 1.05f),
        "여자" to (1.2f to 1.05f),
        "남자" to (0.72f to 1.0f),
        "아이" to (1.5f to 1.1f),
        "차분한" to (0.9f to 0.88f),
    )

    /** 화면에 보일 스타일 이름(저장값 "기본"·"여자"… 은 그대로 두고 보이는 이름만 앱 언어로) */
    fun label(ctx: Context, key: String): String = when (key) {
        "기본" -> ctx.tr(R.string.s_style_basic); "여자" -> ctx.tr(R.string.s_style_female)
        "남자" -> ctx.tr(R.string.s_style_male); "아이" -> ctx.tr(R.string.s_style_child)
        "차분한" -> ctx.tr(R.string.s_style_calm); else -> key
    }

    /** 이 폰의 목소리 목록(이름) · lang = 언어 코드(기본 한국어, 설정은 앱 언어를 넘긴다) */
    fun koreanVoices(tts: TextToSpeech?, lang: String = "ko"): List<String> = runCatching {
        tts?.voices.orEmpty().filter { it.locale.language == lang && !it.isNetworkConnectionRequired }
            .map { it.name }.sorted()
    }.getOrDefault(emptyList())

    fun apply(ctx: Context, tts: TextToSpeech?) {
        val t = tts ?: return
        t.language = Lang.locale(ctx)
        if (ctx.ttsVoice.isNotEmpty()) t.voices?.firstOrNull { it.name == ctx.ttsVoice && it.locale.language == Lang.locale(ctx).language }?.let { t.voice = it }
        val (pitch, rate) = STYLES[ctx.ttsStyle] ?: (1.0f to 1.05f)
        t.setPitch(pitch); t.setSpeechRate(rate)
    }
}
