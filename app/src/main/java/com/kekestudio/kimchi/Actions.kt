package com.kekestudio.kimchi

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

/** 승인 카드 → 실제 행동. 사용자가 '실행'을 누를 때만 부른다. */
object Actions {
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA)
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun time(s: String): Long? = runCatching { fmt.parse(s)?.time }.getOrNull()

    fun icon(a: JSONObject) = when (a.optString("type")) {
        "sms" -> "💬"; "ai_call" -> "📞"; "sms_later" -> "⏰"; "messenger_reply" -> "💬"; "sms_chat" -> "💬"; "calendar" -> "📅"; "reminder" -> "⏰"; "task" -> "✅"
        "map" -> "📍"; "web" -> "🔎"; "link" -> "🔗"; "route" -> "🧭"; "ktx" -> "🚄"; "email" -> "✉️"; "ledger" -> "🧾"; "contact" -> "👤"; else -> "✨"
    }

    /** 카드 머리 3D 그림(없으면 0) */
    fun image(a: JSONObject): Int = when (a.optString("type")) {
        "sms", "sms_chat", "sms_later", "messenger_reply" -> R.drawable.ic3_sms
        "calendar" -> R.drawable.ic3_calendar
        "reminder" -> R.drawable.ic3_alarm
        "task", "ledger" -> R.drawable.ic3_tasks
        "contact" -> R.drawable.ic3_sms
        "ktx" -> R.drawable.ic3_train
        "link" -> R.drawable.ic3_cart
        "web", "map", "route" -> R.drawable.ic3_browser
        "email" -> R.drawable.ic3_code
        else -> 0
    }

    /** ctx 를 주면 앱 언어로(없으면 한국어). 화면에서는 ctx 를 넘긴다 */
    private fun s(ctx: Context?, id: Int, ko: String, vararg a: Any): String = ctx?.tr(id, *a) ?: ko
    /** 받는 사람. 이름이 있어도 실제로 나가는 번호를 함께 보인다(이름만 보이면 "엄마"라 적고 다른 번호로 보내는 카드를 가려낼 수 없다, 2026-11-27 보안 점검 B3) */
    internal fun who(a: JSONObject): String {
        val to = a.optString("to").trim(); val num = a.optString("number").trim()
        return when { to.isEmpty() -> num; num.isEmpty() || to.filter(Char::isDigit) == num.filter(Char::isDigit) -> to; else -> "$to($num)" }
    }

    fun title(a: JSONObject, ctx: Context? = null): String = when (a.optString("type")) {
        "sms" -> s(ctx, R.string.b_ac_sms, "${who(a)}에 문자", who(a))
        "sms_chat" -> s(ctx, R.string.b_ac_sms_chat, "${who(a)}와 문자 대화", who(a))
        "messenger_reply" -> s(ctx, R.string.b_ac_messenger, "${a.optString("app")} · ${a.optString("to")}에 답장", a.optString("app"), a.optString("to"))
        "ai_call" -> s(ctx, R.string.b_ac_ai_call, "${who(a)}에 AI 대신 전화", who(a))
        "sms_later" -> s(ctx, R.string.b_ac_sms_later, "${who(a)}에 예약 문자 · ${a.optString("at")}", who(a), a.optString("at"))
        "calendar" -> s(ctx, R.string.b_ac_calendar, "일정 · ${a.optString("title")}", a.optString("title"))
        "reminder" -> s(ctx, R.string.b_ac_reminder, "알림 · ${a.optString("text")}", a.optString("text"))
        "task" -> s(ctx, R.string.b_ac_task, "할 일 · ${a.optString("text")}", a.optString("text"))
        "map" -> s(ctx, R.string.b_ac_map, "지도 · ${a.optString("query")}", a.optString("query"))
        "web" -> s(ctx, R.string.b_ac_web, "검색 · ${a.optString("query")}", a.optString("query"))
        "ktx" -> s(ctx, R.string.b_ac_ktx, "코레일 예매")
        "route" -> a.optString("from").ifEmpty { s(ctx, R.string.b_ac_here, "여기") }.let { f -> s(ctx, R.string.b_ac_route, "길찾기 · $f → ${a.optString("to")}", f, a.optString("to")) }
        "link" -> a.optString("title").ifEmpty { a.optString("url").removePrefix("https://").take(30) }
        "email" -> s(ctx, R.string.b_ac_email, "메일 · ${a.optString("subject")}", a.optString("subject"))
        "ledger" -> {
            val st = a.optString("store").ifEmpty { s(ctx, R.string.b_ac_receipt, "영수증") }; val n = "%,d".format(a.optInt("total"))
            s(ctx, R.string.b_ac_ledger, "가계부 · $st ${n}원", st, s(ctx, R.string.b_won, "${n}원", n))
        }
        "contact" -> a.optString("name").ifEmpty { a.optString("company") }.let { n -> s(ctx, R.string.b_ac_contact, "연락처 · $n", n) }
        else -> a.optString("type")
    }

    fun detail(a: JSONObject, ctx: Context? = null): String = when (a.optString("type")) {
        // 링크 카드는 제목만 보이면 어디로 가는지 알 수 없다 → 실제 주소를 함께 보인다(2026-11-27 보안 점검 B3)
        "link" -> a.optString("url").let { u -> if (a.optString("title").isBlank()) "" else u.take(90) }
        "sms" -> a.optString("body")
        "messenger_reply" -> a.optString("body")
        "ai_call" -> (s(ctx, R.string.b_ac_ai_call_d, "${a.optString("number")} · 내 070 번호로 AI 가 겁니다", a.optString("number")) + "\n" +
            s(ctx, R.string.b_at_goal, "목표: ${a.optString("goal")}", a.optString("goal")) + "\n" + a.optString("body")).trim()
        "sms_later" -> s(ctx, R.string.b_ac_sms_later_d, "${a.optString("at")} 에 보냄", a.optString("at")) + "\n" + a.optString("body")
        "sms_chat" -> s(ctx, R.string.b_at_goal, "목표: ${a.optString("goal")}", a.optString("goal")) + "\n" + s(ctx, R.string.b_ac_first, "첫 문자: ${a.optString("body")}", a.optString("body"))
        "calendar" -> listOf("${a.optString("start")} ~ ${a.optString("end")}", a.optString("place")).filter { it.isNotBlank() && it != " ~ " }.joinToString("\n")
        "reminder" -> a.optString("at")
        "task" -> a.optString("due")
        "email" -> "${a.optString("to")}\n${a.optString("body")}"
        "ledger" -> listOf(a.optString("date"), a.optString("items")).filter { it.isNotBlank() }.joinToString("\n")
        "contact" -> listOf(listOf(a.optString("company"), a.optString("title")).filter { it.isNotBlank() }.joinToString(" · "),
            a.optString("mobile").let { if (it.isEmpty()) "" else "📱 $it" }, a.optString("tel").let { if (it.isEmpty()) "" else "☎ $it" },
            a.optString("email"), a.optString("address")).filter { it.isNotBlank() }.joinToString("\n")
        else -> ""
    }

    fun buttonLabel(a: JSONObject, ctx: Context? = null) = when (a.optString("type")) {
        "sms" -> s(ctx, R.string.b_btn_sms, "문자 보내기"); "sms_later" -> s(ctx, R.string.b_btn_sms_later, "예약하기")
        "messenger_reply" -> s(ctx, R.string.b_btn_reply, "답장 보내기"); "ai_call" -> s(ctx, R.string.b_btn_call, "전화 걸기")
        "sms_chat" -> s(ctx, R.string.b_btn_auto, "자동으로 대화"); "calendar" -> s(ctx, R.string.b_btn_calendar, "캘린더에 넣기")
        "reminder" -> s(ctx, R.string.b_btn_remind, "알림 맞추기"); "task" -> s(ctx, R.string.b_btn_task, "할 일에 추가")
        "email" -> s(ctx, R.string.b_btn_email, "메일 열기"); "ledger" -> s(ctx, R.string.b_btn_ledger, "가계부에 적기")
        "contact" -> s(ctx, R.string.b_btn_contact, "연락처에 저장"); else -> s(ctx, R.string.b_btn_open, "열기")
    }

    /** 실행. 결과 한 줄 반환 */
    fun run(ctx: Context, a: JSONObject, store: Store): String {
        if (a.optString("type") in setOf("sms_later", "sms_chat", "sms") && !Sms.allowed(ctx)) {
            Perms.assistAsker?.invoke()
            if (a.optString("type") != "sms") return ctx.tr(R.string.b_ac_store_only)
        }
        val i: Intent? = when (a.optString("type")) {
            // 카드를 누르면 바로 건다(권한 없으면 다이얼 화면). 통화는 사용자가 직접 한다
            "ai_call" -> return AiTel.startFromCard(ctx, a)
            "messenger_reply" -> return Messengers.reply(ctx, a.optString("app"), a.optString("to"), a.optString("body"))
            "sms_later" -> return SmsLater.add(ctx, a.optString("number"), a.optString("to"), a.optString("body"), a.optString("at"))
            "sms_chat" -> return if (!Phone.inService(ctx)) ctx.tr(R.string.b_ac_no_service)
                else runCatching { if (ReserveCampaign.isBookingChat(a)) ReserveCampaign.single(ctx, a) else SmsChat.start(ctx, a, a.optBoolean("auto", true)) }.getOrElse { ctx.tr(R.string.b_fail_msg, it.message.orEmpty()) }
            "sms" -> if (!Phone.inService(ctx)) return ctx.tr(R.string.b_ac_no_service)
                else if (Sms.canSend(ctx)) return runCatching {
                    if (a.optBoolean("chat")) SmsChat.find(ctx, a.optString("number"))?.let { c ->
                        c.getJSONArray("log").put(JSONObject().put("me", a.optString("body")))
                        val all = SmsChat.all(ctx); val o = org.json.JSONArray()
                        for (i in 0 until all.length()) { val x = all.getJSONObject(i); if (x.optString("number") != c.optString("number")) o.put(x) }
                        o.put(c); ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit().putString("sms_chats", o.toString()).apply()
                    }
                    // 가게 모드의 답장 초안을 사장님이 보냈으면: 대화에 남기고 예약 요청을 확정(취소면 취소)으로 바꾼다
                    if (a.has("shop")) { Shop.say(ctx, a.optString("number"), "me", a.optString("body"))
                        val today = Shop.today(); val mine = Shop.openOf(Shop.list(Shop.bookings(ctx)), a.optString("number"), today)
                        when (a.optString("shop")) { "book", "change" -> mine?.let { Shop.setStatus(ctx, it.optString("id"), "ok") }; "cancel" -> a.optString("booking").takeIf { it.isNotBlank() }?.let { Shop.setStatus(ctx, it, "cancel") } } }
                    Sms.send(ctx, a.optString("number"), a.optString("body")) }
                    .getOrElse { ctx.tr(R.string.b_ac_send_fail, it.message.orEmpty()) }
                else Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + a.optString("number").filter { it.isDigit() || it == '+' }))
                .putExtra("sms_body", a.optString("body"))
            "calendar" -> {
                val s0 = time(a.optString("start")); val e0 = time(a.optString("end")) ?: 0L
                if (s0 != null) Device.addEvent(ctx, a.optString("title"), s0, e0, a.optString("place"))?.let { return it }
                Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, a.optString("title"))
                .putExtra(CalendarContract.Events.EVENT_LOCATION, a.optString("place"))
                .apply {
                    time(a.optString("start"))?.let { putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it) }
                    time(a.optString("end"))?.let { putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it) }
                }
            }
            "map" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://m.map.naver.com/search2/search.naver?query=" + enc(a.optString("query"))))
            "web" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://m.search.naver.com/search.naver?query=" + enc(a.optString("query"))))
            "route" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://m.map.naver.com/route.nhn?menu=route&sname=" + enc(a.optString("from")) +
                    "&ename=" + enc(a.optString("to")) + "&pathType=1"))
            "link" -> if (a.optString("url").startsWith("app:")) ctx.packageManager.getLaunchIntentForPackage(a.optString("url").removePrefix("app:"))
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://m.map.kakao.com")) else Intent(Intent.ACTION_VIEW, Uri.parse(a.optString("url"))).apply {
                // 유튜브 주소는 로그인된 유튜브 앱으로
                if (a.optString("url").contains("youtube.com") || a.optString("url").contains("youtu.be")) setPackage("com.google.android.youtube")
            }
            "ktx" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.korail.com/ticket/search/general"))
            "email" -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + a.optString("to") +
                    "?subject=" + Uri.encode(a.optString("subject")) + "&body=" + Uri.encode(a.optString("body"))))
            "ledger" -> return Receipts.add(ctx, a.optString("store"), a.optString("date"), a.optInt("total"), a.optString("items"))
            // 연락처 앱의 '새 연락처' 화면을 채워서 연다: 저장은 사용자가 한 번 더 누른다
            "contact" -> Intent(android.provider.ContactsContract.Intents.Insert.ACTION).setType(android.provider.ContactsContract.RawContacts.CONTENT_TYPE).apply {
                putExtra(android.provider.ContactsContract.Intents.Insert.NAME, a.optString("name")); putExtra(android.provider.ContactsContract.Intents.Insert.COMPANY, a.optString("company")); putExtra(android.provider.ContactsContract.Intents.Insert.JOB_TITLE, a.optString("title"))
                a.optString("mobile").takeIf { it.isNotBlank() }?.let { putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, it); putExtra(android.provider.ContactsContract.Intents.Insert.PHONE_TYPE, android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE) }
                a.optString("tel").takeIf { it.isNotBlank() }?.let { putExtra(android.provider.ContactsContract.Intents.Insert.SECONDARY_PHONE, it); putExtra(android.provider.ContactsContract.Intents.Insert.SECONDARY_PHONE_TYPE, android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_WORK) }
                a.optString("email").takeIf { it.isNotBlank() }?.let { putExtra(android.provider.ContactsContract.Intents.Insert.EMAIL, it) }
                a.optString("address").takeIf { it.isNotBlank() }?.let { putExtra(android.provider.ContactsContract.Intents.Insert.POSTAL, it) }
                putExtra("finishActivityOnSaveCompleted", true)
            }
            "task" -> { store.addTask(a.optString("text"), a.optString("due")); return ctx.tr(R.string.b_ac_task_added) }
            "reminder" -> return setReminder(ctx, a)
            else -> null
        }
        if (i == null) return ctx.tr(R.string.b_ac_unknown)
        return try {
            if (i.action == Intent.ACTION_VIEW && i.`package` == null && i.data?.scheme in setOf("http", "https")) {
                Browser.openInternal(ctx, i.dataString.orEmpty())
            } else {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            ctx.tr(R.string.b_ac_opened)
        } catch (e: Exception) { ctx.tr(R.string.b_ac_no_app) }
    }

    private fun setReminder(ctx: Context, a: JSONObject): String {
        val at = time(a.optString("at")) ?: return ctx.tr(R.string.b_ac_bad_time)
        if (at < System.currentTimeMillis()) return ctx.tr(R.string.b_ac_past)
        val text = a.optString("text")
        val pi = PendingIntent.getBroadcast(
            ctx, (at / 1000).toInt(),
            Intent(ctx, ReminderReceiver::class.java).putExtra("text", text),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        Reliable.alarm(ctx, at, pi)   // 허락이 있으면 그 분에 정확히
        // 화면(⏰)에서 보고 지울 수 있게 적어 둔다
        val list = reminders(ctx); list.put(org.json.JSONObject().put("t", at).put("at", a.optString("at")).put("text", text))
        ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit().putString("reminders", list.toString()).apply()
        return ctx.tr(R.string.b_ac_remind_set, a.optString("at"))
    }

    /** 아직 안 울린 알림(지난 것은 빼고) */
    fun reminders(ctx: Context): org.json.JSONArray {
        val sp = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
        val all = runCatching { org.json.JSONArray(sp.getString("reminders", "[]")) }.getOrDefault(org.json.JSONArray())
        val now = System.currentTimeMillis()
        val keep = org.json.JSONArray((0 until all.length()).map { all.getJSONObject(it) }.filter { it.optLong("t") > now })
        if (keep.length() != all.length()) sp.edit().putString("reminders", keep.toString()).apply()
        return keep
    }
    fun cancelReminder(ctx: Context, t: Long) {
        val pi = PendingIntent.getBroadcast(ctx, (t / 1000).toInt(), Intent(ctx, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        ctx.getSystemService(AlarmManager::class.java).cancel(pi)
        val keep = org.json.JSONArray((0 until reminders(ctx).length()).map { reminders(ctx).getJSONObject(it) }.filter { it.optLong("t") != t })
        ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit().putString("reminders", keep.toString()).apply()
    }
}
