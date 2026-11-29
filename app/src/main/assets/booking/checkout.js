// Runs at document start in the browser. Only the user can approve a displayed final total.
(() => {
  if (window.__kimchiCheckout) return;
  window.__kimchiCheckout = true;
  const paymentButton = /결제\s*(하기|확정|완료|승인|진행)|지불하기|^(?:[\d,]+\s*원\s*)?결제$|^(?:pay(?: now)?|place order)$/i;
  const finalAmount = /(?:총\s*결제\s*금액|최종\s*결제\s*금액|결제\s*예정\s*금액|최종\s*금액)\s*[:：]?\s*(?:₩\s*)?([0-9]+(?:,[0-9]{3})*)\s*원/g;
  let reviewedShopEvent, reviewedSubmitter;
  (() => {
    if (window !== window.top) return;
    const purchase = /^(?:[\d,]+\s*원\s*)?(?:결제하기|주문하고\s*결제하기|주문\s*결제하기|pay now|place order)$/i;
    const cancel = /^(?:주문\s*취소(?:하기|\s*신청|\s*확정)?|취소\s*(?:신청하기|신청|요청|확정|완료하기))$/;
    const value = node => (node.innerText || node.value || node.getAttribute('aria-label') || '').trim();
    const visible = node => node.getClientRects().length && getComputedStyle(node).visibility !== 'hidden';
    let armed, consumed;
    function read(button, kind) {
      if (!button?.isConnected || button.disabled || !visible(button) || !(kind === 'pay' ? purchase : cancel).test(value(button))) return null;
      const region = button.closest('[role=dialog],dialog[open],form') || document.body;
      const amounts = kind === 'pay' ? /(?:최종\s*결제\s*금액|총\s*결제\s*금액|결제\s*예정\s*금액)\s*[:：]?\s*([\d,]+)\s*원/g :
        /(?:환불\s*예정\s*금액|예상\s*환불\s*금액|최종\s*환불\s*금액|총\s*환불\s*금액)\s*[:：]?\s*([\d,]+)\s*원/g;
      const totals = [...new Set([...region.innerText.matchAll(amounts)].map(m => m[1].replaceAll(',','')))];
      if (totals.length !== 1 || !/^[0-9]{1,10}$/.test(totals[0])) return null;
      const titles = [...region.querySelectorAll('[itemprop=name],[data-product-name],[class*=productName],[class*=product_name],[class*=product-name],[class*=ProductName],[class*=item_name],[class*=goods_name]')]
        .filter(visible).map(node => node.innerText.trim()).filter(Boolean);
      if (titles.length !== 1 || titles[0].length > 160) return null;
      const orders = [...new Set([...region.innerText.matchAll(/주문\s*번호\s*[:：]?\s*([0-9][0-9-]{5,30})/g)].map(m => m[1]))];
      if (kind === 'cancel' && orders.length !== 1) return null;
      const quantities = [...region.innerText.matchAll(/수량\s*[:：]?\s*(\d+)\s*(?:개)?/g)].map(m => m[1]);
      if (quantities.length !== 1 || Number(quantities[0]) <= 0) return null;
      return {title:titles[0], quantity:quantities[0], amount:totals[0], order:orders[0] || ''};
    }
    window.__kimchiShopReceipt = (detail,kind) => {
      const main = document.querySelector('main,[role=main]') || document.body;
      const scoped = (main?.innerText || '').replace(/\s+/g,' ');
      if (!scoped.includes(detail.title) || (detail.order && !scoped.includes(detail.order))) return '';
      const headings = [...main.querySelectorAll('h1,h2,h3,[role=heading],[role=status]')].filter(visible).map(value);
      if (kind === 'cancel') {
        if (headings.some(h => /^(?:주문\s*)?취소(?:가)?\s*완료(?:되었습니다|됐어요)?[.!]?$/.test(h))) return 'cancelled';
        if (headings.some(h => /^(?:주문\s*)?취소\s*(?:신청|요청)(?:이)?\s*(?:접수|완료)(?:되었습니다)?[.!]?$/.test(h))) return 'requested';
      } else if (headings.some(h => /^주문(?:이)?\s*완료(?:되었습니다|됐어요)?[.!]?$/.test(h)) &&
          /주문\s*번호\s*[:：]?\s*[0-9][0-9-]{5,30}/.test(scoped)) return 'ordered';
      return '';
    };
    window.__kimchiShopDecision = (id,kind,token) => {
      if (!id) { armed = undefined; return ''; }
      const button = document.querySelector('[data-kb="'+id+'"]');
      const detail = read(button,kind);
      if (!detail || consumed) return '';
      armed = {button,kind,token,detail,url:location.href};
      return JSON.stringify(detail);
    };
    window.addEventListener('click', event => {
      if (!armed) return;
      const item = armed;
      armed = undefined;
      const button = event.target.closest('button,input,a,[role=button]');
      const valid = () => item.url === location.href && button === item.button &&
        JSON.stringify(read(button,item.kind)) === JSON.stringify(item.detail);
      if (!event.isTrusted || !valid() || !confirm('kimchi-shop:'+item.token) || !valid()) {
        event.preventDefault();
        event.stopImmediatePropagation();
        return;
      }
      consumed = true;
      // Only this trusted event (and its synchronous form submit) has been reviewed.
      reviewedShopEvent = event;
      reviewedSubmitter = button;
      setTimeout(() => { reviewedShopEvent = undefined; reviewedSubmitter = undefined; },0);
    },true);
  })();
  let previous, submitting, selected;
  let orderSent = false;
  function quote() {
    const values = [...(document.body?.innerText || '').matchAll(finalAmount)].map(m => m[1].replaceAll(',', ''));
    return values.length && values.every(v => v === values[0]) ? values[0] : '';
  }
  function intercept(event) {
    const button = event.type === 'submit'
      ? event.submitter || event.target.querySelector('button[type=submit],input[type=submit]')
      : event.target.closest?.('button,input[type=submit],input[type=button],a,[role=button]');
    if (!button || !paymentButton.test((button.innerText || button.value || button.getAttribute('aria-label') || '').trim())) return;
    if (event.isTrusted && (event === reviewedShopEvent ||
        (event.type === 'submit' && button === reviewedSubmitter))) return;
    const amount = quote();
    const url = location.href;
    const stop = () => { event.preventDefault(); event.stopImmediatePropagation(); };
    if (!event.isTrusted) { stop(); return; }
    if (event.type === 'submit' && submitting?.button === button &&
        submitting.amount === amount && submitting.url === url && amount) {
      submitting = undefined;
      return;
    }
    if (!amount) {
      stop();
      alert('최종 원화 금액을 확인할 수 없어 진행을 멈췄어요. 주문서를 확인해 주세요.');
      return;
    }
    const armed = selected;
    selected = undefined;
    if (armed && (orderSent || armed.button !== button || armed.url !== url || armed.amount !== amount || !armed.matchesOrder())) {
      stop(); return;
    }
    const changed = previous && previous !== amount ? '금액이 ' + Number(previous).toLocaleString('ko-KR') + '원에서 바뀌었어요.\n' : '';
    previous = amount;
    const message = armed ? 'kimchi-order:' + armed.token + ':' + amount :
      changed + '최종 ' + Number(amount).toLocaleString('ko-KR') + '원을 결제할까요? 확인하면 결제가 진행됩니다.';
    if (!confirm(message) || !button.isConnected || location.href !== url || quote() !== amount || (armed && !armed.matchesOrder())) {
      stop(); return;
    }
    if (armed) orderSent = true;
    // Continue the user's original event. A native form submission from that same click
    // can use this approval once, only for this submitter, page and amount.
    if (event.type === 'click') {
      submitting = {button, amount, url};
      setTimeout(() => { submitting = undefined; }, 0);
    }
  }
  window.addEventListener('kimchi-order-review', event => {
    if (window !== window.top || location.hostname !== 'checkout.coupang.com' || !/^\/(?:cart|direct)\/checkout(?:\/|$)/.test(location.pathname) || orderSent) return;
    const request = event.detail;
    if (!request || !request.amount || !request.title || quote() !== request.amount) return;
    const url = location.href;
    const matchesOrder = () => {
      const quantities = [...(document.body?.innerText || '').matchAll(/수량\s*(\d+)\s*개/g)];
      const normalized = s => s.replace(/[\s,]/g,'').toLowerCase();
      return quantities.length === 1 && quantities[0][1] === '1' && [...document.querySelectorAll('span')].some(el =>
        el.childElementCount === 0 && normalized(el.innerText || '') === normalized(request.title));
    };
    const buttons = [...document.querySelectorAll('button')].filter(b => b.getClientRects().length && !b.disabled && b.innerText.trim() === '결제하기');
    if (buttons.length !== 1 || !matchesOrder()) return;
    selected = {button:buttons[0], amount:request.amount, url, token:request.token, matchesOrder};
    buttons[0].setAttribute('data-kimchi-payment', request.token);
    request.status = 'armed';
  });
  window.addEventListener('click', intercept, true);
  window.addEventListener('submit', intercept, true);
  window.addEventListener('pagehide', () => { submitting = undefined; });
})();
