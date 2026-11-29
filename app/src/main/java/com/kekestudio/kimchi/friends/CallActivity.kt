package com.kekestudio.kimchi.friends

import com.kekestudio.kimchi.tr
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.text
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoCapturer
import org.webrtc.VideoTrack

/**
 * 친구 김치와 영상전화(WebRTC, 폰끼리 직접 연결 — 안 되면 Cloudflare TURN 중계).
 * 신호(SDP·ICE)는 RtcSignal 로 암호화해 주고받는다.
 */
class CallActivity : AppCompatActivity() {
    companion object {
        fun call(ctx: Context, friendId: String, video: Boolean = true) =
            ctx.startActivity(Intent(ctx, CallActivity::class.java).putExtra("friend", friendId).putExtra("incoming", false).putExtra("video", video))
        /** 통화 화면은 늘 하나만(새로 뜨면 예전 것은 닫는다) */
        @Volatile private var current: java.lang.ref.WeakReference<CallActivity>? = null
    }

    private lateinit var friendId: String
    private var incoming = false
    private var video = true
    private val egl: EglBase by lazy { EglBase.create() }
    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var capturer: VideoCapturer? = null
    private var localVideo: VideoTrack? = null
    private var localAudio: AudioTrack? = null
    private lateinit var local: SurfaceViewRenderer
    private lateinit var remote: SurfaceViewRenderer
    private lateinit var status: TextView
    private lateinit var buttons: LinearLayout
    private lateinit var avatarView: android.view.View
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    private var connectedAt = 0L
    private val clock = object : Runnable { override fun run() { if (ended) return
        val s = (System.currentTimeMillis() - connectedAt) / 1000; status.text = String.format(java.util.Locale.KOREA, "%02d:%02d", s / 60, s % 60); ui.postDelayed(this, 1000) } }
    private val pendingIce = ArrayList<IceCandidate>()
    private var remoteSet = false
    private var ended = false
    private var micOn = true; private var camOn = true

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        friendId = intent.getStringExtra("friend") ?: return finish()
        incoming = intent.getBooleanExtra("incoming", false)
        // 이미 끊긴 전화(알림을 늦게 누름)는 화면을 띄우지 않는다
        if (incoming && !RtcSignal.pendingOffer.containsKey(friendId)) { CallListenService.stopRing(this); toast(tr(R.string.f_call_ended)); return finish() }
        current?.get()?.takeIf { it !== this }?.let { it.ended = true; it.finish() }
        current = java.lang.ref.WeakReference(this)
        video = if (incoming) RtcSignal.pendingOffer[intent.getStringExtra("friend")]?.optBoolean("video", true) ?: true else intent.getBooleanExtra("video", true)
        val f = Friends.list(this).firstOrNull { it.id == friendId } ?: return finish()
        window.statusBarColor = 0; window.navigationBarColor = 0
        @Suppress("DEPRECATION") window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        // 바탕: 김치 코랄 그라데이션(음성), 영상은 상대 화면 위에 위·아래 어둡게
        val root = FrameLayout(this).apply {
            background = if (video) android.graphics.drawable.ColorDrawable(0xFF1E1714.toInt())
            else android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFFFFAE96.toInt(), 0xFFF06A52.toInt(), 0xFFB83A27.toInt()))
        }
        remote = SurfaceViewRenderer(this); local = SurfaceViewRenderer(this)
        root.addView(remote, FrameLayout.LayoutParams(-1, -1))
        fun scrim(top: Boolean) = android.view.View(this).apply { background = android.graphics.drawable.GradientDrawable(
            if (top) android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM else android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0x99000000.toInt(), 0)) }
        if (video) { root.addView(scrim(true), FrameLayout.LayoutParams(-1, dp(220), Gravity.TOP)); root.addView(scrim(false), FrameLayout.LayoutParams(-1, dp(260), Gravity.BOTTOM)) }
        root.addView(local, FrameLayout.LayoutParams(dp(104), dp(150), Gravity.TOP or Gravity.END).apply { setMargins(0, dp(120), dp(16), 0) })
        if (!video) { local.visibility = android.view.View.GONE; remote.visibility = android.view.View.GONE }
        // 가운데(영상은 위) 프로필: 큰 아바타 + 이름 + 상태
        val profile = Ui.vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL }
        avatarView = FriendUi.avatar(this, f.label, if (video) 84 else 128, circle = true, ring = 4)
        profile.addView(avatarView)
        profile.addView(text(f.label, if (video) 24f else 30f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; setPadding(dp(20), dp(16), dp(20), dp(4)); setShadowLayer(8f, 0f, 1f, 0x40000000) })
        status = text("", 15f, 0xE6FFFFFF.toInt()).apply { gravity = Gravity.CENTER; setPadding(dp(24), 0, dp(24), 0) }
        profile.addView(status)
        root.addView(profile, FrameLayout.LayoutParams(-1, -2, if (video) Gravity.TOP else Gravity.CENTER).apply { if (video) topMargin = dp(72) else bottomMargin = dp(90) })
        buttons = Ui.hbox(this).apply { gravity = Gravity.CENTER; setPadding(dp(12), dp(16), dp(12), dp(56)) }
        root.addView(buttons, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)
        local.init(egl.eglBaseContext, null); local.setMirror(true); local.setZOrderMediaOverlay(true)
        remote.init(egl.eglBaseContext, null)

        RtcSignal.onSignal = { from, p -> if (from == friendId) onSignal(p) }
        RtcSignal.onOffline = { to -> if (to == friendId && !remoteSet) { status.text = tr(R.string.f_call_offline, f.label); buttons.removeAllViews(); addBtn(tr(R.string.f_close), true) { finish() } } }
        RtcSignal.connect(this)

        if (incoming) CallListenService.stopRing(this)
        if (incoming && intent.getBooleanExtra("accept", false)) {
            status.text = tr(R.string.f_connecting); addCallButtons(); withPerms { start(asCaller = false) }
        } else if (incoming) {
            status.text = tr(if (video) R.string.f_incoming_video else R.string.f_incoming_voice)
            addBtn(tr(R.string.f_accept), false) { buttons.removeAllViews(); addCallButtons(); withPerms { start(asCaller = false) } }
            addBtn(tr(R.string.f_decline), true) { send(JSONObject().put("t", "bye")); finish() }
        } else {
            status.text = tr(R.string.f_calling)
            addCallButtons(); withPerms { start(asCaller = true) }
            // 45초 안 받으면 끊고 닫기
            ui.postDelayed({
                if (!ended && !remoteSet) {
                    send(JSONObject().put("t", "bye")); ended = true
                    status.text = tr(R.string.f_no_answer, f.label); buttons.removeAllViews(); addBtn(tr(R.string.f_close), true) { finish() }
                }
            }, 45_000)
        }
        // 뒤로 가기로 나가도 상대에게 끊김(받기 전이면 거절)을 알린다
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { hangup(true) }
        })
    }

    /** 받기(초록)·거절·끊기·닫기(빨강) 동그란 버튼 */
    private fun addBtn(label: String, red: Boolean, on: () -> Unit) =
        buttons.addView(FriendUi.roundButton(this, if (red) R.drawable.ic4_f_phone_disconnect else R.drawable.ic4_f_phone, label,
            if (red) 0xFFE5484D.toInt() else 0xFF34C46A.toInt(), 0xFFFFFFFF.toInt(), 72) { on() }, Ui.lp(0, -2, 1f))

    /** 켜고 끄는 버튼: 켜짐 = 반투명, 꺼짐 = 흰 바탕 */
    private fun toggleBtn(onIcon: Int, offIcon: Int, onLabel: String, offLabel: String, start: Boolean, flip: () -> Boolean) {
        val holder = FrameLayout(this)
        fun paint(state: Boolean) {
            holder.removeAllViews()
            holder.addView(FriendUi.roundButton(this, if (state) onIcon else offIcon, if (state) onLabel else offLabel,
                if (state) 0x33FFFFFF else 0xFFFFFFFF.toInt(), if (state) 0xFFFFFFFF.toInt() else 0xFF3A2E2A.toInt(), 60) { paint(flip()) },
                FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL))
        }
        paint(start)
        buttons.addView(holder, Ui.lp(0, -2, 1f))
    }

    private fun addCallButtons() {
        toggleBtn(R.drawable.ic4_f_microphone, R.drawable.ic4_f_microphone_slash, tr(R.string.f_mic), tr(R.string.f_mute), micOn) { micOn = !micOn; localAudio?.setEnabled(micOn); micOn }
        if (video) toggleBtn(R.drawable.ic4_f_video_camera, R.drawable.ic4_f_video_camera_slash, tr(R.string.f_camera), tr(R.string.f_camera_off), camOn) { camOn = !camOn; localVideo?.setEnabled(camOn); camOn }
        toggleBtn(R.drawable.ic4_f_speaker_high, R.drawable.ic4_f_speaker_slash, tr(R.string.f_speaker), tr(R.string.f_earpiece), video) {
            val am = getSystemService(AUDIO_SERVICE) as AudioManager; am.isSpeakerphoneOn = !am.isSpeakerphoneOn; am.isSpeakerphoneOn }
        addBtn(tr(R.string.f_hang_up), true) { hangup(true) }
    }

    private fun toast(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show()

    private var permCb: (() -> Unit)? = null
    private fun withPerms(ok: () -> Unit) {
        val need = (if (video) arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO) else arrayOf(Manifest.permission.RECORD_AUDIO)).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) ok() else { permCb = ok; requestPermissions(need.toTypedArray(), 31) }
    }
    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(rc, p, r)
        if (r.all { it == PackageManager.PERMISSION_GRANTED }) permCb?.invoke() else { toast(tr(R.string.f_need_cam_mic)); hangup(true) }
    }

    private fun start(asCaller: Boolean) {
        Thread {
            val ice = Friends.iceServers(this)
            runOnUiThread { if (!ended) setup(ice, asCaller) }
        }.start()
    }

    private fun setup(ice: JSONArray, asCaller: Boolean) {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(applicationContext).createInitializationOptions())
        val fac = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext)).createPeerConnectionFactory()
        factory = fac
        val servers = ArrayList<PeerConnection.IceServer>()
        for (i in 0 until ice.length()) {
            val o = ice.getJSONObject(i)
            val urls = o.optJSONArray("urls")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: listOf(o.optString("urls"))
            val b = PeerConnection.IceServer.builder(urls)
            if (o.has("username")) b.setUsername(o.optString("username")).setPassword(o.optString("credential"))
            servers.add(b.createIceServer())
        }
        val cfg = PeerConnection.RTCConfiguration(servers).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN }
        pc = fac.createPeerConnection(cfg, object : PeerConnection.Observer {
            override fun onIceCandidate(c: IceCandidate) { send(JSONObject().put("t", "ice").put("mid", c.sdpMid).put("idx", c.sdpMLineIndex).put("c", c.sdp)) }
            override fun onTrack(t: RtpTransceiver) {
                (t.receiver.track() as? VideoTrack)?.let { v -> runOnUiThread { if (video) v.addSink(remote); status.text = tr(R.string.f_connected); avatarView.visibility = android.view.View.GONE } }
            }
            override fun onConnectionChange(s: PeerConnection.PeerConnectionState) {
                runOnUiThread {
                    when (s) {
                        PeerConnection.PeerConnectionState.CONNECTED -> { if (connectedAt == 0L) { connectedAt = System.currentTimeMillis(); ui.post(clock) } }
                        PeerConnection.PeerConnectionState.FAILED -> { status.text = tr(R.string.f_conn_failed_net) }
                        PeerConnection.PeerConnectionState.DISCONNECTED -> status.text = tr(R.string.f_conn_unstable)
                        else -> {}
                    }
                }
            }
            override fun onSignalingChange(s: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) {}
            override fun onAddStream(s: MediaStream) {}
            override fun onRemoveStream(s: MediaStream) {}
            override fun onDataChannel(d: org.webrtc.DataChannel) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(r: RtpReceiver, s: Array<out MediaStream>) {}
        }) ?: return finish()

        // 내 카메라·마이크
        val en = Camera2Enumerator(this)
        val name = en.deviceNames.firstOrNull { en.isFrontFacing(it) } ?: en.deviceNames.firstOrNull()
        if (video && name != null) {
            val cap = en.createCapturer(name, null); capturer = cap
            val src = fac.createVideoSource(false)
            cap.initialize(SurfaceTextureHelper.create("cap", egl.eglBaseContext), this, src.capturerObserver)
            cap.startCapture(640, 480, 24)
            localVideo = fac.createVideoTrack("v0", src).also { it.addSink(local); pc?.addTrack(it, listOf("s0")) }
        }
        localAudio = fac.createAudioTrack("a0", fac.createAudioSource(MediaConstraints())).also { pc?.addTrack(it, listOf("s0")) }
        (getSystemService(AUDIO_SERVICE) as AudioManager).apply { mode = AudioManager.MODE_IN_COMMUNICATION; isSpeakerphoneOn = video }

        if (asCaller) {
            pc?.createOffer(sdp { d -> pc?.setLocalDescription(sdp {}, d); Thread { send(JSONObject().put("t", "offer").put("sdp", d.description).put("video", video), ring = true) }.start() }, MediaConstraints())
        } else {
            RtcSignal.pendingOffer.remove(friendId)?.let { onSignal(it) }
            RtcSignal.pendingIce.remove(friendId)?.toList()?.forEach { onSignal(it) }
        }
    }

    private fun send(p: JSONObject, ring: Boolean = false) { Thread { runCatching { RtcSignal.send(this, friendId, p, ring) } }.start() }

    private fun onSignal(p: JSONObject) {
        val c = pc
        when (p.optString("t")) {
            "offer" -> {
                if (c == null) { RtcSignal.pendingOffer[friendId] = p; return }
                c.setRemoteDescription(sdp {
                    remoteSet = true; drainIce()
                    c.createAnswer(sdp { d -> c.setLocalDescription(sdp {}, d); send(JSONObject().put("t", "answer").put("sdp", d.description)) }, MediaConstraints())
                }, SessionDescription(SessionDescription.Type.OFFER, p.optString("sdp")))
            }
            "answer" -> c?.setRemoteDescription(sdp { remoteSet = true; drainIce(); runOnUiThread { status.text = tr(R.string.f_connecting) } },
                SessionDescription(SessionDescription.Type.ANSWER, p.optString("sdp")))
            "ice" -> {
                val ic = IceCandidate(p.optString("mid"), p.optInt("idx"), p.optString("c"))
                if (c != null && remoteSet) c.addIceCandidate(ic) else pendingIce.add(ic)
            }
            "bye" -> { toast(tr(R.string.f_hung_up_other)); hangup(false) }
        }
    }

    private fun drainIce() { val c = pc ?: return; pendingIce.forEach { c.addIceCandidate(it) }; pendingIce.clear() }

    private fun sdp(onOk: (SessionDescription) -> Unit) = object : SdpObserver {
        override fun onCreateSuccess(d: SessionDescription) { runOnUiThread { onOk(d) } }
        override fun onSetSuccess() { runOnUiThread { onOk(SessionDescription(SessionDescription.Type.OFFER, "")) } }
        override fun onCreateFailure(e: String?) { runOnUiThread { status.text = tr(R.string.f_conn_failed, e ?: "") } }
        override fun onSetFailure(e: String?) { runOnUiThread { status.text = tr(R.string.f_conn_failed, e ?: "") } }
    }

    private fun hangup(notify: Boolean) {
        if (ended) { finish(); return }; ended = true
        if (notify) send(JSONObject().put("t", "bye"))
        finish()
    }

    override fun onDestroy() {
        ended = true
        val mine = current?.get().let { it == null || it === this }
        if (mine) { current = null; RtcSignal.onSignal = null; RtcSignal.onOffline = null }
        runCatching { capturer?.stopCapture() }; runCatching { capturer?.dispose() }
        runCatching { pc?.close() }; runCatching { pc?.dispose() }
        runCatching { local.release(); remote.release() }
        runCatching { factory?.dispose() }
        runCatching { egl.release() }
        if (mine) (getSystemService(AUDIO_SERVICE) as AudioManager).mode = AudioManager.MODE_NORMAL
        super.onDestroy()
    }
}
