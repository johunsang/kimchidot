package com.kekestudio.kimchi.tools.blog

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.content.ContentJs
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `naver_editor_write`: 네이버 블로그·카페 글쓰기 화면(스마트에디터)에 확인받은 초안을 넣는다. 발행·등록은 따로 */
class NaverEditorWriteTool : AgentTool {
    override val name = "naver_editor_write"
    override fun schema(): JSONObject = fn(name,
        "네이버 블로그·카페 글쓰기 화면(스마트에디터)에 제목·본문·해시태그 넣기. 사용자가 초안 카드에서 '올리기'/'임시저장'을 누른 뒤에만. 본문은 ## 소제목, - 목록, **굵게**, 빈 줄로 문단. 넣은 뒤 사진은 attach_photos, 발행·등록·임시저장 버튼은 browser_click",
        JSONObject().put("title", s("제목")).put("body", s("본문(마크다운 조금)"))
            .put("tags", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "해시태그(# 없이도 됨)")),
        listOf("title", "body"))
    override fun label(a: JSONObject) = "📝 ${ToolText.t(R.string.t_lb_077)} · ${a.optString("title").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        if (!ContentJs.confirmed()) return ContentJs.NEED_OK
        val arg = JSONObject().put("title", a.optString("title")).put("body", a.optString("body"))
            .put("tags", a.optJSONArray("tags") ?: JSONArray())
        val r = ContentJs.editor(env.ctx, "__ke.naver($arg)")
        Thread.sleep(800)
        return r + "\n다음: 첨부 사진이 있으면 attach_photos → browser_read 로 확인 → 사용자가 고른 대로 '발행'(블로그는 발행 설정 창에서 한 번 더 '발행') 또는 '임시저장'/'등록' 을 browser_click. " +
            "제목·본문이 false 면 browser_read 로 화면을 보고 editor_fields → editor_insert 로 넣는다"
    }
}
