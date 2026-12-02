package com.kekestudio.kimchi

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * AI 가 웹페이지를 보는 중(라이브 화면이 떠 있음)에 폰을 가로로 돌려도 라이브 화면·열어 둔 페이지·하던 일이 그대로 남는다.
 * 가짜 AI·가짜 페이지를 쓴다(실제 AI·사이트 안 감). 2026-12-02 사용자 제보.
 */
@RunWith(AndroidJUnit4::class)
class RotationLiveBrowserTest {
    @After fun reset() { TestFlags.fakeAi = null }

    @Test fun liveBrowserAndRunningWorkStayAfterRotation() {
        val inst = InstrumentationRegistry.getInstrumentation()
        var calls = 0; var finish = false
        TestFlags.fakeAi = { _, withTools ->
            val n = calls++
            fun fc(name: String, args: JSONObject) = JSONArray().put(JSONObject().put("type", "function_call").put("name", name).put("call_id", "c$n").put("arguments", args.toString()))
            fun say(t: String) = JSONArray().put(JSONObject().put("type", "message").put("content", JSONArray().put(JSONObject().put("type", "output_text").put("text", t))))
            when {
                !withTools || finish -> say("시험 끝")
                n == 0 -> fc("browser_open", JSONObject().put("url", "https://rotation-test.invalid/page"))
                else -> { SystemClock.sleep(4000); fc("browser_read", JSONObject()) }
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            lateinit var activity: MainActivity
            screen.onActivity { activity = it }
            inst.runOnMainSync {
                Browser.web!!.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) =
                        WebResourceResponse("text/html", "UTF-8", "<meta name=viewport content='width=device-width'><p>검수용 페이지</p><script>window.mark=String(Math.random())</script>".byteInputStream())
                }
            }
            SystemClock.sleep(1500)
            requireNotNull(com.kekestudio.kimchi.pc.PcLink.runner) { "대화 화면이 부탁을 받을 준비가 안 됨" }("시험: 이 페이지를 계속 읽어 줘")
            fun visibleHeight(): Int { val r = android.graphics.Rect(); inst.runOnMainSync { if (!Browser.web!!.getGlobalVisibleRect(r)) r.setEmpty() }; return r.height() }
            var mark = ""
            val end = SystemClock.elapsedRealtime() + 20000
            while (SystemClock.elapsedRealtime() < end) { mark = runCatching { Browser.evalJs("String(window.mark)") }.getOrDefault(""); if (mark.contains("0.") && visibleHeight() > 0 && calls >= 2) break; SystemClock.sleep(300) }
            android.util.Log.i("KB", "rotation live before calls=$calls mark=$mark h=${visibleHeight()}")
            assertTrue("가짜 페이지가 안 열림: $mark (AI 호출 $calls)", mark.contains("0."))
            assertTrue("돌리기 전에 라이브 화면이 안 보임", visibleHeight() > 0)
            fun turn(o: Int, want: Int) {
                inst.runOnMainSync { activity.requestedOrientation = o }
                val e = SystemClock.elapsedRealtime() + 8000; var ok = false
                while (!ok && SystemClock.elapsedRealtime() < e) { SystemClock.sleep(200); inst.runOnMainSync { ok = activity.resources.configuration.orientation == want } }
                assertTrue("화면이 안 돌아감", ok); SystemClock.sleep(1500)
            }
            fun check(where: String) {
                assertFalse("$where: 화면이 새로 만들어짐", activity.isDestroyed)
                val r = android.graphics.Rect()
                inst.runOnMainSync {
                    val w = Browser.web!!
                    var v: android.view.View? = w; val sb = StringBuilder()
                    while (v != null) { sb.append("${v.javaClass.simpleName}[vis=${v.visibility} ${v.width}x${v.height}] < "); v = v.parent as? android.view.View }
                    android.util.Log.i("KB", "rotation chain $where $sb")
                    assertTrue("$where: 라이브 화면이 사라짐", w.isShown)
                    assertTrue("$where: 라이브 화면이 화면 밖", w.getGlobalVisibleRect(r) && r.height() > w.resources.displayMetrics.heightPixels / 8)
                    android.util.Log.i("KB", "rotation live $where visible=${r.width()}x${r.height()} screen=${w.resources.displayMetrics.widthPixels}x${w.resources.displayMetrics.heightPixels}")
                }
                assertEquals("$where: 페이지가 다시 열림", mark, Browser.evalJs("String(window.mark)"))
                val c0 = calls; SystemClock.sleep(9000)
                assertTrue("$where: 하던 일이 멈춤(AI 호출이 더 안 감: $c0 → $calls)", calls > c0)
            }
            try {
                turn(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE); check("가로")
                turn(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT); check("세로")
            } finally {
                finish = true; SystemClock.sleep(5000)
                inst.runOnMainSync { activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            }
        }
    }
}
