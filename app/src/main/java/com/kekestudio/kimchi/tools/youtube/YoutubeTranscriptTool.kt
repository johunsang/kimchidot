package com.kekestudio.kimchi.tools.youtube

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `youtube_transcript` 하나만 한다 */
class YoutubeTranscriptTool : AgentTool {
    override val name = "youtube_transcript"
    override fun schema(): JSONObject = fn("youtube_transcript", "유튜브 영상의 자막(없으면 설명·인기 댓글)을 읽어 오기 — 영상 요약용", JSONObject().put("url", s("영상 주소")), listOf("url"))
    override fun label(a: JSONObject): String = "📜 ${ToolText.t(R.string.t_lb_063)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Browser.transcript(a.optString("url"))
}
