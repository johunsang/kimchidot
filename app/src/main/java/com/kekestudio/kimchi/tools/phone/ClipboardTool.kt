package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.PhoneInfo
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `clipboard`: 복사해 둔 글 읽기·글 복사하기 */
class ClipboardTool : AgentTool {
    override val name = "clipboard"
    override fun schema(): JSONObject = fn(name,
        "📋 클립보드: read=사용자가 복사해 둔 글 읽기('이거 번역해줘', '복사한 주소 열어줘'), copy=글을 복사해 두기(답장 초안·주소·번호)",
        JSONObject().put("action", PhoneToolKit.e("할 일", "read", "copy")).put("text", s("copy 할 글")), listOf("action"))
    override fun label(a: JSONObject) = if (a.optString("action") == "copy") "📋 ${ToolText.t(R.string.t_lb_119)}" else "📋 ${ToolText.t(R.string.t_lb_120)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        if (a.optString("action") == "copy") {
            val t = a.optString("text"); if (t.isEmpty()) "text 가 필요함" else { PhoneInfo.clipCopy(env.ctx, t); com.kekestudio.kimchi.phone.PhoneHub.toast(ToolText.t(R.string.t_toast_copied)); "복사했음(${t.length}자)" }
        } else PhoneInfo.clipRead(env.ctx).let { if (it.isEmpty()) "클립보드가 비어 있음" else "클립보드 글:\n${it.take(4000)}" }
}
