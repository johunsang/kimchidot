package com.kekestudio.kimchi.tools.youtube

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.PhoneHub
import com.kekestudio.kimchi.phone.YtDownload
import com.kekestudio.kimchi.phone.YtLink
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.phone.PhoneToolKit
import org.json.JSONObject

/**
 * 도구 `video_download`: 유튜브 영상(남의 영상 포함)을 폰 안에서 받아 갤러리·📎 첨부에 넣는다.
 * 개인 감상용. 받은 파일은 "남의 영상"으로 표시되어 웹 올리기·공유에 들어가지 않는다.
 */
class VideoDownloadTool : AgentTool {
    override val name = "video_download"
    override fun schema(): JSONObject = fn(name,
        "⬇ 유튜브 영상 받기(남의 영상도, 폰 안에서 바로) → 갤러리 Movies/Kimchi + 📎 첨부. 개인 감상용이라 다시 올리기·공유는 안 함(내 채널 영상을 올릴 거면 my_video_download). " +
            "quality 기본 720, audio 는 소리만(m4a, 음악 Kimchi 폴더). 영상 카드의 ⬇ 받기도 이 도구",
        JSONObject().put("url", s("유튜브 주소(watch?v=…, youtu.be/…, shorts/…) 또는 영상 ID"))
            .put("quality", PhoneToolKit.e("화질(기본 720)", "720", "1080", "480", "360", "best", "audio")),
        listOf("url"))
    override fun label(a: JSONObject) = if (a.optString("quality") == "audio") "🎵 ${ToolText.t(R.string.t_lb_066)}" else "⬇ ${ToolText.t(R.string.t_lb_067)}"

    /** 받기 전에 막을 이유(스위치 꺼짐·주소 아님). 없으면 null */
    internal fun gate(url: String): String? = when {
        !YtDownload.enabled -> YtLink.OFF_MESSAGE
        YtLink.idOf(url) == null -> "유튜브 영상 주소가 아님: $url"
        else -> null
    }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val url = a.optString("url")
        gate(url)?.let { return it }
        val notice = YtDownload.firstNotice(env.ctx)
        notice?.let { PhoneHub.toast("ℹ️ $it") }
        val q = a.optString("quality").ifBlank { "720" }
        val r = YtDownload.download(env.ctx, url, q) { PhoneHub.toast(it) }
        val u = r.uri ?: return r.message
        val att = Attachments.list(env.ctx).filter { it.uri == u.toString() }
        PhoneToolKit.attsCard(env, "⬇ " + ToolText.t(R.string.t_pc_dl_other), att, "${r.title} · ${r.channel} · ${YtLink.notice(env.ctx)}")
        return "${r.message} · ${r.title}(${r.channel}) · $u. 남의 영상이라 올리기·공유는 막혀 있음(편집·감상만)" +
            (notice?.let { " · 처음 받기라 답 끝에 한 줄로 '$it' 안내" } ?: "")
    }
}
