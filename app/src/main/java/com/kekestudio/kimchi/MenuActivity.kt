package com.kekestudio.kimchi

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.icon
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text

/** 메뉴: 아래 막대에 다 못 올리는 기능을 묶음별로 정리한 화면(2026-11-20 사용자 "메뉴가 많으니깐 잘 정리해줘").
 *  칸 = 아이콘 + 이름(설명 문장 없음). 일 · 생활 · 내 것 */
class MenuActivity : AppCompatActivity() {
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        box = Ui.vbox(this).apply { setPadding(dp(18), dp(18), dp(18), dp(30)) }
        setContentView(Tabs.page(this, ScrollView(this).apply { addView(box) }, Tabs.MENU))
    }

    override fun onResume() { super.onResume(); draw() }

    private class Tile(val icon: Int, val name: String, val on: Boolean = false, val go: () -> Unit)

    private fun group(title: String, tiles: List<Tile>) {
        if (tiles.isEmpty()) return
        box.addView(text(title, 13f, c(R.color.sub), true), lp(MATCH, WRAP).apply { topMargin = dp(20); bottomMargin = dp(8) })
        tiles.chunked(2).forEach { pair ->
            val row = Ui.hbox(this).apply { minimumHeight = dp(96) }
            pair.forEachIndexed { i, t ->
                val v = Ui.vbox(this).apply {
                    background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(16), dp(16), dp(16), dp(16))
                    contentDescription = t.name; setOnClickListener { t.go() }
                }
                v.addView(icon(t.icon, c(if (t.on) R.color.brand else R.color.ink)), lp(dp(28), dp(28)))
                v.addView(text(t.name, 16f, c(R.color.ink), true), lp(MATCH, WRAP).apply { topMargin = dp(12) })
                row.addView(v, lp(0, MATCH, 1f).apply { if (i == 0) marginEnd = dp(5) else marginStart = dp(5) })
            }
            if (pair.size == 1) row.addView(android.view.View(this), lp(0, 1, 1f).apply { marginStart = dp(5) })
            box.addView(row, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
        }
    }

    private fun open(cls: Class<*>) { startActivity(Intent(this, cls)); overridePendingTransition(0, 0) }

    private fun draw() {
        box.removeAllViews()
        box.addView(text(getString(R.string.m_tab_menu), 28f, c(R.color.ink), true))
        // 김치총무: 모든 기능을 한눈에(맨 위 큰 칸)
        box.addView(Ui.hbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat(), c(R.color.brand), dp(1)); setPadding(dp(16), dp(16), dp(14), dp(16)); gravity = android.view.Gravity.CENTER_VERTICAL
            contentDescription = getString(R.string.cm_title); setOnClickListener { open(ChongmuActivity::class.java) }
            addView(icon(R.drawable.ic5_squares_four, c(R.color.brand)), lp(dp(28), dp(28)).apply { marginEnd = dp(12) })
            addView(text(getString(R.string.cm_title), 18f, c(R.color.ink), true), lp(0, WRAP, 1f))
            addView(icon(R.drawable.ic5_caret_right, c(R.color.sub)), lp(dp(18), dp(18)))
        }, lp(MATCH, WRAP).apply { topMargin = dp(16) })
        group(getString(R.string.m_menu_work), listOfNotNull(
            Tile(R.drawable.ic5_calendar_check, getString(R.string.m_tab_booking), Shop.on(this)) { open(ShopActivity::class.java) },
            Tile(R.drawable.ic5_microphone, getString(R.string.m_menu_meeting)) { open(com.kekestudio.kimchi.meeting.MeetingActivity::class.java) },
            Tile(R.drawable.ic5_phone, getString(R.string.l_my_tel), AiTel.configured(this)) { open(AiTelActivity::class.java) },
        ))
        group(getString(R.string.m_menu_life), listOf(
            Tile(R.drawable.ic5_flag, getString(R.string.m_menu_foreign)) { open(ForeignActivity::class.java) },
            Tile(R.drawable.ic5_users, getString(R.string.m_menu_friends)) { com.kekestudio.kimchi.friends.FriendsActivity.open(this) },
            Tile(R.drawable.ic5_heart, getString(R.string.m_menu_taste).removePrefix("💛").trim()) { open(TasteActivity::class.java) },
        ))
        group(getString(R.string.m_menu_mine), listOf(
            Tile(R.drawable.ic5_rocket_launch, getString(R.string.ma_title), com.kekestudio.kimchi.friends.MiniApps.all(this).isNotEmpty()) { open(MiniAppsActivity::class.java) },
            Tile(R.drawable.ic5_tray, getString(R.string.m_tab_archive)) { open(ArchiveActivity::class.java) },
            Tile(R.drawable.ic5_user, getString(R.string.m_tab_my)) { open(MyActivity::class.java) },
            Tile(R.drawable.ic5_link, getString(R.string.pc_title), com.kekestudio.kimchi.pc.PcLink.list(this).isNotEmpty()) { open(com.kekestudio.kimchi.pc.PcLinkActivity::class.java) },
        ))
    }
}
