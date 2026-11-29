package com.kekestudio.kimchi.tools.browser

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 도구 `site_connect`: 아무 사이트나 '연결'(내 계정 로그인). 로그인 화면을 보이게 열고, 로그인은 사람이 한다. 연결되면 🔗 연결 목록에 남는다 */
class SiteConnectTool : AgentTool {
    override val name = "site_connect"
    override fun schema(): JSONObject = fn("site_connect",
        "action=read: Gmail 최근 메일 제목과 발신자, Google Calendar 예정 일정, Google Drive 파일 이름·링크, Google Docs 문서 제목·링크, Google Tasks 기본 목록의 앞 100개 중 미완료 할 일을 조회 또는 검색. name에 해당 서비스를 지정한다. 휴대폰 일정은 calendar_list. action=connect(기본)는 사이트를 내 계정으로 연결(로그인). name 을 비우면 로그인 화면 없이 「연결된 앱 및 서비스」 카드만 대화에 띄움(무엇을 연결할 수 있는지·연결 상태를 물을 때). 'SRT 연결해 줘', '○○ 로그인해 줘'면 로그인 방법을 묻지 말고 바로 부른다. 로그인 화면을 크게 열고, 아이디·비밀번호·간편인증은 사용자가 직접 한다. 로그인되면 자동으로 '연결됨'이 되고 🔗 연결 목록에 남는다",
        JSONObject().put("action", s("connect 또는 read (기본 connect)")).put("name", s("서비스 이름: Gmail, Google Calendar, Google Drive, Google Docs, Google Tasks, 캘린더 또는 사이트 이름"))
            .put("query", s("선택 검색어. Gmail 검색 문법 지원")).put("days", JSONObject().put("type", "integer").put("description", "조회할 일정 일수. 기본 7일")).put("url", s("그 사이트 로그인 화면 https 주소. 모르면 첫 화면 주소")),
        listOf())
    override fun label(a: JSONObject): String = "🔗 ${a.optString("name").take(20)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val name = a.optString("name").trim(); val url = a.optString("url").trim()
        if (a.optString("action") == "read") {
            val service = com.kekestudio.kimchi.GoogleWorkspace.named(name) ?: return "조회할 Google 서비스를 지정해 주세요."
            val result = runCatching { service.read(env.ctx, a.optString("query"), a.optInt("days", 7)) }
                .getOrElse { env.ctx.getString(com.kekestudio.kimchi.R.string.workspace_read_failed, service.label) }
            if (!service.linked(env.ctx)) {
                val read = JSONObject().put("query", a.optString("query")).put("days", a.optInt("days", 7).coerceIn(1, 90))
                val row = JSONObject().put("name", service.label).put("label", service.label).put("read", read)
                env.cards.put(JSONObject().put("type", "connect").put("rows", org.json.JSONArray().put(row)))
            }
            return if (service.linked(env.ctx)) result else "$result 이미 나온 연결 카드에서 원래 검색을 이어간다. 추가 연결 창이나 카드를 열지 말 것."
        }
        val google = com.kekestudio.kimchi.GoogleWorkspace.named(name)
        if (google != null && (0 until env.cards.length()).any { i ->
            val rows = env.cards.optJSONObject(i)?.optJSONArray("rows")
            (0 until (rows?.length() ?: 0)).any { j ->
                val row = rows?.optJSONObject(j)
                row?.optString("name") == google.label && row.has("read")
            }
        }) return "이 서비스의 조회용 연결 카드가 이미 있음. 사용자에게 카드를 누르도록 안내."
        if (name.isEmpty()) {
            var rows = org.json.JSONArray(); val l0 = CountDownLatch(1)
            android.os.Handler(android.os.Looper.getMainLooper()).post { rows = runCatching { Browser.connectRows?.invoke("") }.getOrNull() ?: rows; l0.countDown() }
            l0.await(5, TimeUnit.SECONDS)
            env.cards.put(JSONObject().put("type", "connect").put("rows", rows))
            return "연결 카드를 띄웠음(위에 더보기로 전체). 사용자에게 한 줄로만 안내"
        }
        val hook = Browser.onConnect ?: return "앱 화면이 열려 있지 않아 연결 화면을 못 띄웠음"
        var r = ""; val l = CountDownLatch(1)
        android.os.Handler(android.os.Looper.getMainLooper()).post { r = runCatching { hook(name, url) }.getOrDefault("열기 실패"); l.countDown() }
        l.await(5, TimeUnit.SECONDS)
        Browser.connectRows?.invoke("@last")?.takeIf { it.length() > 0 }?.let { env.cards.put(JSONObject().put("type", "connect").put("rows", it)) }
        return r + " → 사용자에게 한 줄로만: 실제 결과에 따라 연결 상태나 다음 권한 승인 단계를 알려라. 비밀번호를 묻거나 대신 넣지 말 것. 이번 답은 여기서 끝낼 것"
    }
}
