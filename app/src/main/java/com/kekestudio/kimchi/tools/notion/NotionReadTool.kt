package com.kekestudio.kimchi.tools.notion

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.content.ContentJs
import org.json.JSONObject

/** 도구 `notion_read`: 노션 페이지를 블록 단위로 읽는다(제목·체크리스트·토글·하위 페이지·데이터베이스 표) */
class NotionReadTool : AgentTool {
    override val name = "notion_read"
    override fun schema(): JSONObject = fn(name,
        "노션 페이지 읽기: url 을 열고(없으면 지금 화면) 제목·본문 블록(# 제목, - 목록, - [x] 체크, ▸ 토글, > 인용, 💡 콜아웃)·하위 페이지·데이터베이스(열 이름·행)·사이드바 페이지 목록을 뽑는다. 요약·찾기용",
        JSONObject().put("url", s("노션 페이지 주소(없으면 지금 화면)")), emptyList())
    override fun label(a: JSONObject) = "📓 ${ToolText.t(R.string.t_lb_078)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        a.optString("url").takeIf { it.startsWith("http") }?.let { Browser.open(it) }
        // 노션은 블록을 늦게 그린다: 본문 블록이 보일 때까지 최대 10초
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end &&
            Browser.evalJs("(function(){return document.querySelector('.notion-page-content [data-block-id]')?'y':'n'})()") != "y") Thread.sleep(500)
        Thread.sleep(800)
        return ContentJs.call(env.ctx, "notion_read.js", JSONObject().put("max", 8000))
    }
}
