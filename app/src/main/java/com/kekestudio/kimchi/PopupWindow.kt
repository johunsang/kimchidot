package com.kekestudio.kimchi

import android.annotation.SuppressLint
import android.app.Dialog
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.text

/** 웹페이지가 새 창을 열 때(로그인 팝업): 김치 안의 작은 인증 창으로 띄우고, 창이 스스로 닫히면 같이 닫는다 */
object PopupWindow {
    private val paymentDialogs = java.util.WeakHashMap<WebView, Dialog>()
    fun waitingForPaymentAuthentication(view: WebView): Boolean = paymentDialogs[view]?.isShowing == true

    private val LOGIN = Regex("login|signin|sign_in|auth|oauth|account|member|kakao|accounts\\.google|facebook\\.com", RegexOption.IGNORE_CASE)

    /** 로그인 화면에서 사람이 연 새 창만 창으로 띄우고, 그 밖(김치가 일하는 중·광고·새 탭 링크)은 원래 화면에서 연다 */
    fun open(parent: WebView, msg: Message?, userGesture: Boolean = true): Boolean {
        val m = msg ?: return false
        val here = parent.url.orEmpty()
        // Payment providers can POST into the new window. Preserve the opener and form body.
        if (CoupangCheckout.orderPage(here) || ShopDecision.authenticating(parent)) return dialog(parent, m, payment = true)
        if (Browser.usedByAgent || !userGesture || !LOGIN.containsMatchIn(here)) return sameView(parent, m)
        return dialog(parent, m)
    }

    /** 새 창 주소를 받아 원래 화면에 연다 */
    private fun sameView(parent: WebView, m: Message): Boolean {
        val tmp = WebView(parent.context)
        tmp.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView?, r: android.webkit.WebResourceRequest?): Boolean {
                val u = r?.url?.toString().orEmpty()
                if (u.startsWith("http")) parent.loadUrl(u) else Browser.appLink(parent, u)
                runCatching { tmp.destroy() }; return true
            }
        }
        (m.obj as? WebView.WebViewTransport)?.webView = tmp
        m.sendToTarget(); return true
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun dialog(parent: WebView, m: Message, payment: Boolean = false): Boolean {
        val ctx = parent.context
        val child = WebView(ctx)
        child.settings.javaScriptEnabled = true
        child.settings.domStorageEnabled = true
        child.settings.userAgentString = parent.settings.userAgentString
        child.settings.setSupportMultipleWindows(true)
        child.settings.javaScriptCanOpenWindowsAutomatically = true
        CookieManager.getInstance().setAcceptThirdPartyCookies(child, true)
        val d = Dialog(ctx, android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(ctx.dp(12), ctx.dp(6), ctx.dp(12), ctx.dp(6)) }
        bar.addView(ctx.text(ctx.tr(R.string.m_close), 16f).apply { setPadding(ctx.dp(6), ctx.dp(8), ctx.dp(16), ctx.dp(8)); setOnClickListener { d.dismiss() } })
        bar.addView(ctx.text(if (payment) "결제 인증" else ctx.tr(R.string.m_login_window), 15f))
        box.addView(bar)
        box.addView(child, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        child.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView?, r: android.webkit.WebResourceRequest?): Boolean = Browser.appLink(v, r?.url?.toString())
            override fun onPageFinished(v: WebView?, url: String?) { CookieManager.getInstance().flush(); LoginKeep.run(v, url) }
        }
        child.webChromeClient = object : WebChromeClient() {
            override fun onCloseWindow(window: WebView?) { runCatching { d.dismiss() } }
            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean = dialogOrSame(child, resultMsg)
        }
        d.setContentView(box)
        d.setOnDismissListener { if (paymentDialogs[parent] === d) paymentDialogs.remove(parent); runCatching { child.stopLoading(); child.destroy() }; CookieManager.getInstance().flush() }
        if (payment) paymentDialogs[parent] = d
        d.show()
        d.window?.setLayout((ctx.resources.displayMetrics.widthPixels * 0.92f).toInt(), (ctx.resources.displayMetrics.heightPixels * (if (payment) 0.72f else 0.48f)).toInt())
        (m.obj as? WebView.WebViewTransport)?.webView = child
        m.sendToTarget()
        return true
    }

    private fun dialogOrSame(parent: WebView, msg: Message?): Boolean { val m = msg ?: return false; return dialog(parent, m) }
}
