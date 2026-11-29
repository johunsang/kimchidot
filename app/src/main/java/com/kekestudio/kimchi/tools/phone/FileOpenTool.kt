package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.net.Uri
import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.PhoneFiles
import com.kekestudio.kimchi.phone.PhoneHub
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `file_open`: 파일을 다른 앱으로 열기·공유하기·첨부하기·첨부 비우기 */
class FileOpenTool : AgentTool {
    override val name = "file_open"
    override fun schema(): JSONObject = fn(name,
        "폰 파일 하나(또는 여럿)를 다른 앱으로 열기(view), 공유 창 띄우기(share: 받을 앱은 사용자가 고름), 📎 첨부에 넣기(attach), 첨부 비우기(clear). uri 는 files_list 결과의 content:// 주소",
        JSONObject().put("action", PhoneToolKit.e("할 일", "view", "share", "attach", "clear"))
            .put("uris", JSONObject().put("type", "array").put("items", s("content:// 주소")).put("description", "파일 주소들(share·attach 는 여러 개 가능)")),
        listOf("action"))
    override fun label(a: JSONObject) = when (a.optString("action")) { "share" -> "📤 ${ToolText.t(R.string.t_lb_105)}"; "attach" -> "📎 ${ToolText.t(R.string.t_lb_106)}"; "clear" -> "📎 ${ToolText.t(R.string.t_lb_107)}"; else -> "📂 ${ToolText.t(R.string.t_lb_108)}" }
    override fun run(env: ToolEnv, a: JSONObject): String {
        val arr = a.optJSONArray("uris") ?: JSONArray()
        val uris = (0 until arr.length()).map { Uri.parse(arr.optString(it)) }.filter { it.scheme == "content" || it.scheme == "file" }
        val ctx = env.ctx
        return when (a.optString("action")) {
            "clear" -> { Attachments.clear(ctx); "첨부를 비웠음" }
            "attach" -> {
                if (uris.isEmpty()) return "uris 가 필요함"
                Attachments.add(ctx, Attachments.fromUris(ctx, uris)); "${uris.size}개를 첨부함"
            }
            "share" -> {
                if (uris.isEmpty()) return "uris 가 필요함"
                if (uris.any { com.kekestudio.kimchi.phone.OthersMedia.isOthers(ctx, it.toString()) }) return com.kekestudio.kimchi.phone.OthersMedia.BLOCK + " — 공유 창을 띄우지 않았음"
                val mime = ctx.contentResolver.getType(uris[0]) ?: "*/*"
                if (PhoneHub.start(ctx, PhoneFiles.shareIntent(uris, if (uris.size > 1) mime.substringBefore('/') + "/*" else mime))) "공유 창을 띄웠음(보낼 앱·사람은 사용자가 고름)" else "공유 창을 못 띄움"
            }
            else -> {
                val u = uris.firstOrNull() ?: return "uris 가 필요함"
                if (PhoneHub.start(ctx, PhoneFiles.openIntent(u, ctx.contentResolver.getType(u) ?: "*/*"))) "파일을 열었음" else "이 파일을 열 앱이 없음"
            }
        }
    }
}
