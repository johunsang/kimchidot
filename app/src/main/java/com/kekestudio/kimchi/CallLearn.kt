package com.kekestudio.kimchi

import android.content.Context
import com.kekestudio.kimchi.tools.spam.SpamCheck
import org.json.JSONArray
import org.json.JSONObject

/**
 * 통화 뒤 학습: AI 비서가 받은 통화를 상황별로 분류해 폰 안에 적고,
 * 같은 종류가 반복되거나 AI 가 답을 못 했으면 '지침 고칠까요?' 카드를 대화창에 띄운다.
 * 반영은 사용자가 카드의 '응'을 눌렀을 때만(accept). 자동 반영은 없다.
 * 기록은 폰 안(kimchi_prefs call_learn, 최근 100건)에만 두고, 상대 번호는 적지 않는다.
 */
object CallLearn {
    data class Call(val kind: String, val urgent: Boolean, val unanswered: String?, val at: Long, val sum: String)
    data class Suggest(val id: String, val title: String, val detail: String, val key: String, val name: String, val answer: String, val edit: Boolean)

    private val DELIVERY = listOf("택배", "배달", "배송", "기사님", "기사입니다", "문 앞", "문앞", "경비실", "퀵", "물건 도착", "음식 왔")
    private val BOOKING = listOf("예약", "병원", "의원", "치과", "한의원", "미용실", "네일", "진료", "내원", "방문 확인", "시술", "검진", "접수")
    private val SALES = SpamCheck.KINDS.filterKeys { it != "택배·배송" && it != "여론조사" }.values.flatten() +
        listOf("이벤트", "혜택", "무료 상담", "가입하시면", "특가", "당첨", "고객님께만")
    private val FAMILY = listOf("엄마", "아빠", "어머니", "아버지", "누나", "언니", "오빠", "형이", "동생", "아들", "딸", "여보", "할머니", "할아버지", "가족")
    private val URGENT = listOf("급해", "급한", "급하게", "빨리", "당장", "응급", "사고", "다쳤", "쓰러", "119", "위독", "큰일")
    /** AI 가 답을 못 했다는 표시 */
    private val CANT = listOf("확인해서 전해", "확인 후 전해", "확인하고 전해", "모르겠", "알 수 없", "답변드리기 어렵", "말씀드리기 어렵", "알려 드릴 수 없", "알려드릴 수 없", "제가 판단하기")

    /** 상황 분류: 지정 번호 > 영업·스팸 > 택배 > 예약 > 가족 말 > 모르는 번호 */
    fun classify(text: String, vip: Boolean): String {
        val t = text.replace(Regex("\\s+"), " ")
        fun has(l: List<String>) = l.any { t.contains(it) }
        return when {
            vip -> "family"
            has(SALES) && !has(DELIVERY) -> "sales"
            has(DELIVERY) -> "delivery"
            has(BOOKING) -> "booking"
            has(FAMILY) -> "family"
            else -> "unknown"
        }
    }

    fun urgent(text: String) = URGENT.any { text.contains(it) }

    /**
     * AI 가 답을 못 한 질문: AI 말에 '모르겠·확인해서 전해' 류가 있으면 그 바로 앞 상대의 말을 돌려준다.
     * lines: (AI 인가, 말) 순서대로. 민감 정보 요구(인증번호·주소 등)를 거절한 것은 '잘한 것'이라 빼고 본다.
     */
    fun unanswered(lines: List<Pair<Boolean, String>>): String? {
        for (i in lines.indices) {
            val (ai, say) = lines[i]
            if (!ai || CANT.none { say.contains(it) }) continue
            val q = lines.subList(0, i).lastOrNull { !it.first }?.second ?: continue
            if (CallGuide.sensitive(q).isNotEmpty() || Regex("주소|계좌|주민|비밀번호|인증번호|카드").containsMatchIn(q)) continue
            return q.trim().take(60)
        }
        return null
    }

    /**
     * 기록을 보고 제안 만들기. guide 에서 이미 고친 규칙(기본값과 다른 답)은 반복 제안을 하지 않는다.
     * dismissed: 이미 보였거나 '아니'를 누른 제안 id.
     */
    fun suggest(calls: List<Call>, g: CallGuide.Guide, now: Long, dismissed: Set<String>): List<Suggest> {
        val out = mutableListOf<Suggest>()
        val week = calls.filter { now - it.at < 7 * 86_400_000L }
        // 꼭 필요할 때만: 택배·예약은 김치가 알아서 채우므로 반복 제안 안 함. 답 못 한 질문은 같은 질문이 2번 이상일 때만
        // 1) AI 가 같은 질문에 두 번 이상 답을 못 함 → 답을 정해 두기(사용자가 직접 답을 적는다)
        val qs = week.mapNotNull { it.unanswered }
        qs.distinctBy { norm(it) }.filter { q -> qs.count { similar(it, q) } >= 2 }.forEach { q ->
            val id = "q:" + norm(q).hashCode()
            if (id !in dismissed && g.rules.none { it.name == q.take(30) })
                out.add(Suggest(id, "AI 가 답을 못 한 질문", "“$q” (이번 주 ${qs.count { similar(it, q) }}번)\n답을 정해 둘까요?", "q" + norm(q).hashCode().toUInt(), q.take(30), "", edit = true))
        }
        // 2) 영업·스팸·모르는 번호가 3번 이상 → 그 상황 답을 더 분명하게(사용자가 고친 규칙은 건드리지 않음)
        val wk = now / (7 * 86_400_000L)
        week.groupingBy { it.kind }.eachCount().filter { it.value >= 3 && it.key in setOf("sales", "unknown") }.forEach { (kind, n) ->
            val cur = g.rules.firstOrNull { it.key == kind }
            val better = BETTER[kind] ?: return@forEach
            val id = "k:$kind:$wk"
            if (cur?.mine == true || cur?.on == false || id in dismissed || cur?.answer == better) return@forEach
            out.add(Suggest(id, "${CallGuide.KIND_NAME[kind]} 전화가 이번 주 ${n}번", "응답을 이렇게 바꿀까요?\n“$better”",
                kind, cur?.name ?: CallGuide.KIND_NAME[kind].orEmpty(), better, edit = false))
        }
        return out.take(1)   // 한 번에 하나만
    }

    private fun norm(q: String) = q.replace(Regex("[^가-힣A-Za-z0-9]"), "").replace(Regex("(요|나요|까요|세요|습니까|해요)$"), "")
    /** 같은 질문인가: 글자만 남겨 한쪽이 다른 쪽을 품거나, 두 글자 조각이 겹침(짧으면 1개, 길면 3개) */
    fun similar(a: String, b: String): Boolean {
        val x = norm(a); val y = norm(b)
        if (x.isEmpty() || y.isEmpty()) return false
        if (x.contains(y) || y.contains(x)) return true
        fun bi(s: String) = s.windowed(2).toSet()
        return (bi(x) intersect bi(y)).size >= if (minOf(x.length, y.length) <= 4) 1 else 3   // 짧은 질문은 낱말 하나만 겹쳐도
    }

    /** 반복될 때 권할 답 */
    val BETTER = mapOf(
        "delivery" to "문 앞에 두고 가 주세요. 사진 문자 주시면 돼요. 직접 받아야 하면 경비실에 맡겨 주세요.",
        "booking" to "예약 시간이 일정과 맞으면 '네, 그때 갈게요'라고 하고, 바꾸는 건 메모로 받아 전해 드려요.",
        "sales" to "관심 없다고 한 문장으로 거절하고 바로 끊어요. 번호는 수신거부해 달라고 해요.",
        "unknown" to "용건, 이름, 회신 번호를 받아요. 급한 일인지도 물어요.",
        "family" to "급하면 바로 전해 드린다고 하고, 지금 어디서 무슨 일인지 짧게 받아요.",
    )

    // ---- 폰 안 기록·카드 ----
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun calls(ctx: Context): List<Call> {
        val a = runCatching { JSONArray(sp(ctx).getString("call_learn", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            Call(it.optString("kind"), it.optBoolean("urgent"), it.optString("q").ifEmpty { null }, it.optLong("at"), it.optString("sum"))
        }
    }
    private fun dismissed(ctx: Context) = sp(ctx).getStringSet("call_learn_seen", emptySet())!!
    private fun markSeen(ctx: Context, id: String) =
        sp(ctx).edit().putStringSet("call_learn_seen", (dismissed(ctx) + id).toList().takeLast(200).toSet()).apply()

    /** 대화창이 열려 있으면 바로 붙이는 통로(MainActivity onResume 에서 넣고 onPause 에서 뺀다) */
    @Volatile var onCard: ((Msg) -> Unit)? = null

    /**
     * 받은 통화 하나를 기록하고 분류 결과(상황 이름)를 돌려준다. 새 제안이 생기면 카드를 띄운다.
     * text: 요약+받아쓰기, lines: 받아쓰기 (AI 인가, 말)
     */
    fun record(ctx: Context, from: String, text: String, lines: List<Pair<Boolean, String>>): Call {
        val g = runCatching { CallGuideSync.effective(ctx).first }.getOrElse { CallGuide.load(ctx) }
        val c = Call(classify(text, CallGuide.isVip(g, from)), urgent(text), unanswered(lines), System.currentTimeMillis(),
            CallGuide.scrub(text).take(80))
        val a = runCatching { JSONArray(sp(ctx).getString("call_learn", "[]")) }.getOrDefault(JSONArray())
        a.put(JSONObject().put("kind", c.kind).put("urgent", c.urgent).put("q", c.unanswered ?: "").put("at", c.at).put("sum", c.sum))
        val keep = JSONArray(); for (i in maxOf(0, a.length() - 100) until a.length()) keep.put(a.get(i))
        sp(ctx).edit().putString("call_learn", keep.toString()).apply()
        offer(ctx)
        return c
    }

    /** 받은 전화 종류의 보이는 이름(한국어는 CallGuide.KIND_NAME 그대로) */
    fun kindLabel(ctx: Context, kind: String): String = if (Lang.isKo(ctx)) CallGuide.KIND_NAME[kind].orEmpty() else ctx.tr(when (kind) {
        "delivery" -> R.string.b_kind_delivery; "booking" -> R.string.b_kind_booking; "family" -> R.string.b_kind_family
        "sales" -> R.string.b_kind_sales; "unknown" -> R.string.b_kind_unknown; else -> R.string.b_kind_other })

    /** 아직 안 보인 제안을 카드로 */
    fun offer(ctx: Context): Int {
        val last = sp(ctx).getLong("call_learn_last_offer", 0)
        if (System.currentTimeMillis() - last < 20 * 3_600_000L) return 0   // 하루에 한 번까지만
        val s = suggest(calls(ctx), CallGuide.load(ctx), System.currentTimeMillis(), dismissed(ctx))
        if (s.isEmpty()) return 0
        val acts = JSONArray()
        s.forEach { x ->
            markSeen(ctx, x.id)
            // 보이는 제목·설명: 한국어가 아니면 앱 언어로(고칠 답 자체는 한국 발신자에게 할 말이라 한국어 그대로)
            val ko = Lang.isKo(ctx); val isQ = x.id.startsWith("q:")
            val title = if (ko) x.title else if (isQ) ctx.tr(R.string.b_cl_q_title) else ctx.tr(R.string.b_cl_k_title, kindLabel(ctx, x.key))
            val detail = if (ko) x.detail else if (isQ) "“${x.name}”\n" + ctx.tr(R.string.b_cl_q_ask) else ctx.tr(R.string.b_cl_k_ask) + "\n“${x.answer}”"
            acts.put(JSONObject().put("type", "guide_suggest").put("sid", x.id).put("title", title).put("detail", detail)
                .put("key", x.key).put("name", x.name).put("answer", x.answer).put("edit", x.edit))
        }
        sp(ctx).edit().putLong("call_learn_last_offer", System.currentTimeMillis()).apply()
        val m = Msg("assistant", ctx.tr(R.string.b_cl_offer), acts)
        val cb = onCard
        if (cb != null) cb(m) else { val st = Store(ctx); val l = st.messages(); l.add(m); st.saveMessages(l) }
        return s.size
    }

    /** 카드 '응': 고칠 답이 정해진 제안은 바로 반영하고 AI 비서에 다시 넣는다. 답을 적어야 하는 건 지침 화면을 연다 */
    fun accept(ctx: Context, a: JSONObject): String {
        if (a.optBoolean("edit")) {
            ctx.startActivity(android.content.Intent(ctx, CallGuideActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("new_key", a.optString("key")).putExtra("new_name", a.optString("name")))
            return ctx.tr(R.string.b_cl_write)
        }
        val (g, err) = CallGuide.setRule(CallGuide.load(ctx), a.optString("key"), a.optString("name"), a.optString("answer"))
        if (err != null) return err
        CallGuide.save(ctx, g)
        CallGuideSync.pushAsync(ctx)
        return ctx.tr(R.string.b_cl_changed, a.optString("name"))
    }
}
