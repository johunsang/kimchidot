package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.net.Uri
import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.PhoneActions
import com.kekestudio.kimchi.phone.VideoEdit
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `video_edit`: 영상 앞뒤 자르기·소리 끄기·해상도 줄이기 → Movies/Kimchi 저장·첨부 */
class VideoEditTool : AgentTool {
    override val name = "video_edit"
    override fun schema(): JSONObject = fn(name,
        "🎬 영상 편집(폰 안에서, 시간이 걸림): start_sec~end_sec 구간만 남기기, mute=소리 끄기, height=세로 해상도(720·480 등), speed=속도(0.5~3), " +
            "subtitles=[{start,end,text}] 자막 넣기(시간은 자른 뒤 영상 기준 초), auto_subtitles=true 면 영상 속 말을 받아 적어 자막으로(OpenAI, 1분쯤), sub_pos=bottom|top|center. " +
            "결과는 Movies/Kimchi 에 저장되고 첨부가 바뀐다. 자막 문구를 다듬고 싶으면 먼저 auto_subtitles 로 만든 뒤 결과의 자막을 고쳐 subtitles 로 다시 편집",
        JSONObject().put("source", s("attached(기본) | latest | content://…"))
            .put("start_sec", PhoneToolKit.n("시작(초, 0=처음)")).put("end_sec", PhoneToolKit.n("끝(초, 0=끝까지)"))
            .put("mute", PhoneToolKit.b("소리 끄기")).put("height", PhoneToolKit.n("세로 해상도(0=그대로)"))
            .put("speed", PhoneToolKit.n("속도 배수(1=그대로)"))
            .put("subtitles", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("start", PhoneToolKit.n("초")).put("end", PhoneToolKit.n("초")).put("text", s("자막")))))
            .put("auto_subtitles", PhoneToolKit.b("영상 속 말을 받아 적어 자막 넣기"))
            .put("sub_pos", PhoneToolKit.e("자막 위치", "bottom", "top", "center")),
        emptyList())
    override fun label(a: JSONObject) = "🎬 ${ToolText.t(R.string.t_lb_110)}" + (if (a.optBoolean("auto_subtitles")) " · ${ToolText.t(R.string.t_lb_111)}" else if ((a.optJSONArray("subtitles")?.length() ?: 0) > 0) " · ${ToolText.t(R.string.t_lb_112)}" else "")
    override fun run(env: ToolEnv, a: JSONObject): String {
        val src = PhoneActions.source(env.ctx, a.optString("source", "attached").ifBlank { "attached" }, true)
            ?: return "편집할 영상이 없음. file_pick(kind=videos) 이나 camera_take(mode=video) 로 먼저 준비"
        val startMs = (a.optDouble("start_sec", 0.0) * 1000).toLong(); val endMs = (a.optDouble("end_sec", 0.0) * 1000).toLong()
        var subs = VideoEdit.subsFrom(a.optJSONArray("subtitles")); var note = ""
        if (a.optBoolean("auto_subtitles") && subs.isEmpty()) {
            val (got, msg) = com.kekestudio.kimchi.phone.AiMedia.transcribe(env.ctx, Uri.parse(src.uri), startMs, endMs)
            subs = got; note = msg
            if (got.isEmpty()) return msg
        }
        val r = VideoEdit.run(env.ctx, Uri.parse(src.uri), VideoEdit.Opts(startMs, endMs, a.optBoolean("mute"), a.optInt("height", 0),
            a.optDouble("speed", 1.0).toFloat().coerceIn(0.25f, 4f), subs, a.optString("sub_pos", "bottom")))
        val u = r.uri ?: return r.message
        Attachments.remove(env.ctx, src.uri); val att = Attachments.fromUris(env.ctx, listOf(u)); Attachments.add(env.ctx, att)
        Attachments.freshForAi = false
        PhoneToolKit.attsCard(env, "🎬 " + ToolText.t(R.string.t_pc_edited_video), att, r.message.substringBefore(" →"))
        return "${r.message} · $u" + (if (subs.isNotEmpty()) "\n넣은 자막: " + com.kekestudio.kimchi.phone.AiMedia.subsJson(subs).toString().take(3000) else "") + (if (note.isNotEmpty()) "\n$note" else "")
    }
}
