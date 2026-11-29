package com.kekestudio.kimchi.friends

import com.kekestudio.kimchi.tr
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 카톡처럼: 친구 / 채팅 / 설정(공개 범위·스킬) 탭 */
class FriendsActivity : AppCompatActivity() {
    companion object { fun open(ctx: Context) = ctx.startActivity(Intent(ctx, FriendsActivity::class.java)) }

    private var tab = "chats"
    private lateinit var body: LinearLayout
    private lateinit var tabs: LinearLayout
    private val main = Handler(Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() {
        Thread { val n = runCatching { FriendHub.poll(this@FriendsActivity) }.getOrDefault(0); if (n > 0) main.post { draw() } }.start()
        main.postDelayed(this, if (RtcSignal.connected) 60_000 else 8000) } }

    private lateinit var title: android.widget.TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = c(R.color.card)
        val root = Ui.vbox(this).apply { setBackgroundColor(c(R.color.card)) }
        // 위 막대(카톡처럼): ← 탭 이름 ……… 친구 추가
        val top = Ui.hbox(this).apply { setPadding(dp(4), dp(6), dp(8), dp(2)) }
        top.addView(FriendUi.icon(this, R.drawable.ic4_caret_left, c(R.color.ink), 24) { finish() })
        title = text("", 22f, c(R.color.ink), true)
        top.addView(title, Ui.lp(0, -2, 1f))
        top.addView(FriendUi.icon(this, R.drawable.ic4_user_plus, c(R.color.ink), 26) { addMenu() })
        root.addView(top)
        body = Ui.vbox(this).apply { setPadding(0, dp(4), 0, dp(24)) }
        root.addView(ScrollView(this).apply { addView(body); isVerticalScrollBarEnabled = false }, Ui.lp(-1, 0, 1f))
        // 아래 탭 막대: 친구 · 채팅 · 설정
        root.addView(FriendUi.divider(this))
        tabs = Ui.hbox(this).apply { setPadding(dp(8), dp(4), dp(8), dp(6)); setBackgroundColor(c(R.color.card)) }
        root.addView(tabs)
        setContentView(root)
        Thread { runCatching { Friends.ensureRegistered(this); Friends.sync(this) }; main.post { draw() } }.start()
    }

    override fun onResume() { super.onResume(); draw(); FriendHub.onUpdate = { draw() }; main.post(tick); RtcSignal.keepOpen(this, true) }
    override fun onPause() { FriendHub.onUpdate = null; main.removeCallbacks(tick); super.onPause() }

    private fun toast(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show()
    private fun bg(work: () -> String, done: (String) -> Unit) = bgOr(work, done, done)
    private fun bgOr(work: () -> String, fail: (String) -> Unit, done: (String) -> Unit) { Thread { val r = runCatching(work); main.post { r.fold({ done(it) }, { fail(tr(R.string.f_error, it.message ?: "")) }) } }.start() }
    private fun ask(title: String, hint: String = "", pre: String = "", ok: (String) -> Unit) {
        val e = EditText(this).apply { this.hint = hint; setText(pre); setPadding(dp(20), dp(12), dp(20), dp(12)) }
        AlertDialog.Builder(this).setTitle(title).setView(e).setPositiveButton(tr(R.string.f_ok)) { _, _ -> ok(e.text.toString().trim()) }.setNegativeButton(tr(R.string.f_cancel), null).show()
    }

    private fun draw() {
        tabs.removeAllViews()
        val unread = FriendHub.totalUnread(this)
        listOf(Triple("friends", tr(R.string.f_tab_friends), R.drawable.ic4_users), Triple("chats", tr(R.string.f_tab_chats), R.drawable.ic4_chats_circle), Triple("settings", tr(R.string.f_tab_settings), R.drawable.ic4_gear_six)).forEach { (k, l, ic) ->
            val on = tab == k
            val col = if (on) c(R.color.brand) else c(R.color.sub)
            val cell = android.widget.FrameLayout(this).apply { setOnClickListener { tab = k; draw() } }
            val v = Ui.vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(4), 0, dp(2)) }
            v.addView(FriendUi.icon(this, ic, col, 26, 2))
            v.addView(text(l, 11f, col, on))
            cell.addView(v, android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            if (k == "chats" && unread > 0) cell.addView(FriendUi.badge(this, unread),
                android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { leftMargin = dp(26) })
            tabs.addView(cell, Ui.lp(0, -2, 1f))
        }
        title.text = tr(when (tab) { "friends" -> R.string.f_tab_friends; "chats" -> R.string.f_tab_chats; else -> R.string.f_tab_settings })
        title.setPadding(dp(2), 0, 0, 0)
        body.removeAllViews()
        when (tab) { "friends" -> friendsTab(); "chats" -> chatsTab(); else -> settingsTab() }
    }

    /** 목록 한 줄(카드 없이 납작하게, 누르면 살짝 물결) */
    private fun row(): LinearLayout = Ui.hbox(this).apply {
        setPadding(dp(18), dp(9), dp(10), dp(9))
        val tv = android.util.TypedValue(); theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true); setBackgroundResource(tv.resourceId)
    }

    private fun header(s: String) = text(s, 12f, c(R.color.sub)).apply { setPadding(dp(18), dp(14), dp(18), dp(4)) }

    private fun friendsTab() {
        val me = Friends.myName(this).ifEmpty { tr(R.string.f_me) }
        val mr = row()
        mr.addView(FriendUi.avatar(this, me, 58))
        val mm = Ui.vbox(this).apply { setPadding(dp(14), 0, 0, 0) }
        mm.addView(text(me, 17f, c(R.color.ink), true))
        mm.addView(text(tr(R.string.f_my_kimchi), 13f, c(R.color.sub)))
        mr.addView(mm, Ui.lp(0, -2, 1f))
        body.addView(mr)
        body.addView(FriendUi.divider(this).apply { (layoutParams as LinearLayout.LayoutParams).setMargins(dp(18), dp(6), dp(18), 0) })
        val l = Friends.list(this)
        if (l.isEmpty()) { body.addView(FriendUi.empty(this, tr(R.string.f_no_friends_t), tr(R.string.f_no_friends), tr(R.string.f_add_friend)) { addMenu() }); return }
        body.addView(header(tr(R.string.f_friends_n, l.size)))
        l.forEach { f ->
            val r = row().apply { setOnClickListener { FriendChatActivity.open(this@FriendsActivity, f.id) }; setOnLongClickListener { friendMenu(f); true } }
            r.addView(FriendUi.avatar(this, f.label, 46))
            r.addView(text(f.label, 16f, c(R.color.ink)).apply { setPadding(dp(14), 0, 0, 0) }, Ui.lp(0, -2, 1f))
            r.addView(FriendUi.icon(this, R.drawable.ic4_phone, c(R.color.sub), 22) { CallActivity.call(this@FriendsActivity, f.id, false) })
            r.addView(FriendUi.icon(this, R.drawable.ic4_video_camera, c(R.color.sub), 22) { CallActivity.call(this@FriendsActivity, f.id, true) })
            body.addView(r)
        }
        // 가족방
        val rooms = Family.rooms(this)
        body.addView(header(tr(R.string.f_rooms_n, rooms.size)))
        rooms.forEach { rm ->
            val r = row().apply { setOnClickListener { roomDialog(rm.optString("rid")) } }
            r.addView(FriendUi.avatar(this, rm.optString("name"), 46))
            val a = rm.optJSONArray("items"); val open = (0 until (a?.length() ?: 0)).count { !a!!.getJSONObject(it).optBoolean("done") }
            val col = Ui.vbox(this).apply { setPadding(dp(14), 0, 0, 0) }
            col.addView(text(rm.optString("name"), 16f, c(R.color.ink)))
            col.addView(text(tr(R.string.f_room_sub, open, rm.optJSONArray("members")?.length() ?: 0), 13f, c(R.color.sub)))
            r.addView(col, Ui.lp(0, -2, 1f))
            body.addView(r)
        }
        body.addView(row().apply { setOnClickListener { newRoom() }; addView(text(tr(R.string.f_new_room), 15f, c(R.color.brand), true).apply { setPadding(dp(4), 0, 0, 0) }) })
    }

    private fun newRoom() {
        val fl = Friends.list(this); if (fl.isEmpty()) { toast(tr(R.string.f_add_friend_first)); return }
        val pick = BooleanArray(fl.size)
        AlertDialog.Builder(this).setTitle(tr(R.string.f_room_pick)).setMultiChoiceItems(fl.map { it.label }.toTypedArray(), pick) { _, w, on -> pick[w] = on }
            .setPositiveButton(tr(R.string.f_next)) { _, _ ->
                val chosen = fl.filterIndexed { i, _ -> pick[i] }; if (chosen.isEmpty()) return@setPositiveButton
                ask(tr(R.string.f_room_name), tr(R.string.f_room_name_hint), tr(R.string.f_room_name_default)) { name -> bg({ Family.create(this, name, chosen); tr(R.string.f_room_made, name) }) { r -> toast(r); draw() } }
            }.setNegativeButton(tr(R.string.f_cancel), null).show()
    }

    private fun roomDialog(rid: String) {
        val rm = Family.rooms(this).firstOrNull { it.optString("rid") == rid } ?: return
        val a = rm.optJSONArray("items") ?: org.json.JSONArray()
        val items = (0 until a.length()).map { a.getJSONObject(it) }.sortedBy { Family.LISTS.keys.indexOf(it.optString("list")) }
        val labels = items.map { "${Family.LISTS[it.optString("list")]?.take(2) ?: ""} ${it.optString("text")}${it.optString("when").takeIf { w -> w.isNotBlank() }?.let { w -> " ($w)" } ?: ""} · ${it.optString("by")}" }.toTypedArray()
        val checked = items.map { it.optBoolean("done") }.toBooleanArray()
        AlertDialog.Builder(this).setTitle("🏠 ${rm.optString("name")}")
            .apply { if (items.isEmpty()) setMessage(tr(R.string.f_room_empty)) else setMultiChoiceItems(labels, checked) { _, w, on ->
                bg({ Family.change(this@FriendsActivity, rm, org.json.JSONObject().put("op", "done").put("iid", items[w].optString("iid")).put("done", on)); "" }) { r -> if (r.isNotEmpty()) toast(r) } } }
            .setPositiveButton(tr(R.string.f_add_item)) { _, _ ->
                AlertDialog.Builder(this).setItems(Family.LISTS.keys.map { Family.listName(this, it) }.toTypedArray()) { _, w ->
                    val list = Family.LISTS.keys.elementAt(w)
                    ask(Family.listName(this, list), tr(if (list == "event") R.string.f_hint_event else R.string.f_hint_shop)) { t -> if (t.isNotBlank())
                        bg({ Family.change(this, Family.rooms(this).first { it.optString("rid") == rid }, org.json.JSONObject().put("op", "add").put("list", list).put("text", t)); tr(R.string.f_added) }) { r -> toast(r); draw() } }
                }.show()
            }
            .setNeutralButton(tr(R.string.f_clear_done)) { _, _ -> bg({ Family.change(this, Family.rooms(this).first { it.optString("rid") == rid }, org.json.JSONObject().put("op", "clear")); tr(R.string.f_cleared) }) { r -> toast(r); draw() } }
            .setNegativeButton(tr(R.string.f_close)) { _, _ -> draw() }.show()
    }

    private fun permDialog(f: Friends.Friend) {
        val p = Perm.get(this, f.id)
        val cals = arrayOf(tr(R.string.f_cal_none), tr(R.string.f_cal_busy), tr(R.string.f_cal_detail))
        AlertDialog.Builder(this).setTitle(tr(R.string.f_perm_title, f.label)).setItems(arrayOf(
            tr(R.string.f_change_suffix, cals[Perm.CALS.indexOf(p.cal)]), tr(R.string.f_change_suffix, tr(R.string.f_perm_mem, tr(if (p.mem) R.string.f_says else R.string.f_not_says))),
            tr(R.string.f_change_suffix, tr(R.string.f_perm_fam, tr(if (p.fam) R.string.f_shown else R.string.f_hidden))), tr(R.string.f_perm_contact), tr(R.string.f_perm_reset))) { _, w ->
            when (w) {
                0 -> AlertDialog.Builder(this).setSingleChoiceItems(cals, Perm.CALS.indexOf(p.cal)) { d, k -> Perm.set(this, f.id, cal = Perm.CALS[k]); d.dismiss(); permDialog(f) }.show()
                1 -> { Perm.set(this, f.id, mem = !p.mem); permDialog(f) }
                2 -> { Perm.set(this, f.id, fam = !p.fam); permDialog(f) }
                4 -> { Perm.reset(this, f.id); toast(tr(R.string.f_perm_reset_done)) }
                else -> permDialog(f)
            }
        }.setNegativeButton(tr(R.string.f_close), null).show()
    }

    private val tf by lazy { FriendUi.dateFmt(this, "a h:mm", "hmm") }; private val df by lazy { FriendUi.dateFmt(this, "M월 d일", "MMMd") }
    private fun whenText(at: Long): String {
        val today = SimpleDateFormat("yyyyMMdd", Locale.KOREA).format(Date())
        return if (SimpleDateFormat("yyyyMMdd", Locale.KOREA).format(Date(at)) == today) tf.format(Date(at)) else df.format(Date(at))
    }

    private fun chatsTab() {
        val rooms = Friends.list(this).mapNotNull { f -> FriendHub.lastOf(this, f.id)?.let { f to it } }.sortedByDescending { it.second.optLong("at") }
        if (rooms.isEmpty()) {
            val hasFriends = Friends.list(this).isNotEmpty()
            body.addView(if (hasFriends) FriendUi.empty(this, tr(R.string.f_no_chats_t), tr(R.string.f_no_chats_friends), tr(R.string.f_see_friends)) { tab = "friends"; draw() }
                else FriendUi.empty(this, tr(R.string.f_no_chats_t), tr(R.string.f_no_chats_none), tr(R.string.f_add_friend)) { addMenu() })
            return
        }
        body.addView(android.view.View(this), Ui.lp(-1, dp(4)))
        rooms.forEach { (f, last) ->
            val r = row().apply { setOnClickListener { FriendChatActivity.open(this@FriendsActivity, f.id) } }
            r.addView(FriendUi.avatar(this, f.label, 50))
            val mid = Ui.vbox(this).apply { setPadding(dp(14), 0, dp(8), 0) }
            mid.addView(text(f.label, 16f, c(R.color.ink), true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            val preview = when { last.optString("audio").isNotEmpty() -> tr(R.string.f_voice_msg); last.optString("image").isNotEmpty() -> tr(R.string.f_photo)
                else -> (if (last.optString("who").contains("김치")) "🤝 " else "") + last.optString("text") }
            mid.addView(text(preview.replace("\n", " "), 14f, c(R.color.sub)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) })
            r.addView(mid, Ui.lp(0, -2, 1f))
            val side = Ui.vbox(this).apply { gravity = Gravity.END; setPadding(0, 0, dp(8), 0) }
            side.addView(text(whenText(last.optLong("at")), 11f, c(R.color.sub)).apply { setSingleLine() })
            val n = FriendHub.unread(this, f.id)
            if (n > 0) side.addView(FriendUi.badge(this, n), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
            else side.addView(android.view.View(this), LinearLayout.LayoutParams(1, dp(26)))
            r.addView(side)
            body.addView(r)
        }
    }

    /** 설정 칸: 연한 파스텔 카드 */
    private fun card(): LinearLayout = Ui.vbox(this).apply { background = round(c(R.color.soft), dp(16).toFloat()); setPadding(dp(16), dp(14), dp(16), dp(14)) }
    private fun cardLp() = Ui.lp(-1, -2).apply { setMargins(dp(16), dp(6), dp(16), dp(6)) }
    private fun chip(l: String, on: Boolean, click: () -> Unit) = pill(l, if (on) c(R.color.brand) else c(R.color.card), if (on) 0xFFFFFFFF.toInt() else c(R.color.ink)) { click() }.apply {
        textSize = 14f; background = round(if (on) c(R.color.brand) else c(R.color.card), dp(40).toFloat(), c(R.color.lineBrand), if (on) 0 else dp(1)) }

    private fun settingsTab() {
        body.addView(header(tr(R.string.f_scope_header)))
        val k1 = card()
        k1.addView(text(rulesText(), 13f, c(R.color.sub)), Ui.lp(-1, -2).apply { bottomMargin = dp(10) })
        val r2 = Ui.hbox(this)
        listOf("hello" to tr(R.string.f_scope_hello), "daily" to tr(R.string.f_scope_daily), "time" to tr(R.string.f_scope_time)).forEach { (k, l) ->
            r2.addView(chip(l, FriendHub.scope(this) == k) { FriendHub.setScope(this, k); draw() }, Ui.lp(0, -2, 1f).apply { marginEnd = dp(6) })
        }
        k1.addView(r2)
        body.addView(k1, cardLp())
        val k2 = card().apply { setPadding(dp(16), dp(6), dp(8), dp(6)) }
        fun line(t: String, v: String, click: () -> Unit) = Ui.hbox(this).apply {
            setPadding(0, dp(10), dp(8), dp(10)); setOnClickListener { click() }
            addView(text(t, 15f, c(R.color.ink)), Ui.lp(0, -2, 1f)); addView(text(v, 14f, c(R.color.brand), true))
        }
        k2.addView(line(tr(R.string.f_free_time), tr(if (FriendHub.calendarOk(this)) R.string.f_told else R.string.f_cal_not_told)) { FriendHub.setCalendarOk(this, !FriendHub.calendarOk(this)); draw() })
        k2.addView(FriendUi.divider(this))
        k2.addView(line(tr(R.string.f_secrets), tr(R.string.f_count, FriendHub.secrets(this).size)) {
            ask(tr(R.string.f_secrets_ask), tr(R.string.f_secrets_hint), FriendHub.secrets(this).joinToString("\n")) { v -> FriendHub.setSecrets(this, v); draw() } })
        body.addView(k2, cardLp())
        body.addView(header(tr(R.string.f_skills_header)))
        val k3 = card()
        k3.addView(text(skillsText(), 14f, c(R.color.ink)))
        k3.addView(text(tr(R.string.f_offers, offersText()), 13f, c(R.color.sub)), Ui.lp(-1, -2).apply { topMargin = dp(8) })
        body.addView(k3, cardLp())
        body.addView(text(tr(R.string.f_skills_tip), 12f, c(R.color.sub)).apply { setPadding(dp(20), dp(8), dp(20), 0) })
    }

    /** 화면용 공개 범위 요약(FriendHub.rulesText 는 AI 용 한국어) */
    private fun rulesText(): String {
        val s = tr(when (FriendHub.scope(this)) { "hello" -> R.string.f_scope_hello_full; "time" -> R.string.f_scope_time_full; else -> R.string.f_scope_daily_full })
        return tr(R.string.f_rules, s, tr(if (FriendHub.calendarOk(this)) R.string.f_cal_free_only else R.string.f_cal_not_told), FriendHub.secrets(this).size)
    }
    /** 화면용 내 스킬 목록(Skills.listText 는 AI 용 한국어) */
    private fun skillsText(): String {
        val a = Skills.all(this); if (a.length() == 0) return tr(R.string.f_skills_none)
        return Skills.rank(a).joinToString("\n") {
            tr(R.string.f_skill_line, it.optString("name"), Skills.score(it), it.optInt("good"), it.optInt("bad"), it.optInt("uses")) +
                (if (it.optString("from", "나") != "나") " · " + tr(R.string.f_skill_from, it.optString("from")) else "") + ": " + it.optString("desc")
        }
    }
    private fun offersText(): String {
        val a = Skills.offers(this); if (a.length() == 0) return tr(R.string.f_offers_none)
        return (0 until a.length()).sortedByDescending { a.getJSONObject(it).optInt("score") }.joinToString("\n") { val o = a.getJSONObject(it)
            tr(R.string.f_offer_line, it + 1, o.optString("name"), o.optString("from"), o.optInt("score"), o.optInt("uses")) + ": " + o.optString("desc") }
    }

    private fun addMenu() {
        AlertDialog.Builder(this).setItems(arrayOf(tr(R.string.f_make_invite), tr(R.string.f_add_by_code))) { _, w ->
            if (w == 0) bgOr({ val (code, link) = Friends.invite(this); "$code\n$link" }, { toast(it) }) { r ->
                val (code, link) = r.split("\n", limit = 2)
                AlertDialog.Builder(this).setTitle(tr(R.string.f_invite_title)).setMessage(tr(R.string.f_invite_msg, code))
                    .setPositiveButton(tr(R.string.f_share)) { _, _ -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tr(R.string.f_invite_share, code, link)), tr(R.string.f_invite_chooser))) }
                    .setNegativeButton(tr(R.string.f_close), null).show()
            } else ask(tr(R.string.f_code_ask), tr(R.string.f_code_hint)) { code -> if (code.isNotEmpty()) bg({ tr(R.string.f_n_friend_added, Friends.accept(this, code).label) }) { r -> toast(r); FriendHub.schedule(this); tab = "friends"; draw() } }
        }.show()
    }

    private fun friendMenu(f: Friends.Friend) {
        AlertDialog.Builder(this).setTitle(f.label).setItems(arrayOf(tr(R.string.f_rename), tr(R.string.f_note), tr(R.string.f_unfriend), tr(R.string.f_privacy))) { _, w ->
            when (w) {
                3 -> permDialog(f)
                0 -> ask(tr(R.string.f_friend_name), "", f.label) { v -> Friends.setNick(this, f.id, v); draw() }
                1 -> ask(tr(R.string.f_note_ask, f.label), tr(R.string.f_note_hint), FriendHub.note(this, f.id)) { v -> FriendHub.setNote(this, f.id, v); toast(tr(R.string.f_saved)) }
                else -> bg({ Friends.remove(this, f.id); tr(R.string.f_unfriended) }) { r -> toast(r); draw() }
            }
        }.show()
    }
}
