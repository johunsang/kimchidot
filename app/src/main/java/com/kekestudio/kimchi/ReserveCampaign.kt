package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Persist the intended SMS before handing it to the radio. An ambiguous send is never replayed. */
object ReserveCampaign {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    @Synchronized fun all(ctx: Context): MutableList<JSONObject> {
        val rows = JSONArray(prefs(ctx).getString("reserve_campaigns", "[]"))
        return MutableList(rows.length()) { rows.getJSONObject(it) }
    }
    private fun save(ctx: Context, rows: List<JSONObject>) {
        check(prefs(ctx).edit().putString("reserve_campaigns", JSONArray(rows).toString()).commit()) { "예약 기록을 저장할 수 없어요" }
    }
    private fun places(c: JSONObject) = c.getJSONArray("places").let { a -> List(a.length()) { a.getJSONObject(it) } }
    fun key(number: String) = number.filter(Char::isDigit).replaceFirst(Regex("^(0082|82)(?=10)"), "0")
    fun isMobile(n: String) = Regex("^(01[016789]\\d{7,8}|070\\d{7,8}|050\\d{8,9})$").matches(key(n))
    private val priceWords = Regex("""[0-9일이삼사오육칠팔구십백천만][0-9,.\s천만]*원|금액|요금|가격|유료|결제|예약금|위약금|수수료|추가금|KRW|USD|EUR|달러|₩|\$|€""", RegexOption.IGNORE_CASE)
    fun isBookingChat(card: JSONObject): Boolean = !card.optBoolean("asAssistant") &&
        (card.optString("goal") + " " + card.optString("script") + " " + card.optString("body")).contains("예약")

    private fun legacyId(chat: JSONObject) = "sms-" + key(chat.optString("number")) + "-" + chat.optLong("startedAt")

    /** Recover a one-shop conversation issued by older versions without sending its first SMS again. */
    @Synchronized fun adopt(ctx: Context, chat: JSONObject): String {
        if (chat.optString("campaign").isNotEmpty()) return chat.getString("campaign")
        if (!chat.optBoolean("active") || !isBookingChat(chat)) return ""
        val rows = all(ctx)
        val id = legacyId(chat)
        if (rows.any { it.optString("id") == id }) return id
        val p = JSONObject().put("number", chat.getString("number")).put("name", chat.optString("to"))
            .put("status", "문의 답장 대기")
        val log = chat.optJSONArray("log") ?: JSONArray()
        for (i in 0 until log.length()) {
            val entry = log.getJSONObject(i)
            if (entry.has("me")) p.put("outgoing", entry.getString("me")).put("replyFresh", false)
            if (entry.has("them")) p.put("reply", entry.getString("them")).put("replyFresh", true)
        }
        if (p.optBoolean("replyFresh")) p.put("manual", true).put("status", "가게 답장 확인")
        rows.add(JSONObject().put("id", id).put("goal", chat.optString("goal")).put("createdAt", chat.optLong("startedAt"))
            .put("places", JSONArray().put(p)))
        save(ctx, rows)
        return id
    }
    fun single(ctx: Context, card: JSONObject): String {
        val single = JSONObject(card.toString()).put("goal", card.optString("goal").ifBlank { card.optString("script").ifBlank { card.optString("body") } })
            .put("places", JSONArray().put(JSONObject().put("name", card.optString("to")).put("number", card.getString("number"))))
        return start(ctx, single)
    }
    fun status(ctx: Context, id: String): String {
        val c = all(ctx).find { it.optString("id") == id } ?: return ""
        return c.optString("booked").ifEmpty { c.optString("goal") }
    }

    @Synchronized fun start(ctx: Context, card: JSONObject): String {
        val rows = all(ctx)
        val id = card.optString("reservationId").ifBlank { UUID.randomUUID().toString().also { card.put("reservationId", it) } }
        if (rows.any { it.optString("id") == id }) return "이미 등록한 문의예요. 예약 관리에서 확인해 주세요."
        if (!Sms.canSend(ctx)) return "이 기기에서 문자 발송 권한을 먼저 확인해 주세요."
        val entries = JSONArray()
        val busy = rows.flatMap(::places).filter { !closed(it) }.map { key(it.optString("number")) }.toMutableSet()
        for (p in places(card)) {
            val n = p.optString("number")
            if (!isMobile(n) || !busy.add(key(n)) || SmsChat.find(ctx, n) != null) continue
            entries.put(JSONObject(p.toString()).put("draft", card.optString("body").replace("{가게}", p.optString("name"))).put("status", "발송 전").put("rev", 0))
        }
        if (entries.length() == 0) return "문의할 번호가 이미 진행 중이거나 문자를 받을 수 없어요."
        val c = JSONObject().put("id", id).put("goal", card.optString("goal")).put("createdAt", System.currentTimeMillis()).put("places", entries)
        rows.add(c); save(ctx, rows)
        for (p in places(c)) {
            val body = p.getString("draft")
            p.put("status", "문의 발송 확인 필요").put("outgoing", body)
            save(ctx, rows)
            runCatching {
                SmsChat.start(ctx, JSONObject().put("number", p.getString("number")).put("to", p.optString("name"))
                    .put("goal", c.optString("goal")).put("body", body).put("campaign", id), auto = card.optBoolean("auto", true))
            }.onSuccess { p.put("status", "문의 답장 대기") }
            save(ctx, rows)
        }
        val skipped = card.getJSONArray("places").length() - entries.length()
        val summary = "${entries.length()}곳의 예약 문의를 등록했어요. 예약 관리에서 가게별 발송 상태와 답장을 볼 수 있어요."
        return if (skipped == 0) summary else "$summary 이미 진행 중이거나 번호가 맞지 않는 ${skipped}곳은 제외했어요."
    }

    fun closed(p: JSONObject) = p.optString("status") in setOf("취소함", "취소 확인", "문의 종료")
    private fun matches(p: JSONObject, n: String) = key(p.optString("number")) == key(n)

    /** Returns true when this reply must stay with the user, including a quoted or changed price. */
    @Synchronized fun incoming(ctx: Context, n: String, body: String, receivedAt: Long = System.currentTimeMillis()): Boolean {
        val rows = all(ctx)
        val c = rows.asReversed().find { places(it).any { p -> !closed(p) && matches(p, n) } } ?: return false
        val p = places(c).find { !closed(it) && matches(it, n) } ?: return false
        val manual = p.optString("status") == "확정" || p.optBoolean("manual") || c.optString("booked").isNotBlank() || priceWords.containsMatchIn(body)
        if (receivedAt < p.optLong("sentAt") || receivedAt <= p.optLong("receivedAt")) return true
        if (p.optString("status") == "확정") { p.put("winner", true); c.put("selected", key(n)) }
        if (p.optString("reply") != body || !p.optBoolean("replyFresh")) {
            p.put("receivedAt", receivedAt).put("reply", body).put("replyFresh", true).put("rev", p.optInt("rev") + 1)
            if (priceWords.containsMatchIn(body)) {
                val quoted = Regex("""(?:[0-9][0-9,]*\s*원)""").findAll(body).map { it.value.filter(Char::isDigit) }.toList()
                val amount = quoted.singleOrNull()
                if (amount == null || amount != p.optString("approvedAmount")) p.put("needsApproval", true)
                p.put("quoteText", body)
                p.put("amount", amount ?: "")
            }
            if (manual) p.put("manual", true).put("status", "가게 답장 확인")
            save(ctx, rows)
            if (manual) SmsChat.notify(ctx, "예약 · " + p.optString("name"), "새 조건과 금액을 예약 관리에서 확인해 주세요.", reservation = true)
        }
        return manual
    }

    /** Reconcile SMS received while Android had stopped this app. Never send during recovery. */
    fun recover(ctx: Context) {
        SmsChat.active(ctx).forEach { adopt(ctx, it) }
        if (!Sms.canRead(ctx)) return
        val open = all(ctx).flatMap { c ->
            val since = c.optLong("createdAt", c.optString("id").toLongOrNull() ?: System.currentTimeMillis())
            places(c).filterNot(::closed).map { key(it.getString("number")) to
                maxOf(since, it.optLong("sentAt"), it.optLong("receivedAt")) }
        }.toMap()
        if (open.isEmpty()) return
        ctx.contentResolver.query(android.provider.Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf("address", "body", "date"), "date >= ?", arrayOf(open.values.min().toString()), "date ASC")?.use { cur ->
            while (cur.moveToNext()) {
                val number = cur.getString(0) ?: continue
                val since = open[key(number)] ?: continue
                if (cur.getLong(2) >= since) incoming(ctx, number, cur.getString(1) ?: continue, cur.getLong(2))
            }
        }
    }

    @Synchronized fun allowsAuto(ctx: Context, id: String, n: String): Boolean {
        val c = all(ctx).find { it.optString("id") == id } ?: return false
        val p = places(c).find { matches(it, n) } ?: return false
        return !p.optBoolean("manual") && !closed(p) && c.optString("selected").isBlank() && c.optString("booked").isBlank()
    }

    @Synchronized fun sendReply(ctx: Context, id: String, number: String, body: String, observedReply: String): Boolean {
        val c = all(ctx).find { it.optString("id") == id } ?: return false
        val p = places(c).find { matches(it, number) } ?: return false
        if (!allowsAuto(ctx, id, number) || p.optString("reply") != observedReply) return false
        if (priceWords.containsMatchIn(body) || Regex("확정|예약할게|예약해\\s*주세요|취소해\\s*주세요").containsMatchIn(body)) {
            propose(ctx, id, number, body); return false
        }
        Sms.send(ctx, number, body)
        return true
    }

    /** The initial delegation covers a matching time. A financial term always needs user review. */
    @Synchronized fun requestMatchingSlot(ctx: Context, id: String, number: String, observed: String, detail: String, automatic: Boolean) {
        if (!allowsAuto(ctx, id, number)) return
        val c = all(ctx).find { it.getString("id") == id } ?: return
        val p = places(c).find { matches(it, number) } ?: return
        if (!p.optBoolean("replyFresh") || p.optString("reply") != observed) return
        if (!automatic || priceWords.containsMatchIn(observed) || priceWords.containsMatchIn(detail)) {
            propose(ctx, id, number, detail)
            return
        }
        val result = act(ctx, id, number, p.optInt("rev"), "확정", "")
        SmsChat.notify(ctx, "예약 진행 상황", result, reservation = true)
    }

    @Synchronized fun propose(ctx: Context, id: String, number: String, proposal: String) {
        val rows = all(ctx)
        val c = rows.find { it.optString("id") == id } ?: return
        if (!allowsAuto(ctx, id, number)) return
        val p = places(c).find { matches(it, number) } ?: return
        p.put("proposal", proposal).put("manual", true).put("status", "확정 전 확인").put("rev", p.optInt("rev") + 1)
        save(ctx, rows)
        SmsChat.notify(ctx, "예약 조건 확인", "예약 관리에서 " + p.optString("name") + "의 답장을 확인해 주세요.", reservation = true)
    }

    @Synchronized fun act(ctx: Context, id: String, number: String, revision: Int, action: String, details: String,
                          dispatch: (Context, String, String) -> Unit = { context, to, msg ->
                              check(Sms.canSend(context)) { "문자 발송 권한을 확인해 주세요" }
                              Sms.send(context, to, msg)
                          }): String {
        val rows = all(ctx)
        val c = rows.find { it.optString("id") == id } ?: return "예약을 찾을 수 없어요"
        val p = places(c).find { matches(it, number) } ?: return "가게를 찾을 수 없어요"
        if (closed(p) || p.optInt("rev") != revision) return "답장 또는 상태가 바뀌었어요. 최신 조건과 금액을 다시 확인해 주세요."
        val awaiting = p.optString("pending")
        val fresh = p.optBoolean("replyFresh")
        val selected = c.optString("selected")
        if (action == "관리 종료") {
            p.put("status", "문의 종료").put("rev", revision + 1)
            save(ctx, rows); SmsChat.stop(ctx, number)
            return "이 기기의 예약 관리를 종료했어요. 가게에는 문자를 보내지 않았어요."
        }
        if (selected.isNotBlank() && selected != key(number) && action !in setOf("상태 조회", "취소") &&
            !(awaiting == "취소" && action in setOf("조건 승인", "회신 확인")))
            return "다른 가게를 예약 중이에요. 이 문의의 철회나 상태 조회만 할 수 있어요."
        if (action == "문의" && p.optString("status") != "발송 전") return "이미 발송을 시작한 문의예요. 상태 조회를 이용해 주세요."
        if (action == "확정" && (p.optBoolean("winner") || p.optString("status") == "확정" || awaiting !in setOf("", "문의")))
            return "기존 예약 또는 요청이 있어요. 새로 확정하지 말고 변경이나 상태 조회를 이용해 주세요."
        if (action == "회신 확인") {
            if (p.optBoolean("needsApproval")) return "달라진 금액을 먼저 확인하고 승인해 주세요."
            if (awaiting !in setOf("확정", "변경", "취소") || !fresh) return "요청 이후의 가게 답장이 필요해요"
            p.put("status", if (awaiting == "취소") "취소 확인" else "예약 확인")
            if (awaiting == "취소" && selected == key(number)) c.remove("selected")
            if (awaiting == "취소" && p.optBoolean("winner")) c.remove("booked")
            if (awaiting != "취소") { c.put("booked", p.optString("name") + " · " + p.optString("reply")); p.put("winner", true) }
            p.remove("pending"); p.put("rev", revision + 1)
            p.put("replyFresh", false)
            if (awaiting == "확정") {
                for (other in places(c).filter { it !== p && !closed(it) && it.optString("pending").isBlank() }) {
                    other.put("manual", true).put("status", "다른 가게 확정 · 문의 철회 전").put("rev", other.optInt("rev") + 1)
                }
            }
            save(ctx, rows)
            if (awaiting == "취소") SmsChat.stop(ctx, number)
            if (awaiting == "확정") {
                for (other in places(c)) {
                    if (other === p || closed(other) || other.optString("pending").isNotBlank()) continue
                    val to = other.getString("number")
                    val msg = "이번에는 다른 곳에 예약해서 앞선 문의를 철회합니다. 감사합니다."
                    other.put("manual", true).put("pending", "취소").put("replyFresh", false)
                        .put("outgoing", msg).put("sentAt", System.currentTimeMillis()).put("status", "취소 발송 확인 필요")
                        .put("rev", other.optInt("rev") + 1)
                    save(ctx, rows)
                    runCatching { dispatch(ctx, to, msg) }.onSuccess { other.put("status", "취소 답장 대기"); save(ctx, rows) }
                }
            }
            return "가게 회신을 확인해 기록했어요."
        }
        if (action !in setOf("상태 조회", "문의", "조건 승인", "확정", "변경", "취소") || (action == "변경" && details.isBlank())) return "요청 내용을 확인해 주세요"
        if (action == "조건 승인" && (!fresh || awaiting.isBlank())) return "새 조건을 먼저 확인해 주세요"
        if (action !in setOf("변경","취소","상태 조회") && awaiting.isNotBlank() && !fresh) return "이전 요청의 가게 회신을 기다리고 있어요."
        if (awaiting == action && !fresh) return "같은 요청의 답장을 기다리고 있어요."
        if (action == "확정" && (!fresh || (selected.isNotBlank() && selected != key(number)) ||
            (c.optString("booked").isNotBlank() && p.optString("status") !in setOf("확정", "예약 확인") && !p.optBoolean("winner"))))
            return "확정할 가게의 최신 답장과 기존 예약을 먼저 확인해 주세요."
        val quote = p.optString("quoteText")
        val conditions = listOf(p.optString("reply"), quote.takeIf { p.optBoolean("needsApproval") }.orEmpty())
            .filter(String::isNotBlank).distinct().joinToString(" / ")
        val body = when (action) {
            "확정" -> "안내하신 다음 조건으로 예약을 부탁드립니다. “${conditions}” 확정 여부를 알려 주세요."
            "상태 조회" -> "앞서 드린 예약 요청의 현재 처리 상태를 확인 부탁드립니다. 추가 예약 요청은 아닙니다."
            "조건 승인" -> "안내하신 “${conditions}” 조건과 금액으로 기존 ${awaiting} 요청을 처리해 주세요. 처리 결과를 알려 주세요."
            "변경" -> "기존 예약을 다음과 같이 변경할 수 있을까요? ${details.trim()}. 최종 조건과 금액을 알려 주세요."
            "취소" -> "기존 예약 또는 문의를 취소하고 싶습니다. 취소 비용이 있다면 처리 전에 알려 주시고, 결과를 회신해 주세요."
            else -> p.optString("draft").ifBlank { c.optString("goal") }
        }
        if (action in setOf("변경", "취소", "문의")) {
            p.remove("approvedAmount"); p.remove("needsApproval"); p.remove("quoteText"); p.remove("amount")
        }
        if (action in setOf("확정", "조건 승인")) {
            p.put("approvedAmount", p.optString("amount")).put("needsApproval", false)
        }
        if (action == "확정") c.put("selected", key(number))
        p.put("sentAt", System.currentTimeMillis()).put("manual", true).put("pending", if (action in setOf("상태 조회", "조건 승인")) awaiting else action).put("outgoing", body).put("replyFresh", false)
            .put("status", "$action 발송 확인 필요").put("rev", revision + 1)
        save(ctx, rows)
        try { dispatch(ctx, number, body) } catch (_: Exception) { return "발송 여부를 문자 앱에서 확인해 주세요. 자동 재전송하지 않아요." }
        p.put("status", "$action 답장 대기"); save(ctx, rows)
        return "가게에 $action 요청을 보냈어요. 답장이 오면 결과를 확인해 주세요."
    }
}
