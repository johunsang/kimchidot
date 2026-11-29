package com.kekestudio.kimchi

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.sin

/**
 * 작업 화면 덧씌우기: 비서가 브라우저로 일하는 동안 웹 화면 위에 그리는 SF 풍 표시.
 * 웹 화면은 [hologram] 으로 어두운 홀로그램(밝기 뒤집기 + 붉은 빛)처럼 바꾸고, 그 위에
 * 옅은 주사선·귀퉁이 꺾쇠·천천히 훑는 빛줄·LIVE 만 그린다(조준 틀·데이터 줄·격자는 과해서 뺐다, 2026-11-14 사용자 지시).
 * 비서가 조작하는 동안에는 웹 화면을 누를 수 없게 막는다(인증·입력 요청에서 해제한다).
 */
class WorkHud(ctx: Context) : View(ctx) {
    companion object {
        /** 웹 화면을 홀로그램처럼: 흰 바탕은 검게, 글자·선은 붉게 빛나게(밝기를 뒤집어 한 색으로) */
        fun hologram(): Paint {
            val r = 1.00f; val g = 0.80f; val b = 0.74f   // 붉은 기는 살짝만: 글자가 또렷이 읽히게
            val m = floatArrayOf(
                -0.299f * r, -0.587f * r, -0.114f * r, 0f, 255f * r,
                -0.299f * g, -0.587f * g, -0.114f * g, 0f, 255f * g,
                -0.299f * b, -0.587f * b, -0.114f * b, 0f, 255f * b,
                0f, 0f, 0f, 1f, 0f)
            return Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(m)) }
        }
    }

    private val d = resources.displayMetrics.density
    private val brand = ctx.getColor(R.color.brand)
    private fun rgba(a: Int) = (brand and 0x00FFFFFF) or (a shl 24)
    private val scan = Paint().apply { color = 0x16000000; strokeWidth = d }
    private val grid = Paint().apply { color = rgba(0x14); strokeWidth = d }
    private val corner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brand; strokeWidth = 2.5f * d; style = Paint.Style.STROKE; strokeCap = Paint.Cap.SQUARE }
    private val thin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rgba(0x99); strokeWidth = d; style = Paint.Style.STROKE }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brand; strokeWidth = 1.5f * d; style = Paint.Style.STROKE; setShadowLayer(6 * d, 0f, 0f, brand) }
    private val sweep = Paint()
    private val vig = Paint()
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brand }
    private val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 10.5f * d; typeface = Typeface.MONOSPACE; letterSpacing = 0.18f }
    private val data = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rgba(0xB0); textSize = 8.5f * d; typeface = Typeface.MONOSPACE }
    private val tag = Paint().apply { color = 0xB3000000.toInt() }
    private var t = 0f
    private var t0 = System.currentTimeMillis()
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 4200; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }

    init { isClickable = true; setLayerType(LAYER_TYPE_SOFTWARE, null) }   // 빛 번짐(그림자)을 그리려고 소프트웨어 층

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (visibility == VISIBLE) anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
    override fun onVisibilityChanged(v: View, vis: Int) {
        super.onVisibilityChanged(v, vis)
        if (vis == VISIBLE && isAttachedToWindow) { if (!anim.isStarted) { t0 = System.currentTimeMillis(); anim.start() } } else anim.cancel()
    }

    /** 0~1 사이 가짜 난수(같은 n 이면 같은 값) */
    private fun rnd(n: Int, k: Int) = abs(sin(n * 12.9898 + k * 78.233) * 43758.5453).let { (it - it.toLong()).toFloat() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); if (w <= 0 || h <= 0) return
        val ms = System.currentTimeMillis() - t0
        // 가장자리 어둠
        vig.shader = RadialGradient(w / 2, h / 2, maxOf(w, h) * 0.72f, intArrayOf(0x00000000, 0x00000000, 0x66000000), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, vig)
        // 주사선(옅게)
        var y = 0f
        while (y < h) { c.drawLine(0f, y, w, y, scan); y += 4 * d }
        // 훑는 빛줄(밝은 한 줄 + 뒤따르는 빛)
        val band = 110 * d; val sy = t * (h + band) - band
        sweep.shader = LinearGradient(0f, sy, 0f, sy + band, intArrayOf(0x00000000, rgba(0x08), rgba(0x22)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, sy, w, sy + band, sweep)
        c.drawLine(0f, sy + band, w, sy + band, glow)
        // 귀퉁이 꺾쇠 + 눈금
        val m = 8 * d; val l = 22 * d
        c.drawLine(m, m, m + l, m, corner); c.drawLine(m, m, m, m + l, corner)
        c.drawLine(w - m, m, w - m - l, m, corner); c.drawLine(w - m, m, w - m, m + l, corner)
        c.drawLine(m, h - m, m + l, h - m, corner); c.drawLine(m, h - m, m, h - m - l, corner)
        c.drawLine(w - m, h - m, w - m - l, h - m, corner); c.drawLine(w - m, h - m, w - m, h - m - l, corner)
        // LIVE + 신호 막대
        val lx = m + l + 10 * d; val ly = m + 12 * d
        c.drawRoundRect(lx - 6 * d, ly - 11 * d, lx + 52 * d, ly + 5 * d, 3 * d, 3 * d, tag)
        dot.alpha = if (ms % 900 < 450) 255 else 70
        c.drawCircle(lx + 2 * d, ly - 3.5f * d, 3 * d, dot); dot.alpha = 255
        c.drawText("LIVE", lx + 10 * d, ly, mono)
    }
}
