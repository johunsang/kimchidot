package com.kekestudio.kimchi

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 예약 문자: 사용자가 카드에서 "예약하기"를 누른 것만 정한 시각에 보낸다.
 * 목록은 폰(kimchi_prefs)에만 있고, 앱을 다시 켜면 알람을 다시 건다(재부팅 대비).
 */
object SmsLater {
    private const val KEY = "sms_later"
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA)
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)

    fun all(ctx: Context): JSONArray = runCatching { JSONArray(sp(ctx).getString(KEY, "[]")) }.getOrDefault(JSONArray())
    private fun save(ctx: Context, a: JSONArray) = sp(ctx).edit().putString(KEY, a.toString()).apply()

    fun add(ctx: Context, number: String, to: String, body: String, at: String): String {
        val t = runCatching { fmt.parse(at)?.time }.getOrNull() ?: return "보낼 시각을 못 읽었어요"
        if (t < System.currentTimeMillis() + 30_000) return "이미 지났거나 너무 가까운 시각이에요"
        if (number.count { it.isDigit() } < 3) return "번호가 이상해요"
        if (body.isBlank()) return "보낼 글이 없어요"
        if (!Sms.canSend(ctx)) return "문자 보내기 권한이 없어요(설정에서 허용)"
        val id = t.toString().takeLast(9) + (System.nanoTime() % 1000)
        val o = JSONObject().put("id", id).put("number", number).put("to", to).put("body", body).put("at", at).put("t", t)
        val a = all(ctx); a.put(o); save(ctx, a)
        arm(ctx, o)
        return "$at 에 ${to.ifEmpty { number }}에게 보낼게요(예약 문자)"
    }

    fun cancel(ctx: Context, id: String): String {
        val a = all(ctx); val keep = JSONArray(); var hit: JSONObject? = null
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optString("id") == id) hit = o else keep.put(o) }
        if (hit == null) return "그런 예약 문자가 없어요"
        save(ctx, keep)
        ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx, hit))
        return "예약 문자를 지웠어요"
    }

    fun listText(ctx: Context): String {
        val a = all(ctx)
        if (a.length() == 0) return "(예약 문자 없음)"
        return (0 until a.length()).map { a.getJSONObject(it) }.sortedBy { it.optLong("t") }
            .joinToString("\n") { "[${it.optString("id")}] ${it.optString("at")} → ${it.optString("to").ifEmpty { it.optString("number") }}(${it.optString("number")}): ${it.optString("body").take(60)}" }
    }

    /** 앱 시작 때: 남은 예약 다시 걸기, 놓친 것(폰 꺼짐 등)은 바로 보내지 않고 알림만 */
    fun restore(ctx: Context) {
        val a = all(ctx); val keep = JSONArray(); val now = System.currentTimeMillis()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            if (o.optLong("t") > now - 15 * 60_000) { keep.put(o); arm(ctx, o) }   // 알람이 조금 늦는 건 기다린다(15분 안이면 곧 보냄)
            else notify(ctx, ctx.tr(R.string.b_sl_missed_title), ctx.tr(R.string.b_sl_missed_body, o.optString("at"), o.optString("to").ifEmpty { o.optString("number") }))
        }
        save(ctx, keep)
    }

    private fun pi(ctx: Context, o: JSONObject) = PendingIntent.getBroadcast(ctx, o.optString("id").hashCode(),
        Intent(ctx, SmsLaterReceiver::class.java).putExtra("id", o.optString("id")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun arm(ctx: Context, o: JSONObject) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val at = maxOf(o.optLong("t"), System.currentTimeMillis() + 3_000)
        val exact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx, o))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx, o))
    }

    /** 알람이 울리면: 목록에서 꺼내 보내고 알린다 */
    fun fire(ctx: Context, id: String) {
        val a = all(ctx); val keep = JSONArray(); var hit: JSONObject? = null
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optString("id") == id) hit = o else keep.put(o) }
        val o = hit ?: return
        save(ctx, keep)
        val who = o.optString("to").ifEmpty { o.optString("number") }
        val r = if (!Phone.inService(ctx)) ctx.tr(R.string.b_sl_no_service)
            else runCatching { Sms.send(ctx, o.optString("number"), o.optString("body")) }.getOrElse { ctx.tr(R.string.b_fail_msg, it.message.orEmpty()) }
        notify(ctx, ctx.tr(R.string.b_sl_title, who), "${o.optString("body").take(40)} — $r")
    }

    private fun notify(ctx: Context, title: String, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sms_later", ctx.tr(R.string.b_ch_sms_later), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 7, Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, "sms_later").setSmallIcon(android.R.drawable.sym_action_email)
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { nm.notify((System.currentTimeMillis() % 100000).toInt(), n) }
    }
}

class SmsLaterReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        SmsLater.fire(ctx, intent.getStringExtra("id") ?: return)
    }
}
