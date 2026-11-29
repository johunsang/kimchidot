package com.kekestudio.kimchi.meeting

import android.content.Context
import android.util.Base64
import com.kekestudio.kimchi.AiProviders
import com.kekestudio.kimchi.Prefs.gptKey
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 녹음 회의록: 녹음 파일 → 말한 사람(화자)별로 나눈 받아쓰기.
 * 받아쓰기는 사용자 자기 키로 직접 부른다(우리 서버 없음):
 *  1) OpenAI API 키가 있으면 gpt-4o-transcribe-diarize(diarized_json, 화자 A·B·C…)
 *  2) 없고 제미나이 키가 있으면 제미나이가 소리를 듣고 화자를 나눠 JSON 으로
 * 화자 이름은 사용자가 화면에서 붙인다(A → 김부장).
 */
object MeetingNotes {
    data class Line(val sp: String, val start: Double, val end: Double, val text: String)
    data class Meeting(val id: String, val at: Long, val dur: Int, val title: String, val names: Map<String, String>, val lines: List<Line>, val engine: String = "", val minutes: String = "", val reportId: String = "")

    private val http = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(600, TimeUnit.SECONDS).writeTimeout(300, TimeUnit.SECONDS).build()
    const val OPENAI_MAX = 24L * 1024 * 1024
    const val GEMINI_MAX = 14L * 1024 * 1024   // 요청 20MB 안(base64 로 33% 커짐)

    // ---------- 보관 ----------
    fun dir(ctx: Context) = File(ctx.filesDir, "meetings").apply { mkdirs() }
    /** 녹음 파일(불러온 파일은 원래 확장자 그대로: m_<id>.mp3 등) */
    fun audio(ctx: Context, id: String): File = dir(ctx).listFiles { f -> f.name.startsWith("m_$id.") && !f.name.endsWith(".json") }?.firstOrNull() ?: File(dir(ctx), "m_$id.m4a")
    fun mimeOf(f: File) = when (f.extension.lowercase()) { "mp3", "mpeg" -> "audio/mpeg"; "wav" -> "audio/wav"; "ogg", "oga" -> "audio/ogg"; "webm" -> "audio/webm"; "flac" -> "audio/flac"; "aac" -> "audio/aac"; else -> "audio/mp4" }
    private fun file(ctx: Context, id: String) = File(dir(ctx), "m_$id.json")

    /** 녹음 도중 앱이 죽어 기록 없이 남은 녹음 파일도 목록에 올린다(다시 받아쓰기·삭제 가능) */
    fun adoptOrphans(ctx: Context, recording: String?) {
        dir(ctx).listFiles { f -> f.name.startsWith("m_") && !f.name.endsWith(".json") }.orEmpty().forEach { f ->
            val id = f.name.removePrefix("m_").substringBefore('.')
            if (id != recording && !file(ctx, id).exists() && id.toLongOrNull() != null && f.length() > 0)
                save(ctx, Meeting(id, id.toLong(), durOf(f), ctx.tr(R.string.mt_default_title, java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.US).format(java.util.Date(id.toLong()))), emptyMap(), emptyList()))
        }
    }

    fun durOf(f: File): Int = runCatching { android.media.MediaMetadataRetriever().run { setDataSource(f.absolutePath); val d = extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0; release(); (d / 1000).toInt() } }.getOrDefault(0)

    fun list(ctx: Context): List<Meeting> = dir(ctx).listFiles { f -> f.name.startsWith("m_") && f.name.endsWith(".json") }.orEmpty()
        .mapNotNull { runCatching { fromJson(JSONObject(it.readText())) }.getOrNull() }.sortedByDescending { it.at }

    fun get(ctx: Context, id: String): Meeting? = runCatching { fromJson(JSONObject(file(ctx, id).readText())) }.getOrNull()
    fun save(ctx: Context, m: Meeting) { file(ctx, m.id).writeText(toJson(m).toString()) }
    fun delete(ctx: Context, id: String) { get(ctx, id)?.let { com.kekestudio.kimchi.ReportStore.remove(ctx, it.reportId) }; file(ctx, id).delete(); audio(ctx, id).delete() }
    fun rename(ctx: Context, id: String, sp: String, name: String) {
        val m = get(ctx, id) ?: return
        save(ctx, m.copy(names = m.names.toMutableMap().apply { if (name.isBlank()) remove(sp) else put(sp, name.trim()) }))
    }

    fun toJson(m: Meeting): JSONObject = JSONObject().put("id", m.id).put("at", m.at).put("dur", m.dur).put("title", m.title).put("engine", m.engine).put("minutes", m.minutes).put("report", m.reportId)
        .put("names", JSONObject().apply { m.names.forEach { (k, v) -> put(k, v) } })
        .put("lines", JSONArray().apply { m.lines.forEach { put(JSONObject().put("sp", it.sp).put("s", it.start).put("e", it.end).put("t", it.text)) } })

    fun fromJson(o: JSONObject): Meeting {
        val n = o.optJSONObject("names") ?: JSONObject(); val a = o.optJSONArray("lines") ?: JSONArray()
        return Meeting(o.getString("id"), o.optLong("at"), o.optInt("dur"), o.optString("title"), n.keys().asSequence().associateWith { n.optString(it) },
            (0 until a.length()).map { a.getJSONObject(it).let { l -> Line(l.optString("sp"), l.optDouble("s", 0.0), l.optDouble("e", 0.0), l.optString("t")) } }, o.optString("engine"), o.optString("minutes"), o.optString("report"))
    }

    // ---------- 글 만들기(순수 함수, 단위 시험) ----------
    fun speakers(m: Meeting): List<String> = m.lines.map { it.sp }.distinct()
    fun nameOf(m: Meeting, sp: String, label: (String) -> String = { "화자 $it" }) = m.names[sp]?.takeIf { it.isNotBlank() } ?: label(sp)
    fun clock(sec: Double): String { val s = sec.toInt().coerceAtLeast(0); return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

    /** 같은 사람이 이어 말한 조각은 한 줄로 붙인다(사이 1.5초 이하) */
    fun merge(lines: List<Line>): List<Line> {
        val out = mutableListOf<Line>()
        for (l in lines) {
            val t = l.text.trim(); if (t.isEmpty()) continue
            val p = out.lastOrNull()
            if (p != null && p.sp == l.sp && l.start - p.end <= 1.5) out[out.size - 1] = p.copy(end = maxOf(p.end, l.end), text = p.text + " " + t)
            else out.add(l.copy(text = t))
        }
        return out
    }

    /** 처음 말한 순서대로 A, B, C… 로 다시 붙인다(엔진마다 이름이 달라서) */
    fun relabel(lines: List<Line>): List<Line> {
        val map = LinkedHashMap<String, String>()
        return lines.map { l -> l.copy(sp = map.getOrPut(l.sp.ifBlank { "?" }) { ('A' + map.size.coerceAtMost(25)).toString() }) }
    }

    fun transcript(m: Meeting, label: (String) -> String = { "화자 $it" }): String =
        m.lines.joinToString("\n") { "[${clock(it.start)}] ${nameOf(m, it.sp, label)}: ${it.text}" }

    /** 화자별 말한 시간(초)·줄 수 */
    fun share(m: Meeting): Map<String, Pair<Double, Int>> = speakers(m).associateWith { sp ->
        m.lines.filter { it.sp == sp }.let { l -> l.sumOf { (it.end - it.start).coerceAtLeast(0.0) } to l.size }
    }

    fun parseOpenAi(body: String): List<Line> {
        val seg = JSONObject(body).optJSONArray("segments") ?: JSONArray()
        return (0 until seg.length()).map { seg.getJSONObject(it) }.map { Line(it.optString("speaker"), it.optDouble("start", 0.0), it.optDouble("end", 0.0), it.optString("text")) }
    }

    /** 제미나이 답(JSON 배열, 앞뒤 ``` 가 붙을 수 있음). end 가 없으면 다음 줄 시작으로 */
    fun parseGemini(text: String): List<Line> {
        val s = text.substringAfter('[', "").substringBeforeLast(']', "")
        val a = runCatching { JSONArray("[$s]") }.getOrElse { return emptyList() }
        val raw = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map {
            Line(it.optString("speaker", it.optString("sp")), secOf(it.opt("start")), secOf(it.opt("end")), it.optString("text", it.optString("t")))
        }
        return raw.mapIndexed { i, l -> if (l.end > l.start) l else l.copy(end = raw.getOrNull(i + 1)?.start?.takeIf { it > l.start } ?: (l.start + 3)) }
    }

    /** 12.5 / "12.5" / "1:02" / "01:02:03" → 초 */
    fun secOf(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        is String -> if (v.contains(':')) v.split(':').fold(0.0) { acc, p -> acc * 60 + (p.trim().toDoubleOrNull() ?: 0.0) } else v.trim().toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    // ---------- 받아쓰기 ----------
    fun canTranscribe(ctx: Context) = ctx.gptKey.isNotEmpty() || AiProviders.key(ctx, "gemini").isNotEmpty()

    /** 받아쓰고 저장한다. 실패하면 사람이 읽을 이유를 던진다 */
    fun transcribe(ctx: Context, id: String, at: Long, dur: Int, title: String): Meeting {
        val f = audio(ctx, id)
        if (!f.exists() || f.length() < 1000) error(ctx.tr(R.string.mt_err_empty))
        val (lines, engine) = when {
            ctx.gptKey.isNotEmpty() && f.length() <= OPENAI_MAX -> viaOpenAi(ctx, f) to "openai"
            AiProviders.key(ctx, "gemini").isNotEmpty() && f.length() <= GEMINI_MAX -> viaGemini(ctx, f) to "gemini"
            !canTranscribe(ctx) -> error(ctx.tr(R.string.mt_err_key))
            else -> error(ctx.tr(R.string.mt_err_long))
        }
        val fixed = merge(relabel(lines.sortedBy { it.start }))
        if (fixed.isEmpty()) error(ctx.tr(R.string.mt_err_none))
        val old = get(ctx, id)
        return Meeting(id, at, dur, title, old?.names ?: emptyMap(), fixed, engine, old?.minutes.orEmpty(), old?.reportId.orEmpty()).also { save(ctx, it) }
    }

    /** 화자 이름을 붙인 받아쓰기로 회의록(요약·결정·할 일)을 만들어 저장하고 보관함에도 넣는다 */
    fun summarize(ctx: Context, id: String): Meeting {
        val m = get(ctx, id) ?: error(ctx.tr(R.string.mt_err_none))
        val label = { sp: String -> ctx.tr(R.string.mt_speaker, sp) }
        val date = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(m.at))
        val people = speakers(m).joinToString(", ") { nameOf(m, it, label) }
        val input = JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray().put(JSONObject().put("type", "input_text")
            .put("text", "회의: ${m.title}\n일시: $date (${clock(m.dur.toDouble())})\n참석(화자): $people\n\n받아쓰기:\n" + transcript(m, label).take(60000)))))
        val md = com.kekestudio.kimchi.Agent(ctx, com.kekestudio.kimchi.Store(ctx)).text(MINUTES_PROMPT + "\n쓰는 언어: " + com.kekestudio.kimchi.Lang.code(ctx), input).trim()
        if (md.isBlank()) error(ctx.tr(R.string.mt_err_sum))
        val full = md + "\n\n---\n\n## " + ctx.tr(R.string.mt_transcript) + "\n\n" + transcript(m, label)
        runCatching { com.kekestudio.kimchi.ReportStore.remove(ctx, m.reportId) }
        val rid = runCatching { com.kekestudio.kimchi.ReportStore.add(ctx, titleOf(md, m.title), full) }.getOrDefault("")
        return m.copy(minutes = md, reportId = rid).also { save(ctx, it) }
    }

    /** 회의록 첫 # 제목, 없으면 받은 제목 */
    /** 회의록 마크다운을 "## 제목" 구역으로 나눈다(제목 줄과 그 앞의 머리말은 뺀다) */
    fun sections(md: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, StringBuilder>>()
        md.lines().forEach { l ->
            if (l.startsWith("## ")) out.add(l.removePrefix("## ").trim() to StringBuilder())
            else if (out.isNotEmpty()) out.last().second.appendLine(l)
        }
        return out.map { it.first to it.second.toString().trim() }.filter { it.second.isNotEmpty() }
    }
    /** 제목이 맞는 구역의 항목(- 로 시작하는 줄) 수 */
    fun items(md: String, heading: Regex): Int = sections(md).filter { heading.containsMatchIn(it.first) }.sumOf { (_, body) -> body.lines().count { it.trim().startsWith("- ") } }
    val DECIDED = Regex("결정|Decision|決定|决定|決まった", RegexOption.IGNORE_CASE)
    val TODO = Regex("할 일|To-?do|Action|やること|ToDo|待办|待辦|タスク", RegexOption.IGNORE_CASE)

    fun titleOf(md: String, fallback: String) = md.lines().firstOrNull { it.startsWith("# ") }?.removePrefix("# ")?.trim()?.takeIf { it.isNotBlank() } ?: fallback

    /** 노션·복사용 마크다운(회의록 + 화자별 받아쓰기) */
    fun markdown(ctx: Context, m: Meeting, withTranscript: Boolean = true): String {
        val label = { sp: String -> ctx.tr(R.string.mt_speaker, sp) }
        val head = m.minutes.ifBlank { "# ${m.title}" }
        if (!withTranscript) return head
        return head + "\n\n---\n\n## " + ctx.tr(R.string.mt_transcript) + "\n\n" + m.lines.joinToString("\n") { "- **${nameOf(m, it.sp, label)}** (${clock(it.start)}) ${it.text}" }
    }

    // ---------- 노션 저장 설정 ----------
    /** mode: new 새 페이지 | under 이 페이지에 이어 쓰기(키 이름은 예전 그대로) | db 데이터베이스 새 행 */
    data class NotionCfg(val mode: String = "new", val url: String = "", val transcript: Boolean = true, val auto: Boolean = false)
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_meeting", Context.MODE_PRIVATE)
    fun notionCfg(ctx: Context) = sp(ctx).let { NotionCfg(it.getString("n_mode", "new")!!, it.getString("n_url", "")!!, it.getBoolean("n_tr", true), it.getBoolean("n_auto", false)) }
    fun saveNotionCfg(ctx: Context, c: NotionCfg) = sp(ctx).edit().putString("n_mode", c.mode).putString("n_url", c.url.trim()).putBoolean("n_tr", c.transcript).putBoolean("n_auto", c.auto).apply()
    /** 이미 노션에 저장했으면 그 주소(보관함 기록) */
    fun notionUrl(ctx: Context, m: Meeting): String {
        if (m.reportId.isBlank()) return ""
        val l = com.kekestudio.kimchi.ReportStore.list(ctx)
        for (i in 0 until l.length()) l.getJSONObject(i).let { if (it.optString("id") == m.reportId) return it.optString("notion") }
        return ""
    }
    fun looksNotion(url: String) = Regex("^https://([a-z0-9-]+\\.)?notion\\.(so|site|com)/", RegexOption.IGNORE_CASE).containsMatchIn(url.trim())

    private val MINUTES_PROMPT = """
        아래 회의 받아쓰기(화자별)로 회의록을 마크다운으로 쓴다. 지어내지 말고 받아쓰기에 있는 것만. 화자 이름은 받아쓰기에 적힌 그대로 쓰되,
        이름 없는 화자(화자 A 등)가 대화에서 이름으로 불렸으면 처음 한 번만 "화자 B(유나 씨로 보임)"처럼 덧붙인다.
        모양(제목 줄은 '쓰는 언어'로 바꿔 쓴다):
        # (회의 주제를 한 줄로)
        - 일시 · 참석
        ## 요약
        (3~5줄)
        ## 결정한 것
        - …
        ## 할 일
        - [ ] (누가) 무엇을 (언제까지, 말한 경우만)
        ## 주요 발언
        - **이름**: 요지
        ## 남은 질문
        - … (없으면 이 칸을 뺀다)
        받아쓰기 원문은 다시 붙이지 않는다. 앞뒤 인사말·설명 없이 회의록만.
    """.trimIndent()

    private fun viaOpenAi(ctx: Context, f: File): List<Line> {
        val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", "gpt-4o-transcribe-diarize").addFormDataPart("response_format", "diarized_json")
            .addFormDataPart("chunking_strategy", "auto")
            .addFormDataPart("file", "meeting." + f.extension.ifBlank { "m4a" }, f.asRequestBody(mimeOf(f).toMediaType())).build()
        val req = Request.Builder().url("https://api.openai.com/v1/audio/transcriptions").addHeader("Authorization", "Bearer ${ctx.gptKey}").post(mb).build()
        return http.newCall(req).execute().use { r ->
            val s = r.body?.string().orEmpty()
            if (!r.isSuccessful) error("OpenAI ${r.code} ${JSONObject(s.ifBlank { "{}" }).optJSONObject("error")?.optString("message")?.take(160) ?: s.take(160)}")
            parseOpenAi(s)
        }
    }

    private const val GEMINI_PROMPT = "Transcribe this meeting recording with speaker diarization. Tell speakers apart by voice and label them A, B, C… in order of first appearance. " +
        "Keep the original spoken language exactly (do not translate). Split at every change of speaker. " +
        "Answer ONLY a JSON array: [{\"speaker\":\"A\",\"start\":12.5,\"end\":15.0,\"text\":\"…\"}] with start/end in seconds from the beginning."

    private fun viaGemini(ctx: Context, f: File): List<Line> {
        val key = AiProviders.key(ctx, "gemini"); val model = AiProviders.model(ctx, "gemini")
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", mimeOf(f)).put("data", Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))))
            .put(JSONObject().put("text", GEMINI_PROMPT)))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0))
        val req = Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .addHeader("x-goog-api-key", key).post(body.toString().toRequestBody("application/json".toMediaType())).build()
        return http.newCall(req).execute().use { r ->
            val s = r.body?.string().orEmpty()
            if (!r.isSuccessful) error("Gemini ${r.code} ${s.take(160)}")
            val parts = JSONObject(s).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
            parseGemini((0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") })
        }
    }
}
