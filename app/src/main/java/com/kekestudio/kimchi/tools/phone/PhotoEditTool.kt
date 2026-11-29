package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.PhoneActions
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `photo_edit`: 사진 자르기·돌리기·밝기·대비·채도·흑백·따뜻/차갑게·크기·글자 → Pictures/Kimchi 저장·첨부 */
class PhotoEditTool : AgentTool {
    override val name = "photo_edit"
    override fun schema(): JSONObject = fn(name,
        "🖼 사진 편집(폰 안에서). ops 는 순서대로: crop{ratio:'1:1'|'4:5'|'16:9'|'9:16'|'3:4', pos:center|top|bottom|left|right}, rotate{deg:90}, flip, " +
            "brightness{value:-100~100}, contrast{value}, saturation{value}, grayscale, sepia, warm{value:0~100}, cool{value}, resize{max:1080}, " +
            "text{text, pos:top|center|bottom, size:화면 너비 %(기본 7), color:'#FFFFFF'}. 결과는 갤러리 Pictures/Kimchi 에 저장되고 첨부가 바뀐다(블로그·인스타 올리기에 씀)",
        JSONObject().put("source", s("attached(기본, 첨부 중 마지막 사진) | latest(갤러리 최신) | content://…"))
            .put("ops", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object")).put("description", "편집 순서 [{op:..., ...}]")),
        listOf("ops"))
    override fun label(a: JSONObject) = "🖼 ${ToolText.t(R.string.t_lb_123)} · " + (a.optJSONArray("ops") ?: JSONArray()).let { o -> (0 until o.length()).joinToString(",") { o.optJSONObject(it)?.optString("op") ?: o.optString(it) } }
    override fun run(env: ToolEnv, a: JSONObject): String {
        val src = PhoneActions.source(env.ctx, a.optString("source", "attached").ifBlank { "attached" }, false)
            ?: return "편집할 사진이 없음. file_pick(kind=images) 이나 camera_take 로 먼저 준비"
        val (msg, uri) = PhoneActions.editPhoto(env.ctx, src, a.optJSONArray("ops") ?: JSONArray())
        if (uri != null) PhoneToolKit.attsCard(env, "🖼 " + ToolText.t(R.string.t_pc_edited_photo), Attachments.fromUris(env.ctx, listOf(uri)), msg.substringBefore(" →"))
        return msg + (uri?.let { " · $it" } ?: "")
    }
}
