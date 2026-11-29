package com.kekestudio.kimchi.tools.gov

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.webkit.CookieManager
import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/**
 * 도구 `gov24`: 정부24 민원 찾기·안내 카드·바로가기·혜택 찾기·내 민원 처리 현황.
 * 모두 앱 안 브라우저로 보이게 연다. 로그인·발급·신청 버튼은 사용자가 직접 누른다(비밀번호는 넣지 않는다).
 */
class Gov24Tool : AgentTool {
    override val name = "gov24"
    override fun schema(): JSONObject = fn(name,
        "정부24(민원·증명서·정부 혜택). action: find(query: '주민등록등본 떼줘','전입신고 어떻게 해' 같은 말 그대로 → 해당 민원 안내 화면을 열고 수수료·처리 기간·필요 서류·발급 버튼 카드를 만든다) | read(지금 연 정부24 민원 안내 화면을 카드로) | shortcuts(자주 쓰는 민원 바로가기 카드) | benefits(query: 출산·청년 월세 같은 낱말, 보조금24 혜택 찾기 결과를 읽음 / mine=true 면 로그인한 사용자의 '나의 혜택') | status(내 민원 신청·처리 현황, 로그인 필요) | docs(발급한 전자문서 목록, 로그인 필요). 발급·신청·결제 버튼은 누르지 않는다. 로그인이 안 돼 있으면 그 말만 하고 멈춘다",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("find", "apply", "read", "shortcuts", "benefits", "status", "docs"))))
            .put("query", s("민원 이름이나 사용자가 한 말 그대로, 혜택 찾기 낱말"))
            .put("mine", JSONObject().put("type", "boolean").put("description", "benefits: 나에게 맞는 혜택(로그인 필요)")),
        listOf("action"))
    override fun label(a: JSONObject) = "🏛️ ${ToolText.t(R.string.t_lb_151)} · ${a.optString("action")} ${a.optString("query")}".trim()

    private val NOT_LOGGED = "정부24 로그인이 안 되어 있어요 → 더 열지 않았음. 사용자에게 '정부24 로그인이 안 되어 있어요. 🔗 연결에서 정부24에 로그인해 주세요(간편인증·공동인증서는 직접)'라고만 짧게 말하고 멈출 것(다른 사이트로 대신 찾지 말 것)"

    override fun run(env: ToolEnv, a: JSONObject): String = when (a.optString("action")) {
        "find" -> find(env, a.optString("query"))
        "apply" -> apply(env, a.optString("query"))
        "read" -> readGuide(env, null, "")
        "shortcuts" -> shortcuts(env)
        "benefits" -> benefits(env, a.optString("query"), a.optBoolean("mine", false))
        "status" -> mine(env, Gov24.MY_APPLY, "내 민원 신청·처리 현황")
        "docs" -> mine(env, Gov24.MY_DOCS, "발급한 전자문서")
        else -> "action 은 find|apply|read|shortcuts|benefits|status|docs"
    }

    private fun find(env: ToolEnv, q: String): String {
        if (q.isBlank()) return "query(민원 이름)가 필요해요"
        val m = Gov24.match(q)
        if (m?.code != null) {
            Browser.open(Gov24.guideUrl(m.code))
            return readGuide(env, m, Gov24.subKind(q))
        }
        // 목록에 없거나 코드가 없는 민원: 정부24 검색 화면을 연다
        val sq = m?.search?.ifBlank { null } ?: Gov24.norm(q).ifBlank { q }
        val page = Browser.open(Gov24.searchUrl(sq))
        val alt = m?.alt?.takeIf { it.isNotBlank() }?.let { "\n다른 공식 창구: $it" } ?: ""
        val tip = m?.note?.takeIf { it.isNotBlank() }?.let { "\n알아 둘 것: $it" } ?: ""
        return "정부24에서 '$sq' 검색 화면을 열었음.$tip$alt\n할 일: 아래 결과에서 민원 이름(…발급/…신청)을 browser_click 으로 열고 gov24 action=read 로 카드를 만든다. " +
            "결과가 안 보이면 browser_read 를 한 번 더. 발급·신청 버튼은 누르지 않는다.\n" + page.take(4500)
    }

    private fun readGuide(env: ToolEnv, m: Minwon0, kind: String): String {
        var raw = Browser.evalJs(Gov24.GUIDE_JS)
        // 늦게 그려지는 경우 한 번 더
        if (!raw.contains("\"fields\":{\"")) { Thread.sleep(1500); raw = Browser.evalJs(Gov24.GUIDE_JS) }
        val url = Browser.currentUrl()
        if (Gov24.isLoginPage(url)) return NOT_LOGGED
        val mm = m ?: Regex("CappBizCD=(\\d+)", RegexOption.IGNORE_CASE).find(url)?.groupValues?.get(1)?.let { c -> Gov24.ALL.firstOrNull { it.code == c } }
        val card = Gov24.guideCard(raw, mm, kind)
            ?: return "정부24 민원 안내를 읽지 못했어요(안내 화면이 아님: ${url.take(120)}). browser_read 로 보고 민원 안내 화면을 연 뒤 다시 read"
        if (env.cards.length() < 4) env.cards.put(card)
        val rows = card.optJSONArray("rows") ?: JSONArray()
        val lines = List(rows.length()) { rows.getJSONObject(it).let { r -> "${r.optString("label")}: ${r.optString("value")}" } }
        return "민원 안내 카드를 만들었음(카드를 다시 글로 늘어놓지 말고 한두 줄로만): ${card.optString("title")}\n" + lines.joinToString("\n") +
            next(env, card) + "\n사용자가 발급한 PDF 를 받으면 자동으로 저장·📎 첨부된다."
    }

    /** 안내로 끝내지 않고 이어서 해 드릴지 묻는 카드(2026-11-20 사용자 "계속 질문을 해서 뭐 해드릴까요") */
    private fun next(env: ToolEnv, card: JSONObject): String {
        if (!card.optString("url").startsWith("https://")) return ""
        val title = card.optString("title")
        val issue = title.contains("발급")
        val q = if (issue) "발급 신청까지 진행할까요?" else "신청 화면까지 진행할까요?"
        if (env.cards.length() < 4) env.cards.put(JSONObject().put("type", "choices").put("question", q)
            .put("options", JSONArray().put("정부24 $title 신청 화면까지 진행해줘").put("괜찮아")).put("recommend", 0))
        return "\n고르기 카드('$q')를 이미 띄웠음. '직접 눌러 주세요'라고 하지 말고, 수수료·처리 기간을 한 줄로 말한 뒤 \"$q\"라고 물을 것."
    }

    /** 신청 화면까지 대신 간다: 로그인(간편인증)과 마지막 신청·발급 버튼만 사용자 확인 */
    private fun apply(env: ToolEnv, q: String): String {
        if (q.isBlank()) return "query(민원 이름)가 필요해요"
        val m = Gov24.match(q)
        val code = m?.code ?: return find(env, q)
        if (neverVisited()) return NOT_LOGGED
        Browser.open(Gov24.guideUrl(code))
        var raw = Browser.evalJs(Gov24.GUIDE_JS)
        if (!raw.contains("\"fields\":{\"")) { Thread.sleep(1500); raw = Browser.evalJs(Gov24.GUIDE_JS) }
        val url = Gov24.guideCard(raw, m, Gov24.subKind(q))?.optString("url").orEmpty()
        if (!url.startsWith("https://")) return "정부24 '${m.name}' 신청 화면 주소를 찾지 못했음. 인터넷 신청이 안 되는 민원일 수 있다. 그렇게 말하고 방문·다른 창구를 안내할 것"
        Browser.open(url); Thread.sleep(2000)
        val body = Browser.evalJs(Gov24.BODY_JS)
        if (Gov24.isLoginPage(Browser.currentUrl(), body)) return NOT_LOGGED
        return "정부24 '${m.name}' 신청 화면을 열었음. browser_read 의 번호로 고를 것(${Gov24.subKind(q).ifBlank { "기본값" }})을 채운다. 주민번호·주소는 답에 쓰지 않는다. " +
            "마지막 신청·발급 버튼은 누르기 전에 무엇을 신청하는지 한 줄로 말하고 ask_choices [신청하기, 그만]로 확인받은 뒤 누른다. 본인 인증 창이 뜨면 그것만 사용자에게 부탁한다.\n" + body.take(4000)
    }

    private fun shortcuts(env: ToolEnv): String {
        val items = JSONArray()
        Gov24.SHORTCUTS.mapNotNull { Gov24.byId(it) }.forEach { m ->
            items.put(JSONObject().put("title", "${m.icon} ${m.name}")
                .put("url", m.code?.let { Gov24.guideUrl(it) } ?: Gov24.searchUrl(m.search.ifBlank { m.name }))
                .put("source", ToolText.t(R.string.t_lb_151)).put("summary", m.note))
        }
        items.put(JSONObject().put("title", "🎁 " + ToolText.t(R.string.t_gov_benefit)).put("url", Gov24.BENEFIT_EASY).put("source", ToolText.t(R.string.t_lb_151)))
        items.put(JSONObject().put("title", "📋 " + ToolText.t(R.string.t_gov_status)).put("url", Gov24.MY_APPLY).put("source", ToolText.t(R.string.t_gov_src_login)))
        if (env.cards.length() < 4) env.cards.put(JSONObject().put("type", "links").put("title", ToolText.t(R.string.t_gov_common)).put("items", items))
        return "정부24 바로가기 카드를 만들었음(누르면 앱 안 브라우저로 안내 화면). 한 줄로만 말할 것"
    }

    private fun neverVisited(): Boolean {
        val cm = CookieManager.getInstance()
        val ck = listOf("https://plus.gov.kr", "https://www.gov.kr").joinToString(";") { runCatching { cm.getCookie(it).orEmpty() }.getOrDefault("") }
        // 쿠키가 하나도 없으면 로그인한 적이 없다(로그인 쿠키 이름은 바뀔 수 있어 열어 본 뒤 한 번 더 확인)
        return ck.replace(Regex("(^|;\\s*)WAF=[^;]*"), "").isBlank()
    }

    /** 로그인이 필요한 내 정보 화면: 로그인 화면으로 넘어가면 바로 멈춘다 */
    private fun mine(env: ToolEnv, url: String, what: String): String {
        if (neverVisited()) return NOT_LOGGED
        Browser.open(url)
        Thread.sleep(1500)
        val now = Browser.currentUrl()
        val body = Browser.evalJs(Gov24.BODY_JS)
        if (Gov24.isLoginPage(now, body)) return NOT_LOGGED
        return "정부24 $what 화면을 읽었음. show_info 카드(제목 '$what', rows=민원 이름·신청일·처리 상태, 최대 6줄)로 정리하고 한 줄로 말할 것. 개인정보(주민번호·주소 전체)는 카드에 넣지 않는다. 없으면 '신청한 민원이 없어요'.\n" + body.take(4500)
    }

    private fun benefits(env: ToolEnv, q: String, mine: Boolean): String {
        if (mine) {
            if (neverVisited()) return NOT_LOGGED
            Browser.open(Gov24.BENEFIT_MY); Thread.sleep(2000)
            val now = Browser.currentUrl(); val body = Browser.evalJs(Gov24.BODY_JS)
            if (Gov24.isLoginPage(now, body)) return NOT_LOGGED
            return benefitAnswer("나에게 맞는 혜택", body)
        }
        Browser.open(Gov24.BENEFIT_ALL)
        if (q.isNotBlank()) {
            Thread.sleep(1200)
            val r = Browser.evalJs(Gov24.benefitSearchJs(q))
            android.util.Log.i("KB", "gov24 benefit search $q => $r")
            Thread.sleep(3500)
        }
        return benefitAnswer(if (q.isBlank()) "정부 혜택" else "'$q' 정부 혜택", Browser.evalJs(Gov24.BODY_JS))
    }

    private fun benefitAnswer(title: String, body: String) =
        "보조금24(정부24 혜택알리미) $title 화면을 읽었음. 결과에서 혜택 3~5개를 골라 show_info 카드(icon 🎁, title '$title', rows: icon·label=혜택 이름·value=지원 내용 한 줄(금액·대상), note=신청 기간이나 '신청은 정부24에서 직접', url=${Gov24.BENEFIT_ALL})로 정리. 본문에 없는 혜택은 지어내지 않는다. 검색 결과가 안 보이면 browser_read 를 한 번 더.\n" +
            body.take(4800)
}

private typealias Minwon0 = Gov24.Minwon?
