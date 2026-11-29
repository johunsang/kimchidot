package com.kekestudio.kimchi.tools.content

import android.content.Context
import com.kekestudio.kimchi.Browser
import org.json.JSONObject

/** 글·콘텐츠 도구가 쓰는 화면 스크립트(assets/js 의 .js 파일). 같은 파일을 맥에서 Playwright 로 시험한다 */
object ContentJs {
    private val cache = HashMap<String, String>()
    fun load(ctx: Context, file: String): String = synchronized(cache) {
        cache.getOrPut(file) { ctx.assets.open("js/$file").bufferedReader().use { it.readText() } }
    }

    /** `(function(A){...})` 모양 스크립트에 인자를 넣어 지금 브라우저 화면에서 돌린다 */
    fun call(ctx: Context, file: String, args: JSONObject = JSONObject()): String =
        Browser.evalJs(load(ctx, file).trim().trimEnd(';') + "(" + args + ")")

    /** 입력 도우미(window.__ke)를 넣고 식 하나를 돌린다 */
    fun editor(ctx: Context, expr: String): String {
        Browser.evalJs(load(ctx, "editor.js"))
        return Browser.evalJs(expr)
    }

    /**
     * 노션은 칸을 실제로 눌러야 입력이 켜진다(.whenFocusedEditable). 켜진 칸이 없으면
     * 본문 마지막 칸(없으면 제목)을 눌러 켠다. 브라우저를 화면에 띄워야 누를 수 있다.
     */
    fun notionFocus() {
        if (!url().contains("notion.")) return
        val on = Browser.evalJs("document.querySelectorAll('.notion-frame [contenteditable=true]').length")
        if ((on.toIntOrNull() ?: 0) > 0) return
        Browser.showNow(); Thread.sleep(600)
        Browser.tapElement("(function(){var c=[].slice.call(document.querySelectorAll('.notion-page-content .whenFocusedEditable'));" +
            "return c.length?c[c.length-1]:document.querySelector('.notion-frame h1.whenFocusedEditable, .notion-frame .whenFocusedEditable')})()")
        Thread.sleep(700)
    }

    fun q(s: String): String = JSONObject.quote(s)

    /** 지금 브라우저 주소 */
    fun url(): String = Browser.evalJs("location.href")

    /** 글 올리기·저장이 사용자 확인을 받았는지(카드의 "올리기" 또는 "올릴까요?" 뒤 "응") */
    fun confirmed(): Boolean = Browser.publishAllowed > 0

    const val NEED_OK = "아직 사용자 확인 전이라 쓰지 않음. 먼저 show_draft 로 초안 카드를 보여 주고, 사용자가 '올리기'를 누르거나 '올릴까요?'에 '응'이라고 한 뒤에 다시 할 것"
}
