package com.kekestudio.kimchi

import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kekestudio.kimchi.tools.content.ContentJs
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ExaoneLoginPageTest {
    @Test fun redirectsAndFailureDoNotInterruptLoginOrActOnAnotherPage() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val context = instrument.targetContext
        val previous = Browser.web
        val previousCallback = Browser.onPageDone
        val loaded = LinkedBlockingQueue<String>()
        lateinit var web: WebView
        try {
            instrument.runOnMainSync {
                web = WebView(context)
                Browser.attach(web)
                Browser.onPageDone = { loaded.offer(it) }
            }
            fun inspect(url: String, offline: Boolean = false): JSONObject {
                instrument.runOnMainSync {
                    if (offline) web.loadUrl(url)
                    else web.loadDataWithBaseURL(url, "<body><input type='email'><input type='password'></body>", "text/html", "UTF-8", null)
                }
                assertEquals(url, loaded.poll(10, TimeUnit.SECONDS))
                return JSONObject(ContentJs.call(context, "exaone_key.js", JSONObject().put("step", "state")))
            }
            val login = inspect("https://id.exaone.ai/login?next=https%3A%2F%2Fdocs.exaone.ai%2Fko")
            assertTrue(login.getBoolean("auth"))
            assertFalse(login.getBoolean("home"))
            assertFalse(login.has("url"))
            val fill = ContentJs.load(context, "exaone_email.js") + "('sample@example.invalid')"
            assertEquals("true", Browser.evalJs(fill))
            assertEquals("sample@example.invalid", Browser.evalJs("document.querySelector('input[type=email]').value"))
            assertEquals("", Browser.evalJs("document.querySelector('input[type=password]').value"))
            Browser.evalJs("document.querySelector('input[type=email]').value = ''")
            assertEquals("false", Browser.evalJs(fill))
            inspect("https://id.exaone.ai/signup")
            Browser.evalJs("document.querySelector('input[type=email]').value = 'manual@example.invalid'")
            assertEquals("false", Browser.evalJs(fill))
            assertEquals("manual@example.invalid", Browser.evalJs("document.querySelector('input[type=email]').value"))
            inspect("https://example.org/login")
            assertEquals("false", Browser.evalJs(fill))

            assertTrue(inspect("https://docs.exaone.ai/api/auth/login").getBoolean("auth"))
            assertTrue(inspect("https://docs.exaone.ai/ko").getBoolean("home"))
            assertTrue(inspect(ExaoneSetup.KEY_URL).getBoolean("keyPage"))
            assertFalse(inspect("https://example.org/my-profile/api-key").getBoolean("keyPage"))
            assertEquals("wrong-page", ContentJs.call(context, "exaone_key.js", JSONObject().put("step", "close")))
            inspect("http://127.0.0.1:1/", offline = true)
            assertTrue(Browser.currentPageFailed())
            inspect("https://id.exaone.ai/login")
            assertFalse(Browser.currentPageFailed())
        } finally {
            instrument.runOnMainSync { Browser.onPageDone = previousCallback; Browser.web = previous; web.destroy() }
        }
    }
}
