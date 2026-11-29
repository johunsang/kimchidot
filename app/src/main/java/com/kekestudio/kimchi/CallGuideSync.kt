package com.kekestudio.kimchi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 응대 지침을 070 AI 비서(매니지드 에이전트)에 넣는다.
 * 한국AI통신 API 확인(2026-11-13, openapi.json):
 *  - 번호 설정의 callContextUrl(통화마다 지시문을 받아 가는 주소)은 우리 서버가 있어야 해서 안 씀.
 *  - 대신 PATCH /agents/{id} 의 instructions(최대 16000자)에 김치 덩어리(START~END)만 갈아 끼운다.
 *    사용자가 콘솔에 쓴 지시문은 그대로 둔다. 발신 통화는 CallContext.Instruction 이 이번 통화만 덮는다.
 * 보내는 것: 상황 규칙·말투·호칭·연결 안 될 때 말·오늘 바쁨/한가(시간만). 연락처·일정 내용·통화 기록은 안 보낸다.
 * 갱신: 지침을 저장할 때 + 받은 전화 확인(15분마다)할 때 바쁨/한가가 바뀌었으면.
 */
object CallGuideSync {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private val stamp = SimpleDateFormat("MM-dd HH:mm", Locale.KOREA)

    /** 오늘(지금~자정) 일정의 시간만. 권한 없으면 빈 목록 */
    fun todayRanges(ctx: Context): List<Pair<Long, Long>> {
        if (ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val now = System.currentTimeMillis()
        val end = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59) }.timeInMillis
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath((now - 12 * 3_600_000L).toString()).appendPath(end.toString()).build()
        val out = mutableListOf<Pair<Long, Long>>()
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.AVAILABILITY), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(2) == 1) continue   // 종일 일정(생일·휴일 등)은 바쁨으로 치지 않는다
                    if (c.getInt(3) == CalendarContract.Events.AVAILABILITY_FREE) continue
                    out.add(c.getLong(0) to c.getLong(1))
                }
            }
        }
        return out
    }

    fun schedule(ctx: Context) = if (ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED)
        "알 수 없음(일정은 말하지 말 것)" else CallGuide.busySummary(todayRanges(ctx), System.currentTimeMillis())

    private fun has(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    private fun midnight(days: Int) = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, days); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

    /** 폰에서 알아서 모으기: 오늘 택배 문자, 오늘·내일 예약 일정(종류·시간만), 기억, 즐겨찾기·가족 연락처. 권한 없는 건 건너뜀 */
    fun facts(ctx: Context): CallGuide.Facts {
        val bodies = if (!Sms.canRead(ctx)) emptyList() else runCatching {
            ctx.contentResolver.query(android.provider.Telephony.Sms.Inbox.CONTENT_URI, arrayOf("body"), "date >= ?", arrayOf(midnight(0).toString()), "date DESC")
                ?.use { c -> generateSequence { if (c.moveToNext()) c.getString(0).orEmpty() else null }.take(200).toList() }
        }.getOrNull().orEmpty()
        val bookings = mutableListOf<Pair<String, String>>()
        if (has(ctx, Manifest.permission.READ_CALENDAR)) runCatching {
            val now = System.currentTimeMillis()
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath(now.toString()).appendPath(midnight(2).toString()).build()
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
                null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
                val hm = SimpleDateFormat("HH:mm", Locale.KOREA)
                while (c.moveToNext()) {
                    val kind = CallGuide.bookingKind(c.getString(0).orEmpty()) ?: continue
                    val day = if (c.getLong(1) < midnight(1)) "오늘" else "내일"
                    bookings.add(kind to (if (c.getInt(2) == 1) day else "$day ${hm.format(Date(c.getLong(1)))}"))
                }
            }
        }
        val mem = runCatching { Store(ctx).memories() }.getOrDefault(mutableListOf())
        val vip = if (!has(ctx, Manifest.permission.READ_CONTACTS)) emptyList() else runCatching {
            val fam = Regex("엄마|아빠|어머니|아버지|母|父|부모|누나|언니|오빠|형|동생|아들|딸|여보|자기|남편|아내|와이프|할머니|할아버지|가족|❤|♥")
            ctx.contentResolver.query(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
                    android.provider.ContactsContract.CommonDataKinds.Phone.STARRED), null, null, null)?.use { c ->
                val out = mutableListOf<String>()
                while (c.moveToNext() && out.size < 30) if (c.getInt(2) == 1 || fam.containsMatchIn(c.getString(0).orEmpty())) out.add(c.getString(1).orEmpty())
                out
            }
        }.getOrNull().orEmpty()
        return CallGuide.Facts(CallGuide.deliveryCount(bodies), bookings, mem, vip)
    }

    /** 저장된 지침 + 폰에서 알아서 모은 것 → 실제 쓰는 지침, 오늘 줄 */
    fun effective(ctx: Context) = CallGuide.effective(CallGuide.load(ctx), facts(ctx))

    fun currentInstruction(ctx: Context): String {
        val base = effective(ctx).let { (g, today) -> CallGuide.instruction(g, schedule(ctx), today) }
        // 예약 모드: 가게 예약 전화 응대를 같은 덩어리 안에 넣는다(끝 표시 앞)
        if (!Shop.callOn(ctx)) return base
        val shop = Shop.callInstruction(Shop.profile(ctx), Shop.list(Shop.bookings(ctx)), Shop.today(), Shop.nowMin())
        return base.replace(CallGuide.END, shop + "\n" + CallGuide.END)
    }

    fun status(ctx: Context): String = sp(ctx).getString("call_guide_sync", "").orEmpty().ifEmpty { ctx.tr(R.string.b_cgs_none) }

    /**
     * 지시문이 지난번과 다르면 에이전트에 넣는다(force 면 항상). 결과 한 줄.
     * 네트워크를 쓰므로 뒤 스레드에서 부른다.
     */
    fun push(ctx: Context, force: Boolean = false): String {
        if (!AiTel.configured(ctx)) return ctx.tr(R.string.b_cgs_not_linked, AiTel.missing(ctx))
        val block = currentInstruction(ctx)
        val h = block.hashCode().toString()
        if (!force && sp(ctx).getString("call_guide_hash", "") == h) return status(ctx)
        val msg = runCatching {
            val agent = AiTel.agent(ctx)
            val merged = CallGuide.merge(agent.optString("instructions"), block)
            val back = AiTel.patchAgent(ctx, JSONObject().put("instructions", merged))
            val ok = back.optString("instructions").contains(CallGuide.START)
            if (!ok) error("에이전트 응답에 지침이 안 보임")
            sp(ctx).edit().putString("call_guide_hash", h).apply()
            ctx.tr(R.string.b_cgs_ok, stamp.format(Date())) + routingNote(ctx)
        }.getOrElse { ctx.tr(R.string.b_cgs_fail, it.message.orEmpty()) }
        sp(ctx).edit().putString("call_guide_sync", msg).apply()
        return msg
    }

    /** 070 번호가 이 에이전트로 받게 돼 있는지(아니면 지침이 안 쓰인다) */
    private fun routingNote(ctx: Context): String = runCatching {
        val n = AiTel.number(ctx)
        if (n.optString("routingType") == "agent" && n.optString("agentId") == AiTel.agentId(ctx)) ""
        else ctx.tr(R.string.b_cgs_routing)
    }.getOrDefault("")

    fun pushAsync(ctx: Context, force: Boolean = false, done: ((String) -> Unit)? = null) {
        val app = ctx.applicationContext
        Thread { val r = push(app, force); done?.invoke(r) }.start()
    }
}
