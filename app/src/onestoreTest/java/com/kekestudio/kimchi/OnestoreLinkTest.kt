package com.kekestudio.kimchi

import android.content.Intent
import android.os.Bundle
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

/** 스토어 빌드에서 연결(로그인) 상태를 실제로 확인한다.
 *  ① 연결 화면이 켜짐으로 보는지(앱의 판정 그대로) ② 로그인해야 보이는 내 정보 화면을 앱과 같은 쿠키로 열어 로그인 화면으로 튕기는지.
 *  계정 이름·화면 글은 남기지 않는다(마지막 주소의 호스트·경로만). */
@RunWith(AndroidJUnit4::class)
class OnestoreLinkTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun out(o: JSONObject) = inst.sendStatus(0, Bundle().apply { putString("result64", Base64.encodeToString(o.toString().toByteArray(), Base64.NO_WRAP)) })

    /** 로그인해야 열리는 주소, 로그인 화면으로 튕겼을 때 주소에 들어가는 말 */
    private val real = listOf(
        Triple("네이버", "https://nid.naver.com/user2/help/myInfoV2?lang=ko_KR", "nidlogin|login"),
        Triple("네이버 메일", "https://mail.naver.com/", "nidlogin|nid.naver.com"),
        Triple("네이버페이 주문", "https://m.pay.naver.com/o/home", "nidlogin|nid.naver.com"),
        Triple("쿠팡", "https://mc.coupang.com/ssr/desktop/order/list", "login"),
        Triple("지메일(웹)", "https://mail.google.com/mail/mu/", "accounts.google.com|signin|ServiceLogin"),
        Triple("유튜브", "https://m.youtube.com/feed/library", "accounts.google.com|signin"),
        Triple("11번가", "https://m.11st.co.kr/MW/MyPage/mypageMain.tmall", "login|Login"),
        Triple("G마켓", "https://m.gmarket.co.kr/n/myg", "login|signin"),
        Triple("무신사", "https://www.musinsa.com/mypage", "login"),
        Triple("올리브영", "https://m.oliveyoung.co.kr/m/mypage/myPageMain.do", "login"),
        Triple("KREAM", "https://kream.co.kr/my", "login"),
        Triple("노션", "https://www.notion.so/", "login"),
        Triple("인스타그램", "https://www.instagram.com/accounts/edit/", "login"),
    )

    @Test fun links() {
        val act = inst.startActivitySync(Intent(inst.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        Thread.sleep(3000)
        // ① 앱의 판정(연결 화면에 켜짐으로 나오는 것)
        val shown = JSONArray()
        runCatching {
            val getSites = MainActivity::class.java.getDeclaredMethod("getSites").apply { isAccessible = true }
            val isOn = MainActivity::class.java.declaredMethods.first { it.name == "isOn" }.apply { isAccessible = true }
            var list: List<*> = emptyList<Any>()
            inst.runOnMainSync { list = getSites.invoke(act) as List<*> }
            list.forEach { s ->
                val name = s!!.javaClass.getDeclaredField("name").apply { isAccessible = true }.get(s) as String
                var on = false
                inst.runOnMainSync { on = runCatching { isOn.invoke(act, s) as Boolean }.getOrDefault(false) }
                shown.put(JSONObject().put("name", name).put("on", on))
            }
        }.onFailure { shown.put(JSONObject().put("name", "(판정 읽기 실패) ${it.message}").put("on", false)) }
        // ② 실제 확인
        val checks = JSONArray()
        var web: WebView? = null
        inst.runOnMainSync {
            web = WebView(act).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true
                settings.userAgentString = settings.userAgentString.replace("; wv", "").replace(Regex("Version/[0-9.]+ "), "")
                webViewClient = WebViewClient() }
        }
        real.forEach { (name, url, bounce) ->
            inst.runOnMainSync { web!!.loadUrl(url) }
            var last = ""; var stable = 0
            for (i in 0 until 14) {   // 최대 14초: 주소가 3초 동안 안 바뀌면 끝
                Thread.sleep(1000); var u = ""
                inst.runOnMainSync { u = web!!.url.orEmpty() }
                if (u == last) stable++ else { stable = 0; last = u }
                if (stable >= 3 && i >= 4) break
            }
            val end = last.substringBefore("?").substringBefore("#").take(90)
            val out = Regex(bounce).containsMatchIn(last.substringBefore("?")) || (name.startsWith("네이버") && last.contains("nidlogin"))
            checks.put(JSONObject().put("name", name).put("loggedIn", !out && last.isNotEmpty()).put("end", end))
        }
        inst.runOnMainSync { web?.destroy() }
        out(JSONObject().put("shown", shown).put("real", checks))
    }
}
