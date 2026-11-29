package com.kekestudio.kimchi

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 메신저 연결(슬랙·디스코드·왓츠앱): 로그인 없이 폰에 깔린 앱의 "알림"을 읽고, 알림의 답장 칸으로 답한다.
 * 받은 내용은 폰(kimchi_prefs)에만 최근 200개 보관. 답장은 사용자가 카드에서 누를 때만.
 */
object Messengers {
    val APPS = linkedMapOf(
        "com.Slack" to "슬랙",
        "com.discord" to "디스코드",
        "com.whatsapp" to "왓츠앱",
        "com.whatsapp.w4b" to "왓츠앱 비즈니스",
        "com.instagram.android" to "인스타",
        "com.instagram.barcelona" to "스레드",
        "com.kakao.talk" to "카톡",
    )

    /** 대화방 이름: 단톡방은 대화 제목(없으면 카톡의 부제=방 이름), 1:1 은 보낸 사람 */
    fun convName(pkg: String, convTitle: String?, title: String?, subText: String?): String =
        (convTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: subText?.trim()?.takeIf { pkg == "com.kakao.talk" && it.isNotEmpty() && !Regex("^\\d+개?의? ?(안 읽은|새) ?메시지").containsMatchIn(it) }
            ?: title?.trim()).orEmpty()
    private const val KEY = "messenger_log"
    private val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.KOREA)

    /** 대화별 마지막 답장 통로(알림이 떠 있는 동안만 쓸 수 있음). 알림이 사라지면 지운다 */
    private val replyActions = java.util.concurrent.ConcurrentHashMap<String, Notification.Action>()
    /** 알림 key → 대화 key (알림이 사라질 때 통로를 지우려고) */
    private val byNotif = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val ALIAS = mapOf("slack" to "슬랙", "discord" to "디스코드", "whatsappbusiness" to "왓츠앱 비즈니스", "whatsapp" to "왓츠앱",
        "instagram" to "인스타", "인스타그램" to "인스타", "threads" to "스레드", "kakaotalk" to "카톡", "kakao" to "카톡", "카카오톡" to "카톡")

    /** AI 가 "Slack"·"인스타 DM"처럼 써도 우리 이름(슬랙·인스타)으로 */
    fun normApp(s: String): String {
        val t = s.trim(); val l = t.lowercase().replace(" ", "")
        ALIAS.entries.firstOrNull { l.startsWith(it.key) }?.let { return it.value }
        return APPS.values.filter { l.startsWith(it.replace(" ", "")) }.maxByOrNull { it.length } ?: t
    }

    /** 대화 이름 비교용: 앞의 #, 대소문자, 띄어쓰기 차이를 없앤다 */
    fun normConv(s: String) = s.trim().removePrefix("#").trim().lowercase().replace(Regex("\\s+"), " ")

    /** 답장 통로 찾기. 엉뚱한 방에 보내지 않도록 이름이 (#·대소문자·띄어쓰기만 빼고) 같을 때만 */
    fun matchKey(keys: Collection<String>, app: String, conv: String): String? {
        val a = normApp(app); val c = normConv(conv)
        return keys.firstOrNull { it.substringBefore('|') == a && normConv(it.substringAfter('|')) == c }
    }

    /** 받은 메시지(보낸 사람, 글, 보낸 시각 0=모름) 가운데 새 것만 기록에 더한다. 더한 개수를 돌려준다 */
    fun merge(a: JSONArray, app: String, conv: String, msgs: List<Triple<String, String, Long>>, now: Long): Int {
        var added = 0
        for ((from, text, ts) in msgs) {
            var dup = false; var seenConv = false
            for (i in a.length() - 1 downTo maxOf(0, a.length() - 80)) {
                val o = a.getJSONObject(i)
                if (o.optString("app") != app || o.optString("conv") != conv) continue
                val same = o.optString("from") == from && o.optString("text") == text
                // 시각을 아는 메시지는 시각까지 같아야 같은 것(같은 말을 두 번 보낸 것은 살린다). 모르면 그 대화의 마지막 것과만 비교
                if (same && (if (ts > 0 && o.has("ts")) o.optLong("ts") == ts else (ts > 0 || !seenConv))) { dup = true; break }
                seenConv = true
                if (ts <= 0L) break
            }
            if (dup) continue
            val e = JSONObject().put("app", app).put("conv", conv).put("from", from).put("text", text).put("at", if (ts > 0) ts else now)
            if (ts > 0) e.put("ts", ts)
            a.put(e); added++
        }
        while (a.length() > 200) a.remove(0)
        return added
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun log(ctx: Context): JSONArray = runCatching { JSONArray(sp(ctx).getString(KEY, "[]")) }.getOrDefault(JSONArray())

    fun enabled(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
        return flat.contains(ComponentName(ctx, MessengerListener::class.java).flattenToString())
    }

    fun installed(ctx: Context, pkg: String) = runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

    fun openSettings(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** 대화 이름: 앱 + 알림 제목(대화방·보낸 사람) */
    private fun convKey(app: String, conv: String) = "$app|$conv"

    /** 문자 앱(RCS·채팅+ 포함). 진행 중인 김치 문자 대화의 답장이면 김치가 이어서 대화한다 */
    private val SMS_APPS = setOf("com.samsung.android.messaging", "com.google.android.apps.messaging")
    private val lastSms = HashMap<String, String>()

    /** 문자 알림 제목 → 보낸 번호. 저장 안 된 번호는 제목이 번호 그대로이고, 저장된 사람은 연락처에서 찾는다(권한이 없거나 여럿이면 모름) */
    fun senderNumber(ctx: Context, title: String): String? {
        val t = title.filter { Character.getType(it) != Character.FORMAT.toInt() }.trim()
        if (t.isNotEmpty() && t.all { it.isDigit() || it in "+()- " }) return t.filter { it.isDigit() || it == '+' }.takeIf { Shop.isMobile(it) }
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        val found = LinkedHashMap<String, String>()   // 끝 8자리 → 번호(같은 번호를 다르게 적어 둔 것은 하나로)
        runCatching {
            ctx.contentResolver.query(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " = ?", arrayOf(t), null)?.use { c ->
                while (c.moveToNext()) c.getString(0)?.filter { it.isDigit() || it == '+' }?.takeIf { Shop.isMobile(it) }?.let { found.putIfAbsent(Shop.tail(it), it) } }
        }
        return found.values.singleOrNull()
    }

    private fun onSmsApp(ctx: Context, sbn: StatusBarNotification, restore: Boolean) {
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras ?: return
        val title = (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim().orEmpty()
        val msgs = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages
        val text = (msgs?.lastOrNull()?.text ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (title.isEmpty() || text.isEmpty()) return
        val chat = SmsChat.findByTitle(ctx, title) ?: run {
            // 예약 모드: 채팅+(RCS)로 온 예약은 문자 수신 신호(SMS_RECEIVED)가 없어 알림으로만 알 수 있다(2026-11-26 원스토어 재반려 원인).
            // 옛 알림을 다시 읽는 때(restore)에는 받지 않는다 — 지난 문자에 답장이 나가면 안 된다
            if (!restore && Sms.allowed(ctx) && Shop.smsOn(ctx)) senderNumber(ctx, title)?.let { number ->
                if (ReserveCampaign.incoming(ctx, number, text, sbn.postTime)) return
                if (Shop.wants(text, number, Shop.talking(ctx, number))) Shop.onIncoming(ctx, number, text)
            }
            return
        }
        val timestamp = msgs?.lastOrNull()?.timestamp?.takeIf { it > 0 } ?: sbn.postTime
        if (restore && (!chat.optBoolean("asAssistant") || chat.optLong("startedAt") <= 0 ||
                timestamp < chat.optLong("startedAt"))) return
        if (lastSms[title] == text) return
        lastSms[title] = text
        // 문자(SMS)로도 같은 게 오면 SmsReceiver 가 처리하므로, 최근에 받은 SMS 와 같으면 건너뛴다
        com.kekestudio.kimchi.SmsChat.onIncoming(ctx, chat.optString("number"), text, timestamp)
    }

    /** restore=true: 서비스가 다시 붙었을 때 떠 있는 알림을 다시 읽는 것(문자 대화는 건드리지 않는다 — 옛 문자에 자동 답장이 나가면 안 됨) */
    fun onPosted(ctx: Context, sbn: StatusBarNotification, restore: Boolean = false) {
        if (sbn.packageName in SMS_APPS) { runCatching { onSmsApp(ctx, sbn, restore) }; return }
        val app = APPS[sbn.packageName] ?: return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras ?: return
        val conv = convName(sbn.packageName, ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            ex.getCharSequence(Notification.EXTRA_TITLE)?.toString(), ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        // 여러 줄 대화형(MessagingStyle)이면 묶여 온 메시지 전부, 아니면 본문 하나
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val msgs = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages.orEmpty()
            .mapNotNull { m -> m.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { Triple(m.person?.name?.toString() ?: title, it.take(1000), m.timestamp) } }
            .ifEmpty {
                val t = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
                if (t.isEmpty()) emptyList() else listOf(Triple(title, t.take(1000), 0L))
            }
        if (msgs.isEmpty() || conv.isEmpty()) return
        n.actions?.firstOrNull { a -> a.remoteInputs?.isNotEmpty() == true }?.let { replyActions[convKey(app, conv)] = it; byNotif[sbn.key] = convKey(app, conv) }
        val a = log(ctx)
        if (merge(a, app, conv, msgs, System.currentTimeMillis()) > 0) sp(ctx).edit().putString(KEY, a.toString()).apply()
    }

    /** 알림이 사라지면 그 대화의 답장 통로도 지운다(같은 대화의 다른 알림이 남아 있으면 둔다) */
    fun onRemoved(sbn: StatusBarNotification) {
        val k = byNotif.remove(sbn.key) ?: return
        if (!byNotif.containsValue(k)) replyActions.remove(k)
    }

    /** 시험용(개발 빌드의 시험 통로만): 대화에 가짜 답장 통로를 걸어 둔다. 보내면 TestReplyReceiver 가 기록 */
    fun seedReply(ctx: Context, app: String, conv: String) {
        val pi = PendingIntent.getBroadcast(ctx, convKey(app, conv).hashCode(), Intent(ctx, TestReplyReceiver::class.java).putExtra("conv", conv),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        replyActions[convKey(app, conv)] = Notification.Action.Builder(null, "답장", pi)
            .addRemoteInput(android.app.RemoteInput.Builder("reply").build()).build()
    }

    fun canReply(app: String, conv: String) = matchKey(replyActions.keys, app, conv) != null

    /** 도구용 목록: 최근 것부터 */
    fun recent(ctx: Context, app: String, query: String, n: Int): String {
        if (!enabled(ctx)) return "메신저 연결(알림 읽기 허용)이 꺼져 있음. 사용자에게 🔗 연결 → 슬랙·디스코드·왓츠앱·카톡 을 눌러 '김치' 알림 접근을 켜 달라고 할 것"
        val a = log(ctx); val out = StringBuilder(); var c = 0
        for (i in a.length() - 1 downTo 0) {
            val o = a.getJSONObject(i)
            if (app.isNotBlank() && !o.optString("app").contains(normApp(app))) continue
            if (query.isNotBlank() && !(o.optString("conv") + " " + o.optString("from") + " " + o.optString("text")).contains(query, true)) continue
            val k = convKey(o.optString("app"), o.optString("conv"))
            out.append("[${o.optString("app")}] ${o.optString("conv")} · ${o.optString("from")} · ${fmt.format(Date(o.optLong("at")))}${if (replyActions.containsKey(k)) " · 답장 가능" else ""}\n  ${o.optString("text").take(300)}\n")
            if (++c >= n) break
        }
        return out.toString().ifEmpty { "(받은 메신저 알림 없음 — 김치를 연결한 뒤에 온 알림만 보임)" }
    }

    /** 카드에서 '답장 보내기'를 눌렀을 때: 알림의 답장 칸으로 보낸다 */
    fun reply(ctx: Context, app: String, conv: String, text: String): String {
        val key = matchKey(replyActions.keys, app, conv)
        val act = key?.let { replyActions[it] } ?: return "그 대화의 알림이 없어 답장할 수 없어요. ${app}에서 직접 답해 주세요"
        val ri = act.remoteInputs?.firstOrNull() ?: return "답장 칸이 없는 알림이에요"
        val intent = Intent(); val b = Bundle()
        android.app.RemoteInput.addResultsToIntent(act.remoteInputs, intent, b.apply { putCharSequence(ri.resultKey, text) })
        return runCatching { act.actionIntent.send(ctx, 0, intent); "${key.replace("|", " · ")} 에 답장했어요" }
            .getOrElse { if (it is PendingIntent.CanceledException) "알림이 이미 사라져서 못 보냈어요. ${app}에서 직접 답해 주세요" else "보내기 실패: ${it.message}" }
    }
}

/** 시험용 답장 받는 곳: 알림 답장 칸으로 들어온 글을 로그에 남긴다(개발 빌드만) */
class TestReplyReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!BuildConfig.DEBUG) return
        val t = android.app.RemoteInput.getResultsFromIntent(intent)?.getCharSequence("reply")
        android.util.Log.i("KB", "test_reply ${intent.getStringExtra("conv")} => $t")
    }
}

class MessengerListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        runCatching { Messengers.onPosted(applicationContext, sbn) }
    }
    /** 앱이 꺼졌다 켜져도 떠 있는 알림의 답장 통로를 되살린다 */
    override fun onListenerConnected() {
        runCatching { activeNotifications?.forEach { Messengers.onPosted(applicationContext, it, restore = true) } }
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        runCatching { Messengers.onRemoved(sbn) }
    }
}
