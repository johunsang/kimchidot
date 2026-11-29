package com.kekestudio.kimchi.friends

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text

/** 친구 화면(목록·대화·통화) 공용 모양: 파스텔 이니셜 아바타, 아이콘 버튼, 빈 화면 안내 */
object FriendUi {
    /** 한국어는 원래 패턴, 다른 언어는 그 언어의 자연스러운 서식(skeleton) */
    fun dateFmt(ctx: Context, koPattern: String, skeleton: String): java.text.SimpleDateFormat =
        if (com.kekestudio.kimchi.Lang.isKo(ctx)) java.text.SimpleDateFormat(koPattern, java.util.Locale.KOREA)
        else com.kekestudio.kimchi.Lang.locale(ctx).let { l -> java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(l, skeleton), l) }

    /** 이름마다 고정된 파스텔 바탕 + 진한 글자 */
    private val PALETTE = listOf(
        0xFFFFD6CC to 0xFFC2412D, 0xFFFFE7A8 to 0xFF9A6A00, 0xFFD8F0C2 to 0xFF3F7A22,
        0xFFCDE7FF to 0xFF2F66A0, 0xFFE6D9FF to 0xFF6A47B8, 0xFFFFD9EC to 0xFFB23A78,
    ).map { (a, b) -> a.toInt() to b.toInt() }

    fun colors(name: String) = PALETTE[Math.floorMod(name.hashCode(), PALETTE.size)]

    /** 아바타: 둥근 사각(카톡 목록처럼) 또는 동그라미. 이름 첫 글자 */
    fun avatar(ctx: Context, name: String, sizeDp: Int, circle: Boolean = false, ring: Int = 0): View = with(ctx) {
        val (bg, fg) = colors(name)
        text(name.trim().take(1).ifEmpty { "?" }, sizeDp * 0.42f, fg, true).apply {
            gravity = Gravity.CENTER; includeFontPadding = false
            background = GradientDrawable().apply {
                setColor(bg)
                if (circle) shape = GradientDrawable.OVAL else cornerRadius = dp(sizeDp).toFloat() * 0.38f
                if (ring > 0) setStroke(dp(ring), 0xFFFFFFFF.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }
    }

    /** 아이콘 하나(색 입힘). 누르는 영역은 넉넉하게 */
    fun icon(ctx: Context, res: Int, color: Int, sizeDp: Int = 26, padDp: Int = 10, onClick: ((View) -> Unit)? = null) = with(ctx) {
        ImageView(this).apply {
            setImageResource(res); imageTintList = ColorStateList.valueOf(color)
            setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp))
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp + padDp * 2), dp(sizeDp + padDp * 2))
            if (onClick != null) { setOnClickListener(onClick); isClickable = true
                val tv = android.util.TypedValue(); theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
                setBackgroundResource(tv.resourceId) }
        }
    }

    /** 동그란 아이콘 버튼 + 아래 이름표 (통화 화면) */
    fun roundButton(ctx: Context, res: Int, label: String, fill: Int, iconColor: Int, sizeDp: Int = 64, labelColor: Int = 0xFFFFFFFF.toInt(), onClick: (View) -> Unit): LinearLayout = with(ctx) {
        val box = Ui.vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL }
        val circle = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fill) }
            setOnClickListener(onClick); isClickable = true
            addView(ImageView(this@with).apply { setImageResource(res); imageTintList = ColorStateList.valueOf(iconColor) },
                FrameLayout.LayoutParams(dp(sizeDp * 42 / 100), dp(sizeDp * 42 / 100), Gravity.CENTER))
        }
        box.addView(circle, LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)))
        box.addView(text(label, 12f, labelColor).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
        box
    }

    /** 빈 화면: 캐릭터 얼굴 + 큰 글 한 줄 + 작은 글 + 버튼 */
    fun empty(ctx: Context, title: String, sub: String, button: String? = null, onClick: (() -> Unit)? = null): LinearLayout = with(ctx) {
        val box = Ui.vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(24), dp(56), dp(24), dp(24)) }
        box.addView(ImageView(this).apply { setImageResource(R.drawable.ic3_mascot) }, LinearLayout.LayoutParams(dp(96), dp(96)))
        box.addView(text(title, 17f, c(R.color.ink), true).apply { gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(6)) })
        box.addView(text(sub, 14f, c(R.color.sub)).apply { gravity = Gravity.CENTER })
        if (button != null && onClick != null) box.addView(pill(button, c(R.color.brand), 0xFFFFFFFF.toInt()) { onClick() },
            LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(20) })
        box
    }

    /** 빨간 안 읽은 수 */
    fun badge(ctx: Context, n: Int): TextView = with(ctx) {
        text(if (n > 99) "99+" else "$n", 11f, 0xFFFFFFFF.toInt(), true).apply {
            gravity = Gravity.CENTER; includeFontPadding = false; minWidth = dp(20); minHeight = dp(20)
            setPadding(dp(6), 0, dp(6), 0); background = round(0xFFE5484D.toInt(), dp(8).toFloat())
        }
    }

    fun divider(ctx: Context): View = with(ctx) { View(this).apply { setBackgroundColor(c(R.color.line)); layoutParams = LinearLayout.LayoutParams(-1, dp(1)) } }
}
