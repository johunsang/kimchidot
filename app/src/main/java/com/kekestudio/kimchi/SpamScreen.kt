package com.kekestudio.kimchi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.core.app.NotificationCompat
import com.kekestudio.kimchi.tools.spam.NumberCheckTool

/**
 * 걸려 오는 전화 가려내기: 모르는 번호로 전화가 오면 벨이 울리는 동안 스팸 신고가 있는지 찾아 알림으로 띄운다.
 * 전화를 끊거나 막지는 않는다(받을지는 사용자가 정한다). 연락처에 있는 번호는 보지 않는다. 폰에서 직접 찾고 우리 서버를 거치지 않는다.
 * 쓰려면 사용자가 "스팸 전화 가려내기"를 켜야 한다(안드로이드의 통화 가려내기 앱으로 지정).
 */
class SpamScreen : CallScreeningService() {
    override fun onScreenCall(d: Call.Details) {
        respondToCall(d, CallResponse.Builder().build())   // 막지 않고 그대로 울리게
        if (Build.VERSION.SDK_INT >= 29 && d.callDirection != Call.Details.DIRECTION_INCOMING) return
        val n = d.handle?.schemeSpecificPart.orEmpty()
        val ctx = applicationContext
        Thread { runCatching { check(ctx, n) } }.start()
    }

    companion object {
        fun roleHeld(ctx: Context): Boolean = Build.VERSION.SDK_INT >= 29 && ctx.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        fun roleIntent(ctx: Context) = if (Build.VERSION.SDK_INT >= 29) ctx.getSystemService(RoleManager::class.java)?.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING) else null

        /** 알릴 만한가: 번호가 있고(발신 표시 제한 아님), 연락처에 없고, 판정이 주의·위험일 때만 */
        fun worth(digits: Int, inContacts: Boolean, verdict: String) = digits >= 8 && !inContacts && (verdict.startsWith("위험") || verdict.startsWith("주의"))

        fun check(ctx: Context, number: String) {
            val d = number.filter { it.isDigit() }
            val known = runCatching { SmsChat.contactName(ctx, number).isNotEmpty() }.getOrDefault(false)
            if (d.length < 8 || known) return
            val r = NumberCheckTool.check(number)
            if (!worth(d.length, known, r.verdict)) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("spam_call", "스팸 의심 전화", NotificationManager.IMPORTANCE_HIGH))
            runCatching {
                nm.notify(d.takeLast(6).toInt() + 40000, NotificationCompat.Builder(ctx, "spam_call").setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setContentTitle("📵 " + ctx.tr(R.string.t_sp_title)).setContentText(NumberCheckTool.shown(ctx, r))
                    .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_CALL).setTimeoutAfter(120_000).setAutoCancel(true).build())
            }
        }
    }
}
