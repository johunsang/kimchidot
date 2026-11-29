package com.kekestudio.kimchi.meeting

import android.content.Context
import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.ReportStore
import com.kekestudio.kimchi.tools.content.ContentJs

/**
 * 회의록을 노션에 저장하는 일을 앱이 정해진 순서로 직접 한다(에이전트가 건너뛰거나 '저장했다'고 지어내던 것, 2026-11-16).
 * 저장할 곳은 회의록 화면의 노션 설정: 새 페이지 | 이 페이지에 이어 쓰기 | 데이터베이스 새 행.
 * (앱 안 브라우저는 모바일 노션이라 /page 메뉴가 뜨지 않아 하위 페이지는 만들 수 없다 → 이어 쓰기, 2026-11-16 시험)
 * 노션 로그인은 사용자가 앱 안 브라우저에서 직접 한다. 성공하면 새 페이지 주소, 실패하면 이유를 던진다.
 */
object MeetingNotion {
    private fun js(s: String) = Browser.evalJs(s).trim('"')
    private fun nap(ms: Long) = Thread.sleep(ms)

    private fun waitNotion(maxMs: Long = 12000): Boolean {
        val end = System.currentTimeMillis() + maxMs
        while (System.currentTimeMillis() < end) {
            if (js("(function(){return document.querySelector('.notion-frame, .notion-peek-renderer') ? 'y' : 'n'})()") == "y") return true
            nap(500)
        }
        return false
    }

    private fun needLogin(): Boolean {
        val u = ContentJs.url()
        return !u.contains("notion.") || Regex("/login|/signup|onboarding").containsMatchIn(u) ||
            js("(function(){return document.querySelector('.notion-frame, .notion-peek-renderer') ? 'y' : 'n'})()") != "y"
    }

    /** 제목 칸(새 페이지·하위 페이지·데이터베이스 행 미리보기)에 제목 넣기 */
    private fun setTitle(title: String): Boolean {
        val pick = "(function(){var c=document.querySelector('.notion-peek-renderer')||document;" +
            "return c.querySelector('h1[contenteditable=true], h1.whenFocusedEditable, [placeholder=\"제목 없음\"], [placeholder=\"Untitled\"], [placeholder=\"New page\"], [placeholder=\"새 페이지\"]')})()"
        // 새 페이지는 제목 칸이 늦게 나타난다 → 최대 10초 기다림
        val end = System.currentTimeMillis() + 10000
        while (System.currentTimeMillis() < end && js("(function(){return $pick ? 'y' : 'n'})()") != "y") nap(500)
        Browser.showNow(); nap(500)
        Browser.tapElement(pick)   // 못 눌러도 아래에서 직접 커서를 둔다
        nap(600)
        val r = js("(function(t){var h=$pick; if(!h) return 'no'; h.focus(); var r=document.createRange(); r.selectNodeContents(h); r.collapse(false);" +
            "var s=getSelection(); s.removeAllRanges(); s.addRange(r); if(!(h.innerText||'').trim()) document.execCommand('insertText',false,t); return (h.innerText||'').trim();})(${ContentJs.q(title)})")
        return r.isNotBlank() && r != "no"
    }

    @Suppress("unused") private fun enter() = js("(function(){var e=document.activeElement; if(!e) return 'no'; ['keydown','keypress','keyup'].forEach(function(t){" +
        "e.dispatchEvent(new KeyboardEvent(t,{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true}))}); return 'ok'})()")

    /** 데이터베이스의 '새로 만들기'(New) */
    private fun newDbRow() {
        Browser.showNow(); nap(500)
        val ok = Browser.tapElement("(function(){var b=[].slice.call(document.querySelectorAll('[role=button], button'));" +
            "return b.find(function(x){var t=(x.innerText||'').trim(); return t==='새로 만들기'||t==='New'||t==='+ 새로 만들기'||t==='+ New'})" +
            "|| b.find(function(x){return /^(\\+\\s*)?(새로 만들기|New)$/.test((x.innerText||'').trim())})})()")
        if (!ok) error("데이터베이스의 '새로 만들기' 버튼을 찾지 못했어요. 데이터베이스 주소인지 확인해 주세요")
        nap(3000); waitNotion()
    }

    fun save(ctx: Context, m: MeetingNotes.Meeting): String {
        val cfg = MeetingNotes.notionCfg(ctx)
        val title = MeetingNotes.titleOf(m.minutes, m.title)
        val body = MeetingNotes.markdown(ctx, m, cfg.transcript).lines()
            .let { l -> if (l.firstOrNull()?.startsWith("# ") == true) l.drop(1) else l }.joinToString("\n").trim()
        Browser.sizeIfHidden()
        val mode = if (cfg.mode != "new" && !MeetingNotes.looksNotion(cfg.url)) "new" else cfg.mode
        Browser.open(if (mode == "new") "https://www.notion.so/new" else cfg.url.trim())
        if (!waitNotion() || needLogin()) error("노션 로그인이 필요해요. 브라우저 탭에서 노션에 로그인한 뒤 다시 눌러 주세요")
        val date = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(m.at))
        val text = if (mode == "under") "## $title ($date)\n\n$body\n\n---" else body
        if (mode == "db") newDbRow()
        if (mode != "under") { if (!setTitle(title)) error("노션 제목 칸을 찾지 못했어요"); nap(500) }
        // 본문: 맨 끝 빈 블록에 붙여넣기(NotionAppendTool 과 같은 방식)
        ContentJs.notionFocus()
        ContentJs.editor(ctx, "__ke.notionEnd()"); nap(700)
        // 마크다운 글 그대로 붙여넣으면 노션이 블록(제목·목록·체크박스)으로 바꾼다(NotionAppendTool 과 같음). HTML 로 넘기면 중간에 잘렸다
        ContentJs.editor(ctx, "__ke.pasteActive(${ContentJs.q(text)}, '')")
        nap(3000)
        // 노션 모바일은 화면 밖 블록을 그리지 않는다 → 첫 줄(새 페이지)이나 끝 줄(이어 쓰기, 커서가 끝에 있음) 중 하나가 보이면 들어간 것
        val ls = text.lines().map { it.trimStart('#', '-', '>', ' ', '*', '[', ']', 'x').replace("**", "").trim() }.filter { it.length >= 6 && it != "---" }
        val probes = org.json.JSONArray(listOfNotNull(ls.firstOrNull()?.take(16), ls.lastOrNull()?.take(16)))
        val seen = js("(function(p){var c=document.querySelector('.notion-peek-renderer .notion-page-content')||document.querySelector('.notion-page-content');" +
            "return c&&p.some(function(x){return c.innerText.indexOf(x)>=0})?'yes':'no'})($probes)")
        if (seen != "yes") error("노션에 본문이 들어가지 않았어요. 잠시 뒤 다시 눌러 주세요")
        val url = pageUrl()
        if (m.reportId.isNotBlank()) ReportStore.setNotion(ctx, m.reportId, url)
        return url
    }

    /** 지금 페이지 주소(데이터베이스 미리보기면 ?p= 의 행 페이지) */
    private fun pageUrl(): String {
        val u = ContentJs.url().trim()
        Regex("[?&]p=([0-9a-f]{32})").find(u)?.let { return "https://www.notion.so/" + it.groupValues[1] }
        return u.substringBefore("#").substringBefore("?")
    }
}
