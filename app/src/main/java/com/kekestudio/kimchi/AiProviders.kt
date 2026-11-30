package com.kekestudio.kimchi

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * AI 고르기: GPT(기본, Responses API) · 제미나이 · 클로드 · 딥시크.
 * 김치의 일 처리(도구 호출 반복)는 Responses 형식으로 돌고, 여기서 각 회사 형식으로 바꿔 부른 뒤 다시 Responses 형식으로 돌려준다.
 * 키는 사용자가 넣은 것만, 폰 금고(SecureBox)에만. 우리 서버 없음.
 */
object AiProviders {
    data class P(val id: String, val labelKo: String, val defModel: String, val keyHint: String, val keyUrl: String, val logo: Int) {
        val label: String get() = Browser.appCtx?.let { if (Lang.code(it) == "ko") labelKo else EN[id] } ?: labelKo
    }
    val ALL = listOf(
        P("openai", "GPT", "", "", "", R.drawable.ai_gpt),
        P("gemini", "제미나이", "gemini-4-hydrogen", "AIza…", "https://aistudio.google.com/apikey", R.drawable.ai_gemini),
        P("claude", "클로드", "claude-sonnet-5-5", "sk-ant-…", "https://console.anthropic.com/settings/keys", R.drawable.ai_claude),
        P("deepseek", "딥시크", "deepseek-flash", "sk-…", "https://platform.deepseek.com/api_keys", R.drawable.ai_deepseek),
        // LG AI연구원 K-EXAONE 2.5(2026-11-09 무료 공개, OpenAI 호환, 글만·초당 1회). 키는 https://docs.exaone.ai 에서
        P("exaone", "엑사원", "k-exaone_v2.5", "API key", "https://docs.exaone.ai/ko/docs/overview", R.drawable.ai_exaone),
    )

    /** 이름: 한국어 화면은 한국어 이름, 그 밖에는 원래 이름(Browser.appCtx 로 앱 언어를 본다) */
    internal val EN = mapOf("openai" to "GPT", "gemini" to "Gemini", "claude" to "Claude", "deepseek" to "DeepSeek", "exaone" to "EXAONE")

    /**
     * 받은 모델 목록에서 가장 최신 모델 고르기.
     * 제미나이: 버전 숫자가 가장 큰 gemini-N(-pro|-flash), 같은 버전이면 pro. 클로드: 목록 맨 앞(최신순)에서 opus/sonnet. 딥시크: deepseek-chat(늘 최신 V 버전)
     */
    fun latest(id: String, list: List<String>): String? {
        if (list.isEmpty()) return null
        return when (id) {
            "gemini" -> {
                // 미리보기(-preview)도 최신이면 포함. lite·tts·live·image 같은 변형은 뺀다
                // 제미나이 4 부터 이름이 원소(hydrogen·carbon·neon·argon). 비서는 빠른 답이 먼저라 hydrogen 을 앞에(2026-11-22 실측 2초)
                val re = Regex("^gemini-(\\d+(?:\\.\\d+)?)-(hydrogen|pro|flash|carbon|neon|argon)(?:-preview|-latest)?$")
                val rank = mapOf("hydrogen" to 5, "pro" to 4, "flash" to 3, "carbon" to 2, "neon" to 1, "argon" to 0)
                list.mapNotNull { m -> re.find(m)?.let { Triple(m, it.groupValues[1].toDouble(), rank[it.groupValues[2]] ?: 0) } }
                    .sortedWith(compareByDescending<Triple<String, Double, Int>> { it.second }.thenByDescending { it.third }).firstOrNull()?.first
            }
            "claude" -> list.firstOrNull { it.contains("sonnet") || it.contains("opus") } ?: list.first()
            // V4 부터 deepseek-flash(사진도 봄·도구)·deepseek-v4-pro(글만). 비서는 사진을 봐야 해서 flash 를 먼저
            "deepseek" -> list.firstOrNull { it.contains("flash") } ?: list.firstOrNull { it == "deepseek-chat" } ?: list.first()
            else -> null
        }
    }
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    /** 고른 적 없으면: ChatGPT 로그인·키가 있으면 GPT, 아니면 무료 엑사원(2026-11-16 기본) */
    fun current(ctx: Context): String = sp(ctx).getString("ai_provider", null)
        ?: if (com.kekestudio.kimchi.Prefs.run { ctx.oauthLoggedIn || ctx.gptKey.isNotEmpty() }) "openai" else "exaone"
    /** 키가 맞는지 짧게 한 번 불러 본다(온보딩) */
    fun check(ctx: Context, id: String, key: String): Boolean = runCatching {
        if (id != "exaone") return models(ctx, id).isNotEmpty()
        val body = JSONObject().put("model", "k-exaone_v2.5").put("max_tokens", 16).put("reasoning_effort", "low")
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "hi")))
        exec(Request.Builder().url("https://api.exaone.ai/v1/chat/completions").addHeader("Authorization", "Bearer $key").post(body.toString().toRequestBody(JSON)).build())
        true
    }.getOrDefault(false)
    fun setCurrent(ctx: Context, id: String) = sp(ctx).edit().putString("ai_provider", id).apply()
    /** 지금 고른 AI 가 쓸 수 있게 연결돼 있는가(GPT: ChatGPT 로그인이나 키, 나머지: 키). 연결 전에는 부탁을 돌리지 않고 연결부터 안내한다 */
    fun connected(ctx: Context): Boolean = current(ctx).let { id ->
        if (id == "openai") com.kekestudio.kimchi.Prefs.run { ctx.oauthLoggedIn || ctx.gptKey.isNotEmpty() } else key(ctx, id).isNotEmpty() }
    fun key(ctx: Context, id: String) = SecureBox.get(ctx, "key_$id")
    fun setKey(ctx: Context, id: String, v: String) = SecureBox.put(ctx, "key_$id", v)
    fun model(ctx: Context, id: String) = sp(ctx).getString("model_$id", null)?.takeIf { it.isNotBlank() } ?: ALL.first { it.id == id }.defModel
    fun setModel(ctx: Context, id: String, v: String) = sp(ctx).edit().putString("model_$id", v).apply()
    /** 사용자가 목록에서 직접 고른 모델이면 자동으로 바꾸지 않는다 */
    fun setManual(ctx: Context, id: String, on: Boolean) = sp(ctx).edit().putBoolean("model_manual_$id", on).apply()
    fun isManual(ctx: Context, id: String) = sp(ctx).getBoolean("model_manual_$id", false)

    /** 하루 한 번: 직접 고른 게 아니면 그 회사의 최신 모델로 올린다(앱 시작 때 뒤에서) */
    fun autoUpdate(ctx: Context) {
        val id = current(ctx); if (id == "openai" || key(ctx, id).isEmpty() || isManual(ctx, id)) return
        val last = sp(ctx).getLong("model_check_$id", 0L)
        if (System.currentTimeMillis() - last < 24 * 3600_000L) return
        val l = models(ctx, id); if (l.isEmpty()) return
        sp(ctx).edit().putLong("model_check_$id", System.currentTimeMillis()).apply()
        latest(id, l)?.let { if (it != model(ctx, id)) setModel(ctx, id, it) }
    }
    /** 드롭다운용: 최신이 위로(버전 숫자 큰 순), 채팅에 못 쓰는 모델(그림·음성·임베딩)은 뺌 */
    /** 목록을 못 받았을 때도 고를 수 있는 기본 모델(최신이 위) */
    fun defaults(id: String): List<String> = when (id) {
        "claude" -> listOf("claude-fable-5-2", "claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5")
        "exaone" -> listOf("k-exaone_v2.5")
        // 키를 넣기 전에도 고를 수 있게(2026-11-22 공식 문서 기준). 키를 넣으면 실제 목록을 받아 최신순으로 바꾼다
        "gemini" -> listOf("gemini-4-hydrogen", "gemini-4-carbon", "gemini-4-neon", "gemini-4-argon", "gemini-3.8-flash", "gemini-3.1-pro-preview")
        "deepseek" -> listOf("deepseek-flash", "deepseek-v4-pro")
        else -> emptyList()
    }

    fun sortedModels(id: String, list: List<String>): List<String> {
        // 대화·도구에 못 쓰는 모델(그림·음성·실시간·받아쓰기·로봇·컴퓨터 조작·Interactions 전용)은 뺀다
        val bad = Regex("embed|lyria|genie|antigravity|deep-research|image|imagen|tts|audio|veo|vision-only|aqa|learnlm|gemma|moderation|reasoner-old|live|transcribe|translate|robotics|computer-use|omni|nano-banana|decision|customtools", RegexOption.IGNORE_CASE)
        val ok = list.filter { !bad.containsMatchIn(it) }.distinct()
        // 버전은 이름 앞쪽 숫자만(뒤의 날짜 10-2025 같은 걸 버전으로 읽지 않게)
        fun ver(m: String) = Regex("^[a-z]+-(\\d+(?:\\.\\d+)?)").find(m)?.groupValues?.get(1)?.toDoubleOrNull()
            ?: Regex("(\\d+(?:\\.\\d+)?)").find(m)?.value?.toDoubleOrNull()?.takeIf { it < 100 } ?: 0.0
        return when (id) {
            "claude" -> ok   // API 가 최신순으로 준다
            else -> ok.sortedWith(compareByDescending<String> { ver(it) }.thenBy { if (it.contains("hydrogen")) 0 else if (it.contains("pro")) 1 else if (it.contains("flash")) 2 else 3 }.thenBy { it.length })
        }
    }

    fun label(ctx: Context) = ALL.first { it.id == current(ctx) }.label + (if (current(ctx) != "openai") " · ${model(ctx, current(ctx))}" else "")

    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(180, TimeUnit.SECONDS).build()
    private val JSON = "application/json".toMediaType()

    /** Responses 형식(instructions·input·tools)으로 받아 → 고른 회사 호출 → Responses 형식 output 항목 */
    fun call(ctx: Context, instructions: String, input: JSONArray, tools: JSONArray?): JSONArray {
        val id = current(ctx)
        val k = key(ctx, id).ifEmpty { error("설정에서 ${ALL.first { it.id == id }.label} API 키를 넣어 주세요") }
        return try { if (id == "claude") claude(k, model(ctx, id), instructions, input, tools)
            else chat(id, k, model(ctx, id), instructions, input, tools) }
        catch (e: Exception) {
            // 엑사원 키는 한 달이면 만료 → '잘못된 키'면 다음에 앱을 열 때 자동으로 새로 받는다(ExaoneSetup.renew)
            if (id == "exaone" && (e.message.orEmpty().contains("401") || e.message.orEmpty().contains("invalid api key", true))) ExaoneSetup.markExpired(ctx)
            // 엑사원(무료)이 붐벼서 끝내 못 받았고 다른 AI 키가 연결돼 있으면, 이번 부탁만 그쪽으로 넘긴다(2026-11-26 사용자 "429 … 자주 뜨는 것 같아요")
            if (id == "exaone" && busy(e.message.orEmpty())) {
                listOf("gemini", "claude", "deepseek").firstOrNull { key(ctx, it).isNotEmpty() }?.let { alt ->
                    android.util.Log.i("KB", "exaone busy -> $alt")
                    return if (alt == "claude") claude(key(ctx, alt), model(ctx, alt), instructions, input, tools) else chat(alt, key(ctx, alt), model(ctx, alt), instructions, input, tools)
                }
            }
            throw e
        }
    }

    // ---------- OpenAI 호환 Chat Completions (제미나이·딥시크) ----------
    private fun chat(id: String, key: String, model: String, instructions: String, input: JSONArray, tools: JSONArray?): JSONArray {
        val url = when (id) {
            "gemini" -> "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
            "exaone" -> "https://api.exaone.ai/v1/chat/completions"
            else -> "https://api.deepseek.com/chat/completions"
        }
        // 딥시크는 flash(V4.1)만 사진을 본다
        val images = id != "exaone" && (id != "deepseek" || model.contains("flash"))
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", instructions))
        var pendingCalls: JSONArray? = null
        var pendingReason: String? = null
        // 딥시크 V4 생각 모드: 받은 reasoning_content 를 도구 호출 메시지에 그대로 돌려줘야 한다(안 주면 400)
        fun flush() {
            pendingCalls?.let {
                // 같은 응답에서 온 글(바로 앞 assistant 글 메시지)과 도구 호출은 한 메시지로 합친다(딥시크는 나뉘면 400)
                val last = if (msgs.length() > 0) msgs.getJSONObject(msgs.length() - 1) else null
                val m = if (last != null && last.optString("role") == "assistant" && !last.has("tool_calls")) last
                    else JSONObject().put("role", "assistant").put("content", JSONObject.NULL).also { n -> msgs.put(n) }
                m.put("tool_calls", it)
                pendingReason?.let { r -> m.put("reasoning_content", r) }
            }
            pendingCalls = null; pendingReason = null
        }
        for (i in 0 until input.length()) {
            val it = input.getJSONObject(i)
            when {
                it.optString("type") == "function_call" -> {
                    val pc = pendingCalls ?: JSONArray().also { a -> pendingCalls = a }
                    // 제미나이 3 은 받은 tool_call(생각 서명 extra_content 포함)을 그대로 돌려받아야 한다
                    val raw = it.optJSONObject("raw_call")
                    it.optString("reasoning").takeIf { r -> r.isNotEmpty() }?.let { r -> pendingReason = r }
                    pc.put(raw ?: JSONObject().put("id", it.optString("call_id")).put("type", "function")
                        .put("function", JSONObject().put("name", it.optString("name")).put("arguments", it.optString("arguments", "{}"))))
                }
                it.optString("type") == "function_call_output" -> { flush(); msgs.put(JSONObject().put("role", "tool").put("tool_call_id", it.optString("call_id")).put("content", it.optString("output"))) }
                it.has("role") -> {
                    flush()
                    val role = if (it.optString("role") == "assistant") "assistant" else "user"
                    val parts = it.optJSONArray("content") ?: JSONArray()
                    val text = StringBuilder(); val imgs = JSONArray()
                    for (k in 0 until parts.length()) {
                        val p = parts.optJSONObject(k) ?: continue
                        when (p.optString("type")) {
                            "input_image" -> if (images && role == "user") imgs.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", p.optString("image_url"))))
                                else text.append("[사진은 이 AI 가 볼 수 없음]")
                            else -> text.append(p.optString("text"))
                        }
                    }
                    if (imgs.length() > 0) {
                        val c = JSONArray().put(JSONObject().put("type", "text").put("text", text.toString().ifEmpty { "(사진)" }))
                        for (k in 0 until imgs.length()) c.put(imgs.get(k))
                        msgs.put(JSONObject().put("role", role).put("content", c))
                    } else if (text.isNotEmpty()) msgs.put(JSONObject().put("role", role).put("content", text.toString()))
                }
            }
        }
        flush()
        val body = JSONObject().put("model", model).put("messages", msgs)
        val t = chatTools(tools); if (t.length() > 0) body.put("tools", t).put("tool_choice", "auto")
        // 엑사원은 늘 생각부터 한다: 비서 답은 빠르게(low), 이전 생각은 도구 호출 사이에 남긴다(문서 권장)
        if (id == "exaone") body.put("reasoning_effort", "low").put("chat_template_kwargs", JSONObject().put("preserve_thinking", true))
        val req = Request.Builder().url(url).addHeader("Authorization", "Bearer $key").post(body.toString().toRequestBody(JSON)).build()
        if (BuildConfig.DEBUG) android.util.Log.i("KB", "chat msgs " + (0 until msgs.length()).joinToString(" | ") { k -> msgs.getJSONObject(k).let { m -> m.optString("role") + (if (m.has("tool_calls")) "+calls" else "") + (if (m.has("reasoning_content")) "+R" else "") } })
        val o = exec(req)
        val msg = o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message") ?: error("빈 응답")
        val out = JSONArray()
        msg.optString("content").trim().takeIf { it.isNotBlank() && it != "null" }?.let { out.put(textItem(it)) }
        val tc = msg.optJSONArray("tool_calls") ?: JSONArray()
        val reason = msg.optString("reasoning_content").takeIf { it.isNotBlank() && it != "null" }
        for (i in 0 until tc.length()) {
            val c = tc.getJSONObject(i); val fn = c.optJSONObject("function") ?: continue
            val cid = c.optString("id").ifEmpty { "call_$i" }
            if (c.optString("id").isEmpty()) c.put("id", cid)
            out.put(JSONObject().put("type", "function_call").put("call_id", cid)
                .put("name", fn.optString("name")).put("arguments", fn.optString("arguments", "{}").ifEmpty { "{}" }).put("raw_call", c)
                .apply { if (i == 0 && reason != null) put("reasoning", reason) })
        }
        return out
    }

    private fun chatTools(tools: JSONArray?): JSONArray {
        val out = JSONArray(); tools ?: return out
        for (i in 0 until tools.length()) {
            val t = tools.getJSONObject(i); if (t.optString("type") != "function") continue
            out.put(JSONObject().put("type", "function").put("function", JSONObject().put("name", t.optString("name"))
                .put("description", t.optString("description")).put("parameters", t.optJSONObject("parameters") ?: JSONObject().put("type", "object"))))
        }
        return out
    }

    // ---------- 클로드(Anthropic Messages API) ----------
    private fun claude(key: String, model: String, instructions: String, input: JSONArray, tools: JSONArray?): JSONArray {
        val msgs = JSONArray()
        fun add(role: String, block: JSONObject) {
            val last = if (msgs.length() > 0) msgs.getJSONObject(msgs.length() - 1) else null
            if (last != null && last.optString("role") == role) last.getJSONArray("content").put(block)
            else msgs.put(JSONObject().put("role", role).put("content", JSONArray().put(block)))
        }
        for (i in 0 until input.length()) {
            val it = input.getJSONObject(i)
            when {
                it.optString("type") == "function_call" -> add("assistant", JSONObject().put("type", "tool_use").put("id", it.optString("call_id"))
                    .put("name", it.optString("name")).put("input", runCatching { JSONObject(it.optString("arguments", "{}")) }.getOrDefault(JSONObject())))
                it.optString("type") == "function_call_output" -> add("user", JSONObject().put("type", "tool_result").put("tool_use_id", it.optString("call_id")).put("content", it.optString("output")))
                it.has("role") -> {
                    val role = if (it.optString("role") == "assistant") "assistant" else "user"
                    val parts = it.optJSONArray("content") ?: JSONArray()
                    for (k in 0 until parts.length()) {
                        val p = parts.optJSONObject(k) ?: continue
                        if (p.optString("type") == "input_image" && role == "user") {
                            val u = p.optString("image_url")
                            val m = Regex("^data:(image/[a-z+]+);base64,(.*)$", RegexOption.DOT_MATCHES_ALL).find(u)
                            if (m != null) add(role, JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64").put("media_type", m.groupValues[1]).put("data", m.groupValues[2])))
                        } else p.optString("text").takeIf { t -> t.isNotBlank() }?.let { t -> add(role, JSONObject().put("type", "text").put("text", t)) }
                    }
                }
            }
        }
        // 첫 메시지는 user 여야 한다
        if (msgs.length() == 0 || msgs.getJSONObject(0).optString("role") != "user")
            { val a = JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "(이어서)")))); for (i in 0 until msgs.length()) a.put(msgs.get(i)); return claudeSend(key, model, instructions, a, tools) }
        return claudeSend(key, model, instructions, msgs, tools)
    }

    private fun claudeSend(key: String, model: String, instructions: String, msgs: JSONArray, tools: JSONArray?): JSONArray {
        val body = JSONObject().put("model", model).put("max_tokens", 4096).put("system", instructions).put("messages", msgs)
        val t = JSONArray()
        if (tools != null) for (i in 0 until tools.length()) {
            val x = tools.getJSONObject(i); if (x.optString("type") != "function") continue
            t.put(JSONObject().put("name", x.optString("name")).put("description", x.optString("description").take(1024))
                .put("input_schema", x.optJSONObject("parameters") ?: JSONObject().put("type", "object")))
        }
        if (t.length() > 0) body.put("tools", t)
        val req = Request.Builder().url("https://api.anthropic.com/v1/messages")
            .addHeader("x-api-key", key).addHeader("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody(JSON)).build()
        val o = exec(req)
        val out = JSONArray(); val c = o.optJSONArray("content") ?: JSONArray(); val text = StringBuilder()
        for (i in 0 until c.length()) {
            val b = c.getJSONObject(i)
            when (b.optString("type")) {
                "text" -> text.append(b.optString("text"))
                "tool_use" -> out.put(JSONObject().put("type", "function_call").put("call_id", b.optString("id")).put("name", b.optString("name"))
                    .put("arguments", (b.optJSONObject("input") ?: JSONObject()).toString()))
            }
        }
        if (text.isNotBlank()) { val a = JSONArray().put(textItem(text.toString())); for (i in 0 until out.length()) a.put(out.get(i)); return a }
        return out
    }

    private fun textItem(t: String) = JSONObject().put("type", "message").put("role", "assistant")
        .put("content", JSONArray().put(JSONObject().put("type", "output_text").put("text", t)))

    /** AI 서버가 붐빈다는 오류인가(429·too many concurrent requests·service is busy) */
    fun busy(msg: String) = msg.contains("429") || msg.contains("too many concurrent", true) || msg.contains("service is busy", true)

    /** 엑사원은 같은 키로 동시에 부르면 429(too many concurrent requests)를 낸다 → 앱 안의 호출(대화·예약 작업·요약)을 한 번에 하나씩 줄 세운다(2026-11-18 전수 시험) */
    private val exaoneGate = java.util.concurrent.Semaphore(1, true)
    private fun exec(req: Request, tries: Int = 0): JSONObject {
        if (tries > 0 || req.url.host != "api.exaone.ai") return exec0(req, tries)
        // 앞 호출이 멈춰 있어도 20초만 기다리고 간다(2026-11-18: 끊긴 호출 하나가 다음 요청을 4분 붙잡음)
        val got = exaoneGate.tryAcquire(20, TimeUnit.SECONDS)
        try { return exec0(req, 0) } finally { if (got) exaoneGate.release() }
    }
    private fun exec0(req: Request, tries: Int = 0): JSONObject = http.newCall(req).execute().use { r ->
        val s = r.body?.string().orEmpty()
        // 호출 한도(엑사원 초당 1회 등): 기다리라는 시간이 짧으면 기다렸다 다시
        // 서버가 바쁘다(too many concurrent requests)고 하면 1.5→3→6→10초로 늘려 가며 다섯 번까지(2026-11-18 전수 시험: 1초만 기다리다 오류 답)
        // 2026-11-26: 엑사원 무료 서버 전체가 붐빌 때(too many concurrent requests(600)) 30초로는 모자라 오류가 자주 떴다 → 일곱 번(약 50초)까지,
        // 여러 폰이 같은 박자로 다시 몰리지 않게 기다리는 시간을 조금씩 흩는다
        if (r.code == 429 && tries < 7) {
            val wait = (r.header("retry-after-ms")?.toLongOrNull() ?: r.header("retry-after")?.toLongOrNull()?.times(1000) ?: minOf(10_000L, 1500L shl tries))
            if (wait <= 10_000) { Thread.sleep(wait + (100..900).random()); return exec0(req, tries + 1) }
        }
        if (!r.isSuccessful) {
            val m = runCatching { JSONObject(s).let { o -> o.optJSONObject("error")?.optString("message") ?: o.optString("message") } }.getOrNull() ?: s.take(160)
            error("응답 ${r.code}: ${m.take(160)}")
        }
        JSONObject(s)
    }

    /** 키가 맞는지·쓸 수 있는 모델 목록(설정 화면) */
    fun models(ctx: Context, id: String): List<String> = runCatching {
        val k = key(ctx, id); if (k.isEmpty()) return emptyList()
        val req = when (id) {
            "gemini" -> Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/openai/models").addHeader("Authorization", "Bearer $k").get().build()
            "claude" -> Request.Builder().url("https://api.anthropic.com/v1/models?limit=50").addHeader("x-api-key", k).addHeader("anthropic-version", "2023-06-01").get().build()
            "deepseek" -> Request.Builder().url("https://api.deepseek.com/models").addHeader("Authorization", "Bearer $k").get().build()
            "exaone" -> return listOf("k-exaone_v2.5")
            else -> return emptyList()
        }
        val a = exec(req).optJSONArray("data") ?: JSONArray()
        (0 until a.length()).map { a.getJSONObject(it).optString("id").removePrefix("models/") }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())
}
