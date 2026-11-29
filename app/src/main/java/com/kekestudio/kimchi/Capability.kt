package com.kekestudio.kimchi

import android.content.Context
import com.kekestudio.kimchi.Prefs.gptKey
import com.kekestudio.kimchi.Prefs.oauthLoggedIn

/**
 * 지금 연결한 AI 로 안 되는 해줘를 시작하기 전에 설명한다(2026-11-16 사용자 "모든 해줘 기능에서 지금 모델로 안 되는 것들을 실행할 때 설명하게").
 * 엑사원은 글만(사진·소리 못 다룸), 소리 받아쓰기는 OpenAI 키(회의록은 제미나이 키도), 그림 만들기는 GPT·제미나이.
 */
object Capability {
    // 해줘 항목(한국어 부탁 문장) → 필요한 것
    internal val VISION = setOf("이 캡처 일정 캘린더에 넣어 줘", "이 사진이랑 비슷한 옷 찾아 줘", "내 기프티콘 정리해 줘", "이 영수증 정리해 줘",
        "이 사진으로 블로그 글 써 줘", "이 음식 칼로리 기록해 줘", "쇼츠 만들어 줘")
    internal val AUDIO = setOf("회의 녹음 시작해 줘")
    internal val DRAW = setOf("그림 만들어 줘")

    fun canSee(ctx: Context): Boolean = when (val id = AiProviders.current(ctx)) {
        "exaone" -> false
        "deepseek" -> AiProviders.model(ctx, id).contains("flash")
        else -> true
    }
    fun canHear(ctx: Context) = ctx.gptKey.isNotEmpty() || AiProviders.key(ctx, "gemini").isNotEmpty()
    fun canDraw(ctx: Context) = ctx.gptKey.isNotEmpty() || ctx.oauthLoggedIn || AiProviders.key(ctx, "gemini").isNotEmpty()

    /** 이 해줘가 지금 AI 로 안 되면 이유 한 줄(되면 null) */
    fun missing(ctx: Context, koAsk: String): String? {
        val ai = AiProviders.ALL.first { it.id == AiProviders.current(ctx) }.label
        return when {
            koAsk in VISION && !canSee(ctx) -> ctx.tr(R.string.cap_vision, ai)
            koAsk in AUDIO && !canHear(ctx) -> ctx.tr(R.string.cap_audio)
            koAsk in DRAW && !canDraw(ctx) -> ctx.tr(R.string.cap_draw)
            else -> null
        }
    }

    /** 지시문: 사진을 못 보는 AI 면 사진이 오면 먼저 그렇게 말하라고(해줘 밖 대화) */
    fun prompt(ctx: Context): String = drawNote(ctx) + if (canSee(ctx)) "" else
        "\n\n[지금 AI 의 한계] 이 AI 는 사진·영상 화면을 볼 수 없고 소리도 들을 수 없다. 사진이 첨부되면('[사진은 이 AI 가 볼 수 없음]') 짐작해서 답하지 말고, " +
            "먼저 '지금 AI(${AiProviders.ALL.first { it.id == AiProviders.current(ctx) }.label})는 사진을 볼 수 없어요. 설정 › AI 연결에서 GPT·제미나이·클로드로 바꾸면 돼요'라고 한 줄로 알린다. 사진이 첨부되지 않았으면 이 이야기는 절대 꺼내지 않는다."

    /** 그림 만들기를 못 하는 AI 면(엑사원) 되묻지 말고 바로 알린다(2026-11-16 "지금 모델로 안 되는 것들을 실행할 때 설명하게") */
    private fun drawNote(ctx: Context): String = if (canDraw(ctx)) "" else
        "\n\n[그림] 지금 연결된 AI 로는 그림을 만들 수 없다. 그림·이미지 만들기를 부탁받으면 되묻지 말고 '지금 AI(${AiProviders.ALL.first { it.id == AiProviders.current(ctx) }.label})는 그림을 못 만들어요. 설정 › AI 연결에서 GPT나 제미나이를 연결하면 돼요'라고 한 줄로 알린다."
}
