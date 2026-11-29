package com.kekestudio.kimchi

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

@Suppress("DEPRECATION")
class PhoneCallActivity : Activity() {
    private lateinit var box: LinearLayout
    private val redraw: () -> Unit = { render() }
    private var keypad = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (android.os.Build.VERSION.SDK_INT < 27) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        keypad = state?.getBoolean("keypad") ?: intent.getBooleanExtra("keypad", false)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 80, 32, 48) }
        setContentView(ScrollView(this).apply { addView(box) })
    }

    override fun onNewIntent(data: Intent) {
        super.onNewIntent(data)
        if (data.getBooleanExtra("keypad", false)) keypad = true
        render()
    }
    override fun onStart() { super.onStart(); KimchiInCallService.refreshUi = redraw; render() }
    override fun onStop() {
        if (KimchiInCallService.refreshUi === redraw) KimchiInCallService.refreshUi = null
        super.onStop()
    }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putBoolean("keypad", keypad) }

    private fun button(text: String, parent: LinearLayout = box, action: () -> Unit) {
        parent.addView(Button(this).apply { this.text = text; setOnClickListener { action() } })
    }

    private fun render() {
        val service = KimchiInCallService.current
        val calls = service?.callsById?.values?.filter { it.state != Call.STATE_DISCONNECTED }.orEmpty()
        if (service == null || calls.isEmpty()) { finish(); return }
        box.removeAllViews()
        calls.sortedBy { if (it.state == Call.STATE_RINGING) 0 else 1 }.forEach { call ->
            val state = when (call.state) {
                Call.STATE_RINGING -> "수신 전화"
                Call.STATE_HOLDING -> "대기 중"
                Call.STATE_ACTIVE -> "통화 중"
                Call.STATE_SELECT_PHONE_ACCOUNT -> "발신 SIM 선택"
                Call.STATE_DISCONNECTING -> "종료 중"
                else -> "연결 중"
            }
            box.addView(TextView(this).apply { text = state; textSize = 18f })
            box.addView(TextView(this).apply { text = KimchiInCallService.label(call); textSize = 28f })
            if (call.state == Call.STATE_RINGING) {
                button("받기") { call.answer(VideoProfile.STATE_AUDIO_ONLY) }
                button("거절") { call.reject(false, null) }
            } else {
                if (call.state == Call.STATE_SELECT_PHONE_ACCOUNT) {
                    val accounts = call.details.intentExtras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS).orEmpty()
                    accounts.forEachIndexed { i, account ->
                        val label = runCatching { getSystemService(TelecomManager::class.java).getPhoneAccount(account)?.label }.getOrNull()
                        button(label?.toString() ?: "SIM ${i + 1}") { call.phoneAccountSelected(account, false) }
                    }
                }
                if (call.details.can(Call.Details.CAPABILITY_HOLD)) {
                    if (call.state == Call.STATE_HOLDING) button("통화 재개") { call.unhold() }
                    if (call.state == Call.STATE_ACTIVE) button("대기") { call.hold() }
                }
                button("끊기") { call.disconnect() }
            }
        }
        val active = calls.firstOrNull { it.state == Call.STATE_ACTIVE } ?: return
        val audio = service.callAudioState
        if (audio != null) {
            button(if (audio.isMuted) "음소거 해제" else "음소거") { service.setMuted(!audio.isMuted) }
            val routes = listOf(CallAudioState.ROUTE_EARPIECE to "수화기", CallAudioState.ROUTE_SPEAKER to "스피커",
                CallAudioState.ROUTE_WIRED_HEADSET to "이어폰", CallAudioState.ROUTE_BLUETOOTH to "블루투스")
                .filter { (route, _) -> audio.supportedRouteMask and route != 0 }
            if (routes.size > 1) button("오디오 출력") {
                AlertDialog.Builder(this).setTitle("오디오 출력").setItems(routes.map { it.second }.toTypedArray()) { _, i ->
                    service.setAudioRoute(routes[i].first)
                }.show()
            }
        }
        button(if (keypad) "키패드 닫기" else "키패드") { keypad = !keypad; render() }
        if (keypad) listOf("123", "456", "789", "*0#").forEach { digits ->
            val row = LinearLayout(this)
            box.addView(row)
            digits.forEach { digit -> button(digit.toString(), row) {
                active.playDtmfTone(digit)
                Handler(Looper.getMainLooper()).postDelayed({ active.stopDtmfTone() }, 140)
            } }
        }
    }
}
