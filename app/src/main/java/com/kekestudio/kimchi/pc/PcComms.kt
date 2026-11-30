package com.kekestudio.kimchi.pc

import android.content.Context
import android.net.Uri
import com.kekestudio.kimchi.AiTel
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.Sms
import com.kekestudio.kimchi.WorkNotice
import com.kekestudio.kimchi.tr
import org.json.JSONArray
import org.json.JSONObject

/**
 * PC 에서 전화·문자 다루기(2026-11-30 사용자 "전화나 문자도 PC 에서 완벽하게 컨트롤하게").
 * - 문자: 대화 목록·대화 보기·보내기. 전화: AI 대리전화(한국AI통신 070) 걸기·기록, 폰 다이얼 열기.
 * - 기본은 꺼짐. 폰의 "PC에서 쓰기"에서 그 PC 를 허용해야 PC 가 문자를 읽고 바로 보낼 수 있다(허용 = 그 PC 에서 누르는 것을 사용자 승인으로 본다).
 *   꺼져 있으면 PC 는 아무 문자도 받지 못하고, 보내기는 예전처럼 부탁으로 들어와 폰의 승인 카드를 거친다.
 * - PC 에서 보낸 것은 폰 알림으로 남긴다. 시간당 한도가 있다. 내용은 PC 와 폰 사이에서만 풀린다(중계 서버는 읽지 못함).
 */
object PcComms {
    const val SMS_PER_HOUR = 30
    const val CALLS_PER_HOUR = 10
    private const val K_ALLOW = "pc_comms_allow"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)

    fun allowed(ctx: Context, pcId: String) = pcId.isNotEmpty() && sp(ctx).getStringSet(K_ALLOW, emptySet())!!.contains(pcId)
    fun setAllowed(ctx: Context, pcId: String, on: Boolean) {
        val s = HashSet(sp(ctx).getStringSet(K_ALLOW, emptySet())!!); if (on) s.add(pcId) else s.remove(pcId)
        sp(ctx).edit().putStringSet(K_ALLOW, s).apply()
    }
    /** PC 연결을 끊으면 허용도 지운다 */
    fun forget(ctx: Context, pcId: String) = setAllowed(ctx, pcId, false)

    // ---------- 한도(순수 함수) ----------
    /** 최근 1시간 안의 기록만 남기고, 한도 안이면 지금 시각을 더한 새 기록을 돌려준다(넘으면 null) */
    fun admit(times: List<Long>, now: Long, limit: Int): List<Long>? {
        val recent = times.filter { now - it in 0 until 3_600_000L }
        return if (recent.size >= limit) null else recent + now
    }
    private fun take(ctx: Context, key: String, limit: Int): Boolean {
        val old = sp(ctx).getString(key, "").orEmpty().split(",").mapNotNull { it.toLongOrNull() }
        val next = admit(old, System.currentTimeMillis(), limit) ?: return false
        sp(ctx).edit().putString(key, next.joinToString(",")).apply(); return true
    }

    /** 번호를 같은 사람끼리 묶을 열쇠로: 숫자만, +82 는 0 으로 */
    fun key(addr: String): String = addr.filter { it.isDigit() }.let { if (it.startsWith("82") && it.length >= 11) "0" + it.drop(2) else it }.ifEmpty { addr.trim() }

    data class Msg(val addr: String, val body: String, val at: Long, val mine: Boolean, val read: Boolean)

    /** 문자들을 상대별 대화로 묶는다(새 대화가 위로). 각 대화: 번호·마지막 글·시각·안 읽은 수 */
    fun threads(all: List<Msg>, limit: Int = 30): List<JSONObject> {
        val by = LinkedHashMap<String, MutableList<Msg>>()
        all.sortedByDescending { it.at }.forEach { by.getOrPut(key(it.addr)) { mutableListOf() }.add(it) }
        return by.entries.take(limit).map { (k, l) -> val last = l.first()
            JSONObject().put("key", k).put("addr", last.addr).put("last", last.body.take(80)).put("at", last.at).put("mine", last.mine)
                .put("unread", l.count { !it.mine && !it.read }) }
    }

    private fun readAll(ctx: Context, max: Int): List<Msg> {
        val out = ArrayList<Msg>()
        runCatching {
            ctx.contentResolver.query(Uri.parse("content://sms"), arrayOf("address", "body", "date", "type", "read"), null, null, "date DESC")?.use { c ->
                while (c.moveToNext() && out.size < max) out.add(Msg(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getLong(2), c.getInt(3) == 2, c.getInt(4) != 0))
            }
        }
        return out
    }
    private fun nameOf(ctx: Context, addr: String): String = runCatching {
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return ""
        ctx.contentResolver.query(Uri.withAppendedPath(android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(addr)),
            arrayOf(android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0).orEmpty() else "" }.orEmpty()
    }.getOrDefault("")

    /** 내 번호로 바로 걸 수 있는 판인가(직접 설치판·개발판만: 스토어판에는 전화 걸기 권한이 없다) */
    fun canCall(ctx: Context) = com.kekestudio.kimchi.Perms.declared(ctx, android.Manifest.permission.CALL_PHONE) &&
        ctx.checkSelfPermission(android.Manifest.permission.CALL_PHONE) == android.content.pm.PackageManager.PERMISSION_GRANTED
    fun canLog(ctx: Context) = com.kekestudio.kimchi.Perms.declared(ctx, android.Manifest.permission.READ_CALL_LOG) &&
        ctx.checkSelfPermission(android.Manifest.permission.READ_CALL_LOG) == android.content.pm.PackageManager.PERMISSION_GRANTED
    /** 이 판에 있고 아직 받지 않은 전화 권한(폰에서 PC 를 허용할 때 같이 묻는다) */
    fun missingCallPerms(ctx: Context): Array<String> = arrayOf(android.Manifest.permission.CALL_PHONE, android.Manifest.permission.READ_CALL_LOG)
        .filter { com.kekestudio.kimchi.Perms.declared(ctx, it) && ctx.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }.toTypedArray()

    /** 폰의 최근 통화(새것부터). type: in · out · missed */
    private fun callLog(ctx: Context, max: Int = 30): JSONArray {
        val out = JSONArray()
        if (!canLog(ctx)) return out
        runCatching {
            ctx.contentResolver.query(android.provider.CallLog.Calls.CONTENT_URI, arrayOf(android.provider.CallLog.Calls.NUMBER, android.provider.CallLog.Calls.CACHED_NAME,
                android.provider.CallLog.Calls.TYPE, android.provider.CallLog.Calls.DATE, android.provider.CallLog.Calls.DURATION), null, null, android.provider.CallLog.Calls.DATE + " DESC")?.use { c ->
                while (c.moveToNext() && out.length() < max) out.put(JSONObject().put("to", c.getString(0).orEmpty()).put("name", c.getString(1).orEmpty())
                    .put("type", when (c.getInt(2)) { android.provider.CallLog.Calls.OUTGOING_TYPE -> "out"; android.provider.CallLog.Calls.MISSED_TYPE, android.provider.CallLog.Calls.REJECTED_TYPE -> "missed"; else -> "in" })
                    .put("at", c.getLong(3)).put("sec", c.getInt(4)))
            }
        }
        return out
    }

    /** PC 가 "폰에 허용 요청"을 누름: 폰에 알림을 띄운다(누르면 PC에서 쓰기 화면). 같은 PC 는 1분에 한 번만 */
    private val asked = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun requestAllow(ctx: Context, pcId: String, pcName: String): Boolean {
        val now = System.currentTimeMillis(); if (now - (asked[pcId] ?: 0L) < 60_000) return false
        asked[pcId] = now
        return runCatching {
            val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
            nm.createNotificationChannel(android.app.NotificationChannel("results", "부탁 결과", android.app.NotificationManager.IMPORTANCE_DEFAULT))
            val open = android.app.PendingIntent.getActivity(ctx, 31, android.content.Intent(ctx, PcLinkActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
                android.app.PendingIntent.FLAG_IMMUTABLE)
            nm.notify("pccomms", 2, androidx.core.app.NotificationCompat.Builder(ctx, "results").setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(ctx.tr(R.string.pcc_req_title, pcName)).setContentText(ctx.tr(R.string.pcc_req_text))
                .setAutoCancel(true).setContentIntent(open).build()); true
        }.getOrDefault(false)
    }

    /** PC 에 보내는 한 통. 허용하지 않은 PC 에는 문자 내용을 하나도 주지 않는다 */
    fun data(ctx: Context, pcId: String, thread: String = ""): JSONObject {
        val ok = allowed(ctx, pcId)
        val o = JSONObject().put("allowed", ok).put("canSend", Sms.canSend(ctx)).put("canRead", Sms.canRead(ctx)).put("aitel", AiTel.configured(ctx))
            .put("canCall", canCall(ctx)).put("canLog", canLog(ctx))
        if (!ok) return o
        if (Sms.canRead(ctx)) {
            val all = readAll(ctx, 600)
            o.put("threads", JSONArray(threads(all).onEach { it.put("name", nameOf(ctx, it.optString("addr"))) }))
            if (thread.isNotEmpty()) o.put("thread", thread).put("msgs", JSONArray(all.filter { key(it.addr) == thread }.take(40).reversed()
                .map { JSONObject().put("body", it.body.take(1000)).put("at", it.at).put("mine", it.mine) }))
        }
        if (canLog(ctx)) o.put("log", callLog(ctx).also { a -> (0 until a.length()).forEach { i -> a.getJSONObject(i).let { c -> if (c.optString("name").isEmpty()) c.put("name", nameOf(ctx, c.optString("to"))) } } })
        // AI 전화 기록(폰에 남긴 최근 것, 새것이 위)
        val log = AiTel.log(ctx)
        o.put("calls", JSONArray((0 until log.length()).map { log.getJSONObject(it) }.reversed().take(15)
            .map { JSONObject().put("who", it.optString("who")).put("to", it.optString("to")).put("goal", it.optString("goal").take(200)).put("at", it.optString("at")) }))
        return o
    }

    /**
     * PC 에서 온 조작. op: sms(to,text) · call(to)=내 번호로 바로 걸기 · aicall(to,who,text=용건) · dial(to)=전화 화면만 열기. 결과 한 줄을 돌려준다(PC 에 그대로 보여 준다).
     * 허용하지 않은 PC 는 아무것도 하지 않는다.
     */
    fun act(ctx: Context, pcId: String, pcName: String, op: String, to: String, who: String, text: String): JSONObject {
        fun res(ok: Boolean, msg: String) = JSONObject().put("ok", ok).put("msg", msg)
        if (!allowed(ctx, pcId)) return res(false, ctx.tr(R.string.pcc_not_allowed))
        val num = to.filter { it.isDigit() || it == '+' }
        if (num.filter { it.isDigit() }.length < 3) return res(false, ctx.tr(R.string.pcc_bad_number))
        return when (op) {
            "sms" -> {
                val body = text.trim().take(2000)
                if (body.isEmpty()) return res(false, ctx.tr(R.string.pcc_empty))
                if (!Sms.canSend(ctx)) return res(false, ctx.tr(R.string.pcc_no_sms))
                if (!take(ctx, "pc_comms_sms_times", SMS_PER_HOUR)) return res(false, ctx.tr(R.string.pcc_limit))
                Sms.send(ctx, num, body)
                runCatching { WorkNotice.result(ctx, "pcsms" + System.currentTimeMillis(), ctx.tr(R.string.pcc_note_sms, pcName, who.ifBlank { num }), body) }
                res(true, ctx.tr(R.string.pcc_sent))
            }
            "aicall" -> {
                if (!AiTel.configured(ctx)) return res(false, ctx.tr(R.string.pcc_no_aitel))
                if (text.isBlank()) return res(false, ctx.tr(R.string.pcc_empty))
                if (!take(ctx, "pc_comms_call_times", CALLS_PER_HOUR)) return res(false, ctx.tr(R.string.pcc_limit))
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    runCatching { AiTel.startFromCard(ctx, JSONObject().put("number", num).put("to", who.ifBlank { num }).put("goal", text.trim().take(500))) } }
                runCatching { WorkNotice.result(ctx, "pccall" + System.currentTimeMillis(), ctx.tr(R.string.pcc_note_call, pcName, who.ifBlank { num }), text.trim().take(300)) }
                res(true, ctx.tr(R.string.pcc_calling))
            }
            // 내 번호로 바로 걸기: 폰이 전화를 건다(통화는 폰이나 이어폰으로). 화면을 띄우지 않고 시스템 전화 기능에 맡긴다
            "call" -> {
                if (!canCall(ctx)) return res(false, ctx.tr(R.string.pcc_no_call))
                if (!take(ctx, "pc_comms_call_times", CALLS_PER_HOUR)) return res(false, ctx.tr(R.string.pcc_limit))
                val ok = runCatching { @Suppress("MissingPermission") ctx.getSystemService(android.telecom.TelecomManager::class.java).placeCall(Uri.fromParts("tel", num, null), android.os.Bundle()); true }.getOrDefault(false)
                if (ok) runCatching { WorkNotice.result(ctx, "pccall" + System.currentTimeMillis(), ctx.tr(R.string.pcc_note_dial, pcName, who.ifBlank { num }), num) }
                res(ok, ctx.tr(if (ok) R.string.pcc_called else R.string.pcc_fail))
            }
            "dial" -> {
                val ok = runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, Uri.parse("tel:$num")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
                res(ok, ctx.tr(if (ok) R.string.pcc_dialed else R.string.pcc_fail))
            }
            else -> res(false, ctx.tr(R.string.pcc_fail))
        }
    }
}
