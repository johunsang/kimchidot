package com.kekestudio.kimchi.meeting

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.DoListActivity
import com.kekestudio.kimchi.MainActivity
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.icon
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text

/** 회의 녹음: 녹음 → 화자별 받아쓰기 → 회의록 자동 정리 → 보관함·노션 */
class MeetingActivity : AppCompatActivity() {
    private lateinit var box: LinearLayout
    private var openId: String? = null
    private val main = Handler(Looper.getMainLooper())
    private var timer: TextView? = null
    private val tick = object : Runnable { override fun run() { timer?.text = MeetingNotes.clock(MeetingRecService.elapsed() / 1000.0); main.postDelayed(this, 500) } }

    private val COLORS = intArrayOf(0xFFF2452E.toInt(), 0xFF5CA8F0.toInt(), 0xFF6FD08C.toInt(), 0xFFF2B84B.toInt(), 0xFFB98CF5.toInt(), 0xFF4FD1C5.toInt(), 0xFFF58CC0.toInt(), 0xFFB0B6C0.toInt())
    private fun colorOf(sp: String) = COLORS[((sp.firstOrNull() ?: 'A') - 'A').coerceAtLeast(0) % COLORS.size]

    private val mic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) startRec() else toast(getString(R.string.mt_need_mic)) }
    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) importFile(u) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        box = Ui.vbox(this).apply { setPadding(dp(18), dp(14), dp(18), dp(40)) }
        val sv = ScrollView(this).apply { setBackgroundColor(c(R.color.bg)); addView(box) }
        setContentView(com.kekestudio.kimchi.Tabs.page(this, sv, com.kekestudio.kimchi.Tabs.MENU))
        openId = intent.getStringExtra("id")
        if (intent.getBooleanExtra("start", false) && !MeetingRecService.running) askMicThenStart()
        // 시험 통로(개발용 빌드만): adb 로 넣은 녹음 파일을 불러온 것처럼
        intent.getStringExtra("test_import")?.takeIf { com.kekestudio.kimchi.BuildConfig.DEBUG }?.let { importFile(Uri.fromFile(java.io.File(it))) }
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); i.getStringExtra("id")?.let { openId = it; draw() } }

    override fun onResume() {
        super.onResume()
        MeetingWork.listener = { main.post { draw() } }
        MeetingRecService.onStopped = { id, sec -> main.post { MeetingWork.afterStop(this, id, sec); openId = id; draw() } }
        draw()
    }

    override fun onPause() {
        super.onPause(); main.removeCallbacks(tick)
        MeetingWork.listener = null; MeetingRecService.onStopped = null
    }

    @Deprecated("back")
    override fun onBackPressed() { if (openId != null) { openId = null; draw() } else @Suppress("DEPRECATION") super.onBackPressed() }

    private fun draw() {
        main.removeCallbacks(tick); timer = null
        // 녹음 중엔 화면을 켜 둔다(스토어판은 앱이 보일 때만 마이크를 쓸 수 있어서)
        if (MeetingRecService.running) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        box.removeAllViews()
        // 바로 노션 저장이 켜져 있고 방금 회의록이 다 됐으면 저장 시작
        MeetingWork.pendingNotion?.let { pid -> if (MeetingWork.busy == null) { MeetingWork.pendingNotion = null; MeetingNotes.get(this, pid)?.let { saveNotion(it); return } } }
        val id = openId
        val m = id?.let { MeetingNotes.get(this, it) }
        if (m != null) detail(m) else home()
    }

    // ---------- 첫 화면: 요약 → 녹음 → 찾기 → 날짜별 목록 ----------
    private var query = ""; private var filter = 0   // 0 전체 · 1 이번 주 · 2 노션에 저장됨
    private fun dayKey(at: Long) = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(at))
    private fun tile(row: LinearLayout, label: String, value: String, first: Boolean) {
        val t = Ui.vbox(this).apply { background = round(c(R.color.card), dp(18).toFloat()); setPadding(dp(14), dp(10), dp(14), dp(10)); contentDescription = "$label $value" }
        t.addView(text(label, 12f, c(R.color.sub))); t.addView(text(value, 20f, c(R.color.ink), true))
        row.addView(t, lp(0, WRAP, 1f).apply { if (!first) marginStart = dp(8) })
    }
    private fun flow(items: List<View>, gap: Int = 8): LinearLayout {
        val col = Ui.vbox(this); var line = Ui.hbox(this); var used = 0
        val room = resources.displayMetrics.widthPixels - dp(40)
        items.forEach { v -> v.measure(0, 0); val w = v.measuredWidth + dp(gap)
            if (used > 0 && used + w > room) { col.addView(line, lp(WRAP, WRAP).apply { bottomMargin = dp(gap) }); line = Ui.hbox(this); used = 0 }
            line.addView(v, lp(WRAP, WRAP).apply { marginEnd = dp(gap) }); used += w }
        col.addView(line); return col
    }
    private fun chip(t: String, on: Boolean, f: () -> Unit) = text(t, 14f, if (on) 0xFFFFFFFF.toInt() else c(R.color.ink), true).apply {
        setPadding(dp(14), dp(9), dp(14), dp(9)); background = round(c(if (on) R.color.brand else R.color.soft), dp(18).toFloat()); setOnClickListener { f() } }

    private fun home() {
        openId = null
        if (!MeetingRecService.running && MeetingWork.busy == null) MeetingNotes.adoptOrphans(this, MeetingRecService.id)
        val all = MeetingNotes.list(this)
        box.addView(text(getString(R.string.mt_title), 26f, c(R.color.ink), true), lp(MATCH, WRAP).apply { bottomMargin = dp(12) })
        // 요약: 전체 · 이번 주 · 녹음한 시간
        val weekAgo = System.currentTimeMillis() - 7 * 86_400_000L
        val sum = Ui.hbox(this)
        tile(sum, getString(R.string.mt_all), getString(R.string.mt_count, all.size), true)
        tile(sum, getString(R.string.mt_week), getString(R.string.mt_count, all.count { it.at >= weekAgo }), false)
        tile(sum, getString(R.string.mt_stat_len), MeetingNotes.clock(all.sumOf { it.dur }.toDouble()), false)
        box.addView(sum, lp(MATCH, WRAP).apply { bottomMargin = dp(12) })
        // 녹음
        val rec = Ui.vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL; background = round(c(R.color.card), dp(24).toFloat()); setPadding(dp(16), dp(20), dp(16), dp(18)) }
        if (MeetingRecService.running) {
            rec.addView(text("● " + getString(R.string.mt_recording), 14f, c(R.color.brand), true).apply { gravity = Gravity.CENTER }, lp(MATCH, WRAP))
            timer = text("0:00", 52f, c(R.color.ink), true).apply { gravity = Gravity.CENTER }
            rec.addView(timer, lp(MATCH, WRAP).apply { bottomMargin = dp(12) })
            rec.addView(bigBtn("■  " + getString(R.string.mt_stop), c(R.color.ink), c(R.color.bg)) { MeetingRecService.stop(this) }, lp(MATCH, dp(56)))
            main.post(tick)
        } else {
            val row = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(icon(R.drawable.ic5_microphone, 0xFFFFFFFF.toInt()).apply { background = round(c(R.color.brand), dp(36).toFloat()); setPadding(dp(18), dp(18), dp(18), dp(18)); setOnClickListener { askMicThenStart() }; contentDescription = getString(R.string.mt_start) }, lp(dp(72), dp(72)))
            val col = Ui.vbox(this)
            col.addView(text(getString(R.string.mt_start), 19f, c(R.color.ink), true))
            col.addView(text(getString(R.string.mt_flow), 13f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(2) })
            row.addView(col, lp(0, WRAP, 1f).apply { marginStart = dp(14) })
            rec.addView(row, lp(MATCH, WRAP))
            rec.addView(bigBtn("＋ " + getString(R.string.mt_import), c(R.color.soft), c(R.color.ink)) { pick.launch("audio/*") }, lp(MATCH, dp(46)).apply { topMargin = dp(14) })
        }
        box.addView(rec, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
        if (!MeetingNotes.canTranscribe(this))
            box.addView(text("🔑 " + getString(R.string.mt_need_key), 13f, c(R.color.sub)).apply { setPadding(dp(4), dp(2), dp(4), dp(10)) })
        status()
        if (all.isEmpty()) { box.addView(text(getString(R.string.mt_empty), 15f, c(R.color.sub)).apply { gravity = Gravity.CENTER; setPadding(0, dp(40), 0, dp(40)) }, lp(MATCH, WRAP)); return }
        // 찾기 + 보기
        val search = EditText(this).apply { setText(query); hint = getString(R.string.mt_search); setSingleLine(); textSize = 15f; setTextColor(c(R.color.ink)); setHintTextColor(c(R.color.sub))
            background = round(c(R.color.card), dp(16).toFloat()); setPadding(dp(16), dp(11), dp(16), dp(11)); imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { v, _, _ -> query = v.text.toString().trim(); draw(); true } }
        box.addView(search, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        box.addView(flow(listOf(getString(R.string.mt_all), getString(R.string.mt_week), getString(R.string.mt_in_notion)).mapIndexed { i, n -> chip(n, filter == i) { query = search.text.toString().trim(); filter = i; draw() } }), lp(MATCH, WRAP).apply { topMargin = dp(10) })
        val shown = all.filter { m -> (filter != 1 || m.at >= weekAgo) && (filter != 2 || MeetingNotes.notionUrl(this, m).isNotBlank()) &&
            (query.isBlank() || MeetingNotes.titleOf(m.minutes, m.title).contains(query, true) || m.minutes.contains(query, true) || m.lines.any { it.text.contains(query, true) }) }
        if (shown.isEmpty()) { box.addView(text(getString(R.string.mt_none_found), 15f, c(R.color.sub)).apply { gravity = Gravity.CENTER; setPadding(0, dp(36), 0, dp(36)) }, lp(MATCH, WRAP)); return }
        // 날짜별 목록
        val today = dayKey(System.currentTimeMillis()); val yesterday = dayKey(System.currentTimeMillis() - 86_400_000L)
        val fmtDay = java.text.SimpleDateFormat("M/d (E)", java.util.Locale.forLanguageTag(com.kekestudio.kimchi.Lang.code(this)))
        val fmtTime = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        shown.groupBy { dayKey(it.at) }.forEach { (key, rows) ->
            box.addView(text(when (key) { today -> getString(R.string.mt_today); yesterday -> getString(R.string.mt_yesterday); else -> fmtDay.format(java.util.Date(rows.first().at)) } + " · " + getString(R.string.mt_count, rows.size),
                13f, c(R.color.sub), true), lp(MATCH, WRAP).apply { topMargin = dp(18); bottomMargin = dp(8) })
            rows.forEach { m ->
                val title = MeetingNotes.titleOf(m.minutes, m.title)
                val card = Ui.vbox(this).apply { background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(16), dp(14), dp(16), dp(14)); contentDescription = title; setOnClickListener { openId = m.id; tabOf = 0; draw() } }
                val top = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL }
                top.addView(text(title, 17f, c(R.color.ink), true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(0, WRAP, 1f))
                if (MeetingWork.busy == m.id) top.addView(android.widget.ProgressBar(this), lp(dp(22), dp(22)))
                else top.addView(icon(R.drawable.ic5_caret_right, c(R.color.sub)), lp(dp(16), dp(16)))
                card.addView(top)
                card.addView(text(fmtTime.format(java.util.Date(m.at)) + " · " + MeetingNotes.clock(m.dur.toDouble()), 13f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(3) })
                // 참석(색 점) + 결정·할 일 수 + 노션
                val tags = mutableListOf<View>()
                val sp = MeetingNotes.speakers(m)
                if (sp.isNotEmpty()) tags.add(TextView(this).apply { textSize = 13f; setTextColor(c(R.color.ink))
                    text = SpannableStringBuilder().apply { sp.take(6).forEach { s -> val at = length; append("● "); setSpan(ForegroundColorSpan(colorOf(s)), at, at + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }; append(getString(R.string.mt_people, sp.size)) }
                    setPadding(dp(10), dp(5), dp(10), dp(5)); background = round(c(R.color.soft), dp(12).toFloat()) })
                fun tag(t: String) = tags.add(text(t, 13f, c(R.color.ink)).apply { setPadding(dp(10), dp(5), dp(10), dp(5)); background = round(c(R.color.soft), dp(12).toFloat()) })
                MeetingNotes.items(m.minutes, MeetingNotes.DECIDED).takeIf { it > 0 }?.let { tag(getString(R.string.mt_stat_decide) + " $it") }
                MeetingNotes.items(m.minutes, MeetingNotes.TODO).takeIf { it > 0 }?.let { tag(getString(R.string.mt_stat_todo) + " $it") }
                if (MeetingNotes.notionUrl(this, m).isNotBlank()) tag("📓 Notion")
                if (m.lines.isEmpty() && MeetingWork.busy != m.id) tag(getString(R.string.mt_retry))
                if (tags.isNotEmpty()) card.addView(flow(tags, 6), lp(MATCH, WRAP).apply { topMargin = dp(10) })
                box.addView(card, lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
            }
        }
    }

    private fun meta(m: MeetingNotes.Meeting): String {
        val d = java.text.SimpleDateFormat("M/d(E) HH:mm", java.util.Locale.forLanguageTag(com.kekestudio.kimchi.Lang.code(this))).format(java.util.Date(m.at))
        val n = MeetingNotes.speakers(m).size
        return "$d · ${MeetingNotes.clock(m.dur.toDouble())}" + (if (n > 0) " · 👥 $n" else "")
    }

    private fun status() {
        val s = MeetingWork.status; if (s.isBlank()) return
        val row = Ui.hbox(this).apply { background = round(c(R.color.soft), dp(16).toFloat()); setPadding(dp(12), dp(10), dp(12), dp(10)) }
        if (MeetingWork.busy != null) row.addView(android.widget.ProgressBar(this), lp(dp(22), dp(22)).apply { marginEnd = dp(10) })
        row.addView(text(s, 14f, c(R.color.ink)), lp(0, WRAP, 1f))
        box.addView(row, lp(MATCH, WRAP).apply { bottomMargin = dp(12) })
    }

    // ---------- 회의 하나: 요약 칸 → 탭(회의록 · 받아쓰기 · 화자) ----------
    private var tabOf = 0
    private fun detail(m: MeetingNotes.Meeting) {
        val head = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(icon(R.drawable.ic5_arrow_left, c(R.color.ink)).apply { background = round(c(R.color.card), dp(18).toFloat()); setPadding(dp(9), dp(9), dp(9), dp(9)); setOnClickListener { openId = null; draw() }; contentDescription = getString(R.string.l_close) }, lp(dp(36), dp(36)).apply { marginEnd = dp(12) })
        head.addView(text(MeetingNotes.titleOf(m.minutes, m.title), 20f, c(R.color.ink), true).apply { maxLines = 2 }, lp(0, WRAP, 1f))
        box.addView(head)
        box.addView(text(meta(m), 13f, c(R.color.sub)).apply { setPadding(0, dp(6), 0, dp(12)) })
        status()
        val busy = MeetingWork.busy == m.id
        if (m.lines.isEmpty()) {
            if (!busy) box.addView(bigBtn(getString(R.string.mt_retry), c(R.color.brand), 0xFFFFFFFF.toInt()) { MeetingWork.run(this, m.id); draw() }, lp(MATCH, dp(50)))
            deleteBtn(m); return
        }
        // 요약 네 칸
        val sum = Ui.hbox(this)
        tile(sum, getString(R.string.mt_stat_len), MeetingNotes.clock(m.dur.toDouble()), true)
        tile(sum, getString(R.string.mt_speakers), "${MeetingNotes.speakers(m).size}", false)
        tile(sum, getString(R.string.mt_stat_decide), "${MeetingNotes.items(m.minutes, MeetingNotes.DECIDED)}", false)
        tile(sum, getString(R.string.mt_stat_todo), "${MeetingNotes.items(m.minutes, MeetingNotes.TODO)}", false)
        box.addView(sum, lp(MATCH, WRAP).apply { bottomMargin = dp(12) })
        // 탭
        val tabs = Ui.hbox(this).apply { background = round(c(R.color.card), dp(22).toFloat()); setPadding(dp(4), dp(4), dp(4), dp(4)) }
        listOf(getString(R.string.mt_title), getString(R.string.mt_tab_script), getString(R.string.mt_speakers)).forEachIndexed { i, name ->
            tabs.addView(text(name, 15f, c(if (i == tabOf) R.color.ink else R.color.sub), true).apply { gravity = Gravity.CENTER; if (i == tabOf) background = round(c(R.color.soft), dp(18).toFloat())
                contentDescription = name; setOnClickListener { if (tabOf != i) { tabOf = i; draw() } } }, lp(0, dp(40), 1f))
        }
        box.addView(tabs, lp(MATCH, WRAP).apply { bottomMargin = dp(12) })
        when (tabOf) {
            0 -> {
                // 할 수 있는 일
                val saved = MeetingNotes.notionUrl(this, m)
                val acts = mutableListOf<View>()
                fun act(t: String, strong: Boolean, f: () -> Unit) = acts.add(text(t, 14f, c(if (strong) R.color.bg else R.color.ink), true).apply {
                    setPadding(dp(14), dp(9), dp(14), dp(9)); background = round(c(if (strong) R.color.ink else R.color.card), dp(18).toFloat()); setOnClickListener { f() } })
                if (saved.isNotBlank()) act("📓 " + getString(R.string.mt_nc_open), true) { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(saved))) } }
                if (m.minutes.isNotBlank()) act("📓 " + getString(R.string.mt_notion), saved.isBlank()) { saveNotion(m) }
                act("⧉ " + getString(R.string.mt_copy), false) { copy(MeetingNotes.markdown(this, m)) }
                if (!busy) act("↻ " + getString(R.string.mt_resummarize), false) { MeetingWork.run(this, m.id, resummarize = true); draw() }
                act("⚙ " + getString(R.string.mt_nc_settings), false) { notionDialog() }
                box.addView(flow(acts), lp(MATCH, WRAP).apply { bottomMargin = dp(12) })
                // 회의록: 구역(요약·결정·할 일·주요 발언)마다 카드 한 장
                val secs = MeetingNotes.sections(m.minutes)
                if (secs.isEmpty() && m.minutes.isNotBlank()) box.addView(TextView(this).apply { text = md(m.minutes); textSize = 15f; setTextColor(c(R.color.ink)); setLineSpacing(0f, 1.25f); setTextIsSelectable(true)
                    background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(16), dp(14), dp(16), dp(14)) }, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
                secs.forEach { (title, body) ->
                    val card = Ui.vbox(this).apply { background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(16), dp(14), dp(16), dp(14)) }
                    val accent = MeetingNotes.DECIDED.containsMatchIn(title) || MeetingNotes.TODO.containsMatchIn(title)
                    card.addView(text(title, 13f, c(if (accent) R.color.brand else R.color.sub), true))
                    card.addView(TextView(this).apply { text = md(body); textSize = 15f; setTextColor(c(R.color.ink)); setLineSpacing(0f, 1.3f); setTextIsSelectable(true) }, lp(MATCH, WRAP).apply { topMargin = dp(6) })
                    box.addView(card, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
                }
            }
            1 -> m.lines.forEach { l ->
                val row = Ui.vbox(this).apply { setPadding(dp(12), dp(8), dp(4), dp(8)) }
                row.addView(TextView(this).apply {
                    textSize = 13f; setTextColor(c(R.color.sub))
                    text = SpannableStringBuilder(label(m, l.sp)).apply {
                        setSpan(ForegroundColorSpan(colorOf(l.sp)), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); setSpan(StyleSpan(android.graphics.Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        append("  " + MeetingNotes.clock(l.start))
                    }
                    setOnClickListener { renameDialog(m, l.sp) }
                })
                row.addView(text(l.text, 15f, c(R.color.ink)).apply { setTextIsSelectable(true); setPadding(0, dp(2), 0, 0) })
                val wrap = Ui.hbox(this).apply { gravity = Gravity.TOP }
                wrap.addView(View(this).apply { background = round(colorOf(l.sp), dp(2).toFloat()) }, lp(dp(3), MATCH))
                wrap.addView(row, lp(0, WRAP, 1f))
                box.addView(wrap, lp(MATCH, WRAP).apply { bottomMargin = dp(4) })
            }
            else -> {
                // 화자: 이름(눌러서 붙이기) · 말한 시간 · 비율 막대
                val share = MeetingNotes.share(m); val total = share.values.sumOf { it.first }.coerceAtLeast(1.0)
                MeetingNotes.speakers(m).forEach { sp ->
                    val sec = share[sp]?.first ?: 0.0; val pct = (sec * 100 / total).toInt()
                    val card = Ui.vbox(this).apply { background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(16), dp(14), dp(16), dp(14)); setOnClickListener { renameDialog(m, sp) }; contentDescription = label(m, sp) }
                    val top = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL }
                    top.addView(View(this).apply { background = round(colorOf(sp), dp(6).toFloat()) }, lp(dp(12), dp(12)).apply { marginEnd = dp(10) })
                    top.addView(text(label(m, sp), 16f, c(R.color.ink), true), lp(0, WRAP, 1f))
                    top.addView(text("${MeetingNotes.clock(sec)} · $pct%", 14f, c(R.color.sub)))
                    card.addView(top)
                    val bar = Ui.hbox(this).apply { background = round(c(R.color.soft), dp(4).toFloat()) }
                    bar.addView(View(this).apply { background = round(colorOf(sp), dp(4).toFloat()) }, lp(0, dp(8), pct.coerceAtLeast(1).toFloat()))
                    bar.addView(View(this), lp(0, dp(8), (100 - pct).coerceAtLeast(0).toFloat()))
                    card.addView(bar, lp(MATCH, WRAP).apply { topMargin = dp(10) })
                    card.addView(text(getString(R.string.mt_count_lines, share[sp]?.second ?: 0), 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { topMargin = dp(6) })
                    box.addView(card, lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
                }
            }
        }
        deleteBtn(m)
    }

    private fun saveNotion(m: MeetingNotes.Meeting) {
        val cfg = MeetingNotes.notionCfg(this)
        if (cfg.mode != "new" && !MeetingNotes.looksNotion(cfg.url)) { toast(getString(R.string.mt_nc_need_url)); notionDialog(); return }
        ask(getString(R.string.mt_notion_ask, MeetingNotes.titleOf(m.minutes, m.title), m.id))
    }

    /** 노션 저장 설정: 저장할 곳(새 페이지·이 페이지 아래·데이터베이스 새 행), 주소, 받아쓰기 원문 넣기, 바로 저장 */
    private fun notionDialog() {
        val cur = MeetingNotes.notionCfg(this)
        val col = Ui.vbox(this).apply { setPadding(dp(22), dp(6), dp(22), 0) }
        col.addView(text(getString(R.string.mt_nc_where), 13f, c(R.color.sub), true).apply { setPadding(0, dp(6), 0, dp(4)) })
        val modes = listOf("new" to R.string.mt_nc_new, "under" to R.string.mt_nc_under, "db" to R.string.mt_nc_db)
        val rg = android.widget.RadioGroup(this)
        modes.forEachIndexed { i, (k, l) -> rg.addView(android.widget.RadioButton(this).apply { id = 100 + i; text = getString(l); textSize = 15f; isChecked = cur.mode == k }) }
        col.addView(rg)
        val url = EditText(this).apply { setText(cur.url); hint = getString(R.string.mt_nc_url_hint); setSingleLine(); textSize = 14f; inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI }
        col.addView(url, lp(MATCH, WRAP))
        fun syncUrl() { url.visibility = if (rg.checkedRadioButtonId == 100) View.GONE else View.VISIBLE }
        rg.setOnCheckedChangeListener { _, _ -> syncUrl() }; syncUrl()
        val tr = android.widget.CheckBox(this).apply { text = getString(R.string.mt_nc_transcript); textSize = 15f; isChecked = cur.transcript }
        val auto = android.widget.CheckBox(this).apply { text = getString(R.string.mt_nc_auto); textSize = 15f; isChecked = cur.auto }
        col.addView(tr); col.addView(auto)
        AlertDialog.Builder(this).setTitle(getString(R.string.mt_nc_title)).setView(ScrollView(this).apply { addView(col) })
            .setPositiveButton(getString(R.string.mt_save)) { _, _ ->
                val mode = modes[(rg.checkedRadioButtonId - 100).coerceIn(0, 2)].first
                val u = url.text.toString().trim()
                MeetingNotes.saveNotionCfg(this, MeetingNotes.NotionCfg(if (mode != "new" && !MeetingNotes.looksNotion(u)) "new" else mode, u, tr.isChecked, auto.isChecked))
                if (mode != "new" && !MeetingNotes.looksNotion(u)) toast(getString(R.string.mt_nc_need_url))
                draw()
            }.setNegativeButton(getString(R.string.b_cancel), null).show()
    }

    private fun label(m: MeetingNotes.Meeting, sp: String) = MeetingNotes.nameOf(m, sp) { getString(R.string.mt_speaker, it) }

    /** # · ## · - [ ] 정도만 굵게·크게 */
    private fun md(src: String): CharSequence {
        val sb = SpannableStringBuilder()
        src.lines().filter { it.isNotBlank() }.forEach { raw ->
            val (t, size, bold) = when {
                raw.startsWith("# ") -> Triple(raw.removePrefix("# "), 1.3f, true)
                raw.startsWith("## ") -> Triple("\n" + raw.removePrefix("## "), 1.1f, true)
                raw.trimStart().startsWith("- [ ] ") -> Triple("☐ " + raw.trimStart().removePrefix("- [ ] "), 1f, false)
                raw.trimStart().startsWith("- [x] ") -> Triple("☑ " + raw.trimStart().removePrefix("- [x] "), 1f, false)
                raw.trimStart().startsWith("- ") -> Triple("• " + raw.trimStart().removePrefix("- "), 1f, false)
                else -> Triple(raw, 1f, false)
            }
            val clean = t.replace("**", ""); val s = sb.length
            sb.append(clean).append("\n")
            if (bold) sb.setSpan(StyleSpan(android.graphics.Typeface.BOLD), s, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (size != 1f) sb.setSpan(android.text.style.RelativeSizeSpan(size), s, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb.trim()
    }

    private fun deleteBtn(m: MeetingNotes.Meeting) {
        box.addView(text(getString(R.string.mt_delete), 14f, c(R.color.sub)).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(24), 0, dp(8))
            setOnClickListener {
                AlertDialog.Builder(this@MeetingActivity).setMessage(getString(R.string.mt_delete_q))
                    .setPositiveButton(getString(R.string.mt_delete)) { _, _ -> MeetingNotes.delete(this@MeetingActivity, m.id); openId = null; draw() }
                    .setNegativeButton(getString(R.string.b_cancel), null).show()
            }
        }, lp(MATCH, WRAP))
    }

    private fun renameDialog(m: MeetingNotes.Meeting, sp: String) {
        val et = EditText(this).apply { setText(m.names[sp].orEmpty()); hint = getString(R.string.mt_speaker, sp); setSingleLine() }
        val wrap = android.widget.FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(et) }
        AlertDialog.Builder(this).setTitle(getString(R.string.mt_rename)).setView(wrap)
            .setPositiveButton(getString(R.string.mt_save)) { _, _ ->
                MeetingNotes.rename(this, m.id, sp, et.text.toString()); draw()
                if (m.minutes.isNotBlank()) toast(getString(R.string.mt_rename_hint))
            }.setNegativeButton(getString(R.string.b_cancel), null).show()
    }

    // ---------- 녹음·불러오기 ----------
    private fun askMicThenStart() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRec() else mic.launch(Manifest.permission.RECORD_AUDIO)
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 44)
    }

    private fun startRec() {
        runCatching { MeetingRecService.start(this) }.onFailure { toast(it.message ?: "") }
        main.postDelayed({ draw() }, 400)
    }

    private fun importFile(u: Uri) {
        val id = System.currentTimeMillis().toString()
        Thread {
            val err = runCatching {
                val name = (if (u.scheme == "file") u.lastPathSegment else runCatching { contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()).orEmpty()
                val ext = name.substringAfterLast('.', "").lowercase().takeIf { it in setOf("m4a", "mp4", "mp3", "wav", "ogg", "oga", "webm", "flac", "aac", "mpeg") } ?: "m4a"
                val f = java.io.File(MeetingNotes.dir(this), "m_$id.$ext")
                contentResolver.openInputStream(u)?.use { i -> f.outputStream().use { i.copyTo(it) } } ?: error("open")
                val sec = MeetingNotes.durOf(f)
                val title = name.substringBeforeLast('.').ifBlank { MeetingWork.defaultTitle(this, id.toLong()) }
                main.post { MeetingWork.afterStop(this, id, sec, title); openId = id; draw() }
            }.exceptionOrNull()
            if (err != null) main.post { toast(getString(R.string.mt_st_fail, err.message ?: "")) }
        }.start()
    }

    // ---------- 그 밖 ----------
    private fun bigBtn(t: String, fill: Int, fg: Int, f: () -> Unit) = text(t, 16f, fg, true).apply { gravity = Gravity.CENTER; background = round(fill, dp(16).toFloat()); setOnClickListener { f() } }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun copy(s: String) {
        (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("minutes", s))
        toast(getString(R.string.mt_copied))
    }
    private fun ask(t: String) {
        startActivity(com.kekestudio.kimchi.Trusted.main(this).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(DoListActivity.EXTRA_ASK, t))
        finish()
    }
}
