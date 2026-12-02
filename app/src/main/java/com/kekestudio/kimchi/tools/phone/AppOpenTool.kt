package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.PhoneInfo
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `app_open`: 이름으로 폰 앱 찾아 열기(또는 목록) */
class AppOpenTool : AgentTool {
    override val name = "app_open"
    override fun schema(): JSONObject = fn(name,
        "📲 폰에 깔린 앱을 이름으로 찾아 연다(예: 카카오톡, 토스, 카메라, 계산기). find_only=true 면 열지 않고 비슷한 앱 목록만",
        JSONObject().put("name", s("앱 이름")).put("find_only", PhoneToolKit.b("목록만 볼 때 true")), listOf("name"))
    override fun label(a: JSONObject) = "📲 ${ToolText.t(R.string.t_lb_104)} · ${a.optString("name")}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val found = PhoneInfo.findApps(env.ctx, a.optString("name"))
        // 폰에 깔린 앱이 아니면 김치가 만들어 둔 미니앱일 수 있다("뽀모도로 앱 열어줘")
        if (found.isEmpty()) com.kekestudio.kimchi.friends.MiniApps.byName(env.ctx, a.optString("name").removeSuffix("앱").removeSuffix("미니").trim())?.let {
            env.cards.put(com.kekestudio.kimchi.friends.MiniApps.card(it)); return "폰에 깔린 앱은 아니고 내 미니앱 '${it.optString("name")}'임. 여는 카드를 보여 줬음 — 한 줄로만 알릴 것" }
        if (found.isEmpty()) return "'${a.optString("name")}' 앱을 못 찾음(안 깔려 있을 수 있음). 플레이 스토어 링크를 안내"
        if (a.optBoolean("find_only")) return "찾은 앱: " + found.take(10).joinToString(", ") { "${it.label}(${it.pkg})" }
        val app = found.first()
        return if (PhoneInfo.openApp(env.ctx, app.pkg)) "${app.label} 앱을 열었음" else "${app.label} 앱을 못 열었음"
    }
}
