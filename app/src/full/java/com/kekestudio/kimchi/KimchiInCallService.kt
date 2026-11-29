package com.kekestudio.kimchi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import java.util.UUID

@Suppress("DEPRECATION")
class KimchiInCallService : InCallService() {
    companion object {
        var current: KimchiInCallService? = null
            private set
        var refreshUi: (() -> Unit)? = null
        private const val NOTIFICATION = 3401
        fun label(call: Call): String {
            val details = call.details
            if (details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED) return "발신번호 표시 제한"
            return details.callerDisplayName?.takeIf { details.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED }
                ?: details.handle?.schemeSpecificPart ?: "전화"
        }
    }

    val callsById = linkedMapOf<String, Call>()
    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = update()
        override fun onDetailsChanged(call: Call, details: Call.Details) = update()
    }
    private val notifications get() = getSystemService(NotificationManager::class.java)
    override fun onCreate() { super.onCreate(); current = this }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        callsById[UUID.randomUUID().toString()] = call
        call.registerCallback(callback)
        update()
        if (call.state == Call.STATE_RINGING) scheduleAutoAnswer(call)
        if (call.state != Call.STATE_RINGING) onBringToForeground(false)
    }

    private fun scheduleAutoAnswer(call: Call) {
        val prefs = getSharedPreferences("phone_auto_answer", MODE_PRIVATE)
        val expected = prefs.getString("number", null) ?: return
        val details = call.details
        if (details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED || details.handle?.scheme != "tel") return
        if (android.telephony.PhoneNumberUtils.stripSeparators(details.handle.schemeSpecificPart) != expected) return
        android.os.Handler(mainLooper).postDelayed({
            if (current === this && callsById.size == 1 && call in callsById.values &&
                call.state == Call.STATE_RINGING && prefs.getString("number", null) == expected &&
                call.details.handlePresentation == TelecomManager.PRESENTATION_ALLOWED &&
                call.details.handle == details.handle &&
                getSystemService(TelecomManager::class.java).defaultDialerPackage == packageName) {
                call.answer(VideoProfile.STATE_AUDIO_ONLY)
                onBringToForeground(false)
            }
        }, 5000)
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        callsById.values.remove(call)
        update()
        super.onCallRemoved(call)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) { refreshUi?.invoke() }
    override fun onBringToForeground(showDialpad: Boolean) {
        val intent = screen().putExtra("keypad", showDialpad)
        runCatching { startActivity(intent) }
    }

    private fun screen() = Intent(this, PhoneCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    private fun action(id: String, name: String): PendingIntent {
        val intent = Intent(this, PhoneCallAction::class.java).setAction(name)
            .setData(Uri.fromParts("kimchi-call", id, null))
        return PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun update() {
        refreshUi?.invoke()
        val active = callsById.entries.firstOrNull { it.value.state == Call.STATE_RINGING }
            ?: callsById.entries.firstOrNull { it.value.state != Call.STATE_DISCONNECTED }
        if (active == null) { notifications.cancel(NOTIFICATION); return }
        val (id, call) = active
        val incoming = call.state == Call.STATE_RINGING
        val channel = if (incoming) "phone_incoming" else "phone_ongoing"
        val title = if (incoming) "전화가 왔어요" else "통화 중"
        notifications.createNotificationChannel(NotificationChannel(channel, if (incoming) "수신 전화" else "진행 중인 전화",
            if (incoming) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_LOW).apply {
            setSound(null, null)
        })
        val open = PendingIntent.getActivity(this, 0, screen(), PendingIntent.FLAG_IMMUTABLE)
        val end = action(id, if (incoming) "decline" else "end")
        val builder = Notification.Builder(this, channel).setContentTitle(title).setContentText(label(call))
            .setSmallIcon(R.drawable.ic4_phone).setContentIntent(open).setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
        if (incoming) builder.setFullScreenIntent(open, true)
        if (Build.VERSION.SDK_INT >= 31 && incoming) {
            val person = Person.Builder().setName(label(call).ifBlank { "전화" }).build()
            builder.setStyle(Notification.CallStyle.forIncomingCall(person, end, action(id, "answer")))
        } else {
            if (incoming) builder.addAction(Notification.Action.Builder(null, "받기", action(id, "answer")).build())
            builder.addAction(Notification.Action.Builder(null, if (incoming) "거절" else "끊기", end).build())
        }
        notifications.notify(NOTIFICATION, builder.build())
    }

    override fun onDestroy() {
        callsById.values.forEach { it.unregisterCallback(callback) }
        callsById.clear()
        current = null
        notifications.cancel(NOTIFICATION)
        refreshUi?.invoke()
        super.onDestroy()
    }
}

@Suppress("DEPRECATION")
class PhoneCallAction : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val service = KimchiInCallService.current ?: return
        val call = service.callsById[intent.data?.schemeSpecificPart] ?: return
        when (intent.action) {
            "answer" -> if (call.state == Call.STATE_RINGING) {
                call.answer(VideoProfile.STATE_AUDIO_ONLY)
                service.onBringToForeground(false)
            }
            "decline" -> if (call.state == Call.STATE_RINGING) call.reject(false, null)
            "end" -> if (call.state != Call.STATE_RINGING) call.disconnect()
        }
    }
}
