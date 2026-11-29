package com.kekestudio.kimchi

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/** 화면 조립 도우미 */
object Ui {
    fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    fun Context.c(id: Int) = ContextCompat.getColor(this, id)
    fun Context.bold(): Typeface = Typeface.DEFAULT_BOLD
    fun Context.regular(): Typeface = Typeface.DEFAULT

    /** 둥근 모양 */
    fun round(color: Int, radius: Float, stroke: Int = 0, strokeW: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius
        if (strokeW > 0) setStroke(strokeW, stroke)
    }

    fun Context.text(s: String, size: Float = 16f, color: Int = c(R.color.ink), bold: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(color)
            typeface = if (bold) bold() else regular()
            setLineSpacing(0f, 1.15f)
        }

    /** 아래 시트 바탕: 위 모서리만 크게 둥글게 */
    fun sheetBg(ctx: Context) = GradientDrawable().apply {
        setColor(ctx.c(R.color.sheet))
        val r = ctx.dp(28).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
    }

    /** 둥근 버튼(알약 모양) */
    fun Context.pill(s: String, fill: Int, fg: Int, onClick: (View) -> Unit) = text(s, 15f, fg, true).apply {
        background = round(fill, dp(40).toFloat())
        setPadding(dp(18), dp(10), dp(18), dp(10))
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setOnClickListener(onClick)
    }

    /** 선 아이콘(ic5_*): 흰 벡터에 색을 입힌다 */
    fun Context.icon(res: Int, tint: Int = c(R.color.ink)) = android.widget.ImageView(this).apply {
        setImageResource(res); imageTintList = android.content.res.ColorStateList.valueOf(tint)
        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
    }

    /** 동그란 아이콘 버튼(44dp 이상 누름 영역) */
    fun Context.iconBtn(res: Int, name: String, fill: Int = c(R.color.card), tint: Int = c(R.color.ink), pad: Int = 11, onClick: (View) -> Unit) = icon(res, tint).apply {
        contentDescription = name; setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
        background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF), round(fill, dp(40).toFloat()), null)
        setOnClickListener(onClick)
    }

    fun vbox(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    fun hbox(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
    const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
}
