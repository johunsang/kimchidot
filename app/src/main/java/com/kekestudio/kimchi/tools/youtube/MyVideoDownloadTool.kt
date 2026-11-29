package com.kekestudio.kimchi.tools.youtube

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.phone.Attachments
import com.kekestudio.kimchi.phone.MediaEditorActivity
import com.kekestudio.kimchi.phone.WebDownload
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.phone.PhoneToolKit
import org.json.JSONArray
import org.json.JSONObject

/**
 * 도구 `my_video_download`: 내 유튜브 채널 영상을 유튜브 스튜디오의 공식 "다운로드"로 받아 갤러리·첨부에 넣는다.
 * 스튜디오는 내 채널 영상만 열린다. 남의 영상은 video_download(개인 감상용, 올리기·공유 막힘).
 */
class MyVideoDownloadTool : AgentTool {
    override val name = "my_video_download"
    override fun schema(): JSONObject = fn(name,
        "⬇️ 내 유튜브 채널 영상 받기(유튜브 스튜디오 공식 다운로드) → 갤러리 Movies/Kimchi + 📎 첨부. 받은 뒤 video_edit 로 자르기·자막·속도 편집. " +
            "video 를 비우면 내 채널 영상 목록(제목·ID)을 돌려준다. 남의 영상은 이 도구로 안 열림 — video_download 로 받기(개인 감상용)",
        JSONObject().put("video", s("영상 ID 또는 주소(watch?v=…, youtu.be/…, shorts/…, studio …/video/ID). 비우면 목록"))
            .put("open_editor", PhoneToolKit.b("받은 뒤 김치 편집기 화면 열기")),
        emptyList())
    override fun label(a: JSONObject) = if (a.optString("video").isBlank()) "📼 ${ToolText.t(R.string.t_lb_064)}" else "⬇️ ${ToolText.t(R.string.t_lb_065)}"

    internal fun idOf(v: String): String? {
        val t = v.trim()
        if (Regex("^[\\w-]{11}$").matches(t)) return t
        return Regex("(?:v=|youtu\\.be/|shorts/|/video/|/live/|embed/)([\\w-]{11})").find(t)?.groupValues?.get(1)
    }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val v = a.optString("video")
        if (v.isBlank()) return list()
        val id = idOf(v) ?: return "영상 ID를 알 수 없음: $v"
        Browser.open("https://studio.youtube.com/video/$id/edit")
        val url = Browser.currentUrl()
        if (url.contains("accounts.google") || url.contains("ServiceLogin")) return "유튜브(구글) 로그인이 안 되어 있음. 받지 말고 '🔗 연결에서 유튜브에 로그인해 주세요'라고만 답할 것"
        // 스튜디오가 다 그려질 때까지
        var ready = false
        repeat(30) {
            val st = Browser.evalJs("(function(){var t=document.body?document.body.innerText:'';" +
                "if(/권한이 없|접근할 수 없|찾을 수 없|isn.t available|don.t have permission|not found/i.test(t))return 'deny';" +
                "return document.querySelector('ytcp-video-metadata-editor,#textbox,ytcp-video-details-section')?'ok':''})()")
            if (st == "deny") return "이 영상은 내 채널 영상이 아니라 스튜디오에서 열리지 않음. video_download(url) 로 다시 받을 것(개인 감상용, 다시 올리기 안 됨)"
            if (st == "ok") { ready = true; return@repeat }
            Thread.sleep(700)
        }
        if (!ready) return "스튜디오 편집 화면이 열리지 않음(로그인한 계정의 채널 영상인지 확인 필요) · 지금 주소 ${Browser.currentUrl()}"
        WebDownload.quiet = true; WebDownload.last = null
        try {
            val started = System.currentTimeMillis()
            val menu = Browser.evalJs("""(function(){
              var q=['#overflow-menu-button','ytcp-icon-button#overflow-menu-button','[aria-label="옵션"]','[aria-label="Options"]','[aria-label="더보기"]','[aria-label*="작업"]'];
              for(var i=0;i<q.length;i++){var e=document.querySelector(q[i]); if(e&&e.getBoundingClientRect().width>0){e.click();return 'menu'}}
              return ''})()""")
            if (menu != "menu") return "스튜디오에서 옵션(⋮) 버튼을 찾지 못함"
            Thread.sleep(1200)
            // 스튜디오 메뉴의 "오프라인 저장"(= 공식 download_my_video 링크)
            val href = Browser.evalJs("""(function(){
              var a=document.querySelector('a[href*="download_my_video"]'); if(a) return a.href;
              var els=document.querySelectorAll('tp-yt-paper-item,[role=menuitem],[role=option]');
              for(var i=0;i<els.length;i++){var e=els[i],t=(e.innerText||'').trim(); if(/^(오프라인 저장|다운로드|Download)$/i.test(t)&&e.getBoundingClientRect().width>0){var x=e.closest('a')||e.querySelector('a'); if(x&&x.href) return x.href; e.click(); return 'clicked'}}
              return ''})()""")
            if (href.isBlank()) return "옵션 메뉴에 '오프라인 저장(다운로드)'이 없음(스튜디오가 처리 중이거나 다운로드가 막힌 영상)"
            Browser.evalJs("document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}));1")
            if (href.startsWith("https://")) WebDownload.start(env.ctx, href, Browser.userAgent(), null, "video/mp4")
            // 다운로드가 시작되고 끝날 때까지(최대 10분)
            val end = started + 600_000
            while (System.currentTimeMillis() < end) {
                val d = WebDownload.last
                if (d != null && d.at >= started && !WebDownload.running) {
                    val u = d.uri ?: return d.message
                    val att = Attachments.fromUris(env.ctx, listOf(u))
                    PhoneToolKit.attsCard(env, "⬇️ " + ToolText.t(R.string.t_pc_dl_mine), att, d.message.removePrefix("✅ "))
                    if (a.optBoolean("open_editor")) runCatching { MediaEditorActivity.open(env.ctx, u.toString(), true) }
                    return "${d.message} · ${d.name} · $u (📎 첨부됨, video_edit source=attached 로 편집)"
                }
                Thread.sleep(800)
            }
            return if (WebDownload.running) "아직 받는 중(큰 영상). 끝나면 갤러리 Kimchi 폴더에 생김" else "다운로드가 시작되지 않음"
        } finally { WebDownload.quiet = false }
    }

    private fun list(): String {
        Browser.open("https://studio.youtube.com/")
        val url = Browser.currentUrl()
        if (url.contains("accounts.google") || url.contains("ServiceLogin")) return "유튜브(구글) 로그인이 안 되어 있음. '🔗 연결에서 유튜브에 로그인해 주세요'라고만 답할 것"
        val ch = Regex("/channel/(UC[\\w-]+)").find(url)?.groupValues?.get(1)
            ?: run { Thread.sleep(2500); Regex("/channel/(UC[\\w-]+)").find(Browser.currentUrl())?.groupValues?.get(1) }
            ?: return "스튜디오 채널을 찾지 못함(이 계정에 유튜브 채널이 없을 수 있음) · ${Browser.currentUrl()}"
        val all = ArrayList<String>()
        for ((tab, label) in listOf("upload" to "동영상", "short" to "Shorts", "live" to "라이브")) {
            Browser.open("https://studio.youtube.com/channel/$ch/videos/$tab")
            val got = readRows()
            if (got.isNotBlank()) all.add("[$label]\n$got")
        }
        return if (all.isEmpty()) "내 채널에 올린 영상이 없거나 목록을 읽지 못함"
        else "내 채널 영상(ID · 제목):\n${all.joinToString("\n")}\n→ my_video_download(video=ID) 로 받기"
    }

    private fun readRows(): String {
        var out = ""
        repeat(8) {
            out = Browser.evalJs("""(function(){var seen={},o=[];
              document.querySelectorAll('a[href*="/video/"]').forEach(function(e){var m=e.getAttribute('href').match(/\/video\/([\w-]{11})/); if(!m||seen[m[1]])return;
                var row=e.closest('ytcp-video-row')||e; var t=((row.querySelector('#video-title')||e).innerText||'').trim().split('\n')[0];
                if(!t)return; seen[m[1]]=1; o.push(m[1]+' · '+t.slice(0,60))});
              return o.slice(0,30).join('\n')})()""")
            if (out.isNotBlank()) return out
            if (Browser.evalJs("/콘텐츠가 없습니다|No content/.test(document.body.innerText)") == "true") return ""
            Thread.sleep(800)
        }
        return out
    }
}
