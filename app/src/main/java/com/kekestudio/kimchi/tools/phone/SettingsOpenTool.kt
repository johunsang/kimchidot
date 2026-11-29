package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.PhoneInfo
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import org.json.JSONObject

/** 도구 `settings_open`: 폰 설정 화면 바로가기(김치는 설정을 직접 바꾸지 않는다) */
class SettingsOpenTool : AgentTool {
    override val name = "settings_open"
    override fun schema(): JSONObject = fn(name,
        "폰 설정 화면 열기(와이파이·블루투스·밝기·소리·배터리·저장공간·알림·앱 정보 등). 김치는 설정을 직접 바꾸지 않고 화면만 연다. 켜고 끄기는 사용자가 한다",
        JSONObject().put("screen", PhoneToolKit.e("열 화면", *PhoneInfo.SETTINGS.keys.toTypedArray())),
        listOf("screen"))
    override fun label(a: JSONObject) = "⚙️ ${ToolText.t(R.string.t_lb_100)} · ${shown(a.optString("screen"))}"

    /** 진행 표시에 보이는 설정 이름(앱 언어). 폰 시트에 있는 것은 PhoneInfo.settingLabel, 나머지는 여기 */
    private fun shown(key: String): String {
        val ko = PhoneInfo.SETTINGS[key]?.first ?: return key
        val c = ToolText.app ?: return ko
        val id = when (key) {
            "mobile_data" -> R.string.t_set_mobile_data; "airplane" -> R.string.t_set_airplane; "battery_saver" -> R.string.t_set_battery_saver
            "apps" -> R.string.t_set_apps; "security" -> R.string.t_set_security; "accessibility" -> R.string.t_set_accessibility
            "language" -> R.string.t_set_language; "date" -> R.string.t_set_date; "accounts" -> R.string.t_set_accounts
            "developer" -> R.string.t_set_developer; "about" -> R.string.t_set_about; "nfc" -> null
            else -> return PhoneInfo.settingLabel(c, key)
        } ?: return ko
        return ko.substringBefore(' ') + " " + ToolText.t(id)
    }
    override fun run(env: ToolEnv, a: JSONObject): String = PhoneInfo.openSettings(env.ctx, a.optString("screen", "all"))
}
