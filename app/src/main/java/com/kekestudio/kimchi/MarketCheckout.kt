package com.kekestudio.kimchi

import android.os.SystemClock
import org.json.JSONObject
import java.net.URI

internal object MarketCheckout {
    internal val productButton = """(() => {
        const buttons = [...document.querySelectorAll('button,a,[role=button]')].filter(e =>
            !e.disabled && e.getAttribute('aria-disabled') !== 'true' && e.getClientRects().length &&
            getComputedStyle(e).visibility !== 'hidden' && /^(바로\s*구매(?:하기)?|구매하기)$/.test(e.innerText.trim()) &&
            !e.closest('[class*=recommend i],[class*=related i],[class*=recommendation i]'));
        const leaves = buttons.filter(e => !buttons.some(other => other !== e && e.contains(other)));
        if (leaves.length === 1) return leaves[0];
        const inFront = leaves.filter(e => {
            const r = e.getBoundingClientRect();
            const top = Math.max(0,r.top), bottom = Math.min(innerHeight,r.bottom);
            const left = Math.max(0,r.left), right = Math.min(innerWidth,r.right);
            return top < bottom && left < right && e.contains(document.elementFromPoint((left+right)/2,(top+bottom)/2));
        });
        if (inFront.length === 1) return inFront[0];
        // The merchant can render the same buy control in both the product panel and a sticky bar.
        const target = e => [e.tagName,e.getAttribute('href'),e.getAttribute('onclick'),e.formAction,e.innerText.trim()].join('|');
        return inFront.length && inFront.every(e => target(e) === target(inFront[0])) ? inFront[0] : null;
    })()"""
    private val paymentButton = """(() => {
        const buttons = [...document.querySelectorAll('button,input[type=submit],a,[role=button]')].filter(e =>
            !e.disabled && e.getClientRects().length && /^(?:[\d,]+\s*원\s*)?(?:결제하기|주문하고\s*결제하기|주문\s*결제하기)$/.test((e.innerText || e.value || '').trim()));
        if (buttons.length !== 1) return '';
        document.querySelector('[data-kb="910001"]')?.removeAttribute('data-kb');
        buttons[0].setAttribute('data-kb','910001');
        return (buttons[0].innerText || buttons[0].value).trim();
    })()"""

    fun prepare(offer: JSONObject): String {
        val source = offer.getString("source")
        val selected = offer.getString("url")
        var opened = false
        val inputStages = mutableSetOf<String>()
        var until = SystemClock.elapsedRealtime() + 30_000
        while (SystemClock.elapsedRealtime() < until) {
            val url = Browser.currentUrl()
            val uri = runCatching { URI(url) }.getOrNull()
            if (uri == null || uri.scheme != "https") { Thread.sleep(250); continue }
            if (opened && MarketPurchase.checkoutHost(source, url)) {
                val label = Browser.evalJs(paymentButton)
                if (ShopDecision.finalButton(label)) {
                    val decision = ShopDecision("선택한 상품 구매", uri.rawAuthority, offer)
                    return decision.submit(910001, label, Browser::evalJs)
                }
            }
            val onSelected = MarketPurchase.sameProduct(selected, url)
            if (!opened && onSelected) {
                // Bind the gesture to the product URL even if the merchant navigates between reads.
                val target = "location.href === ${JSONObject.quote(url)} && $productButton"
                if (Browser.tapElement(target)) opened = true
            }
            val stage = when {
                uri.host in loginHosts -> "login"
                onSelected -> "option"
                MarketPurchase.checkoutHost(source, url) -> "checkout"
                else -> ""
            }
            if (stage.isNotEmpty() && stage !in inputStages && Browser.evalJs(needsInput) == "yes") {
                val response = Browser.askHelp("판매처에서 로그인 또는 상품 옵션을 선택한 뒤 ‘이어서 해’를 눌러 주세요.")
                if (!response.startsWith("사용자가 해결함")) return "판매처 입력 단계에서 주문 준비를 멈췄어요."
                inputStages.add(stage)
                if (MarketPurchase.sameProduct(selected, Browser.currentUrl())) opened = false
                until = SystemClock.elapsedRealtime() + 30_000
            }
            Thread.sleep(300)
        }
        return "${source}에서 선택한 상품의 주문서를 확인하지 못했어요. 결제 요청은 보내지 않았어요."
    }

    private val loginHosts = setOf("nid.naver.com", "login.11st.co.kr", "signinssl.gmarket.co.kr")
    private val needsInput = """(() => {
        const visible = e => e.getClientRects().length && getComputedStyle(e).visibility !== 'hidden';
        return [...document.querySelectorAll('input[type=password],select[required],select[name*=option i]')]
            .some(e => visible(e) && !e.value) ? 'yes' : '';
    })()"""
}
