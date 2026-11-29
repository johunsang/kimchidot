package com.kekestudio.kimchi.phone

import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.kekestudio.kimchi.Lang
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.regular
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import com.kekestudio.kimchi.cards.CardHost
import com.kekestudio.kimchi.cards.FilesCard
import com.kekestudio.kimchi.cards.InfoCard
import org.json.JSONArray
import org.json.JSONObject

/**
 * 📱 폰 시트: 첨부·카메라·AI 사진 분석·파일·사진/영상 편집·설정 바로가기·알람·손전등·상태·앱·클립보드를 한곳에.
 * (위쪽 버튼 줄은 늘리지 않고 빠른 부탁 줄의 "📱 폰"에서 연다)
 */
class PhonePanel(private val h: CardHost) {
    private val a get() = h.act
    private var dlg: BottomSheetDialog? = null
    private var box: LinearLayout? = null

    fun show() {
        val d = BottomSheetDialog(a); dlg = d
        val b = Ui.vbox(a).apply { setPadding(a.dp(20), a.dp(18), a.dp(20), a.dp(28)); background = Ui.sheetBg(a) }
        box = b; fill(b)
        d.setContentView(ScrollView(a).apply { addView(b) })
        d.show()
    }

    /** 같은 시트 안에서 다시 그린다(스크롤 위치 유지) */
    private fun redraw() {
        val b = box ?: return
        if (dlg?.isShowing != true) { show(); return }
        b.removeAllViews(); fill(b)
    }

    private fun fill(box: LinearLayout) = with(a) {
        // 제목 + 닫기(✕)
        val head = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(text(tr(R.string.p_title), 20f, c(R.color.ink), true), lp(0, WRAP, 1f))
        head.addView(text("✕", 20f, c(R.color.ink), true).apply {
            gravity = Gravity.CENTER; contentDescription = tr(R.string.p_close)
            background = round(c(R.color.soft), dp(24).toFloat())
            setOnClickListener { dlg?.dismiss() }
        }, lp(dp(44), dp(44)))
        box.addView(head, lp(MATCH, WRAP).apply { bottomMargin = dp(4) })
        box.addView(text(tr(R.string.p_intro), 13f, c(R.color.sub)))

        // 📎 첨부
        val atts = Attachments.list(this)
        section(box, if (atts.isEmpty()) tr(R.string.p_att_none) else tr(R.string.p_att_n, atts.size))
        if (atts.isNotEmpty()) {
            box.addView(FilesCard(h) { redraw() }.render(JSONObject().put("type", "files").put("title", tr(R.string.p_att_now)).put("attached", true)
                .put("items", JSONArray().apply { atts.forEach { put(it.toJson()) } })), lp(MATCH, WRAP).apply { topMargin = dp(6) })
        }
        // 첨부 비우기는 목록 바로 아래에 눈에 띄게(2026-11-30 사용자 의견: 비우려면 따로 요청해야 했다)
        if (atts.isNotEmpty()) box.addView(Ui.run { pill(tr(R.string.p_att_clear_n, atts.size), c(R.color.card), c(R.color.me)) { Attachments.clear(this@with); redraw() } }, lp(MATCH, WRAP).apply { topMargin = dp(8) })
        // 고르거나 찍은 뒤 안 붙었으면 이유를 알려 준다
        fun told(block: () -> Boolean): () -> Unit = { bg { if (!block()) PhoneActions.pickNote(this@with)?.let { m -> runOnUiThread { toast(m) } } }; Unit }
        grid(box, listOf(
            tr(R.string.p_pick_media) to told { PhoneActions.pickMedia(this, "all", 10, byUser = true).isNotEmpty() },
            tr(R.string.p_pick_file) to told { PhoneActions.pickFile(this, byUser = true).isNotEmpty() },
            tr(R.string.p_take_photo) to told { PhoneActions.takePhoto(this, byUser = true) != null },
            tr(R.string.p_take_video) to told { PhoneActions.takeVideo(this, byUser = true) != null },
        ))

        // 🤖 사진을 AI 에게
        section(box, tr(R.string.p_sec_ai))
        grid(box, listOf(
            tr(R.string.p_ai_what) to tr(R.string.p_ai_what_ask),
            tr(R.string.p_ai_text) to tr(R.string.p_ai_text_ask),
            tr(R.string.p_ai_shop) to tr(R.string.p_ai_shop_ask),
            tr(R.string.p_ai_clothes) to tr(R.string.p_ai_clothes_ask),
            tr(R.string.p_ai_receipt) to tr(R.string.p_ai_receipt_ask),
            tr(R.string.p_ai_card) to tr(R.string.p_ai_card_ask),
        ).map { (label, ask) -> label to {
            dlg?.dismiss()
            // 옷은 찍기보다 저장해 둔 사진(캡처·사진)을 고르는 일이 많다
            if (Attachments.list(this).none { it.isImage || it.isVideo }) {
                if (label.startsWith("👗")) job({ PhoneActions.pickMedia(this, "images", 1) }) { r -> if (!r.isNullOrEmpty()) h.send(ask) }
                else job({ PhoneActions.takePhoto(this) }) { r -> if (r != null) h.send(ask) }
            }
            else h.send(ask)
        } })

        // 🖼 편집
        section(box, tr(R.string.p_sec_photo))
        fun edit(label: String, ops: String) = label to { editPhoto(JSONArray(ops)) }
        grid(box, listOf(
            tr(R.string.p_photo_editor) to { Attachments.list(a).lastOrNull { it.isImage }?.let { MediaEditorActivity.open(a, it.uri, false) } ?: toast(tr(R.string.p_need_photo)) },
            edit(tr(R.string.p_crop11), """[{"op":"crop","ratio":"1:1"}]"""),
            edit(tr(R.string.p_crop45), """[{"op":"crop","ratio":"4:5"}]"""),
            edit(tr(R.string.p_rotate), """[{"op":"rotate","deg":90}]"""),
            edit(tr(R.string.p_brighter), """[{"op":"brightness","value":15},{"op":"contrast","value":8}]"""),
            edit(tr(R.string.p_vivid), """[{"op":"contrast","value":15},{"op":"saturation","value":20}]"""),
            edit(tr(R.string.p_bw), """[{"op":"grayscale"}]"""),
            edit(tr(R.string.p_warm), """[{"op":"warm","value":40}]"""),
            edit(tr(R.string.p_cool), """[{"op":"cool","value":40}]"""),
            edit(tr(R.string.p_shrink), """[{"op":"resize","max":1080}]"""),
            tr(R.string.p_add_text) to { askText(tr(R.string.p_text_to_add)) { t -> editPhoto(JSONArray().put(JSONObject().put("op", "text").put("text", t).put("pos", "bottom"))) } },
        ))
        section(box, tr(R.string.p_sec_video))
        grid(box, listOf(
            tr(R.string.p_video_editor) to { Attachments.list(a).lastOrNull { it.isVideo }?.let { MediaEditorActivity.open(a, it.uri, true) } ?: toast(tr(R.string.p_need_video)) },
            tr(R.string.p_mute) to { editVideo(mute = true) },
            "📉 720p" to { editVideo(height = 720) },
            tr(R.string.p_trim) to { askText(tr(R.string.p_trim_ask)) { t ->
                val p = t.split("-", "~", " ").mapNotNull { it.trim().toDoubleOrNull() }
                if (p.size == 2 && p[1] > p[0]) editVideo(start = (p[0] * 1000).toLong(), end = (p[1] * 1000).toLong()) else toast(tr(R.string.p_trim_bad))
            } },
        ))

        // 📁 파일
        section(box, tr(R.string.p_sec_files))
        grid(box, listOf(
            tr(R.string.p_recent_photos) to { files("images", tr(R.string.p_recent_photos)) },
            tr(R.string.p_recent_videos) to { files("videos", tr(R.string.p_recent_videos)) },
            tr(R.string.p_downloads) to { files("downloads", tr(R.string.p_downloads)) },
            tr(R.string.p_documents) to { files("documents", tr(R.string.p_documents)) },
            tr(R.string.p_music) to { files("audio", tr(R.string.p_music)) },
            tr(R.string.p_find_file) to { askText(tr(R.string.p_file_name)) { q -> files("recent", "🔎 $q", q) } },
        ))

        // ⚙️ 설정
        section(box, tr(R.string.p_sec_settings))
        grid(box, listOf("wifi", "bluetooth", "hotspot", "display", "sound", "dnd", "battery", "storage", "notifications", "app_info", "location", "all")
            .map { k -> PhoneInfo.settingLabel(this, k) to { PhoneInfo.openSettings(this, k); Unit } })

        // ⏰ 🔦
        section(box, tr(R.string.p_sec_alarm))
        grid(box, listOf(
            tr(R.string.p_timer_min, 3) to { PhoneInfo.setTimer(this, 180, tr(R.string.p_timer_label)); Unit },
            tr(R.string.p_timer_min, 5) to { PhoneInfo.setTimer(this, 300, tr(R.string.p_timer_label)); Unit },
            tr(R.string.p_timer_min, 10) to { PhoneInfo.setTimer(this, 600, tr(R.string.p_timer_label)); Unit },
            tr(R.string.p_set_alarm) to { PhoneHub.start(this, android.content.Intent(android.provider.AlarmClock.ACTION_SET_ALARM)); Unit },
            tr(R.string.p_alarms) to { PhoneInfo.showAlarms(this); Unit },
            tr(if (PhoneInfo.torchOn) R.string.p_torch_off else R.string.p_torch_on) to {
                val want = !PhoneInfo.torchOn; val r = PhoneInfo.torch(this, want)
                toast(if (Lang.isKo(this)) r else tr(if (PhoneInfo.torchOn != want) R.string.p_torch_fail else if (want) R.string.p_torch_lit else R.string.p_torch_dark)); redraw()
            },
        ))

        // 🔋 상태
        section(box, tr(R.string.p_sec_status))
        val rows = JSONArray()
        listOf(PhoneInfo.batteryRows(this), PhoneInfo.storageRows(this)).forEach { r -> for (i in 0 until r.length()) rows.put(r.get(i)) }
        box.addView(InfoCard(h).render(JSONObject().put("type", "info").put("icon", "🔋").put("title", tr(R.string.p_battery_storage)).put("rows", rows)),
            lp(MATCH, WRAP).apply { topMargin = dp(6) })

        // 🏛️ 정부24 (로그인·발급 버튼은 사용자가 직접)
        section(box, tr(R.string.p_sec_gov))
        grid(box, listOf(
            tr(R.string.p_gov_resident) to tr(R.string.p_gov_resident_ask),
            tr(R.string.p_gov_family) to tr(R.string.p_gov_family_ask),
            tr(R.string.p_gov_move) to tr(R.string.p_gov_move_ask),
            tr(R.string.p_gov_common) to tr(R.string.p_gov_common_ask),
            tr(R.string.p_gov_benefit) to tr(R.string.p_gov_benefit_ask),
            tr(R.string.p_gov_status) to tr(R.string.p_gov_status_ask),
        ).map { (label, ask) -> label to { dlg?.dismiss(); h.send(ask) } })

        // 📲 앱 · 📋 클립보드
        section(box, tr(R.string.p_sec_apps))
        val appIn = input(tr(R.string.p_app_hint)) { q ->
            val found = PhoneInfo.findApps(this, q)
            if (found.isEmpty()) toast(tr(R.string.p_app_not_found, q)) else { PhoneInfo.openApp(this, found.first().pkg); dlg?.dismiss() }
        }
        box.addView(appIn, lp(MATCH, WRAP).apply { topMargin = dp(6) })

        section(box, tr(R.string.p_sec_clip))
        val clip = PhoneInfo.clipRead(this)
        box.addView(text(if (clip.isEmpty()) tr(R.string.p_clip_empty) else clip.take(200), 14f, c(if (clip.isEmpty()) R.color.sub else R.color.ink)).apply {
            background = round(c(R.color.card), dp(12).toFloat()); setPadding(dp(12), dp(10), dp(12), dp(10)) }, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        if (clip.isNotEmpty()) grid(box, listOf(
            tr(R.string.p_clip_send) to { dlg?.dismiss(); h.send(tr(R.string.p_clip_send_ask, clip.take(2000))) },
            tr(R.string.p_clip_tr) to { dlg?.dismiss(); h.send(tr(R.string.p_clip_tr_ask, clip.take(2000))) },
        ))
    }

    // ---------- 도우미 ----------
    private fun section(box: LinearLayout, title: String) = with(a) {
        box.addView(text(title, 15f, c(R.color.brandDark), true), lp(MATCH, WRAP).apply { topMargin = dp(18) })
    }

    /** 버튼을 줄바꿈하며 늘어놓는다(한 줄에 3개) */
    private fun grid(box: LinearLayout, items: List<Pair<String, () -> Unit>>) = with(a) {
        items.chunked(3).forEach { rowItems ->
            val r = Ui.hbox(this)
            rowItems.forEach { (label, on) ->
                r.addView(text(label, 13f, c(R.color.ink), true).apply {
                    gravity = Gravity.CENTER; minHeight = dp(52); maxLines = 2
                    background = round(c(R.color.card), dp(14).toFloat(), c(R.color.line), dp(1))
                    setPadding(dp(6), dp(8), dp(6), dp(8)); setOnClickListener { on() }
                }, lp(0, WRAP, 1f).apply { marginEnd = dp(6) })
            }
            repeat(3 - rowItems.size) { r.addView(View(this), lp(0, 1, 1f).apply { marginEnd = dp(6) }) }
            box.addView(r, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        }
    }

    private fun input(hintText: String, onDone: (String) -> Unit) = EditText(a).apply {
        hint = hintText; typeface = a.regular(); textSize = 15f; inputType = InputType.TYPE_CLASS_TEXT
        imeOptions = EditorInfo.IME_ACTION_GO
        background = round(a.c(R.color.card), a.dp(12).toFloat(), a.c(R.color.line), a.dp(1)); setPadding(a.dp(12), a.dp(10), a.dp(12), a.dp(10))
        setOnEditorActionListener { v, _, _ -> v.text.toString().trim().takeIf { it.isNotEmpty() }?.let(onDone); true }
    }

    private fun askText(title: String, onOk: (String) -> Unit) {
        val e = EditText(a).apply { inputType = InputType.TYPE_CLASS_TEXT; setPadding(a.dp(20), a.dp(12), a.dp(20), a.dp(12)) }
        androidx.appcompat.app.AlertDialog.Builder(a).setTitle(title).setView(e)
            .setPositiveButton(a.tr(R.string.p_ok)) { _, _ -> e.text.toString().trim().takeIf { it.isNotEmpty() }?.let(onOk) }
            .setNegativeButton(a.tr(R.string.p_cancel), null).show()
    }

    private fun toast(s: String) = android.widget.Toast.makeText(a, s, android.widget.Toast.LENGTH_SHORT).show()

    /** 오래 걸리는 일(고르기·찍기·편집)은 뒤에서 하고 끝나면 시트를 다시 그린다 */
    private fun bg(work: () -> Any?) = job(work) { redraw() }

    private fun <T> job(work: () -> T, after: (T?) -> Unit) {
        Thread {
            val r = runCatching(work).getOrNull()
            a.runOnUiThread { after(r) }
        }.start()
    }

    private fun editPhoto(ops: JSONArray) {
        val src = Attachments.list(a).lastOrNull { it.isImage } ?: return toast(a.tr(R.string.p_need_photo))
        toast(a.tr(R.string.p_editing))
        job({ PhoneActions.editPhoto(a, src, ops) }) { r ->
            toast(if (Lang.isKo(a)) r?.first ?: a.tr(R.string.p_edit_fail) else a.tr(if (r?.second != null) R.string.p_photo_saved else R.string.p_edit_fail)); redraw()
        }
    }

    private fun editVideo(start: Long = 0, end: Long = 0, mute: Boolean = false, height: Int = 0) {
        val src = Attachments.list(a).lastOrNull { it.isVideo } ?: return toast(a.tr(R.string.p_need_video))
        toast(a.tr(R.string.p_video_working))
        job({ VideoEdit.run(a, Uri.parse(src.uri), start, end, mute, height) }) { r ->
            if (r?.uri != null) { Attachments.remove(a, src.uri); Attachments.add(a, Attachments.fromUris(a, listOf(r.uri))) }
            toast(if (Lang.isKo(a)) r?.message ?: a.tr(R.string.p_video_fail) else a.tr(if (r?.uri != null) R.string.p_video_saved else R.string.p_video_fail)); redraw()
        }
    }

    /** 파일 목록을 시트 하나로 */
    private fun files(kind: String, title: String, q: String = "") {
        job({
            if (!PhoneHub.ensure(a, PhoneFiles.permsFor(kind))) null else PhoneFiles.list(a, kind, q, limit = 30)
        }) { list ->
            // 갤러리 전체를 읽지 않는 판: "권한 없음" 대신 사진 선택창을 연다
            if (list == null && kind in setOf("images", "videos") && !com.kekestudio.kimchi.Perms.galleryReadable(a)) {
                Thread { if (PhoneActions.pickMedia(a, kind, 10, byUser = true).isEmpty()) PhoneActions.pickNote(a)?.let { m -> a.runOnUiThread { toast(m) } } }.start(); return@job
            }
            if (list == null) { toast(a.tr(R.string.p_no_perm)); return@job }
            val d = BottomSheetDialog(a)
            val box = Ui.vbox(a).apply { setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(24)); background = Ui.sheetBg(a) }
            box.addView(FilesCard(h)
                .render(PhoneFiles.card(title, list, if (list.isEmpty()) a.tr(R.string.p_files_empty_note) else "")))
            d.setContentView(ScrollView(a).apply { addView(box) }); d.show()
        }
    }
}
