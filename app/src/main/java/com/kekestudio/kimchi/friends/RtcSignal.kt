package com.kekestudio.kimchi.friends

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/**
 * 영상전화 신호(중계 WebSocket). SDP·ICE 는 친구 공유 키로 암호화해 보낸다.
 * 앱이 열려 있는 동안 연결해 두고, 친구가 전화를 걸면 CallActivity 를 띄운다.
 */
object RtcSignal {
    @Volatile private var ws: WebSocket? = null
    @Volatile private var appCtx: Context? = null
    private val main = Handler(Looper.getMainLooper())
    /** 통화 화면이 받는 신호: (친구 id, 내용) */
    @Volatile var onSignal: ((String, JSONObject) -> Unit)? = null
    /** 상대가 꺼져 있음 */
    @Volatile var onOffline: ((String) -> Unit)? = null
    /** 전화가 와 있음(통화 화면이 아직 없을 때 받은 offer) */
    val pendingOffer = java.util.concurrent.ConcurrentHashMap<String, JSONObject>()
    /** 통화 화면이 뜨기 전에 온 ICE(받기 누를 때까지 모아 둔다) */
    val pendingIce = java.util.concurrent.ConcurrentHashMap<String, MutableList<JSONObject>>()

    /** 실시간 연결이 살아 있으면 우편함을 자주 확인하지 않아도 된다 */
    @Volatile var connected = false; private set
    @Volatile private var wantOpen = false
    private var backoff = 2000L

    /** 연결 유지(앱 화면 또는 CallListenService 가 켬, 끊기면 점점 늦게 다시 연결) */
    fun keepOpen(ctx: Context, on: Boolean) {
        wantOpen = on
        if (on) connect(ctx) else disconnect()
    }
    private fun retry() {
        connected = false; ws = null
        val ctx = appCtx ?: return
        if (!wantOpen) return
        main.postDelayed({ if (wantOpen) connect(ctx) }, backoff); backoff = (backoff * 2).coerceAtMost(60_000)
    }

    fun connect(ctx: Context) {
        appCtx = ctx.applicationContext
        if (ws != null || Friends.myId(ctx).isEmpty()) return
        Thread {
            runCatching {
                ws = Friends.wsClient.newWebSocket(Friends.wsRequest(ctx), object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        connected = true; backoff = 2000L; android.util.Log.i("KB", "rtc open")
                        // 연결된 사이 놓친 게 있을 수 있으니 한 번 확인
                        Thread { runCatching { FriendHub.poll(ctx) } }.start()
                    }
                    override fun onMessage(webSocket: WebSocket, text: String) { handle(text) }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { android.util.Log.i("KB", "rtc closed $code"); retry() }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { android.util.Log.i("KB", "rtc fail ${t.message}"); retry() }
                })
            }
        }.start()
    }

    fun disconnect() { wantOpen = false; connected = false; runCatching { ws?.close(1000, "bye") }; ws = null }

    fun send(ctx: Context, friendId: String, payload: JSONObject, ring: Boolean = false): Boolean {
        val f = Friends.list(ctx).firstOrNull { it.id == friendId } ?: return false
        if (ws == null) { connect(ctx); Thread.sleep(1500) }
        val m = JSONObject().put("type", "rtc").put("to", friendId).put("box", Friends.seal(ctx, f, payload.toString())).put("ring", ring)
        return ws?.send(m.toString()) ?: false
    }

    private fun appVisible(): Boolean {
        val st = android.app.ActivityManager.RunningAppProcessInfo()
        android.app.ActivityManager.getMyMemoryState(st)
        return st.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }

    private fun handle(text: String) {
        val ctx = appCtx ?: return
        val m = runCatching { JSONObject(text) }.getOrNull() ?: return
        if (m.optString("type") == "offline") { main.post { onOffline?.invoke(m.optString("to")) }; return }
        if (m.optString("kind") != "rtc") {
            // 친구가 열쇠를 바꿨으면 목록 새로, 일반 우편이 오면 바로 받아서 화면 새로
            if (m.optString("kind") == "key") Thread { runCatching { Friends.sync(ctx) } }.start()
            else if (m.has("kind")) Thread { runCatching { if (FriendHub.poll(ctx) > 0) main.post { FriendHub.onUpdate?.invoke() } } }.start()
            return
        }
        val from = m.optString("from")
        android.util.Log.i("KB", "rtc msg from=${from.take(6)}")
        val f = Friends.list(ctx).firstOrNull { it.id == from } ?: return
        val p = runCatching { JSONObject(Friends.open(ctx, f, m.optString("box")) ?: return) }.getOrNull() ?: return
        val cb = onSignal
        if (cb != null) { main.post { cb(from, p) }; return }
        if (p.optString("t") == "ice") { pendingIce.getOrPut(from) { java.util.Collections.synchronizedList(mutableListOf()) }.add(p); return }
        if (p.optString("t") == "offer") {
            pendingOffer[from] = p; pendingIce.remove(from)
            // 앱이 앞에 있으면 전화 화면을 바로, 뒤에 있으면(안드로이드가 막음) 전화 알림으로 띄운다
            CallListenService.ring(ctx, from, f.label, p.optBoolean("video", true))
            if (appVisible()) main.post {
                runCatching { ctx.startActivity(Intent(ctx, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra("friend", from).putExtra("incoming", true)) }
            }
        } else if (p.optString("t") == "bye") {
            // 받기 전에 상대가 끊음
            pendingIce.remove(from); if (pendingOffer.remove(from) != null) CallListenService.stopRing(ctx)
        }
    }
}
