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

/** 도구 `youtube_videos` 하나만 한다 */
class YoutubeVideosTool : AgentTool {
    override val name = "youtube_videos"
    override fun schema(): JSONObject = fn("youtube_videos", "지금 브라우저의 유튜브 목록(검색·채널·인기)에서 영상 목록(제목·채널·조회수·길이·사진·주소) 뽑기. 뮤비·영상을 '틀어줘·재생해줘·play'라고 해도 화면을 눌러 재생하지 않는다(숨은 브라우저에서 틀면 사용자에게 보이지 않는다): 유튜브 검색을 열고 이 도구로 목록을 뽑아 show_videos 카드로 보여 주면 사용자가 카드의 재생 단추로 본다", JSONObject(), emptyList())
    override fun label(a: JSONObject): String = "🎬 ${ToolText.t(R.string.t_lb_068)}"
    override fun run(env: ToolEnv, a: JSONObject): String =
        Browser.videos()
}
