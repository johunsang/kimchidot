package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.PhoneActions
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `file_pick`: 사용자에게 사진·영상(포토 피커) 또는 아무 파일(파일 창)을 고르게 해 📎 첨부로 */
class FilePickTool : AgentTool {
    override val name = "file_pick"
    override fun schema(): JSONObject = fn(name,
        "사용자가 폰에서 사진·영상·파일을 직접 고르게 해 📎 첨부로 붙인다(권한 필요 없음). 고른 사진은 AI 가 바로 본다. 웹에 올릴 파일도 이걸로 준비",
        JSONObject().put("kind", PhoneToolKit.e("고를 것", "images", "videos", "media", "file"))
            .put("mime", s("file 일 때 종류(예: application/pdf, 기본 */*)"))
            .put("max", PhoneToolKit.n("최대 몇 개(기본 5)")),
        listOf("kind"))
    override fun label(a: JSONObject) = "📎 ${ToolText.t(R.string.t_lb_102)} · ${a.optString("kind")}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val kind = a.optString("kind", "media")
        val got = if (kind == "file") PhoneActions.pickFile(env.ctx, a.optString("mime", "*/*"))
        else PhoneActions.pickMedia(env.ctx, if (kind == "media") "all" else kind, a.optInt("max", 5))
        if (got.isEmpty()) return "첨부된 것 없음: " + PhoneActions.pickReason()
        val seen = com.kekestudio.kimchi.phone.Vision.queueFreshAttachments(env.ctx)
        PhoneToolKit.attsCard(env, "📎 " + ToolText.t(R.string.t_pc_attached), got)
        return "고른 것 ${got.size}개를 첨부함: " + got.joinToString(", ") { "${it.name}(${it.mime}) ${it.uri}" } + (if (seen.isNotEmpty()) "\n사진은 바로 다음에 보인다" else "")
    }
}
