package com.kekestudio.kimchi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 단체 문자: 사용자가 카드에서 "N명에게 보내기"를 눌러야만 보낸다.
 * 3초 간격·한 번 최대 100명·하루 300건(통신사 스팸 차단·실수 방지). {이름} 은 사람마다 바꿔 넣는다.
 */
object BulkSms {
    const val MAX_BATCH = 100
    const val MAX_DAY = 300
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.KOREA).format(Date())

    fun sentToday(ctx: Context): Int = if (sp(ctx).getString("bulk_day", "") == today()) sp(ctx).getInt("bulk_count", 0) else 0
    private fun addToday(ctx: Context, n: Int) {
        sp(ctx).edit().putString("bulk_day", today()).putInt("bulk_count", sentToday(ctx) + n).apply()
    }

    fun personalize(body: String, name: String) = body.replace("{이름}", name.ifBlank { "" }).replace(Regex("\\s{2,}"), " ").trim()

    /** 카드 확인 뒤 보내기 시작 */
    fun start(ctx: Context, recipients: JSONArray, body: String): String {
        val n = minOf(recipients.length(), MAX_BATCH)
        val left = MAX_DAY - sentToday(ctx)
        if (left <= 0) return "오늘 보낼 수 있는 단체 문자(${MAX_DAY}건)를 다 썼어요. 내일 다시 해 주세요"
        val take = minOf(n, left)
        val list = JSONArray((0 until take).map { recipients.getJSONObject(it) })
        sp(ctx).edit().putString("bulk_job", JSONObject().put("to", list).put("body", body).toString()).apply()
        sp(ctx).edit().putInt("bulk_done", 0).putInt("bulk_total", take).putBoolean("bulk_running", true).apply()
        WorkManager.getInstance(ctx).enqueueUniqueWork(WORK, androidx.work.ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BulkSmsWorker>().setInputData(workDataOf("n" to take)).build())
        return "${take}명에게 3초 간격으로 보내기 시작했어요(약 ${take * 3 / 60 + 1}분)" + if (take < recipients.length()) " · 나머지 ${recipients.length() - take}명은 한도 때문에 빠졌어요" else ""
    }

    const val WORK = "bulk_sms"
    /** 보내는 중이면 (보낸 수, 전체) */
    fun progress(ctx: Context): Pair<Int, Int>? =
        if (sp(ctx).getBoolean("bulk_running", false)) sp(ctx).getInt("bulk_done", 0) to sp(ctx).getInt("bulk_total", 0) else null
    internal fun setDone(ctx: Context, n: Int, running: Boolean) = sp(ctx).edit().putInt("bulk_done", n).putBoolean("bulk_running", running).apply()
    /** 남은 사람에게는 안 보낸다 */
    fun stop(ctx: Context) { WorkManager.getInstance(ctx).cancelUniqueWork(WORK); sp(ctx).edit().putBoolean("bulk_running", false).apply() }

    fun job(ctx: Context): JSONObject? = sp(ctx).getString("bulk_job", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
    fun countDone(ctx: Context, n: Int) = addToday(ctx, n)
}

class BulkSmsWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val job = BulkSms.job(ctx) ?: return Result.success()
        val to = job.getJSONArray("to"); val body = job.getString("body")
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("bulk", ctx.tr(R.string.b_ch_bulk), NotificationManager.IMPORTANCE_LOW))
        var ok = 0; var fail = 0
        val stopIt = androidx.work.WorkManager.getInstance(ctx).createCancelPendingIntent(id)
        // 누른 뒤 5초는 되돌릴 수 있게 기다린다
        delay(5000)
        for (i in 0 until to.length()) {
            if (isStopped) break
            val r = to.getJSONObject(i)
            val res = runCatching { Sms.send(ctx, r.optString("number"), BulkSms.personalize(body, r.optString("name"))) }.getOrElse { "실패" }
            if (res.contains("실패") || res.contains("이상")) fail++ else ok++
            runCatching {
                nm.notify(4001, NotificationCompat.Builder(ctx, "bulk").setSmallIcon(android.R.drawable.sym_action_email)
                    .setContentTitle(ctx.tr(R.string.b_bulk_progress, i + 1, to.length())).setProgress(to.length(), i + 1, false).setOngoing(true)
                    .addAction(0, ctx.tr(R.string.b_pause), stopIt).build())
            }
            BulkSms.setDone(ctx, i + 1, true)
            delay(3000)
        }
        BulkSms.setDone(ctx, ok + fail, false)
        BulkSms.countDone(ctx, ok)
        nm.cancel(4001)
        val msg = (if (isStopped) ctx.tr(R.string.b_bulk_paused, ok, to.length() - ok - fail) else ctx.tr(R.string.b_bulk_done, ok)) + if (fail > 0) ctx.tr(R.string.b_bulk_failed, fail) else ""
        runCatching { nm.notify(4002, NotificationCompat.Builder(ctx, "bulk").setSmallIcon(android.R.drawable.sym_action_email).setContentTitle(msg).setAutoCancel(true).build()) }
        val store = Store(ctx); val msgs = store.messages(); msgs.add(Msg("assistant", msg)); store.saveMessages(msgs)
        return Result.success()
    }
}
