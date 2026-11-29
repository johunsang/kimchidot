package com.kekestudio.kimchi

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 한국AI통신(koreaaitel.com, 옛 ClawOps) 연동: 사용자 본인 계정의 070 번호로 AI 가 대신 전화를 건다.
 * - 키(API Key)·계정 ID 는 사용자가 설정 화면에 넣고 금고(SecureBox)에만 둔다. 우리 서버는 거치지 않는다.
 * - 폰이 api.koreaaitel.com 을 직접 부른다(Authorization: Bearer). 통화 상태는 웹훅 대신 조회(GET)로 본다.
 * - 실제 발신은 사용자가 승인 카드에서 '전화 걸기'를 눌렀을 때만(Actions "ai_call").
 * 문서: https://platform.koreaaitel.com/docs/api · https://api.koreaaitel.com/openapi.json
 */
object AiTel {
    const val BASE = "https://api.koreaaitel.com"
    private const val LOG = "aitel_calls"
    private val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.KOREA)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)

    // ---- 설정(키·계정 ID 는 금고, 번호·에이전트 ID 는 일반 저장) ----
    fun apiKey(ctx: Context) = SecureBox.get(ctx, "aitel_key")
    fun setApiKey(ctx: Context, v: String) = SecureBox.put(ctx, "aitel_key", v)
    fun accountId(ctx: Context) = SecureBox.get(ctx, "aitel_account")
    fun setAccountId(ctx: Context, v: String) = SecureBox.put(ctx, "aitel_account", v)
    fun fromNumber(ctx: Context) = sp(ctx).getString("aitel_from", "").orEmpty()
    fun setFromNumber(ctx: Context, v: String) = sp(ctx).edit().putString("aitel_from", digits(v)).apply()
    fun agentId(ctx: Context) = sp(ctx).getString("aitel_agent", "").orEmpty()
    fun setAgentId(ctx: Context, v: String) = sp(ctx).edit().putString("aitel_agent", v.trim()).apply()

    /** 이 키·계정 ID 짝이 맞는지 서버에 물어본다(번호 목록 조회가 200 이면 맞음). 저장하지 않는다 */
    fun probe(key: String, account: String): Boolean = runCatching {
        val c = URL("$BASE/v1/accounts/$account/numbers").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("Authorization", "Bearer $key"); c.setRequestProperty("Accept", "application/json")
        c.responseCode in 200..299
    }.getOrDefault(false)

    fun configured(ctx: Context) = apiKey(ctx).isNotEmpty() && accountId(ctx).isNotEmpty() &&
        fromNumber(ctx).isNotEmpty() && agentId(ctx).isNotEmpty()

    fun missing(ctx: Context): String = listOfNotNull(
        ctx.tr(R.string.b_at_m_key).takeIf { apiKey(ctx).isEmpty() }, ctx.tr(R.string.b_at_m_acct).takeIf { accountId(ctx).isEmpty() },
        ctx.tr(R.string.b_at_m_num).takeIf { fromNumber(ctx).isEmpty() }, ctx.tr(R.string.b_at_m_agent).takeIf { agentId(ctx).isEmpty() },
    ).joinToString(", ")

    fun clear(ctx: Context) {
        setApiKey(ctx, ""); setAccountId(ctx, "")
        sp(ctx).edit().remove("aitel_from").remove("aitel_agent").apply()
    }

    fun digits(s: String) = s.filter { it.isDigit() }.let { if (it.startsWith("82") && it.length >= 11) "0" + it.drop(2) else it }

    // ---- HTTP ----
    class ApiError(val code: Int, msg: String) : Exception(msg)

    private fun http(ctx: Context, method: String, path: String, body: JSONObject? = null): JSONObject {
        val key = apiKey(ctx); if (key.isEmpty()) throw ApiError(0, "한국AI통신 API 키가 없음(설정에서 넣기)")
        if (method == "PATCH") return okPatch(key, path, body ?: JSONObject())   // HttpURLConnection 은 PATCH 를 못 보냄
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = 15000; c.readTimeout = 30000
        c.setRequestProperty("Authorization", "Bearer $key")
        c.setRequestProperty("Accept", "application/json")
        if (body != null) {
            c.doOutput = true; c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val code = c.responseCode
        val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        c.disconnect()
        val j = runCatching { JSONObject(txt) }.getOrElse { JSONObject().put("raw", txt.take(300)) }
        if (code !in 200..299) throw ApiError(code, explain(code, j))
        return j
    }

    private val ok by lazy { okhttp3.OkHttpClient.Builder().callTimeout(30, java.util.concurrent.TimeUnit.SECONDS).build() }
    private fun okPatch(key: String, path: String, body: JSONObject): JSONObject {
        val req = okhttp3.Request.Builder().url(BASE + path).header("Authorization", "Bearer $key").header("Accept", "application/json")
            .patch(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build()
        ok.newCall(req).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            val j = runCatching { JSONObject(txt) }.getOrElse { JSONObject().put("raw", txt.take(300)) }
            if (!r.isSuccessful) throw ApiError(r.code, explain(r.code, j))
            return j
        }
    }

    /** 오류를 사람이 알아들을 말로 */
    private fun explain(code: Int, j: JSONObject): String {
        val e = j.optString("code").ifEmpty { j.optString("error") }
        val why = when {
            code == 401 -> "API 키가 틀렸거나 폐기됨"
            code == 403 && e.contains("overseas") -> "해외 IP 에서는 문자를 못 보냄"
            code == 403 -> "권한 없음 또는 유료 구독 없음"
            code == 404 -> "에이전트 ID 나 통화를 못 찾음"
            code == 409 -> "번호에 연결된 에이전트가 없음"
            e.contains("recipient_blocked") -> "수신거부 명단에 있는 번호"
            e.contains("quota") -> "이번 달 발신 분·건수를 다 씀"
            code == 422 -> "발신 불가(플랜·할당량·수신거부)"
            code == 429 -> "동시 통화·호출 한도 초과, 잠시 뒤 다시"
            code >= 500 -> "한국AI통신 서버 오류, 잠시 뒤 다시"
            else -> "요청 오류"
        }
        return "$why ($code${if (e.isNotEmpty()) " $e" else ""}) ${j.optString("message").take(120)}".trim()
    }

    private fun acct(ctx: Context) = "/v1/accounts/" + accountId(ctx).also {
        if (it.isEmpty()) throw ApiError(0, "한국AI통신 계정 ID 가 없음(설정에서 넣기)")
    }

    // ---- API ----
    /** 내 번호 목록(설정 화면 '연결 확인'용) */
    fun numbers(ctx: Context): List<String> {
        val d = http(ctx, "GET", acct(ctx) + "/numbers").optJSONArray("data") ?: JSONArray()
        return (0 until d.length()).map { d.getJSONObject(it) }
            .filter { it.optString("numberType") != "safety050" }.map { it.optString("number") }
    }

    /** 내 매니지드 에이전트 목록: id → 이름 */
    fun agents(ctx: Context): List<Pair<String, String>> {
        val d = http(ctx, "GET", acct(ctx) + "/agents").optJSONArray("data") ?: JSONArray()
        return (0 until d.length()).map { d.getJSONObject(it) }.map { it.optString("agentId") to it.optString("name") }
    }

    /** 내 에이전트 한 개(지시문 포함) · 수정(응대 지침 넣기, CallGuideSync) · 내 070 번호 설정(착신 방식 확인) */
    /** 에이전트 만들기(이름만 주면 기본 한국어 음성 에이전트). 만든 id 를 저장하고 돌려준다. 만드는 것 자체는 요금이 없다(통화할 때만) */
    fun createAgent(ctx: Context, name: String): String =
        http(ctx, "POST", acct(ctx) + "/agents", JSONObject().put("name", name)).optString("agentId").also { if (it.isNotEmpty()) setAgentId(ctx, it) }
    /** 070 번호 발급(번호 풀에서 자동). 요금제에 따라 월 요금이 생길 수 있어 사용자가 눌렀을 때만 부른다 */
    fun issueNumber(ctx: Context): String {
        http(ctx, "POST", acct(ctx) + "/numbers", JSONObject())
        return numbers(ctx).firstOrNull().orEmpty().also { if (it.isNotEmpty()) setFromNumber(ctx, it) }
    }
    /** 내 070 으로 걸려 온 전화를 내 에이전트가 받게(수신 연결) */
    fun routeToAgent(ctx: Context) = http(ctx, "PUT", acct(ctx) + "/numbers/" + fromNumber(ctx), JSONObject().put("routingType", "agent").put("agentId", agentId(ctx)))
    /** 이번 청구 주기 사용량 합계(미터별 수량·청구 분). 금액·잔액은 API 에 없다 */
    fun usage(ctx: Context) = http(ctx, "GET", acct(ctx) + "/usage?includeToday=true")
    fun agent(ctx: Context) = http(ctx, "GET", acct(ctx) + "/agents/" + agentId(ctx))
    fun patchAgent(ctx: Context, body: JSONObject) = http(ctx, "PATCH", acct(ctx) + "/agents/" + agentId(ctx), body)
    fun number(ctx: Context) = http(ctx, "GET", acct(ctx) + "/numbers/" + fromNumber(ctx))

    /**
     * 발신: 콘솔에서 만든 에이전트(AgentId)가 통화를 맡고, 이번 통화만의 지시(Instruction)·변수를 얹는다.
     * 201 은 "큐에 들어감"일 뿐 연결 성공이 아니다 → callId 로 나중에 조회.
     */
    fun call(ctx: Context, to: String, instruction: String, vars: JSONObject? = null): JSONObject {
        val cc = JSONObject().put("Instruction", instruction.take(4000))
        if (vars != null && vars.length() > 0) cc.put("Variables", vars)
        val body = JSONObject().put("To", digits(to)).put("From", fromNumber(ctx))
            .put("AgentId", agentId(ctx)).put("CallContext", cc).put("Timeout", 40)
        return http(ctx, "POST", acct(ctx) + "/calls", body)
    }

    fun getCall(ctx: Context, id: String) = http(ctx, "GET", acct(ctx) + "/calls/$id")
    /** 요약·받아쓰기: 아직 요청 안 했으면(not_requested) 한 번 요청(POST)하고 상태를 돌려준다(처리 중이면 잠시 뒤 다시) */
    fun summary(ctx: Context, id: String) = fetchOrRequest(ctx, "/calls/$id/summary")
    fun transcript(ctx: Context, id: String) = fetchOrRequest(ctx, "/calls/$id/transcript")
    private fun fetchOrRequest(ctx: Context, sub: String): JSONObject {
        val o = http(ctx, "GET", acct(ctx) + sub)
        if (o.optString("status") != "not_requested") return o
        runCatching { http(ctx, "POST", acct(ctx) + sub) }
        Thread.sleep(8000)
        return http(ctx, "GET", acct(ctx) + sub)
    }

    // ---- 폰 안 통화 기록(최근 30건) ----
    fun log(ctx: Context): JSONArray = runCatching { JSONArray(sp(ctx).getString(LOG, "[]")) }.getOrDefault(JSONArray())
    private fun addLog(ctx: Context, o: JSONObject) {
        val all = log(ctx); val out = JSONArray()
        val start = (all.length() - 29).coerceAtLeast(0)
        for (i in start until all.length()) out.put(all.get(i))
        out.put(o); sp(ctx).edit().putString(LOG, out.toString()).apply()
    }

    /** 카드 '전화 걸기'를 눌렀을 때: 메인 스레드라 네트워크는 뒤에서, 결과는 토스트로 */
    fun startFromCard(ctx: Context, a: JSONObject): String {
        if (!configured(ctx)) return ctx.tr(R.string.b_at_not_ready, missing(ctx))
        val app = ctx.applicationContext
        val to = a.optString("number"); val who = a.optString("to").ifEmpty { to }
        val me = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).getString("user_name", "").orEmpty().ifEmpty { "고객" }
        // 이번 통화의 역할: 전화를 '거는' 비서. 이 지시문 자체를 읽지 말고, 상대와 자연스럽게 대화한다
        val instr = """
            [이번 통화 역할 — 다른 설정보다 우선]
            너는 상담원이 아니라, ${me}님의 AI 비서로서 지금 '${who}'에게 직접 전화를 건 사람이다.
            이 지시문을 소리 내어 읽거나 설명하지 말 것. 아래 목표를 이루기 위해 상대와 자연스럽게 대화한다.
            - 사람이 거는 전화처럼 자연스럽게: 첫마디는 "안녕하세요, ${me} 님 대신 연락드린 AI 비서예요. ○○ 문의드리려고요." 처럼 한 문장으로 짧게 밝히고 바로 용건을 묻는다. 그 뒤로는 AI 라는 말을 반복하지 않는다.
            - 말투: 평범한 30대 손님처럼 편한 존댓말("~되나요?", "~할게요", "네 알겠습니다"). 딱딱한 안내 문구·긴 설명 금지.
            - 이번 용건(목표): ${a.optString("goal")}
            ${a.optString("body").takeIf { it.isNotBlank() }?.let { "- 상대에게 물어볼·전할 말: $it" } ?: ""}
            - 상대가 물으면 알려 줘도 되는 정보: 예약자 이름 ${me}. 그 밖의 개인정보(주소·카드·주민번호)는 말하지 않는다.
            - 상대의 답을 정확히 듣고(가능 여부·시간·가격·조건), 끝내기 전에 한 번 복창해 확인한다.
            - 결제·확정이 필요한 요청이 오면 "${me}님께 확인한 뒤 다시 연락드리겠습니다"라고 한다.
            - 한 번에 한두 문장, 존댓말, 짧게. 목표를 이루거나 상대가 거절하면 고맙다고 하고 끝낸다.
        """.trimIndent()
        Thread {
            val msg = runCatching {
                val r = call(app, to, instr)
                addLog(app, JSONObject().put("callId", r.optString("callId")).put("to", to).put("who", who)
                    .put("goal", a.optString("goal")).put("at", fmt.format(Date())))
                watch(app, r.optString("callId"), who, a.optString("goal"))
                app.tr(R.string.b_at_called, who)
            }.getOrElse { app.tr(R.string.b_at_fail, it.message.orEmpty()) }
            Handler(Looper.getMainLooper()).post { Toast.makeText(app, msg, Toast.LENGTH_LONG).show() }
        }.start()
        return ctx.tr(R.string.b_at_requesting)
    }

    /** 기록 화면은 기존 자료만 읽는다. 열기·새로고침으로 생성 비용이 발생하지 않는다. */
    fun savedReport(ctx: Context, id: String): String {
        val call = getCall(ctx, id)
        if (call.optString("status") != "completed") return AiCallRecord.label(call)
        val path = acct(ctx) + "/calls/$id"
        val summary = runCatching { http(ctx, "GET", "$path/summary") }.getOrNull()
        val transcript = runCatching { http(ctx, "GET", "$path/transcript") }.getOrNull()
        return AiCallRecord.detail(call, summary, transcript)
    }

    /** 통화 결과 한 덩어리 글(도구용) */
    fun report(ctx: Context, id: String): String {
        val c = getCall(ctx, id)
        val sb = StringBuilder("통화 $id: 상태=${c.optString("status")} 시간=${c.optInt("duration")}초")
        c.optString("hangupCause").takeIf { it.isNotEmpty() && it != "null" }?.let { sb.append(" 종료사유=$it") }
        if (c.optString("status") != "completed") return sb.append(" · ").append(AiCallRecord.status(c.optString("status"))).toString()
        runCatching { summary(ctx, id) }.getOrNull()?.let { s ->
            if (s.optString("status") == "completed") sb.append("\n요약: ").append(s.optJSONObject("resultJson")?.toString()?.take(1500))
            else sb.append("\n요약: ").append(s.optString("status"))
        }
        runCatching { transcript(ctx, id) }.getOrNull()?.let { t ->
            val seg = t.optJSONArray("segments")
            if (t.optString("status") == "completed" && seg != null) {
                sb.append("\n받아쓰기:")
                for (i in 0 until minOf(seg.length(), 60)) seg.getJSONObject(i).let { sb.append("\n").append(it.optString("speaker")).append(": ").append(it.optString("text")) }
            } else sb.append("\n받아쓰기: ").append(t.optString("status"))
        }
        return sb.toString().take(6000)
    }

    /**
     * 통화가 끝날 때까지 지켜보다가(최대 15분) 끝나면 받아쓰기·요약을 받아 바로 대화창과 알림으로 결과를 알린다.
     * 안 받음·통화 중·실패도 알린다.
     */
    fun watch(ctx: Context, id: String, who: String, goal: String) {
        if (id.isBlank()) return
        Thread {
            val end = System.currentTimeMillis() + 15 * 60_000
            var c = JSONObject()
            while (System.currentTimeMillis() < end) {
                Thread.sleep(5000)
                c = runCatching { getCall(ctx, id) }.getOrNull() ?: continue
                if (c.optString("status") !in setOf("queued", "ringing", "in-progress", "initiated")) break
            }
            val st = c.optString("status"); val sec = c.optInt("duration")
            val head = when (st) {
                "completed" -> ctx.tr(R.string.b_at_done, who, sec)
                "no-answer" -> ctx.tr(R.string.b_at_noanswer, who)
                "busy" -> ctx.tr(R.string.b_at_busy, who)
                "failed", "canceled" -> ctx.tr(R.string.b_at_failed, who, c.optString("hangupCause").ifEmpty { st })
                else -> ctx.tr(R.string.b_at_state, who, st)
            }
            val body = StringBuilder(head).append("\n").append(ctx.tr(R.string.b_at_goal, goal))
            if (st == "completed" && sec > 0) {
                // 받아쓰기·요약은 통화 뒤 몇 초~1분 걸린다
                var lines = ""; var summary = ""
                for (k in 0 until 12) {
                    val t = runCatching { transcript(ctx, id) }.getOrNull()
                    if (t?.optString("status") == "completed") {
                        val seg = t.optJSONArray("segments") ?: org.json.JSONArray()
                        lines = (0 until minOf(seg.length(), 20)).joinToString("\n") { j -> seg.getJSONObject(j).let { s ->
                            (if (s.optString("speaker") == "speaker_0") "🤖 AI: " else ctx.tr(R.string.b_at_them) + " ") + s.optString("text") } }
                        break
                    }
                    Thread.sleep(5000)
                }
                runCatching { summary(ctx, id) }.getOrNull()?.optJSONObject("resultJson")?.let { r -> summary = r.optString("coreSummary") }
                if (summary.isNotBlank()) body.append("\n").append(ctx.tr(R.string.b_at_summary, summary))
                if (lines.isNotBlank()) body.append("\n\n").append(lines.take(1500))
            }
            com.kekestudio.kimchi.friends.FriendHub.postToChat(ctx, body.toString())
            notifyInboundStyle(ctx, head, body.toString())
        }.start()
    }

    private fun notifyInboundStyle(ctx: Context, title: String, text: String) {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(android.app.NotificationChannel("aitel_out", ctx.tr(R.string.b_ch_aitel_out), android.app.NotificationManager.IMPORTANCE_DEFAULT))
        val pi = android.app.PendingIntent.getActivity(ctx, 12, com.kekestudio.kimchi.Trusted.main(ctx), android.app.PendingIntent.FLAG_IMMUTABLE)
        runCatching { nm.notify((System.currentTimeMillis() % 100000).toInt(), androidx.core.app.NotificationCompat.Builder(ctx, "aitel_out")
            .setSmallIcon(android.R.drawable.sym_call_outgoing).setContentTitle(title).setContentText(text.take(120))
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(text.take(1000))).setContentIntent(pi).setAutoCancel(true).build()) }
    }

    // ---- 받은 전화(수신): 070 으로 걸려 온 전화를 AI 가 받고, 김치가 주기적으로 확인해 알린다 ----
    fun recentCalls(ctx: Context, n: Int = 10): JSONArray =
        http(ctx, "GET", acct(ctx) + "/calls?limit=$n").optJSONArray("data") ?: JSONArray()

    /** 새로 끝난 '걸려 온 전화'를 찾아 요약을 받아 알림. 알린 건 다시 안 알림 */
    fun checkInbound(ctx: Context): Int {
        if (!configured(ctx)) return 0
        runCatching { CallGuideSync.push(ctx) }   // 바쁨/한가가 바뀌었으면 지침 다시 넣기(같으면 네트워크 안 씀)
        val seen = sp(ctx).getStringSet("aitel_seen_in", emptySet())!!.toMutableSet()
        var n = 0
        val a = runCatching { recentCalls(ctx, 10) }.getOrNull() ?: return 0
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i)
            val id = c.optString("callId")
            if (c.optString("direction") != "inbound" || c.optString("status") != "completed" || id in seen) continue
            seen.add(id); n++
            val sum = runCatching { summary(ctx, id) }.getOrNull()?.optJSONObject("resultJson")
                ?.let { r -> r.optString("coreSummary").ifEmpty { r.toString().take(200) } }.orEmpty()
            val seg = runCatching { transcript(ctx, id) }.getOrNull()?.optJSONArray("segments") ?: JSONArray()
            val lines = (0 until minOf(seg.length(), 60)).map { seg.getJSONObject(it) }
                .map { (it.optString("speaker") == "speaker_0") to it.optString("text") }
            handleInbound(ctx, c.optString("from"), c.optInt("duration"), sum, lines)
        }
        sp(ctx).edit().putStringSet("aitel_seen_in", seen.toList().takeLast(200).toSet()).apply()
        return n
    }

    /** 받은 통화 하나: 상황 분류·기록(CallLearn) → 알림·대화창. 가족·지정 번호의 급한 일은 높은 알림. 시험 통로도 이걸 부른다 */
    fun handleInbound(ctx: Context, from: String, sec: Int, summary: String, lines: List<Pair<Boolean, String>>): CallLearn.Call {
        val text = summary.ifBlank { lines.take(8).joinToString(" / ") { it.second }.take(240) }.ifBlank { ctx.tr(R.string.b_at_sum_wait) }
        val all = summary + "\n" + lines.joinToString("\n") { it.second }
        val k = CallLearn.record(ctx, from, all, lines)
        val tag = CallLearn.kindLabel(ctx, k.kind)
        val hot = k.kind == "family" && k.urgent
        val head = ctx.tr(if (hot) R.string.b_at_in_urgent else R.string.b_at_in, from, sec, tag)
        val more = buildString {
            if (k.unanswered != null) append("\n").append(ctx.tr(R.string.b_at_unanswered, k.unanswered))
            if (k.kind == "sales") append("\n").append(ctx.tr(R.string.b_at_spam_hint, from))
        }
        notifyInbound(ctx, head, text + more, hot)
        // 예약 모드: 통화에서 정한 예약을 장부에 적는다
        if (Shop.callOn(ctx)) runCatching { Shop.onCall(ctx, from, summary, lines) }
        // 대화창에는 요약만이 아니라 실제로 주고받은 말도 남긴다(2026-11-20 사용자 "뭐라고 했는지 히스토리가 없어")
        val talk = lines.filter { it.second.isNotBlank() }.take(14).joinToString("\n") { (if (it.first) "AI  " else "상대  ") + it.second.take(160) }
        com.kekestudio.kimchi.friends.FriendHub.postToChat(ctx, "$head\n$text$more" + if (talk.isNotEmpty() && summary.isNotBlank()) "\n\n$talk" else "")
        return k
    }

    private fun notifyInbound(ctx: Context, title: String, text: String, hot: Boolean = false) {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        val ch = if (hot) "aitel_in_urgent" else "aitel_in"
        nm.createNotificationChannel(android.app.NotificationChannel(ch, ctx.tr(if (hot) R.string.b_ch_aitel_urgent else R.string.b_ch_aitel_in),
            if (hot) android.app.NotificationManager.IMPORTANCE_HIGH else android.app.NotificationManager.IMPORTANCE_DEFAULT))
        val pi = android.app.PendingIntent.getActivity(ctx, 11, com.kekestudio.kimchi.Trusted.main(ctx), android.app.PendingIntent.FLAG_IMMUTABLE)
        runCatching { nm.notify((System.currentTimeMillis() % 100000).toInt(), androidx.core.app.NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(android.R.drawable.sym_call_incoming).setContentTitle(title)
            .setPriority(if (hot) androidx.core.app.NotificationCompat.PRIORITY_HIGH else androidx.core.app.NotificationCompat.PRIORITY_DEFAULT)
            .setContentText(text).setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi).setAutoCancel(true).build()) }
    }

    fun scheduleInbound(ctx: Context) {
        if (!configured(ctx)) return
        androidx.work.WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("aitel_inbound", androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            androidx.work.PeriodicWorkRequestBuilder<AiTelInboundWorker>(15, java.util.concurrent.TimeUnit.MINUTES).build())
    }
}

class AiTelInboundWorker(ctx: Context, p: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result { runCatching { AiTel.checkInbound(applicationContext) }; return Result.success() }
}
