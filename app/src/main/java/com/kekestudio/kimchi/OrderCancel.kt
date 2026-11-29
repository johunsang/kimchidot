package com.kekestudio.kimchi

import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

/**
 * "방금 주문 취소해줘" 한마디로 주문목록 → 그 주문 → 사유 선택 → 마지막 취소 단추 앞까지 알아서 간다
 * (2026-11-19 사용자 "쇼핑 결제부터 취소까지 다 알아서").
 * 마지막 취소 단추는 ShopDecision 이 상품·주문번호·환불 금액을 보여 주고 사용자가 승인해야만 한 번 눌린다.
 * 판매처 화면을 읽지 못하면 누르지 않고 대화에서 그렇게 알린다(브라우저로 넘기지 않는다).
 */
internal object OrderCancel {
    /** returning=true 면 반품 신청(배송이 끝나 취소가 안 되는 주문) */
    data class Ask(val market: String, val product: String, val returning: Boolean = false)

    private val ask = Regex("""^(.{0,60}?)\s*취소\s*(?:해|시켜|좀\s*해)\s*(?:줘|주세요|줄래)[.!?~]*$""")
    private val askReturn = Regex("""^(.{0,60}?)\s*(?:반품|환불)\s*(?:신청\s*)?(?:해|시켜|좀\s*해)\s*(?:줘|주세요|줄래)[.!?~]*$""")
    private val about = Regex("""주문|구매|결제|산\s*거|산\s*것|샀던|시킨""")
    private val other = Regex("""예약|일정|알람|알림|구독|전화|문자|메일|송금|이체|회의|약속|하지\s*마|말고|방법|가능|어떻게""")
    private val names = linkedMapOf("쿠팡" to "쿠팡", "11번가" to "11번가", "G마켓" to "G마켓", "지마켓" to "G마켓",
        "네이버쇼핑" to "네이버쇼핑", "네이버페이" to "네이버쇼핑", "스마트스토어" to "네이버쇼핑", "네이버" to "네이버쇼핑")
    private val filler = Regex("""방금|아까|오늘|어제|조금\s*전|그거|그것|이거|이것|내가|에서|주문한|주문했던|주문|구매한|구매|결제한|결제|산\s*거|산\s*것|샀던|시킨|[을를은는이가의]\s|[을를]$|한\s*거|한\s*것|거$|것$""")
    val lists = mapOf(
        "쿠팡" to CoupangCheckout.HISTORY,
        "11번가" to "https://m.11st.co.kr/MW/MyPage/V1/orderDeliveryList.tmall",
        "G마켓" to "https://my.gmarket.co.kr/",
        "네이버쇼핑" to "https://new-m.pay.naver.com/historybenefit/paymenthistory")

    /** 쇼핑 주문 취소 부탁이면 판매처(안 말했으면 쿠팡)와 상품 낱말을 돌려준다. 예약·일정 취소는 다루지 않는다. */
    fun parse(text: String): Ask? {
        val returning = ask.matchEntire(text.trim()) == null
        val head = (ask.matchEntire(text.trim()) ?: askReturn.matchEntire(text.trim()))?.groupValues?.get(1) ?: return null
        if (other.containsMatchIn(head)) return null
        val named = names.entries.firstOrNull { head.contains(it.key, ignoreCase = true) }
        if (named == null && !returning && !about.containsMatchIn(head)) return null
        var rest = head
        for (key in names.keys) rest = rest.replace(key, " ", ignoreCase = true)
        repeat(2) { rest = filler.replace("$rest ", " ") }
        return Ask(named?.value ?: "쿠팡", rest.trim().replace(Regex("""\s+"""), " "), returning)
    }

    /**
     * 주문목록에서 취소할 수 있는 주문 줄을 찾아 그 단추에 표시를 남긴다. {count, text, via}
     * via=cancel: 목록에 취소 단추가 바로 있음. via=manage: 쿠팡처럼 '배송 · 주문 관리'로 들어가야 취소가 나옴(2026-11-20 실제 화면).
     */
    internal fun finder(product: String, returning: Boolean = false) = """(() => {
        const visible = e => e.getClientRects().length && getComputedStyle(e).visibility !== 'hidden';
        const label = e => (e.innerText || e.value || '').replace(/\s+/g,' ').trim();
        const want = /^(?:주문\s*취소|주문\s*[·ㆍ,]\s*배송\s*취소|취소\s*신청|주문\s*취소\s*신청|결제\s*취소|구매\s*취소)$/;
        const manage = /^(?:배송\s*[·ㆍ]\s*주문\s*관리|주문\s*상세\s*보기|주문\s*상세|상세\s*보기)$/;
        const over = /배송\s*완료|도착\s*완료|취소\s*(?:완료|접수)|구매\s*확정|반품|교환/;
        const words = ${JSONObject.quote(product)}.toLowerCase().split(/\s+/).filter(Boolean);
        const norm = t => t.toLowerCase().replace(/[\s,]/g,'');
        const all = [...document.querySelectorAll('a,button,[role=button]')].filter(e => visible(e) && !e.disabled);
        let ended = 0;
        const pick = (re, skip) => {
            const buttons = all.filter(e => re.test(label(e)));
            const rows = [];
            for (const b of buttons) {
                let row = b.parentElement;
                while (row && row !== document.body && (row.innerText || '').trim().length < 40) row = row.parentElement;
                if (!row || row === document.body) continue;
                // 그 주문만 담은 가장 큰 칸(상태 글자가 단추 줄 밖에 있다)
                let block = row;
                while (block.parentElement && block.parentElement !== document.body && (block.parentElement.innerText || '').length < 600
                    && buttons.filter(o => block.parentElement.contains(o)).length === 1
                    && ((block.parentElement.innerText || '').match(/\d{4}\.\s*\d{1,2}\.\s*\d{1,2}/g) || []).length <= 1) block = block.parentElement;
                const text = (block.innerText || '').replace(/\s+/g,' ').trim();
                if (text.length > 1500 || !words.every(w => norm(text).includes(norm(w)))) continue;
                if (skip.test(text)) { ended++; continue; }
                rows.push({b, text});
            }
            return rows;
        };
        document.querySelectorAll('[data-kimchi-cancel]').forEach(e => e.removeAttribute('data-kimchi-cancel'));
        let via = 'cancel', rows = $returning ? [] : pick(want, /취소\s*(?:완료|접수)/);
        if (!rows.length) { via = 'manage'; rows = pick(manage, $returning ? /취소\s*(?:완료|접수)|반품\s*(?:완료|접수)/ : over); }
        if (!rows.length) return JSON.stringify({count:0, text:'', ended});
        rows[0].b.setAttribute('data-kimchi-cancel','1');
        return JSON.stringify({count:rows.length, text:rows[0].text.slice(0,140), via});
    })()"""

    /** 주문 관리 화면에서 취소(또는 반품 신청)로 들어가는 줄을 찾아 표시한다: ok | delivered(취소 대신 반품만 됨) | '' */
    internal fun opener(listUrl: String, returning: Boolean = false) = """(() => {
        if (location.href === ${JSONObject.quote(listUrl)}) return '';
        const visible = e => e.getClientRects().length && getComputedStyle(e).visibility !== 'hidden';
        // 쿠팡은 '교환, 반품 신청' 아래에 '…까지 신청 가능'이 한 줄 더 붙는다 → 첫 줄만 본다
        const first = e => (e.innerText || e.value || '').trim().split('\n')[0].replace(/\s+/g,' ').trim();
        const want = $returning ? /^(?:교환\s*[,·ㆍ\/]\s*반품\s*신청|반품\s*[,·ㆍ\/]\s*교환\s*신청|반품\s*신청|반품\s*요청)$/
            : /^(?:주문\s*취소|주문\s*[·ㆍ,]\s*배송\s*취소|취소\s*신청|주문\s*취소\s*신청|결제\s*취소|구매\s*취소)$/;
        const all = [...document.querySelectorAll('a,button,[role=button],div,span,li')].filter(e => visible(e) && (e.innerText || '').trim().length < 80 && want.test(first(e)));
        const tap = all.filter(e => getComputedStyle(e).cursor === 'pointer' || /^(?:A|BUTTON)$/.test(e.tagName));
        const pool = tap.length ? tap : all;
        const leaf = pool.filter(e => !pool.some(o => o !== e && e.contains(o)));
        document.querySelectorAll('[data-kimchi-cancel]').forEach(e => e.removeAttribute('data-kimchi-cancel'));
        if (leaf.length === 1) { leaf[0].setAttribute('data-kimchi-cancel','1'); return 'ok'; }
        if ($returning) return '';
        return /교환\s*,?\s*반품\s*신청|도착\s*완료|배송\s*완료/.test(document.body.innerText || '') ? 'delivered' : '';
    })()"""

    /** 취소 화면에서 지금 할 일을 하나 고른다: final(마지막 단추에 data-kb) | reason | next | done | '' */
    internal val stepper = """(() => {
        const visible = e => e.getClientRects().length && getComputedStyle(e).visibility !== 'hidden';
        const label = e => (e.innerText || e.value || e.getAttribute('aria-label') || '').replace(/\s+/g,' ').trim();
        const heads = [...document.querySelectorAll('h1,h2,h3,[role=heading],[role=status]')].filter(visible).map(label);
        if (heads.some(h => /취소(?:가)?\s*완료|취소\s*(?:신청|요청)(?:이)?\s*(?:접수|완료)/.test(h))) return 'done';
        const buttons = [...document.querySelectorAll('button,input[type=submit],input[type=button],a,[role=button]')].filter(e => visible(e) && !e.disabled && e.getAttribute('aria-disabled') !== 'true');
        const final = buttons.filter(e => !e.hasAttribute('data-kimchi-cancel') && /^(?:주문\s*취소(?:하기|\s*신청|\s*확정)?|취소\s*(?:신청하기|신청|요청|확정|완료하기))$/.test(label(e)));
        document.querySelectorAll('[data-kimchi-step]').forEach(e => e.removeAttribute('data-kimchi-step'));
        const reasons = [...document.querySelectorAll('input[type=radio]')].filter(e => {
            const box = e.closest('label') || document.querySelector('label[for="' + e.id + '"]') || e.parentElement;
            return box && visible(box);
        });
        if (reasons.length && !reasons.some(e => e.checked)) {
            const box = e => e.closest('label') || document.querySelector('label[for="' + e.id + '"]') || e.parentElement;
            const pick = reasons.find(e => /단순\s*변심|주문\s*실수|잘못\s*주문|필요\s*없|다른\s*상품/.test(label(box(e)))) || reasons[0];
            box(pick).setAttribute('data-kimchi-step','1');
            return 'reason';
        }
        if (final.length === 1) {
            document.querySelector('[data-kb="910002"]')?.removeAttribute('data-kb');
            final[0].setAttribute('data-kb','910002');
            return 'final:' + label(final[0]);
        }
        const next = buttons.filter(e => /^(?:다음|다음\s*단계|다음으로|계속|계속하기)$/.test(label(e)));
        if (next.length === 1) { next[0].setAttribute('data-kimchi-step','1'); return 'next'; }
        return '';
    })()"""

    private val needsLogin = """(() => [...document.querySelectorAll('input[type=password]')].some(e => e.getClientRects().length) ? 'yes' : '')()"""

    fun run(request: String, ask: Ask, onStep: (String) -> Unit, cancelled: () -> Boolean): Reply {
        val list = lists.getValue(ask.market)
        val doing = if (ask.returning) "반품" else "취소"
        val step = "${ask.market} 주문목록에서 ${doing}할 주문 찾기"
        onStep(step)
        // 브라우저로 넘기는 링크·"직접 눌러 주세요"는 없다(2026-11-20 사용자 "절대 브라우저에 업무를 넘기지 마")
        fun reply(say: String, withLink: Boolean = true) = Reply(say, JSONArray(), listOf(step))
        // 취소가 안 되면 끝내지 말고 다음 일을 묻는다(2026-11-20 사용자 "반품도 신청해 드릴까요? 라고 문의를 해야지")
        fun offerReturn(say: String): Reply {
            val again = listOf(ask.market, ask.product, "주문 반품 신청해줘").filter { it.isNotEmpty() }.joinToString(" ")
            val card = JSONObject().put("type", "choices").put("question", "반품을 신청해 드릴까요?").put("options", JSONArray().put(again).put("아니요")).put("recommend", 0)
            return Reply("$say 반품을 신청해 드릴까요?", JSONArray().put(card), listOf(step))
        }
        if (Browser.headless) return reply("주문 $doing${if (ask.returning) "은" else "는"} 화면을 열어 둔 상태에서만 할 수 있어요.")
        // 주문목록은 로그인 쿠키가 없으면 열지 않는다(LoginGate) → 헛돌지 말고 바로 알린다
        if ("로그인이 안 돼 있음" in Browser.open(list)) return reply("${ask.market} 로그인이 안 돼 있어요. 🔗 연결에서 로그인한 뒤 다시 말해 주세요.", false)

        // 1) 주문목록에서 주문 찾기(로그인이 풀려 있으면 사용자에게 한 번 넘긴다)
        var found: JSONObject? = null
        var ended = 0
        var until = SystemClock.elapsedRealtime() + 25_000
        while (found == null && SystemClock.elapsedRealtime() < until) {
            if (cancelled()) return reply("그만했어요.", false)
            Thread.sleep(400)
            if (Browser.evalJs(needsLogin) == "yes") return reply("${ask.market} 로그인이 풀려 있어요. 🔗 연결에서 로그인한 뒤 다시 말해 주세요.")
            val seen = runCatching { JSONObject(Browser.evalJs(finder(ask.product, ask.returning))) }.getOrNull()
            ended = seen?.optInt("ended") ?: ended
            found = seen?.takeIf { it.optInt("count") > 0 }
        }
        if (found == null && ended > 0) return offerReturn("${ask.market}${if (ask.product.isEmpty()) "" else " ‘${ask.product}’"} 주문은 이미 배송이 끝나 취소할 수 없어요.")
        if (found == null && ask.returning) return reply("${ask.market} 주문목록에서${if (ask.product.isEmpty()) "" else " ‘${ask.product}’"} 반품할 주문을 찾지 못했어요.")
        if (found == null) return reply(
            if (ask.product.isEmpty()) "${ask.market} 주문목록에서 취소할 수 있는 주문을 찾지 못했어요. 이미 배송이 시작됐거나 취소된 주문일 수 있어요."
            else "${ask.market} 주문목록에서 ‘${ask.product}’ 주문 중 취소할 수 있는 것을 찾지 못했어요.")
        val order = found.optString("text").replace(Regex("""\s*(?:배송\s*[·ㆍ]\s*주문\s*관리|주문\s*상세\s*보기|주문\s*취소|주문취소)\s*$"""), "")
        val listUrl = Browser.currentUrl()
        if (!Browser.tapElement("location.href === ${JSONObject.quote(listUrl)} && document.querySelector('[data-kimchi-cancel]')"))
            return reply("주문목록에서 그 주문을 열지 못했어요.")
        if (found.optString("via") == "manage") {
            // 쿠팡: 주문 관리 화면으로 들어가 거기서 '주문 취소'를 누른다
            var state = ""
            until = SystemClock.elapsedRealtime() + 15_000
            while (state != "ok" && SystemClock.elapsedRealtime() < until) {
                if (cancelled()) return reply("그만했어요. 취소 요청은 보내지 않았어요.", false)
                Thread.sleep(500)
                state = Browser.evalJs(opener(listUrl, ask.returning)).trim('"')
                if (state == "delivered") { Thread.sleep(1500); if (Browser.evalJs(opener(listUrl)).trim('"') == "delivered") break else state = "" }
            }
            if (state == "delivered") return offerReturn("이미 배송된 주문이라 취소는 안 돼요.")
            if (state != "ok" && ask.returning) return reply("주문 관리 화면에 반품 신청이 없어요. 반품 기간이 지났거나 반품이 안 되는 상품일 수 있어요.\n$order")
            if (state != "ok") return reply("주문 관리 화면에서 취소 단추를 찾지 못했어요. 배송이 시작돼 취소가 막힌 주문일 수 있어요.\n$order")
            val here = Browser.currentUrl()
            if (!Browser.tapElement("location.href === ${JSONObject.quote(here)} && document.querySelector('[data-kimchi-cancel]')"))
                return reply("주문 관리 화면의 취소 단추를 누르지 못했어요.")
        }
        if (ask.returning) return returnFlow(ask, order, onStep, cancelled, ::reply)
        onStep("취소 사유 선택 후 취소 확인 화면 열기")

        // 2) 취소 화면: 사유 고르기·다음 단계까지만 알아서, 마지막 단추는 승인 창을 거친다
        var moves = 0
        until = SystemClock.elapsedRealtime() + 40_000
        while (SystemClock.elapsedRealtime() < until && moves < 8) {
            if (cancelled()) return reply("그만했어요. 취소 요청은 보내지 않았어요.", false)
            Thread.sleep(500)
            val now = Browser.evalJs(stepper)
            when {
                now == "done" -> return reply("${ask.market}에서 주문 취소가 접수된 것을 확인했어요.\n$order")
                now.startsWith("final:") -> {
                    val say = ShopDecision(request).submit(910002, now.removePrefix("final:"), Browser::evalJs)
                    return when {
                        "승인을 확인하지" in say -> reply("취소를 승인하지 않아 주문은 그대로 뒀어요.\n$order")
                        "취소 완료" in say || "취소 신청 접수" in say || "한 번 요청" in say -> reply("$say\n$order")
                        else -> byHand(ask, order, ::reply)   // 화면을 읽지 못함 → 누르지 않고 사용자에게
                    }
                }
                now == "reason" || now == "next" -> {
                    val here = Browser.currentUrl()
                    if (Browser.tapElement("location.href === ${JSONObject.quote(here)} && document.querySelector('[data-kimchi-step]')")) moves++
                    Thread.sleep(600)
                }
            }
        }
        return byHand(ask, order, ::reply)
    }

    /**
     * 반품 신청 화면(쿠팡: 상품 선택 → 사유 선택 → 해결방법 선택). 판매처가 접수를 막아 둔 상품이면 그대로 알린다.
     * 마지막 신청 단계는 실제 화면을 확인하기 전까지 보내지 않는다(2026-11-20: 실제 계정에 반품할 수 있는 주문이 없어 끝 화면을 못 봄).
     */
    private fun returnFlow(ask: Ask, order: String, onStep: (String) -> Unit, cancelled: () -> Boolean, reply: (String, Boolean) -> Reply): Reply {
        onStep("반품 신청 화면 확인")
        val blocked = Regex("접수할 수 없는 상태|신청할 수 없|반품이 불가|반품 불가|반품할 수 없")
        val form = Regex("상품을 선택해|사유 선택|반품 사유|해결방법")
        var seenForm = 0
        val until = SystemClock.elapsedRealtime() + 20_000
        while (SystemClock.elapsedRealtime() < until && seenForm < 6) {
            if (cancelled()) return reply("그만했어요. 반품 신청은 보내지 않았어요.", false)
            Thread.sleep(700)
            val text = Browser.evalJs("(document.body.innerText||'').replace(/\\s+/g,' ').slice(0,4000)")
            if (blocked.containsMatchIn(text)) {
                // 막혔어도 끝내지 않고 다음에 해 줄 일을 묻는다(2026-11-20 사용자 "계속 질문을 해서 뭐 해드릴까요? 애프터 서비스를 계속")
                val card = JSONObject().put("type", "choices").put("question", "대신 해 드릴 일이 있을까요?")
                    .put("options", JSONArray().put("${ask.market} 고객센터 전화번호 알려줘").put("${ask.market} 주문목록 가져와").put("괜찮아")).put("recommend", -1)
                return Reply("${ask.market}에 이 상품은 지금 반품을 접수할 수 없는 상태라고 나와요. 반품 신청은 하지 못했어요.\n$order\n대신 해 드릴 일이 있을까요?", JSONArray().put(card), listOf("반품 신청 화면 확인"))
            }
            if (form.containsMatchIn(text)) seenForm++
        }
        return reply(if (seenForm > 0) "반품 신청 화면까지 갔지만 마지막 신청 단계는 아직 제가 끝내지 못해요. 신청은 보내지 않았어요.\n$order"
            else "반품 신청 화면을 읽지 못했어요. 신청은 보내지 않았어요.\n$order", false)
    }

    private fun byHand(ask: Ask, order: String, reply: (String, Boolean) -> Reply): Reply =
        reply("${ask.market} 취소 화면을 끝까지 읽지 못해 취소 요청은 보내지 않았어요. 주문은 그대로예요.\n$order", false)
}
