package com.kekestudio.kimchi

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class BrowserControlsTest {
    @Test fun visibleFooterIsIndexedAndHiddenControlsLoseTheirPreviousId() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ready = CountDownLatch(1)
        val previous = Browser.web
        lateinit var view: WebView
        val recommendations = (1..145).joinToString("") { "<button>Item $it</button>" }
        try {
            instrumentation.runOnMainSync {
                view = WebView(instrumentation.targetContext)
                view.settings.javaScriptEnabled = true
                view.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) { ready.countDown() }
                }
                view.layout(0, 0, 800, 1000)
                Browser.web = view
                view.loadDataWithBaseURL(null, """
                    <style>button{display:block;height:80px}footer{position:fixed;bottom:0}</style>
                    <button id="first">Old option</button>$recommendations
                    <footer><button id="cart">Add to cart</button></footer>
                """.trimIndent(), "text/html", "UTF-8", null)
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS))
            Browser.read()
            assertEquals("true", Browser.evalJs("document.getElementById('cart').hasAttribute('data-kb')"))
            assertEquals("true", Browser.evalJs("document.getElementById('first').hasAttribute('data-kb')"))
            val cartId = Browser.evalJs("document.getElementById('cart').getAttribute('data-kb')")
            val oldOptionId = Browser.evalJs("document.getElementById('first').getAttribute('data-kb')")
            Browser.evalJs("document.getElementById('first').style.display='none'")
            Browser.read()
            assertEquals("false", Browser.evalJs("document.getElementById('first').hasAttribute('data-kb')"))
            assertEquals(cartId, Browser.evalJs("document.getElementById('cart').getAttribute('data-kb')"))
            assertEquals("0", Browser.evalJs("document.querySelectorAll('[data-kb=\"$oldOptionId\"]').length"))
            Browser.evalJs("document.getElementById('cart').textContent='Remove from cart'")
            Browser.read()
            assertEquals("0", Browser.evalJs("document.querySelectorAll('[data-kb=\"$cartId\"]').length"))
        } finally {
            instrumentation.runOnMainSync {
                Browser.web = previous
                view.destroy()
            }
        }
    }
}
