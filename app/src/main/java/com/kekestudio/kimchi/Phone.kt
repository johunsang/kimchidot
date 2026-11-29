package com.kekestudio.kimchi

import android.content.Context
import android.telephony.TelephonyManager

/** 전화·문자가 가능한 상태인지(유심·신호) */
object Phone {
    fun inService(ctx: Context): Boolean {
        val tm = ctx.getSystemService(TelephonyManager::class.java) ?: return false
        if (tm.simState != TelephonyManager.SIM_STATE_READY) return false
        // 망 사업자 이름이 비어 있으면 신호 없음(권한 없이 확인 가능한 방법)
        return tm.networkOperatorName.isNotBlank()
    }
}
