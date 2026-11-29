package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.net.Uri
import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.MediaIo
import com.kekestudio.kimchi.phone.PhoneActions
import com.kekestudio.kimchi.phone.Vision
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `photo_look`: 첨부·갤러리 최신·주소의 사진을 AI 가 본다(무엇인지·글자·번역·상품·영수증·명함) */
class PhotoLookTool : AgentTool {
    override val name = "photo_look"
    override fun schema(): JSONObject = fn(name,
        "🔍 사진 보기: source=attached(📎 첨부 사진 전부), latest(갤러리 최신 사진), 또는 content:// 주소. 사진이 다음 메시지에 보인다. " +
            "무엇인지 설명, 글자 읽기·번역, 상품이면 쿠팡·네이버 검색어를 만들어 찾기, 영수증(가게·날짜·품목·합계)·명함(이름·회사·번호·메일) 정리를 show_info 카드로",
        JSONObject().put("source", s("attached | latest | content://…")), listOf("source"))
    override fun label(a: JSONObject) = "🔍 ${ToolText.t(R.string.t_lb_101)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val src = a.optString("source", "attached").ifBlank { "attached" }
        val list = if (src == "attached") Attachments.list(env.ctx).filter { it.isImage || it.isVideo }.takeLast(4)
        else listOfNotNull(PhoneActions.source(env.ctx, src, false))
        if (list.isEmpty()) return "볼 사진이 없음. camera_take 로 찍거나 file_pick 으로 고르게 한다"
        var n = 0; val seen = StringBuilder()
        list.forEach { at ->
            val u = Uri.parse(at.uri)
            // 폰이 먼저 글자·바코드를 읽어 둔다(AI 가 사진에서 다시 읽느라 틀리거나 느려지지 않게)
            if (!at.isVideo) com.kekestudio.kimchi.phone.LocalRead.read(env.ctx, u).let { r ->
                if (r.text.isNotBlank()) seen.append("\n[${at.name} 에서 폰이 읽은 글자]\n").append(r.text.take(1500))
                if (r.codes.isNotEmpty()) seen.append("\n[바코드·QR] ").append(r.codes.joinToString(", ").take(300))
            }
            val url = if (at.isVideo) MediaIo.videoFrame(env.ctx, u)?.let { MediaIo.bitmapDataUrl(it) } else MediaIo.dataUrl(env.ctx, u)
            if (url != null) { Vision.add(at.name, url); n++ }
        }
        Attachments.freshForAi = false
        return if (n == 0) "사진을 읽지 못했음" else "사진 ${n}장을 다음 메시지에 붙였음: " + list.joinToString(", ") { it.name } + seen
    }
}
