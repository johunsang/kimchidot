package com.kekestudio.kimchi.tools.spam

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import com.kekestudio.kimchi.tools.ToolText

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.kekestudio.kimchi.SmsChat
import com.kekestudio.kimchi.WebText
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `number_check`: 모르는 번호를 공개 웹 검색(신고 내역)으로 확인. 연락처에 있으면 그 이름 */
class NumberCheckTool : AgentTool {
    override val name = "number_check"
    override fun schema(): JSONObject = fn(name,
        "📵 모르는 번호 확인: 연락처에 있는지 보고, 없으면 네이버 검색의 공개 신고 내역(스팸·대출 광고·보험·보이스피싱 등)으로 판단해 '대출 광고로 신고 12건'처럼. " +
            "검색에 없는 건 지어내지 않고 '정보 없음'. 결과는 show_info 카드로. 사용자 대신 전화·문자로 확인하지 않는다",
        JSONObject().put("number", s("전화번호")), listOf("number"))
    override fun label(a: JSONObject) = "📵 ${ToolText.t(R.string.t_lb_001)} · ${SpamCheck.format(a.optString("number"))}"

    override fun run(env: ToolEnv, a: JSONObject): String {
        val n = a.optString("number"); if (n.count { it.isDigit() } < 7) return "번호가 너무 짧음"
        val name = runCatching { SmsChat.contactName(env.ctx, n) }.getOrDefault("")
        if (name.isNotEmpty()) return "${SpamCheck.format(n)} · 연락처에 저장된 번호: $name"
        return check(n).line() + "\n근거: 네이버 검색 '${SpamCheck.format(n)} 스팸' (공개 신고 글)"
    }

    companion object {
        /** 알림 한 줄: 한국어면 원래 줄, 아니면 번호·판정·신고 수만(신고 종류는 한국어 낱말이라 뺀다) */
        fun shown(ctx: Context, r: SpamCheck.Result): String = if (com.kekestudio.kimchi.Lang.isKo(ctx)) r.line() else
            "${r.number} · " + ctx.tr(if (r.verdict.startsWith("위험")) R.string.t_sp_danger else R.string.t_sp_caution) +
                (if (r.reports > 0) " · " + ctx.tr(R.string.t_sp_reports, r.reports) else "")

        fun check(n: String): SpamCheck.Result = SpamCheck.analyze(n, runCatching { WebText.fetch(SpamCheck.searchUrl(n), mainOnly = true) }.getOrDefault(""))

        /** 모르는 번호 문자가 오면 백그라운드에서 확인해 알림(설정 'spam_check' 가 켜져 있을 때만, 결과가 주의·위험일 때만) */
        fun onIncoming(ctx: Context, from: String) {
            val sp = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
            if (!sp.getBoolean("spam_check", true)) return
            val d = from.filter { it.isDigit() }
            if (d.length < 8 || SmsChat.contactName(ctx, from).isNotEmpty()) return
            // 같은 번호는 하루 한 번만
            val key = "spam_seen_$d"; val now = System.currentTimeMillis()
            if (now - sp.getLong(key, 0) < 86_400_000L) return
            sp.edit().putLong(key, now).apply()
            Thread {
                val r = runCatching { check(from) }.getOrNull() ?: return@Thread
                if (!r.verdict.startsWith("위험") && !r.verdict.startsWith("주의")) return@Thread
                val nm = ctx.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(NotificationChannel("spam", ctx.tr(R.string.t_ch_spam), NotificationManager.IMPORTANCE_DEFAULT))
                runCatching { nm.notify(d.takeLast(6).toInt() + 30000, NotificationCompat.Builder(ctx, "spam").setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setContentTitle("📵 " + ctx.tr(R.string.t_sp_title)).setContentText(shown(ctx, r)).setAutoCancel(true).build()) }
            }.start()
        }
    }
}
