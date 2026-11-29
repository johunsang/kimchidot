package com.kekestudio.kimchi.phone

import android.app.ProgressDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.Lang
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.text
import org.json.JSONArray
import org.json.JSONObject

/**
 * 앱 안 편집기: 사진(자르기·돌리기·밝기·필터·글자)과 영상(구간·소리·속도·해상도·자막).
 * 손으로 바로 고치거나 "AI에게 맡기기"로 김치에게 말로 시킨다. 결과는 갤러리 + 첨부.
 */
class MediaEditorActivity : AppCompatActivity() {
    companion object {
        /** 메인 화면이 넣어 준다: AI에게 맡길 말을 대화로 보낸다 */
        var onAsk: ((String) -> Unit)? = null
        fun open(ctx: Context, uri: String, video: Boolean) =
            ctx.startActivity(Intent(ctx, MediaEditorActivity::class.java).putExtra("uri", uri).putExtra("video", video))
    }

    private lateinit var srcUri: Uri
    private var video = false

    // 사진
    private val stack = ArrayList<Bitmap>()
    private lateinit var imageView: ImageView

    // 영상
    private lateinit var videoView: VideoView
    private lateinit var info: TextView
    private var startMs = 0L; private var endMs = 0L; private var durMs = 0L
    private var mute = false; private var speed = 1f; private var height = 0
    private val subs = ArrayList<VideoEdit.Sub>()
    private lateinit var subList: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        srcUri = Uri.parse(intent.getStringExtra("uri") ?: return finish())
        video = intent.getBooleanExtra("video", false)
        val root = Ui.vbox(this).apply { setBackgroundColor(0xFF111111.toInt()) }
        val top = Ui.hbox(this).apply { setPadding(dp(8), dp(6), dp(8), dp(6)) }
        top.addView(text("✕", 22f, 0xFFFFFFFF.toInt(), true).apply { setPadding(dp(10), dp(6), dp(16), dp(6)); setOnClickListener { finish() } })
        top.addView(text(tr(if (video) R.string.p_edit_video_title else R.string.p_edit_photo_title), 17f, 0xFFFFFFFF.toInt(), true), Ui.lp(0, -2, 1f))
        top.addView(pill(tr(R.string.p_save), c(R.color.brand), 0xFFFFFFFF.toInt()) { save() })
        root.addView(top)
        OthersMedia.labelOf(this, srcUri.toString())?.let {
            root.addView(text(tr(R.string.p_others_src, it, YtLink.notice(this)), 12f, 0xFFBBBBBB.toInt()).apply { setPadding(dp(18), 0, dp(18), dp(6)) })
        }
        val stage = FrameLayout(this)
        root.addView(stage, Ui.lp(-1, 0, 1f))
        val tools = Ui.vbox(this).apply { setBackgroundColor(c(R.color.bg)); setPadding(dp(10), dp(10), dp(10), dp(14)) }
        root.addView(ScrollView(this).apply { addView(tools) }, Ui.lp(-1, -2))
        setContentView(root)
        if (video) buildVideo(stage, tools) else buildImage(stage, tools)
    }

    private fun row(box: LinearLayout, items: List<Pair<String, () -> Unit>>) {
        val r = Ui.hbox(this)
        items.forEach { (l, f) -> r.addView(pill(l, c(R.color.card), c(R.color.ink)) { f() }, Ui.lp(-2, -2).apply { marginEnd = dp(8) }) }
        box.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(r) }, Ui.lp(-1, -2).apply { bottomMargin = dp(8) })
    }

    private fun ask(title: String, hint: String = "", number: Boolean = false, ok: (String) -> Unit) {
        val e = EditText(this).apply { this.hint = hint; inputType = if (number) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT; setPadding(dp(20), dp(12), dp(20), dp(12)) }
        AlertDialog.Builder(this).setTitle(title).setView(e)
            .setPositiveButton(tr(R.string.p_ok)) { _, _ -> e.text.toString().trim().takeIf { it.isNotEmpty() }?.let(ok) }
            .setNegativeButton(tr(R.string.p_cancel), null).show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    /** 한국어면 편집 결과 글을 그대로, 다른 언어면 짧은 번역 문구 */
    private fun ko() = Lang.isKo(this)

    private fun aiRow(box: LinearLayout) {
        row(box, listOf(tr(R.string.p_ai_do) to {
            ask(tr(R.string.p_ai_do_title), tr(if (video) R.string.p_ai_do_hint_video else R.string.p_ai_do_hint_photo)) { t ->
                val cb = onAsk ?: return@ask toast(tr(R.string.p_main_closed))
                // 편집할 파일을 첨부로 두고 대화로 넘긴다
                Attachments.add(this, Attachments.fromUris(this, listOf(srcUri)))
                cb(tr(if (video) R.string.p_ai_do_ask_video else R.string.p_ai_do_ask_photo, t)); finish()
            }
        }))
    }

    // ---------- 사진 ----------
    private fun buildImage(stage: FrameLayout, tools: LinearLayout) {
        imageView = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        stage.addView(imageView, FrameLayout.LayoutParams(-1, -1))
        Thread {
            val bm = MediaIo.loadBitmap(this, srcUri, 2560)
            runOnUiThread { if (bm == null) { toast(tr(R.string.p_cant_read_photo)); finish() } else { stack.add(bm); imageView.setImageBitmap(bm) } }
        }.start()
        fun op(l: String, json: String) = l to { applyOps(JSONArray(json)) }
        row(tools, listOf(op("⬛ 1:1", """[{"op":"crop","ratio":"1:1"}]"""), op("📱 4:5", """[{"op":"crop","ratio":"4:5"}]"""),
            op("📲 9:16", """[{"op":"crop","ratio":"9:16"}]"""), op("🖥 16:9", """[{"op":"crop","ratio":"16:9"}]"""),
            op(tr(R.string.p_rotate), """[{"op":"rotate","deg":90}]"""), op(tr(R.string.p_flip), """[{"op":"flip"}]""")))
        row(tools, listOf(op(tr(R.string.p_brighter), """[{"op":"brightness","value":12}]"""), op(tr(R.string.p_darker), """[{"op":"brightness","value":-12}]"""),
            op(tr(R.string.p_contrast), """[{"op":"contrast","value":12}]"""), op(tr(R.string.p_sat_up), """[{"op":"saturation","value":20}]"""),
            op(tr(R.string.p_sat_down), """[{"op":"saturation","value":-20}]""")))
        row(tools, listOf(op(tr(R.string.p_bw), """[{"op":"grayscale"}]"""), op(tr(R.string.p_sepia), """[{"op":"sepia"}]"""),
            op(tr(R.string.p_warm), """[{"op":"warm","value":30}]"""), op(tr(R.string.p_cool), """[{"op":"cool","value":30}]"""),
            op("📉 1080", """[{"op":"resize","max":1080}]""")))
        row(tools, listOf(
            tr(R.string.p_text_bottom) to { ask(tr(R.string.p_text_to_add)) { t -> applyOps(JSONArray().put(JSONObject().put("op", "text").put("text", t).put("pos", "bottom"))) } },
            tr(R.string.p_text_top) to { ask(tr(R.string.p_text_to_add)) { t -> applyOps(JSONArray().put(JSONObject().put("op", "text").put("text", t).put("pos", "top"))) } },
            tr(R.string.p_undo) to { if (stack.size > 1) { stack.removeAt(stack.size - 1); imageView.setImageBitmap(stack.last()) } else toast(tr(R.string.p_at_start)) },
        ))
        aiRow(tools)
    }

    private fun applyOps(ops: JSONArray) {
        val cur = stack.lastOrNull() ?: return
        Thread {
            val (out, done) = PhotoEdit.apply(cur, ops)
            runOnUiThread { if (done.isNotEmpty()) { stack.add(out); while (stack.size > 12) stack.removeAt(1); imageView.setImageBitmap(out) } }
        }.start()
    }

    // ---------- 영상 ----------
    private fun buildVideo(stage: FrameLayout, tools: LinearLayout) {
        videoView = VideoView(this)
        stage.addView(videoView, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        videoView.setMediaController(MediaController(this).apply { setAnchorView(videoView) })
        videoView.setVideoURI(srcUri)
        videoView.setOnPreparedListener { durMs = it.duration.toLong(); if (endMs == 0L) endMs = durMs; showInfo(); videoView.start() }
        info = text("", 14f, c(R.color.ink), true).apply { setPadding(dp(4), 0, 0, dp(8)) }
        tools.addView(info)
        fun pos() = videoView.currentPosition.toLong()
        row(tools, listOf(
            tr(R.string.p_start_here) to { startMs = pos().coerceAtMost(maxOf(0, endMs - 500)); showInfo() },
            tr(R.string.p_end_here) to { endMs = pos().coerceAtLeast(startMs + 500); showInfo() },
            tr(R.string.p_range) to { ask(tr(R.string.p_trim_ask)) { t ->
                val p = t.split("-", "~", " ").mapNotNull { it.trim().toDoubleOrNull() }
                if (p.size == 2 && p[1] > p[0]) { startMs = (p[0] * 1000).toLong(); endMs = (p[1] * 1000).toLong(); showInfo() } else toast(tr(R.string.p_range_bad))
            } },
            tr(R.string.p_range_reset) to { startMs = 0; endMs = durMs; showInfo() },
        ))
        row(tools, listOf(
            tr(R.string.p_sound) to { mute = !mute; showInfo() },
            tr(R.string.p_speed) to { speed = when (speed) { 1f -> 1.5f; 1.5f -> 2f; 2f -> 0.5f; else -> 1f }; showInfo() },
            tr(R.string.p_res) to { height = when (height) { 0 -> 720; 720 -> 480; else -> 0 }; showInfo() },
        ))
        row(tools, listOf(
            tr(R.string.p_sub_now) to { addSubAt(pos()) },
            tr(R.string.p_sub_auto) to { autoSubs() },
            tr(R.string.p_sub_clear) to { subs.clear(); drawSubs() },
        ))
        row(tools, listOf(
            tr(R.string.p_highlight) to { ask(tr(R.string.p_highlight_ask), "30", true) { t -> highlight(t.trim().toIntOrNull() ?: 30) } },
        ))
        subList = Ui.vbox(this); tools.addView(subList)
        aiRow(tools)
    }

    private fun sec(ms: Long) = "%.1f".format(ms / 1000.0)

    private fun showInfo() {
        info.text = tr(R.string.p_info, sec(startMs), sec(endMs), tr(if (mute) R.string.p_snd_off else R.string.p_snd_on), speed.toString(), if (height == 0) tr(R.string.p_orig_quality) else "${height}p", subs.size)
    }

    private fun addSubAt(posMs: Long) {
        val rel = ((posMs - startMs).coerceAtLeast(0)) / 1000.0
        ask(tr(R.string.p_sub_at, "%.1f".format(rel))) { t ->
            subs.add(VideoEdit.Sub(rel, rel + 3.0, t)); subs.sortBy { it.start }; drawSubs()
        }
    }

    private fun drawSubs() {
        subList.removeAllViews()
        subs.forEachIndexed { i, s ->
            val r = Ui.hbox(this).apply { setPadding(dp(4), dp(4), dp(4), dp(4)) }
            r.addView(text(tr(R.string.p_sub_row, "%.1f".format(s.start), "%.1f".format(s.end), s.text), 14f, c(R.color.ink)), Ui.lp(0, -2, 1f))
            r.addView(text("✕", 16f, c(R.color.sub), true).apply { setPadding(dp(12), dp(4), dp(8), dp(4)); setOnClickListener { subs.removeAt(i); drawSubs() } })
            subList.addView(r)
        }
        showInfo()
    }

    private fun autoSubs() {
        @Suppress("DEPRECATION") val pd = ProgressDialog.show(this, null, tr(R.string.p_transcribing), true)
        Thread {
            val (got, msg) = AiMedia.transcribe(this, srcUri, startMs, if (endMs >= durMs) 0 else endMs)
            runOnUiThread { pd.dismiss(); toast(if (ko()) msg else if (got.isNotEmpty()) tr(R.string.p_sub_got, got.size) else tr(R.string.p_sub_fail)); if (got.isNotEmpty()) { subs.clear(); subs.addAll(got); drawSubs() } }
        }.start()
    }

    /** 장면이 크게 바뀌는 곳을 골라 짧게 이어 붙인다 */
    private fun highlight(sec: Int) {
        @Suppress("DEPRECATION") val pd = ProgressDialog.show(this, null, tr(R.string.p_picking), true)
        Thread {
            val segs = Highlight.pick(this, srcUri, sec.coerceIn(5, 300))
            val r = Highlight.build(this, srcUri, segs, mute, height)
            runOnUiThread {
                pd.dismiss(); toast(if (ko()) r.message.substringBefore(" →") else tr(if (r.uri != null) R.string.p_highlight_done else R.string.p_highlight_fail))
                r.uri?.let { u -> Attachments.add(this, Attachments.fromUris(this, listOf(u))); open(this, u.toString(), true); finish() }
            }
        }.start()
    }

    // ---------- 저장 ----------
    private fun save() {
        @Suppress("DEPRECATION") val pd = ProgressDialog.show(this, null, tr(if (video) R.string.p_making_video else R.string.p_saving), true)
        Thread {
            val (msg, uri) = if (video) {
                val r = VideoEdit.run(this, srcUri, VideoEdit.Opts(startMs, if (endMs >= durMs) 0 else endMs, mute, height, speed, subs.toList()))
                r.message to r.uri
            } else {
                val bm = stack.lastOrNull(); val u = bm?.let { MediaIo.saveImage(this, it) }
                (if (u != null) "사진 저장 완료 → 갤러리 Pictures/Kimchi" else "저장 실패") to u
            }
            runOnUiThread {
                pd.dismiss(); toast(if (ko()) msg.substringBefore(" →") else tr(if (uri != null) (if (video) R.string.p_video_saved else R.string.p_photo_saved) else (if (video) R.string.p_video_fail else R.string.p_save_fail)))
                if (uri != null) {
                    Attachments.remove(this, srcUri.toString()); Attachments.add(this, Attachments.fromUris(this, listOf(uri)))
                    finish()
                }
            }
        }.start()
    }
}
