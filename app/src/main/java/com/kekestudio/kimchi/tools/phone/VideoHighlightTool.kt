package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.net.Uri
import com.kekestudio.kimchi.phone.AiMedia
import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.Highlight
import com.kekestudio.kimchi.phone.PhoneActions
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `video_highlight`: 주요 장면만 골라 이어 붙인 짧은 영상 만들기 → Movies/Kimchi·첨부 */
class VideoHighlightTool : AgentTool {
    override val name = "video_highlight"
    override fun schema(): JSONObject = fn(name,
        "✨ 주요 장면 영상(하이라이트): 긴 영상에서 중요한 장면만 골라 짧게 이어 붙인다(폰 안에서). " +
            "segments=[{start,end}](초)를 주면 그 구간들을 순서대로 이어 붙이고, 비우면 화면이 크게 바뀌거나 움직임이 많은 곳을 자동으로 고른다. " +
            "by_speech=true 면 먼저 말을 받아 적은 시간표를 돌려주니(OpenAI API 키 필요) 내용상 중요한 구간을 골라 segments 로 다시 부를 것",
        JSONObject().put("source", s("attached(기본) | latest | content://…"))
            .put("target_sec", PhoneToolKit.n("완성 길이(초, 기본 30)"))
            .put("clip_sec", PhoneToolKit.n("자동일 때 장면 하나 길이(초, 기본 3)"))
            .put("segments", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("start", PhoneToolKit.n("초")).put("end", PhoneToolKit.n("초")))))
            .put("by_speech", PhoneToolKit.b("말 내용으로 고르기(시간표 먼저 받기)"))
            .put("mute", PhoneToolKit.b("소리 끄기")).put("height", PhoneToolKit.n("세로 해상도(0=그대로)")),
        emptyList())
    override fun label(a: JSONObject) = if (a.optBoolean("by_speech") && (a.optJSONArray("segments")?.length() ?: 0) == 0) "📝 ${ToolText.t(R.string.t_lb_113)}" else "✨ ${ToolText.t(R.string.t_lb_114)}"

    override fun run(env: ToolEnv, a: JSONObject): String {
        val src = PhoneActions.source(env.ctx, a.optString("source", "attached").ifBlank { "attached" }, true)
            ?: return "영상이 없음. file_pick(kind=videos)·my_video_download 로 먼저 준비"
        val uri = Uri.parse(src.uri)
        val arr = a.optJSONArray("segments")
        val segs: List<Highlight.Seg> = if (arr != null && arr.length() > 0) {
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let {
                val st = (it.optDouble("start", 0.0) * 1000).toLong(); val en = (it.optDouble("end", 0.0) * 1000).toLong()
                if (en > st) Highlight.Seg(st, en) else null } }
        } else if (a.optBoolean("by_speech")) {
            val (subs, msg) = AiMedia.transcribe(env.ctx, uri)
            if (subs.isEmpty()) return "$msg — 대신 by_speech 없이 부르면 화면 변화로 자동으로 고름"
            return "말 시간표(초):\n" + subs.joinToString("\n") { "%.1f~%.1f %s".format(it.start, it.end, it.text) }.take(6000) +
                "\n→ 중요한 구간을 골라 video_highlight(segments=[{start,end},…]) 로 다시 부를 것(합계 target_sec 안팎)"
        } else Highlight.pick(env.ctx, uri, a.optInt("target_sec", 30).coerceIn(5, 300), a.optDouble("clip_sec", 3.0))
        if (segs.isEmpty()) return "장면을 고르지 못함(영상을 읽지 못함)"
        val r = Highlight.build(env.ctx, uri, segs, a.optBoolean("mute"), a.optInt("height", 0))
        val u = r.uri ?: return r.message
        val att = Attachments.fromUris(env.ctx, listOf(u)); Attachments.add(env.ctx, att); Attachments.freshForAi = false
        PhoneToolKit.attsCard(env, "✨ " + ToolText.t(R.string.t_lb_114), att, r.message.substringBefore(" →"))
        return "${r.message} · $u\n고른 장면: ${segs.joinToString(", ")}"
    }
}
