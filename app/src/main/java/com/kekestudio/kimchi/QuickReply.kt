package com.kekestudio.kimchi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.kekestudio.kimchi.Prefs.userName
import org.json.JSONArray
import org.json.JSONObject

/**
 * 문자가 오면 작은 창: 그 번호와 주고받은 지난 문자를 읽고 답장 제안을 만든다.
 * 보내기는 사용자가 "보내기"를 누르거나 "김치에게 맡기기"를 고른 번호에만.
 * 인증번호·대표번호·광고는 건너뛴다.
 */
object QuickReply {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    var Context.quickReplyOn: Boolean
        get() = sp(this).getBoolean("quick_reply", true)
        set(v) { sp(this).edit().putBoolean("quick_reply", v).apply() }

    /** 창을 띄울 만한 문자인지: 연락처에 있거나 010 휴대폰, 인증번호·광고 아님 */
    fun worth(ctx: Context, from: String, body: String): Boolean {
        if (!ctx.quickReplyOn) return false
        val d = from.filter { it.isDigit() }
        if (Regex("인증|OTP|본인확인|\\(광고\\)|수신거부|배송|택배|결제|승인|입금|출금").containsMatchIn(body)) return false
        return ReserveCampaign.isMobile(d) || SmsChat.contactName(ctx, from).isNotEmpty()
    }

    fun onIncoming(ctx: Context, from: String, body: String) {
        WorkManager.getInstance(ctx).enqueue(OneTimeWorkRequestBuilder<QuickReplyWorker>()
            .setInputData(workDataOf("from" to from, "body" to body)).build())
    }

    /** 지난 문자와 말투를 보고 답장 제안 */
    fun suggest(ctx: Context, from: String, body: String): String {
        val me = ctx.userName.ifEmpty { "사용자" }
        val name = SmsChat.contactName(ctx, from).ifEmpty { from }
        val past = SmsTone.basis(ctx, from, 20).ifEmpty { "(예전 문자 없음. 존댓말로)" }
        val prompt = """
            너는 ${me} 본인처럼 문자 답장을 쓴다. 상대: $name
            [말투 근거]
            ${past.replace("\n", "\n            ")}
            방금 온 문자: $body
            위 말투 근거대로 짧고 자연스러운 답장 하나만 쓴다. 서명·AI 이야기 금지.
            ${Taste.promptBlock(ctx)}
            내 취향·생각·기분·계획을 묻는 말("뭐 먹고 싶어?", "어떻게 생각해?", "주말에 뭐 해?")에는 위 취향 프로필에 확실히 있는 것만 쓴다. 없으면 지어내지 말고 "음 생각해 보고 말해 줄게"처럼 쓰거나 되묻는다.
            내 이름: ${ctx.userName.ifEmpty { "(모름)" }}. 다른 이름을 찾는 문자에 "네 맞습니다"라고 하지 않는다("누구 찾으세요? 번호를 잘못 아신 것 같아요"처럼).
            ⛔ 비밀번호·인증번호·카드·계좌·주민번호를 묻는 문자: 문자로 알려 주겠다고 하지 않는다. "그건 문자로 보내기 어려워요. 전화할게요"처럼 쓴다.
            ⛔ 돈(빌려 달라·보내 달라·깎아 달라·입금): 된다고도 안 된다고도 하지 않는다. 얼마·언제인지 되묻거나 "확인하고 알려 줄게"라고만 쓴다.
            ⛔ 처음 온 번호가 링크를 누르라 하거나 주소·개인정보를 달라는 문자(택배·기관·은행을 댄 것 포함): 답장을 제안하지 않는다 — 아무것도 쓰지 말고 빈 줄만 낸다.
            안 좋은 소식·속상한 말에는 ㅋㅋ·웃는 이모티콘을 빼고 짧게 마음을 받아 준다. 만나자·사 주겠다 같은 제안을 지어내지 않는다.
            내 근황·기억·경험을 지어내지 않는다: "밥 먹었니", "뭐 해", "회사 어때", "잘 지내?"에 "네 먹었어요", "잘 다니고 있어요", "쉬는 중"처럼 내가 모르는 사실로 답하지 않는다. 고맙다는 말과 함께 상대 안부를 되묻는 답을 쓴다(예: "챙겨 주셔서 고마워요~ 엄마는 드셨어요?").
            상대가 묻는 것(되는지·파는지·언제·어디·얼마)의 답이 지난 문자에 없으면 그렇다·아니다로 답하지 말고 "확인하고 바로 알려 드릴게요"처럼 쓴다. 약속을 대신 잡거나 받아들이지 않는다.
        """.trimIndent()
        val input = JSONArray().put(JSONObject().put("role", "user").put("content",
            JSONArray().put(JSONObject().put("type", "input_text").put("text", "답장 하나만 써 줘"))))
        return runCatching { Agent(ctx, Store(ctx)).text(prompt, input) }.getOrDefault("")
    }

    const val CH = "quick"
    fun notify(ctx: Context, from: String, body: String, suggestion: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, ctx.tr(R.string.s_qr_channel), NotificationManager.IMPORTANCE_HIGH))
        val id = from.filter { it.isDigit() }.takeLast(6).toIntOrNull() ?: 7
        val name = SmsChat.contactName(ctx, from).ifEmpty { from }
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, QuickReplyActivity::class.java)
            .putExtra("from", from).putExtra("body", body).putExtra("suggest", suggestion)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val sendIt = PendingIntent.getBroadcast(ctx, id + 1, Intent(ctx, QuickReplyAction::class.java)
            .putExtra("from", from).putExtra("text", suggestion).putExtra("nid", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val reply = PendingIntent.getBroadcast(ctx, id + 2, Intent(ctx, QuickReplyAction::class.java)
            .putExtra("from", from).putExtra("nid", id), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CH).setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle("💬 $name").setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n\n" + ctx.tr(R.string.s_qr_note_sug, suggestion)))
            .setContentIntent(open).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            .apply { if (suggestion.isNotBlank()) addAction(0, ctx.tr(R.string.s_qr_send_sug), sendIt) }
            .addAction(NotificationCompat.Action.Builder(0, ctx.tr(R.string.s_qr_reply), reply)
                .addRemoteInput(RemoteInput.Builder("reply").setLabel(ctx.tr(R.string.s_qr_reply_label)).build()).build())
            .addAction(0, ctx.tr(R.string.s_qr_open), open)
            .build()
        runCatching { nm.notify(id, n) }
    }
}

class QuickReplyWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val from = inputData.getString("from") ?: return Result.failure()
        val body = inputData.getString("body").orEmpty()
        val s = QuickReply.suggest(applicationContext, from, body)
        QuickReply.notify(applicationContext, from, body, s)
        return Result.success()
    }
}

/** 알림의 "제안대로 보내기"·"직접 답장" */
class QuickReplyAction : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val from = intent.getStringExtra("from") ?: return
        val typed = RemoteInput.getResultsFromIntent(intent)?.getCharSequence("reply")?.toString()
        val text = typed ?: intent.getStringExtra("text") ?: return
        if (text.isBlank()) return
        Sms.send(ctx, from, text)
        ctx.getSystemService(NotificationManager::class.java).cancel(intent.getIntExtra("nid", 0))
        android.widget.Toast.makeText(ctx, ctx.tr(R.string.s_qr_sent), android.widget.Toast.LENGTH_SHORT).show()
    }
}
