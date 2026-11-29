package com.kekestudio.kimchi

import android.app.Activity
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.regular
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text

/**
 * 설정 화면의 "📞 AI 전화(한국AI통신)" 칸. SettingsActivity 에서 한 줄로 붙인다:
 *   AiTelSettings.addTo(this, box) { draw() }
 * 키·계정 ID 는 금고(SecureBox)에만, 저장된 키는 다시 보여 주지 않는다. 칸 안의 '저장·연결 확인'으로 따로 저장한다.
 */
object AiTelSettings {
    private fun Activity.field(hint: String, value: String, secret: Boolean = false) = EditText(this).apply {
        this.hint = hint; setText(value); typeface = regular(); textSize = 16f
        setTextColor(c(R.color.ink)); setHintTextColor(c(R.color.sub))
        background = round(c(R.color.card), dp(14).toFloat(), c(R.color.line), dp(1))
        setPadding(dp(14), dp(12), dp(14), dp(12))
        inputType = if (secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_CLASS_TEXT
    }

    fun addTo(act: Activity, box: LinearLayout, redraw: () -> Unit) = with(act) {
        fun gap() = lp(MATCH, WRAP).apply { topMargin = dp(12) }
        box.addView(text(tr(R.string.s_tel_head), 14f, c(R.color.sub), true), gap().apply { topMargin = dp(24) })
        box.addView(text(tr(R.string.s_tel_note), 13f, c(R.color.sub)), gap())
        val saved = AiTel.apiKey(this)
        val key = field(if (saved.isNotEmpty()) tr(R.string.s_key_saved, saved.takeLast(4)) else tr(R.string.s_tel_key), "", secret = true)
        box.addView(key, gap())
        val acct = field(if (AiTel.accountId(this).isNotEmpty()) tr(R.string.s_tel_acct_saved) else tr(R.string.s_tel_acct), "", secret = true)
        box.addView(acct, gap())
        val from = field(tr(R.string.s_tel_from), AiTel.fromNumber(this)).apply { inputType = InputType.TYPE_CLASS_PHONE }
        box.addView(from, gap())
        val agent = field(tr(R.string.s_tel_agent), AiTel.agentId(this))
        box.addView(agent, gap())
        fun save() {
            key.text.toString().trim().takeIf { it.isNotEmpty() }?.let { AiTel.setApiKey(this, it) }
            acct.text.toString().trim().takeIf { it.isNotEmpty() }?.let { AiTel.setAccountId(this, it) }
            AiTel.setFromNumber(this, from.text.toString()); AiTel.setAgentId(this, agent.text.toString())
        }
        box.addView(pill(tr(R.string.s_tel_save), c(R.color.card), c(R.color.ink)) {
            save()
            Thread {
                val msg = runCatching {
                    val nums = AiTel.numbers(this); val ags = AiTel.agents(this)
                    runOnUiThread {
                        if (from.text.isBlank() && nums.isNotEmpty()) from.setText(nums[0])
                        if (agent.text.isBlank() && ags.isNotEmpty()) agent.setText(ags[0].first)
                        save()
                    }
                    tr(R.string.s_tel_ok, nums.size, ags.size) + if (ags.isEmpty()) tr(R.string.s_tel_no_agent) else ""
                }.getOrElse { tr(R.string.s_tel_fail, it.message.orEmpty()) }
                runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            }.start()
        }, gap())
        if (saved.isNotEmpty()) box.addView(pill(tr(R.string.s_tel_clear), c(R.color.card), c(R.color.sub)) { AiTel.clear(this); redraw() }, gap())

        // 응대 지침: 걸려 온 전화를 AI 비서가 어떻게 받을지(상황별 답·말투·민감 정보 차단)
        box.addView(pill(tr(R.string.s_tel_guide, CallGuideSync.status(this).take(24)), c(R.color.card), c(R.color.ink)) {
            startActivity(android.content.Intent(this, CallGuideActivity::class.java))
        }, gap())

        // 응답원 모드: 내 휴대폰으로 온 전화를 못 받으면(무응답·통화 중·꺼짐) 070 AI 비서에게 넘긴다(통신사 착신전환)
        if (AiTel.fromNumber(this).isNotEmpty()) {
            box.addView(text(tr(R.string.s_tel_answer), 14f, c(R.color.ink), true), gap().apply { topMargin = dp(18) })
            box.addView(text(tr(R.string.s_tel_answer_note), 12f, c(R.color.sub)), gap())
            val row = Ui.hbox(this)
            row.addView(pill(tr(R.string.s_tel_on_noans), c(R.color.brand), 0xFFFFFFFF.toInt()) { AnswerMode.dial(this, AnswerMode.onNoAnswer(AiTel.fromNumber(this))) }, Ui.lp(0, WRAP, 1f).apply { marginEnd = dp(6) })
            row.addView(pill(tr(R.string.s_tel_on_busy), c(R.color.card), c(R.color.ink)) { AnswerMode.dial(this, AnswerMode.onBusy(AiTel.fromNumber(this))) }, Ui.lp(0, WRAP, 1f).apply { marginEnd = dp(6) })
            row.addView(pill(tr(R.string.s_tel_off), c(R.color.card), c(R.color.sub)) { AnswerMode.dial(this, AnswerMode.OFF_ALL) }, Ui.lp(0, WRAP, 1f))
            box.addView(row, gap())
        }
    }
}
