package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONObject

/**
 * 시험 통로(개발용 빌드 + test_hook 켠 폰만, MainActivity.testAsk 가 부른다):
 *   adb shell am start -n com.kekestudio.kimchi/.MainActivity --es call_guide_test '{"do":"inbound",...}'
 * 결과는 kimchi_prefs 의 cg_test_out 에 {"id":…, "out":…}.
 *  - inbound: 가짜 받은 통화(from, summary, lines=[[AI인가, 말]…]) → 분류·기록·제안 카드
 *  - reset: 통화 학습 기록·본 제안·지침을 지움
 *  - instruction: 지금 보낼 지시문
 *  - push: AI 비서에 반영(실제 API)
 */
object CallGuideHook {
    fun run(ctx: Context, raw: String) {
        val j = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val out = runCatching { exec(ctx, j) }.getOrElse { "오류: ${it.message}" }
        ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit()
            .putString("cg_test_out", JSONObject().put("id", j.optString("id")).put("out", out).toString()).apply()
    }

    private fun exec(ctx: Context, j: JSONObject): String = when (j.optString("do")) {
        "inbound" -> {
            val a = j.optJSONArray("lines") ?: org.json.JSONArray()
            val lines = (0 until a.length()).map { a.getJSONArray(it) }.map { it.getBoolean(0) to it.getString(1) }
            val k = AiTel.handleInbound(ctx, j.optString("from", "01000000000"), j.optInt("sec", 30), j.optString("summary"), lines)
            JSONObject().put("kind", k.kind).put("urgent", k.urgent).put("q", k.unanswered ?: "").toString()
        }
        "reset" -> {
            ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit().remove("call_learn").remove("call_learn_seen").remove("call_learn_last_offer")
                .apply { if (j.optBoolean("guide")) remove("call_guide").remove("call_guide_hash") }.apply(); "ok"
        }
        "instruction" -> CallGuideSync.currentInstruction(ctx)
        "push" -> CallGuideSync.push(ctx, force = true)
        else -> "모르는 명령"
    }
}
