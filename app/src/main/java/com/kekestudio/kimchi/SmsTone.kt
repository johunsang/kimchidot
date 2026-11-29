package com.kekestudio.kimchi

import android.content.Context
import android.net.Uri

/**
 * 문자 말투 근거(2026-11-14 사용자 지시 "다 고쳐"): 문자를 쓰기 전에 AI 가 예전 문자를 읽는지에 기대지 않고, 코드가 직접 붙여 준다.
 *  - 그 번호와 주고받은 문자가 있으면 그것(그 사람에게 쓰던 말투)
 *  - 처음 연락하는 번호면 사용자가 평소 다른 사람에게 보낸 문자 몇 개(문장 길이·이모티콘·맺음말 습관)
 * 문자 읽기 권한이 없으면(스토어판) 아무것도 못 준다.
 */
object SmsTone {
    private const val NONE = "(해당 문자 없음)"
    fun key(number: String) = number.filter { it.isDigit() }.takeLast(8)

    /** 보낸 문자에서 말투 표본을 고른다: 너무 짧거나 긴 것, 주소·인증번호·자동 문구는 뺀다 */
    fun pickSamples(bodies: List<String>, max: Int = 8): List<String> =
        bodies.map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.length in 4..120 && !Regex("https?://|인증|\\[Web발신]|\\(광고\\)|\\d{6}").containsMatchIn(it) }
            .distinct().take(max)

    /** 사용자가 평소 보낸 문자(누구에게든, 최근 것부터) */
    fun mySamples(ctx: Context): List<String> {
        if (!Sms.canRead(ctx)) return emptyList()
        val raw = ArrayList<String>()
        runCatching {
            ctx.contentResolver.query(Uri.parse("content://sms/sent"), arrayOf("body"), null, null, "date DESC")?.use { c ->
                while (c.moveToNext() && raw.size < 60) raw.add(c.getString(0) ?: "")
            }
        }
        return pickSamples(raw)
    }

    /** 그 번호와 주고받은 예전 문자. 없으면 빈칸 */
    fun past(ctx: Context, number: String, n: Int = 12): String {
        val k = key(number); if (k.length < 7 || !Sms.canRead(ctx)) return ""
        return runCatching { Sms.recent(ctx, n, k) }.getOrDefault("").takeIf { it.isNotBlank() && !it.startsWith(NONE) }.orEmpty()
    }

    /** 평소 말투 한 덩이(처음 연락하는 번호용). 없으면 빈칸 */
    fun mine(ctx: Context): String = mySamples(ctx).takeIf { it.size >= 2 }?.let { s ->
        "사용자가 평소 보낸 문자(다른 사람에게 보낸 것 — 내용은 쓰지 말 것):\n" + s.joinToString("\n") { "· $it" }
    }.orEmpty()

    /** 처음 연락·받기만 한 번호: 친한 사람에게 쓰던 이모티콘·ㅋㅋ가 가게·거래처에 새지 않게(2026-11-14 긴 시험: 미용실에 "앗 … 😊") */
    private const val FIRST = "담백한 존댓말로 쓸 것. 이모티콘·물결(~)·ㅋㅋ·'앗' 같은 말은 쓰지 않고, 아래에서는 문장 길이와 맺음말만 따른다."

    /** 덧붙이지 않기: 말투를 따르다가 시키지 않은 말을 지어 붙이는 일이 잦았다(2026-11-14 시험: "다음에 뵈면 인사드릴게요", "조만간 또 보자") */
    const val ONLY = "문자에는 사용자가 말한 용건만 담는다. 시키지 않은 약속·제안·부탁·칭찬·안부를 덧붙이지 않는다."

    /**
     * 말투 근거 한 덩이(문자 카드·답장 제안·문자 대화가 같이 쓴다). 세 경우:
     *  ① 내가 그 번호에 보낸 문자가 있다 → 그 말투 그대로
     *  ② 받기만 했다 → 상대 말투를 흉내 내지 않고 존댓말 + 내 평소 습관(예전 문자는 흐름 파악용)
     *  ③ 처음이다 → 존댓말 + 내 평소 습관
     * 줄 것이 없으면 빈칸(문자 읽기 권한 없음 등)
     */
    fun basis(ctx: Context, number: String, n: Int = 12): String = basisOf(past(ctx, number, n), mine(ctx))

    fun basisOf(past: String, mine: String): String = when {
        past.contains("보냄→") -> "이 번호와 주고받은 예전 문자(최근 순):\n$past\n내가 보낸 문자(보냄→)의 말투(반말·존댓말, 호칭, 이모티콘, 문장 길이)를 그대로 따를 것."
        past.isNotEmpty() -> "이 번호에서 받은 문자만 있고 내가 보낸 적은 없다(흐름 파악용, 최근 순):\n$past\n상대 말투를 흉내 내지 말고 $FIRST" + (if (mine.isEmpty()) "" else "\n$mine")
        mine.isNotEmpty() -> "이 번호와는 처음 연락한다(예전 문자 없음). $FIRST\n$mine"
        else -> ""
    }

    /** 문자 카드를 만들기 전에 AI 에 돌려줄 말투 근거. 줄 것이 없으면 null */
    fun note(ctx: Context, number: String): String? = basis(ctx, number).takeIf { it.isNotEmpty() }?.let { "$it\n$ONLY" }

    // 한 부탁 안에서 같은 번호에 근거를 두 번 붙이지 않는다(3분)
    private val seen = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun markSeen(number: String) { key(number).takeIf { it.length >= 7 }?.let { seen[it] = System.currentTimeMillis() } }
    fun fresh(number: String): Boolean = (seen[key(number)] ?: 0L) > System.currentTimeMillis() - 180_000
}
