package com.kekestudio.kimchi.tools.tax

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.webkit.CookieManager
import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.Schedules
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 도구 `hometax`: 홈택스(손택스) 연말정산·현금영수증·신고 기한·신고서 미리보기·납부·증명 발급 화면.
 * 앱 안 브라우저로 보이게 연다. 로그인(간편인증·공동인증서)·신고 제출·납부·발급 확정은 사용자가 직접 누른다.
 * 화면 글은 주민번호·전화번호를 가린 뒤에만 넘기고, 로그에는 남기지 않는다.
 */
class HometaxTool : AgentTool {
    override val name = "hometax"
    override fun schema(): JSONObject = fn(name,
        "홈택스(국세청: 연말정산·현금영수증·종합소득세·부가세·납부·증명). action: " +
            "guide(손택스 첫 화면을 열고 바로가기 카드+다가오는 기한) | deadlines(taxes: 종합소득세·부가세·연말정산·all → 신고 기한·대상 카드, 접속 안 함) | " +
            "remind(taxes, 신고 마감 전날 9시 알림 걸기 / off=true 면 끄기) | yearend(연말정산 간소화 자료 조회 화면·금액 카드) | " +
            "receipts(현금영수증 사용내역, 카드 사용액은 간소화 자료에 있음) | file(tax: income|vat → 신고서 화면을 열고 보이는 금액 미리보기, 제출은 사용자) | " +
            "pay(납부할 세액 / history=true 면 납부내역) | cert(kind: 소득금액증명·사업자등록증명·납세증명·납부내역증명·과세표준증명 → 발급 화면, 발급은 사용자) | read(지금 연 홈택스 화면 금액 카드). " +
            "로그인이 안 돼 있으면 그 말만 하고 멈춘다. 신고 제출·납부·발급 버튼은 누르지 않는다",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("guide", "deadlines", "remind", "yearend", "receipts", "file", "pay", "cert", "read"))))
            .put("taxes", s("deadlines/remind: 종합소득세, 부가세, 연말정산, all (쉼표로 여러 개)"))
            .put("tax", JSONObject().put("type", "string").put("enum", JSONArray(listOf("income", "vat"))).put("description", "file: income=종합소득세, vat=부가가치세"))
            .put("kind", s("cert: 증명 이름(소득금액증명, 사업자등록증명, 납세증명서, 납부내역증명, 부가세 과세표준증명)"))
            .put("history", JSONObject().put("type", "boolean").put("description", "pay: 납부내역(낸 세금) 보기"))
            .put("off", JSONObject().put("type", "boolean").put("description", "remind: 알림 끄기")),
        listOf("action"))

    override fun label(a: JSONObject) = "🧾 ${ToolText.t(R.string.t_lb_053)} · ${a.optString("action")} ${a.optString("tax")}${a.optString("kind")}".trim()

    private val NOT_LOGGED = "홈택스 로그인이 안 되어 있어요 → 더 열지 않았음. 사용자에게 '홈택스 로그인이 안 되어 있어요. 🔗 연결에서 홈택스에 로그인해 주세요(간편인증·공동인증서는 직접)'라고만 짧게 말하고 멈출 것(다른 사이트로 대신 찾지 말 것, 로그인 버튼 누르지 말 것)"
    private val PRIVACY = "주민번호·주소·계좌 전체는 카드·답에 넣지 않는다."

    override fun run(env: ToolEnv, a: JSONObject): String = when (a.optString("action")) {
        "guide" -> guide(env)
        "deadlines" -> deadlines(env, a.optString("taxes"))
        "remind" -> remind(env, a.optString("taxes"), a.optBoolean("off", false))
        "yearend" -> readMenu(env, "yearend_data", query = true,
            note = ToolText.t(R.string.t_hx_yearend), want = null,
            more = "항목별(보험료·의료비·교육비·신용카드·현금영수증 등) 금액이 보이면 카드로. 1월 15일 전이면 '아직 안 열렸어요'")
        "receipts" -> readMenu(env, "cash_receipt", query = true,
            note = ToolText.t(R.string.t_hx_receipts), want = null,
            more = "현금영수증 사용 합계·최근 건(가맹점·금액)을 카드로")
        "file" -> file(env, a.optString("tax"))
        "pay" -> if (a.optBoolean("history", false)) readMenu(env, "pay_history", query = true, note = ToolText.t(R.string.t_hx_paid), want = null,
                more = "세목·납부일·금액을 카드로(최대 6줄)")
            else readMenu(env, "pay_due", query = true, note = ToolText.t(R.string.t_hx_due), want = Regex("납부|세액|합계|가산|고지"),
                more = "세목·납부기한·납부할 세액을 카드로. 없으면 '지금 낼 세금이 없어요'")
        "cert" -> cert(env, a.optString("kind"))
        "read" -> readCurrent(env)
        else -> "action 은 guide|deadlines|remind|yearend|receipts|file|pay|cert|read"
    }

    private fun guide(env: ToolEnv): String {
        val today = LocalDate.now()
        Browser.open(Hometax.HOME)   // 손택스 첫 화면(로그인 없이 열림)을 보이게 연다
        if (env.cards.length() < 4) env.cards.put(Hometax.shortcutsCard())
        if (env.cards.length() < 4) env.cards.put(Hometax.deadlineCard(today, Hometax.upcoming(today, Hometax.REMIND_DEFAULT + "yearend_open")))
        return "홈택스 바로가기·다가오는 기한 카드를 만들었음(누르면 앱 안 브라우저, 로그인은 사용자가 직접). 카드를 글로 다시 늘어놓지 말고 한 줄로만 말할 것"
    }

    private fun deadlines(env: ToolEnv, taxes: String): String {
        val today = LocalDate.now()
        val list = Hometax.upcoming(today, Hometax.taxIds(taxes))
        if (env.cards.length() < 4) env.cards.put(Hometax.deadlineCard(today, list))
        return "세금 기한 카드를 만들었음(오늘 ${today}). 한두 줄로만: 가장 가까운 것 = " +
            list.take(3).joinToString(" / ") { "${it.name} ${Hometax.fmt(it.due)}(대상: ${it.who})" + if (it.note.isNotBlank()) " ※${it.note}" else "" } +
            ". 마감 전날 알림이 필요하면 hometax remind 를 권할 것"
    }

    private fun remind(env: ToolEnv, taxes: String, off: Boolean): String {
        val ctx = env.ctx
        Schedules.all(ctx).filter { it.optString("prompt").startsWith(TAG) }.forEach { Schedules.cancel(ctx, it.optString("id")) }
        if (off) return "세금 마감 알림을 껐어요"
        val ids = if (taxes.isBlank()) Hometax.REMIND_DEFAULT else Hometax.taxIds(taxes) - "yearend_open"
        val now = LocalDateTime.now()
        val set = mutableListOf<String>()
        // 이번 기한이 이미 전날 9시를 지났으면 그다음 해 것으로
        for (id in ids) {
            var d = Hometax.upcoming(now.toLocalDate(), setOf(id)).first()
            var at = Hometax.remindAt(d, now)
            if (at == null) { d = Hometax.upcoming(d.due.plusDays(1), setOf(id)).first(); at = Hometax.remindAt(d, now) }
            if (at == null) continue
            Schedules.add(ctx, "$TAG ${d.name} 내일(${Hometax.fmt(d.due)}) 마감. show_info 로 짧게 알려 주고(홈택스 바로가기 url ${Hometax.menu(if (id.startsWith("vat")) "vat_help" else "income_help")?.url}), " +
                "hometax(action=remind, taxes=${taxes.ifBlank { "종합소득세,부가세" }}) 로 다음 알림을 다시 걸어 줘. 신고·납부는 사용자가 직접", at, "none")
            set += "${d.name} → ${at.substring(5).replace('-', '/')} 9시"
        }
        val today = LocalDate.now()
        if (env.cards.length() < 4) env.cards.put(Hometax.deadlineCard(today, Hometax.upcoming(today, ids)).put("title", ToolText.t(R.string.t_ht_remind)).put("note", ToolText.t(R.string.t_ht_remind_note)))
        return if (set.isEmpty()) "걸 수 있는 알림이 없었음" else "마감 전날 알림을 걸었음(카드 있음, 한 줄로만): " + set.joinToString(", ")
    }

    private fun file(env: ToolEnv, tax: String): String {
        val today = LocalDate.now()
        val (menuId, dlIds) = if (tax == "vat") "vat_prefill" to setOf("vat1", "vat2") else "income_easy" to setOf("income", "faithful")
        val d = Hometax.upcoming(today, dlIds).first()
        val season = if (d.inProgress(today)) "지금 신고 기간(${Hometax.fmt(d.due)}까지)" else "다음 신고 기간 ${d.start?.let(Hometax::fmt) ?: ""}~${Hometax.fmt(d.due)}"
        return readMenu(env, menuId, query = false,
            note = ToolText.t(R.string.t_hx_file, if (d.inProgress(today)) ToolText.t(R.string.t_hx_season_now, Hometax.shownDate(d.due))
                else ToolText.t(R.string.t_hx_season_next, d.start?.let(Hometax::shownDate) ?: "", Hometax.shownDate(d.due))), want = Regex("세액|소득|수입|매출|매입|공제|납부|환급|합계|과세표준"),
            more = "신고서 화면이 여러 단계면 첫 화면에서 보이는 금액(수입금액·소득금액·납부할 세액 등)만 미리보기로. '신고서 제출'·'납부' 단추는 절대 누르지 않는다. $season")
    }

    private fun cert(env: ToolEnv, kind: String): String {
        val m = Hometax.certMenu(kind) ?: return "증명 종류를 몰라요: 소득금액증명, 사업자등록증명, 납세증명서, 납부내역증명, 부가세 과세표준증명 중 하나"
        if (neverVisited()) return NOT_LOGGED
        Browser.open(m.url); Thread.sleep(1500)
        val url = Browser.currentUrl(); val body = Browser.evalJs(Hometax.BODY_JS) + "\n" + Browser.evalJs(Hometax.ALERT_JS)
        if (Hometax.isLoginPage(url, body)) return NOT_LOGGED
        if (env.cards.length() < 4) env.cards.put(JSONObject().put("type", "info").put("icon", m.icon).put("title", m.name)
            .put("subtitle", ToolText.t(R.string.t_ht_cert_sub))
            .put("rows", JSONArray()
                .put(JSONObject().put("icon", "💰").put("label", ToolText.t(R.string.t_gov_fee)).put("value", ToolText.t(R.string.t_ht_free)))
                .put(JSONObject().put("icon", "📝").put("label", ToolText.t(R.string.t_ht_todo)).put("value", ToolText.t(R.string.t_ht_todo_v)))
                .put(JSONObject().put("icon", "🗂️").put("label", ToolText.t(R.string.t_ht_got)).put("value", ToolText.t(R.string.t_ht_got_v))))
            .put("note", ToolText.t(R.string.t_ht_cert_note))
            .put("url", m.url).put("url_label", ToolText.t(R.string.t_ht_issue)))
        return "${m.name} 화면을 열었고 안내 카드를 만들었음. 한 줄로만 말할 것(발급은 사용자가 직접). $PRIVACY"
    }

    private fun neverVisited(): Boolean {
        val cm = CookieManager.getInstance()
        val ck = Hometax.COOKIE_HOSTS.joinToString(";") { runCatching { cm.getCookie(it).orEmpty() }.getOrDefault("") }
        return ck.isBlank()
    }

    /** 로그인이 필요한 메뉴를 열고(로그인 화면이면 멈춤) 보이는 금액을 카드로 */
    private fun readMenu(env: ToolEnv, id: String, query: Boolean, note: String, want: Regex?, more: String): String {
        val m = Hometax.menu(id) ?: return "메뉴 없음: $id"
        if (neverVisited()) return NOT_LOGGED
        Browser.open(m.url); Thread.sleep(2000)
        var url = Browser.currentUrl()
        var body = Browser.evalJs(Hometax.BODY_JS) + "\n" + Browser.evalJs(Hometax.ALERT_JS)
        if (Hometax.isLoginPage(url, body)) return NOT_LOGGED
        if (query && Browser.evalJs(Hometax.QUERY_JS).contains("clicked")) {
            Thread.sleep(2500)
            url = Browser.currentUrl(); body = Browser.evalJs(Hometax.BODY_JS) + "\n" + Browser.evalJs(Hometax.ALERT_JS)
            if (Hometax.isLoginPage(url, body)) return NOT_LOGGED
        }
        return answer(env, m, body, note, want, more)
    }

    private fun readCurrent(env: ToolEnv): String {
        val url = Browser.currentUrl()
        if (!url.contains("hometax.go.kr")) return "지금 화면이 홈택스가 아님. hometax 다른 action 으로 먼저 열 것"
        val body = Browser.evalJs(Hometax.BODY_JS) + "\n" + Browser.evalJs(Hometax.ALERT_JS)
        if (Hometax.isLoginPage(url, body)) return NOT_LOGGED
        val act = Regex("actionId=([A-Z0-9]+)").find(url)?.groupValues?.get(1).orEmpty()
        val m = Hometax.MENUS.firstOrNull { it.action.startsWith(act) && act.isNotBlank() } ?: Hometax.Menu("", "홈택스 화면", "🧾", java.net.URI(url).host, act, "")
        return answer(env, m, body, "제출·납부·발급 버튼은 직접 눌러 주세요", null, "보이는 금액·기한을 카드로")
    }

    private fun answer(env: ToolEnv, m: Hometax.Menu, body: String, note: String, want: Regex?, more: String): String {
        val safe = Hometax.mask(body)
        val card = Hometax.amountCard(m, safe, note, want)
        if (card != null && env.cards.length() < 4) {
            env.cards.put(card)
            return "${m.name} 화면을 읽어 금액 카드를 만들었음(카드를 다시 늘어놓지 말고 한두 줄로만). $PRIVACY 화면 요약:\n" + safe.take(2500)
        }
        return "${m.name} 화면을 읽었음. $more → show_info 카드(icon ${m.icon}, title '${m.name}', rows 최대 6줄, note '$note', url ${m.url})로 정리하고 한 줄로 말할 것. " +
            "본문에 없는 숫자는 지어내지 않는다. $PRIVACY\n" + safe.take(4500)
    }

    companion object { const val TAG = "[세금 마감]" }
}
