package com.kekestudio.kimchi.tools.friends

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.friends.Friends
import com.kekestudio.kimchi.friends.MiniApps
import com.kekestudio.kimchi.friends.Skills
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `skill`: 스킬(잘 된 일하는 방법) 저장·목록·쓰기·점수·친구에게 공유·받은 스킬 설치 */
class SkillTool : AgentTool {
    override val name = "skill"
    override fun schema(): JSONObject = fn(name,
        "🧩 스킬: suggest(name, desc, steps, emoji, ask: 방금 잘 끝낸 일을 스킬로 굳히자는 저장 카드를 낸다 — 말로 묻지 않는다. 사용자가 카드에서 눌러야 저장됨), save(name, desc, steps: 방금 잘 끝낸 일의 방법을 단계로 저장 — 사용자가 '이거 스킬로 저장해'라고 하거나 같은 부탁이 반복될 때), list(점수순 목록), " +
            "use(name: 방법 꺼내기), rate(name, good, note: 쓴 뒤 잘 됐는지 👍/👎), share(name, who: 친구 김치에게 보내기), share_top(who, n: 점수 높은 내 스킬 n개를 보내기), offers(친구가 보낸 스킬), install(n: 받은 스킬 설치), delete(name). " +
            "steps 에는 어느 사이트·어떤 도구·순서·주의점을 구체적으로(개인정보·비밀번호는 넣지 않는다). " +
            "🧩 미니앱(사용자가 원하는 기능의 작은 앱을 만들어 폰에 두고 쓰기): app_make(name, emoji, desc, html: HTML 한 장 전체 — 같은 이름이면 고치기), app_list, app_get(name: 고치기 전에 지금 코드 읽기), app_open(name: 여는 카드), app_share(name, who: 친구에게 보내 함께 쓰기), app_delete(name)",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("suggest", "save", "list", "use", "rate", "share", "share_top", "offers", "install", "delete", "app_make", "app_list", "app_get", "app_open", "app_share", "app_delete"))))
            .put("name", s("스킬 이름(12자 안쪽, 일의 이름)")).put("desc", s("한 줄 설명")).put("steps", s("방법(단계별, 한 단계 한 줄, 3~6단계)"))
            .put("emoji", s("스킬 그림 이모지 하나")).put("ask", s("이 스킬을 부를 때 쓸 부탁 한 문장(개인 값 없이)")).put("when", s("이 스킬이 불려야 할 낱말 3~6개, 쉼표로(예: 쿠팡,최저가,재입고). 사이트 이름·일의 이름"))
            .put("html", s("app_make 전용: 미니앱 HTML 한 장 전체(<!doctype html>부터, CSS·JS 는 안에 넣음)")).put("good", JSONObject().put("type", "boolean")).put("note", s("점수 메모")).put("who", s("친구")).put("n", JSONObject().put("type", "integer")),
        listOf("action"))
    override fun label(a: JSONObject): String {
        val act = a.optString("action")
        if (act == "app_share") return "🧩 ${a.optString("name")} → ${a.optString("who")}"
        if (act.startsWith("app_")) return "🧩 ${ToolText.t(R.string.ma_title)} ${a.optString("name")}".trim()
        return "🧩 ${ToolText.t(R.string.t_lb_134)} · " + when (act) {
            "save" -> "${ToolText.t(R.string.t_lb_135)} ${a.optString("name")}"; "use" -> a.optString("name"); "rate" -> "${a.optString("name")} ${if (a.optBoolean("good")) "👍" else "👎"}"
            "share", "share_top" -> ToolText.t(R.string.t_lbm_send_to, a.optString("who")); "install" -> ToolText.t(R.string.t_lbm_install); else -> act
        }
    }
    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx; val n = a.optString("name")
        return runCatching {
            when (a.optString("action")) {
                "app_make" -> {
                    val (o, msg) = MiniApps.make(ctx, n, a.optString("emoji"), a.optString("desc"), a.optString("html"))
                    if (o != null) { card(env, o); "$msg. 여는 카드를 보여 줬음 — 코드나 쓰는 법을 길게 설명하지 말고 한 줄로만 알릴 것" } else msg
                }
                "app_list" -> { val l = MiniApps.all(ctx); l.take(8).forEach { card(env, it) }
                    if (l.isEmpty()) "(만든 미니앱 없음)" else MiniApps.listText(ctx) + "\n→ 여는 카드 ${minOf(l.size, 8)}장을 보여 줬음. show_info 로 다시 나열하지 말고 한 줄로만 알릴 것" }
                "app_get" -> MiniApps.byName(ctx, n)?.let { "미니앱 '${it.optString("name")}' 지금 코드:\n" + MiniApps.html(ctx, it.optString("id")) } ?: "그런 미니앱 없음. app_list 로 확인"
                "app_open" -> MiniApps.byName(ctx, n)?.let { card(env, it); "여는 카드를 보여 줬음" } ?: "그런 미니앱 없음. app_list 로 확인"
                "app_share" -> { val f = Friends.find(ctx, a.optString("who")) ?: return "그런 친구 없음"
                    val o = MiniApps.byName(ctx, n) ?: return "그런 미니앱 없음. app_list 로 확인"; MiniApps.share(ctx, f, o.optString("id")).second }
                "app_delete" -> MiniApps.byName(ctx, n)?.let { MiniApps.delete(ctx, it.optString("id")); "미니앱 '${it.optString("name")}' 지움" } ?: "그런 미니앱 없음"
                "suggest" -> {
                    if (n.isBlank() || a.optString("steps").isBlank()) return "이름과 방법(steps)이 필요함"
                    if (Skills.byName(ctx, n) != null) return "같은 이름의 스킬이 이미 있음 — 카드를 내지 않았음"
                    Skills.privacyIssue(a.optString("steps") + "\n" + a.optString("desc"))?.let { return "steps 에 ${it}가 들어 있음. 개인 값은 빼고 다시" }
                    env.cards.put(JSONObject().put("type", "skill_save").put("name", n.trim().take(40)).put("desc", a.optString("desc").take(200))
                        .put("steps", a.optString("steps").take(4000)).put("emoji", a.optString("emoji").take(4)).put("ask", a.optString("ask").take(200)).put("when", a.optString("when").take(100)))
                    "스킬 저장 카드를 보여 줬음. 말로 다시 묻지 말 것"
                }
                "save" -> Skills.add(ctx, n, a.optString("desc"), a.optString("steps"), emoji = a.optString("emoji"), ask = a.optString("ask"), whenWords = a.optString("when"))
                "list" -> Skills.listText(ctx)
                "use" -> Skills.use(ctx, n)
                "rate" -> Skills.rate(ctx, n, a.optBoolean("good"), a.optString("note"))
                "share" -> { val f = Friends.find(ctx, a.optString("who")) ?: return "그런 친구 없음"; Skills.share(ctx, f, n) }
                "share_top" -> { val f = Friends.find(ctx, a.optString("who")) ?: return "그런 친구 없음"; Skills.shareTop(ctx, f, a.optInt("n", 3)) }
                "offers" -> Skills.offersText(ctx)
                "install" -> Skills.install(ctx, a.optInt("n", 1))
                "delete" -> Skills.delete(ctx, n)
                else -> "action 확인"
            }
        }.getOrElse { "스킬 오류: ${it.message}" }
    }
    private fun card(env: ToolEnv, o: JSONObject) { env.cards.put(MiniApps.card(o)) }
}
