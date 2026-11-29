package com.kekestudio.kimchi

import android.app.AlertDialog
import android.net.Uri
import android.webkit.JsResult
import android.webkit.WebView
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A single submitted merchant gesture per user request, shared by shopping browser tools. */
internal class ShopDecision(private val request: String, private val selectedOrigin: String? = null, private val offer: JSONObject? = null) {
    private var attempted = false
    private data class Review(val view: WebView, val url: String, val token: String, val detail: JSONObject, val cancel: Boolean) {
        val decided = CountDownLatch(1)
        @Volatile var approved = false
    }

    companion object {
        @Volatile private var pending: Review? = null
        private val purchase = Regex("""(?:[\d,]+\s*원\s*)?(?:결제하기|주문하고\s*결제하기|주문\s*결제하기|pay now|place order)""", RegexOption.IGNORE_CASE)
        private val cancellation = Regex("""주문\s*취소(?:하기|\s*신청|\s*확정)?|취소\s*(?:신청하기|신청|요청|확정|완료하기)""")
        private val hosts = setOf("order.pay.naver.com","orders.pay.naver.com","m.pay.naver.com","pay.naver.com",
            "smartstore.naver.com","m.smartstore.naver.com","brand.naver.com","checkout.coupang.com","mc.coupang.com",
            "order.coupang.com","order.11st.co.kr","buy.gmarket.co.kr")
        fun fromMessages(history: List<Msg>): ShopDecision {
            val request = history.lastOrNull { it.role == "user" }?.text.orEmpty()
            val selected = history.asReversed().asSequence().filter { it.role == "assistant" }.flatMap { message ->
                (0 until message.actions.length()).asSequence().mapNotNull(message.actions::optJSONObject)
            }
                .filter { it.optString("type") == "products" && it.optInt("chosen") > 0 }
                .mapNotNull { it.optJSONArray("items")?.optJSONObject(it.optInt("chosen") - 1)?.optString("url") }
                .firstOrNull { it.isNotBlank() && request.contains("($it)") }
            val origin = selected?.let(Uri::parse)?.takeIf { it.scheme == "https" && it.userInfo == null }?.encodedAuthority
            return ShopDecision(request, origin)
        }
        fun authenticating(view: WebView): Boolean = pending?.let { it.view === view && !it.cancel && it.approved } == true

        fun finalButton(label: String) = purchase.matches(label.trim()) || cancellation.matches(label.trim())

        fun confirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
            if (message?.startsWith("kimchi-shop:") != true) return false
            val review = pending
            if (review == null || review.view !== view || url != review.url || view.url != url || message != "kimchi-shop:" + review.token) {
                result?.cancel(); return true
            }
            val details = review.detail
            val price = String.format(Locale.KOREA, "%,d원", details.getLong("amount"))
            val amountLabel = if (review.cancel) "환불 예정" else "최종 결제"
            val order = details.optString("order").let { if (it.isBlank()) "" else "\n주문번호 $it" }
            AlertDialog.Builder(view.context).setTitle(if (review.cancel) "이 주문을 취소할까요?" else "이 상품을 구매할까요?")
                .setMessage("${details.getString("title")} · 수량 ${details.getString("quantity")}\n$amountLabel $price$order\n${Uri.parse(url).host}")
                .setPositiveButton(if (review.cancel) "주문 취소하기" else "$price 구매하기") { _, _ ->
                    if (pending === review && view.url == url) { review.approved = true; result?.confirm() } else result?.cancel()
                    review.decided.countDown()
                }.setNegativeButton("돌아가기") { _, _ -> result?.cancel(); review.decided.countDown() }
                .setOnCancelListener { result?.cancel(); review.decided.countDown() }.show()
            return true
        }
    }

    fun submit(id: Int, label: String, evaluate: (String) -> String): String {
        val cancel = cancellation.matches(label.trim())
        val words = request.substringBefore(" (https://")
        val decisionRequest = !Regex("하지\\s*마|말아|말고|여부|방법|가능한지|조회|내역.{0,5}(?:보여|확인)").containsMatchIn(words)
        val explicit = decisionRequest && if (cancel) "취소" in words else Regex("구매|주문|결제|사\\s*줘|이걸로").containsMatchIn(words) && "취소" !in words
        if (!explicit || Browser.headless) return "이 요청에는 해당 주문 작업을 실행할 수 없어요."
        val view = Browser.web ?: return "주문 화면이 열리지 않았어요."
        val url = Browser.currentUrl()
        val uri = Uri.parse(url)
        if (uri.scheme != "https" || (uri.host !in hosts && (selectedOrigin == null || uri.encodedAuthority != selectedOrigin))) return "이 판매처의 주문 확인 화면을 지원하지 않아요."
        if (attempted) return "이 요청에서는 이미 결정했어요. 다시 누르지 말고 주문 내역을 확인하세요."
        val token = UUID.randomUUID().toString()
        val kind = if (cancel) "cancel" else "pay"
        val raw = evaluate("window.__kimchiShopDecision?.($id,'$kind','$token') || ''")
        val detail = runCatching { JSONObject(raw) }.getOrNull() ?: return "상품·수량·최종 금액을 확인할 수 없어요. 해당 주문의 상세 확인 화면을 먼저 열어 주세요."
        if (offer != null) {
            fun normalize(value: String) = value.lowercase().filter(Char::isLetterOrDigit)
            if (!MarketPurchase.checkoutHost(offer.optString("source"), url) ||
                normalize(detail.optString("title")) != normalize(offer.optString("title")) ||
                detail.optString("quantity") != "1" || detail.optLong("amount") <= 0) {
                evaluate("window.__kimchiShopDecision?.(0)")
                return "주문서의 판매처·상품명·수량을 선택과 대조할 수 없어 결제를 멈췄어요."
            }
        }
        val receipt = "window.__kimchiShopReceipt?.($detail,'$kind') || ''"
        if (evaluate(receipt).isNotBlank()) return "이미 판매처의 처리 결과가 있어요. 주문 내역을 확인해 주세요."
        val review = Review(view, url, token, detail, cancel)
        synchronized(ShopDecision::class.java) {
            if (pending != null) return "진행 중인 주문 결정을 기다려 주세요."
            pending = review
        }
        return try {
            attempted = true
            val target = "location.href === ${JSONObject.quote(url)} && document.querySelector('[data-kb=\"$id\"]')"
            if (!Browser.tapElement(target) || !review.decided.await(120, TimeUnit.SECONDS) || !review.approved)
                return "구매 또는 취소 요청의 승인을 확인하지 못했어요. 다시 실행하지 마세요."
            var checks = 0
            var askedForAuth = false
            val until = android.os.SystemClock.elapsedRealtime() + TimeUnit.MINUTES.toMillis(5)
            while (checks < 14 && android.os.SystemClock.elapsedRealtime() < until) {
                Thread.sleep(450)
                if (offer != null && Browser.paymentPopupVisible()) continue
                val current = Uri.parse(Browser.currentUrl())
                val sameMerchant = offer != null && MarketPurchase.checkoutHost(offer.optString("source"), current.toString())
                if (current.scheme == "https" && (current.host == uri.host || sameMerchant)) {
                    when (evaluate(receipt)) {
                        "ordered" -> return "판매처에서 해당 상품의 주문 완료와 주문번호를 확인했어요."
                        "cancelled" -> return "판매처에서 해당 주문번호의 취소 완료를 확인했어요."
                        "requested" -> return "판매처에서 취소 신청 접수를 확인했어요. 환불 완료 여부는 별도예요."
                    }
                    if (offer != null && !askedForAuth && evaluate("Boolean([...document.querySelectorAll('input[type=password],iframe[title*=인증]')].some(e=>e.getClientRects().length))") == "true") {
                        askedForAuth = true
                        if (!Browser.askHelp("결제사의 인증을 마친 뒤 ‘이어서 해’를 눌러 주세요.").startsWith("사용자가 해결함")) break
                        checks = 0
                    }
                }
                checks++
            }
            "판매처에 한 번 요청했어요. 다시 실행하지 말고 주문 내역에서 접수 또는 완료 상태를 확인하세요."
        } finally {
            pending = null
            evaluate("window.__kimchiShopDecision?.(0)")
        }
    }
}
