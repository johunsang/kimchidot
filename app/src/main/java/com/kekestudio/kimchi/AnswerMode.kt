package com.kekestudio.kimchi

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 응답 모드(대신 받기): 통신사 착신전환으로 내 휴대폰에 온 전화를 내 070 AI 비서에게 넘긴다.
 * 국내 통신사는 "착신전환" 부가서비스(유료)에 가입한 뒤 *71 + 받을 번호 + 통화 로 켠다(켜 둔 동안 모든 전화가 넘어감).
 *   SKT  켜기 *71번호 · 끄기 *73   (T world 공식 안내로 확인, 2026-11-14)
 *   KT · LG U+  켜기 *71번호 · 끄기 *710   (여러 안내 글 기준, 통신사 공식 문서로는 확인하지 못함 — 안 되면 고객센터 100·101)
 * 예전에 쓰던 GSM 표준 코드(**61*번호*11*초# 무응답, **67* 통화 중, ##002# 끄기)는 국내 통신사가 받는다는 근거를 찾지 못해 기본에서 뺐다.
 * 회선 설정이라 다이얼에 채워 주기만 하고, 통화(신청) 버튼은 사용자가 누른다.
 */
object AnswerMode {
    enum class Carrier(val label: String, val off: String) { SKT("SKT", "*73"), KT("KT", "*710"), LGU("LG U+", "*710") }

    private fun d(n: String) = n.filter { it.isDigit() }
    fun on(to: String) = "*71${d(to)}"
    fun off(c: Carrier) = c.off

    /** 지금 유심의 통신사(알뜰폰은 망 이름이 다르게 나올 수 있어 모르면 SKT) */
    fun carrier(ctx: Context): Carrier {
        val saved = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).getString("answer_carrier", "").orEmpty()
        Carrier.values().firstOrNull { it.name == saved }?.let { return it }
        val n = runCatching { (ctx.getSystemService(Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager).networkOperatorName.orEmpty() }.getOrDefault("").uppercase()
        return when { n.contains("KT") || n.contains("OLLEH") -> Carrier.KT; n.contains("LG") || n.contains("U+") -> Carrier.LGU; else -> Carrier.SKT }
    }
    fun setCarrier(ctx: Context, c: Carrier) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit().putString("answer_carrier", c.name).apply()

    // 옛 GSM 코드(도구·시험에서 참조). 국내 회선에서는 안 될 수 있다
    fun onNoAnswer(to: String, sec: Int = 20) = "**61*${d(to)}*11*$sec#"
    fun onBusy(to: String) = "**67*${d(to)}#"
    fun onUnreachable(to: String) = "**62*${d(to)}#"
    const val OFF_ALL = "##002#"

    fun dial(ctx: Context, code: String) {
        val i = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(code))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
        android.widget.Toast.makeText(ctx, ctx.tr(R.string.b_forward_dial), android.widget.Toast.LENGTH_LONG).show()
    }
}
