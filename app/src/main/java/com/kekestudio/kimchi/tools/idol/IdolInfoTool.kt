package com.kekestudio.kimchi.tools.idol

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/**
 * 도구 `idol_info`: 아이돌·가수 일정과 정보를 카드로(사진·일정·링크). 좋아하는 가수 저장(폰 안 취향 프로필).
 * 서버에는 가수 이름만 간다. 예매·결제는 사람이(예매 화면 열기까지만)
 */
class IdolInfoTool : AgentTool {
    override val name = "idol_info"
    override fun schema(): JSONObject = fn(name,
        "🎤 아이돌·가수 일정·정보 카드(사진·일정·링크, 카드 자동). action: " +
            "now='OO 요즘 뭐 해?'(앞으로 일정+최근 앨범+소식) · concert='OO 콘서트 언제야?'(공연·팬미팅·티켓 오픈) · album=최신 앨범·발매 예정 · " +
            "shows='이번 주 음방 라인업'(name 비우면 전체 라인업, 있으면 그 가수 출연) · news=최근 소식 · birthday=생일·기념일 · " +
            "like=좋아하는 가수 저장(묻지 말고: '좋아하는 아이돌은 OO', 'OO 팬이야', 대화·검색에서 자주 나오면) · unlike=빼기 · mine=내 가수 이번 주 일정. " +
            "그룹·멤버·영문·한글·별명 다 됨(카리나→에스파). 저장한 가수는 김치가 알아서 컴백·발매·공연·티켓 오픈(하루 전·10분 전)·음방·생일을 알림",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("now", "concert", "album", "shows", "news", "birthday", "like", "unlike", "mine"))))
            .put("name", s("가수·그룹·멤버 이름(예: 에스파, 카리나, BTS 정국, 아이유)")),
        listOf("action"))

    override fun label(a: JSONObject): String {
        val n = a.optString("name")
        return when (a.optString("action")) {
            "like" -> "💛 ${ToolText.t(R.string.t_lb_002)} · $n"; "unlike" -> "💛 ${ToolText.t(R.string.t_lb_003)} · $n"; "shows" -> "📺 ${ToolText.t(R.string.t_lb_004)}" + if (n.isNotBlank()) " · $n" else ""
            "concert" -> "🎤 " + ToolText.t(R.string.t_lbm_concert, n); "album" -> "💿 " + ToolText.t(R.string.t_lbm_album, n); "mine" -> "💛 " + ToolText.t(R.string.t_lbm_my_artists); else -> "🎤 " + ToolText.t(R.string.t_lbm_news, n)
        }
    }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx; val today = IdolWatch.today()
        val act = a.optString("action").ifBlank { "now" }
        val name = a.optString("name").trim()
        val fans = IdolFans.list(ctx)
        val mineLabels = fans.map { it.label }

        if (act == "mine" || (name.isBlank() && act != "shows")) {
            if (fans.isEmpty()) return "저장된 좋아하는 가수 없음 → 사용자에게 '좋아하는 가수를 말해 주면 일정을 챙겨 드려요'라고 짧게"
            val lines = StringBuilder()
            fans.forEach { h ->
                val ev = IdolSchedule.thisWeek(IdolWatch.events(ctx, h), today).filter { it.kind != "news" }
                env.cards.put(IdolCards.card(h, "💛 " + ToolText.t(R.string.t_ii_week, h.label), ev, emptyList(), today, mine = true))
                lines.append(h.label).append(": ").append(if (ev.isEmpty()) "이번 주 일정 없음" else ev.joinToString(", ") { "${IdolCards.day(it.date, today)} ${it.icon}${it.title.take(20)}" }).append("\n")
            }
            return lines.toString() + "(카드 붙음. 한두 줄로만 말할 것)"
        }

        if (act == "shows" && name.isBlank()) {
            val rows = IdolApi.lineup(today)
            if (rows.isEmpty()) return "이번 주 음방 라인업 기사를 못 찾음(서버 응답 없음) → 방송사 출연진 페이지를 browser_open 으로 열어 보여 줄 것: 뮤직뱅크 https://program.kbs.co.kr/2tv/enter/musicbank/pc/index.html"
            env.cards.put(IdolCards.lineupCard(rows, mineLabels, today))
            return rows.joinToString("\n") { (s, n) -> "${IdolCards.day(IdolSchedule.nextDay(today, s.day), today)} ${s.name}: ${n.joinToString(", ")}" } + "\n(카드 붙음)"
        }

        val hit = IdolNames.findOrRaw(name)
        val mine = mineLabels.contains(hit.label)
        when (act) {
            "like" -> {
                IdolFans.add(ctx, hit); IdolWatch.forgetCache(ctx, hit.label)
                val ev = runCatching { IdolWatch.events(ctx, hit, fresh = true) }.getOrDefault(emptyList())
                env.cards.put(IdolCards.card(hit, "💛 " + ToolText.t(R.string.t_ii_follow, hit.label), ev.filter { it.kind != "news" }.ifEmpty { ev }, emptyList(), today, mine = true, maxRows = 5))
                return "저장함: ${hit.label}" + (if (hit.idol == null) "(이름표에 없는 가수 — 들은 이름으로 찾음)" else "") +
                    ". 앞으로 컴백·발매·공연·티켓 오픈·음방·생일을 알아서 알림(하루 ${IdolSchedule.CAP}개까지). 한 줄로 '챙길게요'만"
            }
            "unlike" -> {
                runCatching { com.kekestudio.kimchi.Taste.forget(ctx, com.kekestudio.kimchi.TItem("music", hit.saveName)) }
                IdolWatch.forgetCache(ctx, hit.label)
                return "뺐음: ${hit.label}"
            }
        }

        val (ev0, al) = runCatching { IdolApi.schedule(hit, today, withAlbums = act in setOf("now", "album")) }.getOrElse { return "자료를 못 받음(${it.message}). web_search 로 찾아 show_links 로" }
        IdolWatch.keepCache(ctx, hit.label, ev0)
        val ev = when (act) {
            "concert" -> ev0.filter { it.kind in setOf("concert", "ticket") }
            "album" -> ev0.filter { it.kind in setOf("release", "comeback") }
            "shows" -> ev0.filter { it.kind == "show" }
            "news" -> ev0.filter { it.kind == "news" }
            "birthday" -> hit.idol?.let { IdolSchedule.anniversaries(it, today, 365) }.orEmpty().sortedBy { it.date }
            else -> ev0.filter { it.kind != "news" }.take(6) + ev0.filter { it.kind == "news" }.take(3)
        }
        val title = when (act) {
            "concert" -> "🎤 " + ToolText.t(R.string.t_ii_concert, hit.label); "album" -> "💿 " + ToolText.t(R.string.t_lbm_album, hit.label); "shows" -> "📺 " + ToolText.t(R.string.t_ii_shows, hit.label)
            "news" -> "📰 " + ToolText.t(R.string.t_lbm_news, hit.label); "birthday" -> "🎂 " + ToolText.t(R.string.t_ii_bday, hit.label); else -> "🎤 " + ToolText.t(R.string.t_ii_now, hit.label)
        }
        // 공연 자료를 직접 조회하지 않는다(뉴스에서 읽은 일정뿐) → 못 찾았으면 빈 카드도, "없다"는 단정도 하지 않는다(2026-11-20 검수)
        if (act == "concert" && ev.isEmpty())
            return "${hit.label} 공연·예매 공지를 뉴스에서 찾지 못함. 공연 일정을 직접 조회한 것이 아니니 '예정된 공연이 없다'고 말하지 말 것. " +
                "바로 web_search 로 '${hit.label} 콘서트 일정 예매'를 찾아, 확인된 날짜·장소·예매처만 출처와 함께 답하고, 그래도 없으면 '아직 공지를 찾지 못했어요'라고 말하기"
        env.cards.put(IdolCards.card(hit, title, ev, if (act in setOf("now", "album")) al else emptyList(), today, mine))
        val sum = ev.take(8).joinToString("\n") { "${IdolCards.day(it.date, today)}${it.time?.let { t -> " %02d:%02d".format(t.hour, t.minute) } ?: ""} ${it.icon} ${it.title}" + if (it.place.isNotEmpty()) " @${it.place}" else "" }
        val albums = if (act in setOf("now", "album")) al.take(3).joinToString(", ") { "${it.title}(${it.date ?: ""})" } else ""
        return buildString {
            append(title).append("\n")
            append(sum.ifEmpty { "앞으로 잡힌 일정 없음" }).append("\n")
            if (albums.isNotEmpty()) append("최근 앨범: ").append(albums).append("\n")
            if (!mine && hit.idol != null) append("(아직 최애 아님 — 사용자가 좋아한다고 말한 적 있으면 like 로 저장)\n")
            append("(카드 붙음. 날짜·이름만 짧게 말하고 카드 내용을 다시 늘어놓지 말 것. 예매·결제는 사용자가)")
        }
    }
}
