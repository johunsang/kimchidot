package com.kekestudio.kimchi.friends

import com.kekestudio.kimchi.tr
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 친구 한 명과의 대화: 사람끼리 글·음성 메시지, "🤝 김치끼리" 로 내 김치가 친구 김치에게 묻기.
 * 모든 내용은 폰끼리 암호화(중계 서버는 못 읽음). 음성은 1분까지.
 */
class FriendChatActivity : AppCompatActivity() {
    companion object {
        fun open(ctx: Context, friendId: String) = ctx.startActivity(Intent(ctx, FriendChatActivity::class.java).putExtra("friend", friendId))
        @Volatile var showing: String? = null
    }

    private lateinit var f: Friends.Friend
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var recBtn: android.widget.ImageView
    private var agentMode = false
    private var rec: MediaRecorder? = null; private var recFile: File? = null; private var recStart = 0L
    private var player: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() {
        Thread { runCatching { if (FriendHub.poll(this@FriendChatActivity) > 0) FriendHub.markRead(this@FriendChatActivity, f) }; main.post { draw() } }.start()
        main.postDelayed(this, if (RtcSignal.connected) 60_000 else 6000) } }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val id = intent.getStringExtra("friend") ?: return finish()
        f = Friends.list(this).firstOrNull { it.id == id } ?: return finish()
        window.statusBarColor = c(R.color.card)
        val root = Ui.vbox(this).apply { setBackgroundColor(c(R.color.bg)) }
        // 위 막대: ← (아바타) 이름 ……… 📞 📹
        val top = Ui.hbox(this).apply { setPadding(dp(4), dp(6), dp(6), dp(6)); setBackgroundColor(c(R.color.card)) }
        top.addView(FriendUi.icon(this, R.drawable.ic4_caret_left, c(R.color.ink), 24) { finish() })
        top.addView(FriendUi.avatar(this, f.label, 36, circle = true))
        top.addView(text(f.label, 17f, c(R.color.ink), true).apply { setPadding(dp(10), 0, 0, 0); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, Ui.lp(0, -2, 1f))
        top.addView(FriendUi.icon(this, R.drawable.ic4_phone, c(R.color.ink), 24) { CallActivity.call(this@FriendChatActivity, f.id, false) })
        top.addView(FriendUi.icon(this, R.drawable.ic4_video_camera, c(R.color.ink), 24) { CallActivity.call(this@FriendChatActivity, f.id, true) })
        root.addView(top)
        root.addView(FriendUi.divider(this))
        list = Ui.vbox(this).apply { setPadding(dp(12), dp(6), dp(12), dp(12)) }
        scroll = ScrollView(this).apply { addView(list); isVerticalScrollBarEnabled = false }
        root.addView(scroll, Ui.lp(-1, 0, 1f))
        // 아래: [💬 ○○님에게 | 🤝 김치끼리] 바꾸기 + 입력줄 ＋ 글칸 🎤 ➤
        val dock = Ui.vbox(this).apply { setBackgroundColor(c(R.color.card)); setPadding(dp(10), dp(8), dp(10), dp(10)) }
        val mode = Ui.hbox(this).apply { background = round(c(R.color.soft), dp(20).toFloat()); setPadding(dp(3), dp(3), dp(3), dp(3)) }
        val toPerson = text(tr(R.string.f_to_person, f.label), 13f, c(R.color.ink), true).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(7), dp(8), dp(7)); maxLines = 1 }
        val toAgent = text(tr(R.string.f_to_agent), 13f, c(R.color.ink), true).apply {
            gravity = Gravity.CENTER; setPadding(dp(8), dp(7), dp(8), dp(7)); compoundDrawablePadding = dp(4)
            setCompoundDrawablesRelative(androidx.core.content.ContextCompat.getDrawable(this@FriendChatActivity, R.drawable.ic3_logo)?.apply { setBounds(0, 0, dp(18), dp(18)) }, null, null, null)
        }
        fun paint() {
            toPerson.background = if (!agentMode) round(c(R.color.card), dp(18).toFloat()) else null; toPerson.setTextColor(if (!agentMode) c(R.color.brand) else c(R.color.sub))
            toAgent.background = if (agentMode) round(c(R.color.card), dp(18).toFloat()) else null; toAgent.setTextColor(if (agentMode) 0xFF3F7A22.toInt() else c(R.color.sub))
            input.hint = if (agentMode) tr(R.string.f_hint_agent, f.label) else tr(R.string.f_hint_msg)
        }
        toPerson.setOnClickListener { agentMode = false; paint() }; toAgent.setOnClickListener { agentMode = true; paint() }
        mode.addView(toPerson, Ui.lp(0, -2, 1f)); mode.addView(toAgent, Ui.lp(0, -2, 1f))
        dock.addView(mode, Ui.lp(-1, -2).apply { bottomMargin = dp(8) })
        val bar = Ui.hbox(this)
        input = EditText(this).apply { background = round(c(R.color.bg), dp(22).toFloat()); setPadding(dp(16), dp(10), dp(16), dp(10)); maxLines = 4; textSize = 15f; minHeight = dp(44) }
        bar.addView(FriendUi.icon(this, R.drawable.ic4_plus, c(R.color.sub), 24, 8) { pickPhoto.launch("image/*") })
        bar.addView(input, Ui.lp(0, -2, 1f).apply { marginStart = dp(2) })
        recBtn = FriendUi.icon(this, R.drawable.ic4_microphone, c(R.color.sub), 24, 10) { toggleRec() }.apply { background = round(0, dp(22).toFloat()) }
        bar.addView(recBtn, Ui.lp(dp(44), dp(44)).apply { marginStart = dp(4) })
        bar.addView(android.widget.ImageView(this).apply { setImageResource(R.drawable.ic3_send); setOnClickListener { sendText() } }, Ui.lp(dp(44), dp(44)).apply { marginStart = dp(4) })
        dock.addView(bar)
        root.addView(FriendUi.divider(this))
        root.addView(dock)
        setContentView(root)
        paint(); draw()
        // 시험 통로(개발용 빌드만, MainActivity 가 넘겨줌): 글을 넣고 보내기
        if (com.kekestudio.kimchi.BuildConfig.DEBUG) intent.getStringExtra("draft")?.let { d ->
            agentMode = intent.getBooleanExtra("agent", false); paint()
            main.postDelayed({ input.setText(d); input.setSelection(d.length) }, 900)
            if (intent.getBooleanExtra("send", false)) main.postDelayed({ sendText() }, 2200)
        }
    }

    override fun onResume() { super.onResume(); showing = f.id; FriendHub.onUpdate = { draw(); Thread { FriendHub.markRead(this, f) }.start() }; RtcSignal.keepOpen(this, true); main.post(tick); Thread { FriendHub.markRead(this, f) }.start() }
    override fun onPause() { showing = null; FriendHub.onUpdate = null; main.removeCallbacks(tick); super.onPause() }
    override fun onDestroy() { runCatching { rec?.release() }; runCatching { player?.release() }; super.onDestroy() }

    private val fmt by lazy { FriendUi.dateFmt(this, "a h:mm", "hmm") }
    private val day by lazy { FriendUi.dateFmt(this, "yyyy년 M월 d일 E요일", "yMMMMdEEEE") }
    private var lastCount = -1; private var lastRead = -1L

    private val pickPhoto = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u ->
        u ?: return@registerForActivityResult
        Thread {
            val r = runCatching {
                val bm = com.kekestudio.kimchi.phone.MediaIo.loadBitmap(this, u, 1280) ?: error(tr(R.string.f_err_photo_read))
                val out = java.io.ByteArrayOutputStream(); var q = 82
                do { out.reset(); bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, out); q -= 12 } while (out.size() > 700_000 && q > 30)
                FriendHub.photo(this, f, out.toByteArray()); ""
            }.getOrElse { tr(R.string.f_photo_fail, it.message ?: "") }
            main.post { if (r.isNotEmpty()) toast(r); draw() }
        }.start()
    }

    /** 말풍선: 첫 말풍선은 꼬리 쪽 모서리를 작게(꼬리처럼) */
    private fun bubbleBg(fill: Int, mine: Boolean, first: Boolean, stroke: Int = 0) = android.graphics.drawable.GradientDrawable().apply {
        setColor(fill); if (stroke != 0) setStroke(dp(1), stroke)
        val r = dp(18).toFloat(); val t = if (first) dp(4).toFloat() else r
        cornerRadii = if (mine) floatArrayOf(r, r, t, t, r, r, r, r) else floatArrayOf(t, t, r, r, r, r, r, r)
    }

    private fun draw() {
        val a = FriendHub.log(this, f.id); val readAt = FriendHub.readAt(this, f.id)
        if (a.length() == lastCount && readAt == lastRead) return
        lastCount = a.length(); lastRead = readAt; list.removeAllViews()
        if (a.length() == 0) {
            list.addView(FriendUi.empty(this, tr(R.string.f_chat_empty_t, f.label), tr(R.string.f_chat_empty)))
            return
        }
        var lastDay = ""
        val minute = SimpleDateFormat("yyyyMMddHHmm", Locale.KOREA)
        fun whoOf(o: JSONObject) = o.optString("who")
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val who = whoOf(o); val mine = o.optBoolean("mine", who.startsWith("나") || who.startsWith("내 김치"))
            val agent = who.contains("김치")
            val d = day.format(Date(o.optLong("at")))
            val newDay = d != lastDay
            if (newDay) { lastDay = d
                list.addView(text(d, 12f, c(R.color.sub)).apply { gravity = Gravity.CENTER; background = round(0x0F3A2E2A, dp(14).toFloat()); setPadding(dp(14), dp(5), dp(14), dp(5)) },
                    LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(14); bottomMargin = dp(6) }) }
            // 같은 사람이 같은 분에 이어 보낸 말은 묶는다: 이름·아바타는 처음에만, 시간은 마지막에만
            val prev = if (i > 0 && !newDay) a.getJSONObject(i - 1) else null
            val next = if (i + 1 < a.length()) a.getJSONObject(i + 1) else null
            val first = prev == null || whoOf(prev) != who || minute.format(Date(prev.optLong("at"))) != minute.format(Date(o.optLong("at")))
            val last = next == null || whoOf(next) != who || minute.format(Date(next.optLong("at"))) != minute.format(Date(o.optLong("at")))
            val fill = when { agent -> c(R.color.leafSoft); mine -> c(R.color.lineBrand); else -> c(R.color.card) }
            val bubble = Ui.vbox(this).apply {
                background = bubbleBg(fill, mine, first, if (agent) 0xFFCFE8B4.toInt() else if (!mine) c(R.color.line) else 0)
                setPadding(dp(13), dp(9), dp(13), dp(9))
            }
            if (agent && first) bubble.addView(Ui.hbox(this).apply {
                addView(android.widget.ImageView(this@FriendChatActivity).apply { setImageResource(R.drawable.ic3_logo) }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(4) })
                addView(text(whoLabel(who), 11f, 0xFF3F7A22.toInt(), true))
                setPadding(0, 0, 0, dp(2))
            })
            val img = o.optString("image")
            if (img.isNotEmpty()) bubble.addView(android.widget.ImageView(this).apply {
                adjustViewBounds = true; maxHeight = dp(260); clipToOutline = true
                outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: android.view.View, ol: android.graphics.Outline) { ol.setRoundRect(0, 0, v.width, v.height, dp(12).toFloat()) } }
                Thread { val bm = android.graphics.BitmapFactory.decodeFile(img, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }); main.post { if (bm != null) setImageBitmap(bm) else { scaleType = android.widget.ImageView.ScaleType.CENTER; setImageResource(R.drawable.ic5_image) } } }.start()
                setOnClickListener { runCatching { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(androidx.core.content.FileProvider.getUriForFile(this@FriendChatActivity, packageName + ".files", File(img)), "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } }
            }, LinearLayout.LayoutParams(dp(200), -2))
            val audio = o.optString("audio")
            if (audio.isNotEmpty()) bubble.addView(Ui.hbox(this).apply {
                setOnClickListener { play(audio) }
                addView(text("▶", 13f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; background = round(c(R.color.brand), dp(14).toFloat()) }, Ui.lp(dp(28), dp(28)))
                addView(text("  " + tr(R.string.f_voice_sec, o.optInt("sec")), 15f, c(R.color.ink), true))
            })
            if (o.optString("text").isNotBlank()) bubble.addView(text(o.optString("text"), 15f, c(R.color.ink)).apply { setTextIsSelectable(true); maxWidth = dp(250) })
            // 약속 후보 고르기·스킬 설치 버튼(누르는 건 사람)
            o.optJSONArray("buttons")?.takeIf { !o.optBoolean("done") }?.let { btns ->
                val idx = i
                for (k in 0 until btns.length()) { val bt = btns.getJSONObject(k)
                    bubble.addView(pill(bt.optString("label"), c(R.color.card), c(R.color.ink)) {
                        Thread {
                            val r = runCatching { FriendHub.action(this, f, bt.optString("act")).also { FriendHub.markDone(this, f.id, idx) } }.getOrElse { tr(R.string.f_failed, it.message ?: "") }
                            main.post { toast(r); lastCount = -1; draw() }
                        }.start()
                    }.apply { textSize = 14f }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
                }
            }
            val row = LinearLayout(this).apply { gravity = (if (mine) Gravity.END else Gravity.START) or Gravity.BOTTOM }
            // 카톡처럼: 말풍선 옆에 시간, 내 말은 상대가 아직 안 읽었으면 '1'
            val side = Ui.vbox(this).apply { gravity = if (mine) Gravity.END else Gravity.START; setPadding(dp(5), 0, dp(5), dp(1)) }
            if (mine && !agent && o.optLong("at") > readAt) side.addView(text("1", 11f, 0xFFF2B705.toInt(), true))
            if (last) side.addView(text(fmt.format(Date(o.optLong("at"))), 10f, c(R.color.sub)))
            if (mine) { row.addView(side); row.addView(bubble) }
            else {
                // 상대 말: 첫 말풍선 왼쪽에 아바타, 위에 이름
                val left = android.widget.FrameLayout(this)
                if (first && !agent) left.addView(FriendUi.avatar(this, f.label, 38, circle = true), android.widget.FrameLayout.LayoutParams(dp(38), dp(38)))
                // 친구 김치가 한 말은 김치 로고 얼굴
                if (first && agent) left.addView(kimchiFace(38), android.widget.FrameLayout.LayoutParams(dp(38), dp(38)))
                val col = Ui.vbox(this)
                if (first && !agent) col.addView(text(f.label, 12f, c(R.color.sub)).apply { setPadding(dp(2), 0, 0, dp(3)) })
                col.addView(Ui.hbox(this).apply { gravity = Gravity.BOTTOM; addView(bubble); addView(side) })
                val wrap = Ui.hbox(this).apply { gravity = Gravity.TOP }
                wrap.addView(left, LinearLayout.LayoutParams(dp(38), if (first) dp(38) else 1).apply { marginEnd = dp(8) })
                wrap.addView(col)
                row.addView(wrap)
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = if (first) dp(10) else dp(3) })
        }
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    /** 저장된 말한 사람(한국어 고정값, 로직용)을 화면 언어로 */
    private fun whoLabel(who: String): String {
        val l = f.label
        return when (who) {
            "내 김치→$l 김치" -> tr(R.string.f_who_my_to, l)
            "내 김치→$l" -> tr(R.string.f_who_my_tell, l)
            "내 김치(대신 답함)" -> tr(R.string.f_who_my_answered)
            "$l 김치→내 김치" -> tr(R.string.f_who_friend_asked, l)
            "$l 김치(답)" -> tr(R.string.f_who_friend_answer, l)
            "$l 김치" -> tr(R.string.f_who_friend_kimchi, l)
            else -> who
        }
    }

    private fun toast(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show()

    private fun sendText() {
        val t = input.text.toString().trim(); if (t.isEmpty()) return
        input.setText("")
        Thread {
            val r = runCatching {
                if (agentMode) {
                    val qid = FriendHub.ask(this, f, t); main.post { draw() }
                    val end = System.currentTimeMillis() + 60_000; var ans: String? = null
                    while (System.currentTimeMillis() < end && ans == null) { Thread.sleep(3000); FriendHub.poll(this); ans = FriendHub.answer(qid) }
                    if (ans == null) tr(R.string.f_friend_offline) else ""
                } else { FriendHub.chat(this, f, t); "" }
            }.getOrElse { tr(R.string.f_send_fail, it.message ?: "") }
            main.post { if (r.isNotEmpty()) toast(r); draw() }
        }.start()
    }

    // ---------- 음성 메시지 ----------
    private fun toggleRec() {
        if (rec != null) { stopRec(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41); return }
        val file = File(cacheDir, "vm_${System.currentTimeMillis()}.m4a"); recFile = file
        rec = (if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC); setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC); setAudioEncodingBitRate(32_000); setAudioSamplingRate(22_050)
            setMaxDuration(60_000); setOutputFile(file.absolutePath)
            setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) main.post { stopRec() } }
            prepare(); start()
        }
        recStart = System.currentTimeMillis()
        recBtn.background = round(c(R.color.brand), dp(22).toFloat()); recBtn.setImageResource(R.drawable.ic4_f_microphone); recBtn.imageTintList = android.content.res.ColorStateList.valueOf(0xFFFFFFFF.toInt())
        toast(tr(R.string.f_recording))
    }

    private fun stopRec() {
        val r = rec ?: return; rec = null
        runCatching { r.stop() }; r.release()
        recBtn.background = round(0, dp(22).toFloat()); recBtn.setImageResource(R.drawable.ic4_microphone); recBtn.imageTintList = android.content.res.ColorStateList.valueOf(c(R.color.sub))
        val file = recFile ?: return
        val sec = ((System.currentTimeMillis() - recStart) / 1000).toInt().coerceAtLeast(1)
        if (sec < 1 || file.length() < 500) { toast(tr(R.string.f_too_short)); return }
        Thread {
            val res = runCatching { FriendHub.voice(this, f, file, sec); "" }.getOrElse { tr(R.string.f_voice_fail, it.message ?: "") }
            main.post { if (res.isNotEmpty()) toast(res); draw() }
        }.start()
    }

    private fun play(path: String) {
        runCatching { player?.release() }
        player = MediaPlayer().apply { setDataSource(path); setOnCompletionListener { it.release(); player = null }; prepare(); start() }
    }

    /** 김치 로고 동그라미(김치끼리 대화 표시) */
    private fun kimchiFace(size: Int) = android.widget.ImageView(this).apply {
        setImageResource(R.drawable.ic3_logo); scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        background = round(0xFFFFFFFF.toInt(), dp(size / 2).toFloat(), 0xFFCFE8B4.toInt(), dp(1)); clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: android.view.View, o: android.graphics.Outline) { o.setOval(0, 0, v.width, v.height) } }
    }
}
