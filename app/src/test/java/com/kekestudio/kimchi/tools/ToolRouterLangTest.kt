package com.kekestudio.kimchi.tools

import org.junit.Assert.assertTrue
import org.junit.Test

/** 한국에 사는 중국인·외국인이 중국어·영어로 말해도 맞는 도구가 골라지는지 */
class ToolRouterLangTest {
    private val all = listOf("weather", "map_places", "show_places", "route_find", "transit", "sms_read", "foreign_life", "show_products",
        "medical_find", "calendar_list", "gov24", "trash_day", "real_estate", "parcel_track", "ai_call_now", "schedule_list")
    private fun has(text: String, tool: String) = assertTrue("$text → $tool", tool in ToolRouter.pick(text, "", all))

    @Test fun chinese() {
        has("今天天气怎么样", "weather")
        has("帮我找附近的药店", "map_places")
        has("坐地铁怎么去江南站", "route_find")
        has("签证到期前提醒我", "foreign_life")
        has("外国人登录证怎么办理", "foreign_life")
        has("帮我找最低价", "show_products")
        has("帮我查快递", "parcel_track")
        has("韩国垃圾怎么分类", "trash_day")
        has("帮我检查租房合同风险", "real_estate")
    }

    @Test fun english() {
        has("What's the weather today", "weather")
        has("Find a pharmacy nearby", "map_places")
        has("When does my visa expire", "foreign_life")
        has("Remind me before my Visa expires", "foreign_life")
        has("Track my parcel", "parcel_track")
    }
}
