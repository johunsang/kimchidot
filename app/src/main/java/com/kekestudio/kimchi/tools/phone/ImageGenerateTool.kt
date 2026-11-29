package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.net.Uri
import com.kekestudio.kimchi.phone.AiMedia
import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.MediaIo
import com.kekestudio.kimchi.phone.PhoneActions
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `image_generate`: GPT 로 그림 만들기, 또는 첨부 사진을 글대로 고치기 → 갤러리·첨부 */
class ImageGenerateTool : AgentTool {
    override val name = "image_generate"
    override fun schema(): JSONObject = fn(name,
        "🎨 그림 만들기(GPT 이미지 또는 제미나이 이미지, 연결된 쪽으로): prompt 대로 새 그림을 만들거나(edit=false), 첨부 사진을 prompt 대로 고친다(edit=true: 배경 바꾸기·스타일 바꾸기·물건 지우기·옷 바꾸기 등). " +
            "단순 자르기·밝기·글자는 photo_edit 가 빠르고 무료. prompt 는 자세히(무엇·어디·스타일·색·구도). 1분쯤 걸린다. 결과는 갤러리 Pictures/Kimchi 에 저장되고 첨부가 된다",
        JSONObject().put("prompt", s("만들·고칠 내용(자세히, 한국어 가능)"))
            .put("edit", PhoneToolKit.b("true=첨부 사진을 고치기, false=새로 만들기"))
            .put("size", PhoneToolKit.e("모양", "square", "portrait", "landscape"))
            .put("source", s("edit 일 때: attached(기본) | latest | content://…"))
            .put("engine", PhoneToolKit.e("그림 엔진(기본 auto: GPT 먼저, 없거나 실패하면 제미나이)", "auto", "gpt", "gemini")),
        listOf("prompt"))
    override fun label(a: JSONObject) = (if (a.optBoolean("edit")) "🎨 ${ToolText.t(R.string.t_lb_117)} · " else "🎨 ${ToolText.t(R.string.t_lb_118)} · ") + a.optString("prompt").take(20)
    override fun run(env: ToolEnv, a: JSONObject): String {
        val p = a.optString("prompt").trim(); if (p.isEmpty()) return "prompt 가 없음"
        val r = if (a.optBoolean("edit")) {
            val src = PhoneActions.source(env.ctx, a.optString("source", "attached").ifBlank { "attached" }, false)
                ?: return "고칠 사진이 없음. file_pick(kind=images)·camera_take 로 먼저 준비"
            val b = MediaIo.loadBitmap(env.ctx, Uri.parse(src.uri), 2048) ?: return "사진을 못 읽었음"
            val eng = a.optString("engine", "auto")
            if (eng == "gemini" || (eng == "auto" && !AiMedia.canGpt(env.ctx) && AiMedia.canGemini(env.ctx))) AiMedia.editGemini(env.ctx, b, p)
            else AiMedia.edit(env.ctx, b, p, a.optString("size", "auto")).let { r -> if (r.uri == null && eng == "auto" && AiMedia.canGemini(env.ctx)) AiMedia.editGemini(env.ctx, b, p) else r }
        } else AiMedia.generate(env.ctx, p, a.optString("size", "square"), engine = a.optString("engine", "auto"))
        val u = r.uri ?: return r.message
        val att = Attachments.fromUris(env.ctx, listOf(u)); Attachments.add(env.ctx, att)
        PhoneToolKit.attsCard(env, "🎨 " + ToolText.t(if (a.optBoolean("edit")) R.string.t_pc_ai_photo else R.string.t_pc_made_img), att, p.take(60))
        return "${r.message} · $u"
    }
}
