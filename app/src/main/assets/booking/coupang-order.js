(function(item, vendor, title, token, stage) {
  const u = new URL(location.href);
  if (stage === 'auth') {
    if (u.protocol !== 'https:' || u.hostname !== 'checkout.coupang.com') return '';
    const visible = [...document.querySelectorAll('iframe[src]')].some(frame => {
      const provider = new URL(frame.src, u);
      const rect = frame.getBoundingClientRect();
      return provider.protocol === 'https:' && ['payment.coupang.com','rocketpay.coupang.com'].includes(provider.hostname)
        && rect.width > 20 && rect.height > 20 && getComputedStyle(frame).visibility !== 'hidden';
    });
    return visible ? 'visible' : '';
  }
  if (stage === 'receipt') {
    if (!['checkout.coupang.com','order.coupang.com','mc.coupang.com'].includes(u.hostname)) return '';
    return /주문이\s*(?:완료|정상적으로 완료)|주문\s*완료/.test(document.querySelector('h1,h2,[role=heading]')?.innerText || document.title) ? 'complete' : '';
  }
  if (stage === 'quote' || stage === 'approve') {
    if (u.hostname !== 'checkout.coupang.com' || !/^\/(?:cart|direct)\/checkout(?:\/|$)/.test(u.pathname)) return '';
    const text = document.body?.innerText || '';
    const quantities = [...text.matchAll(/수량\s*(\d+)\s*개/g)];
    if (!quantities.length) return '';
    const normalize = t => t.replace(/[\s,]/g,'').toLowerCase();
    if (quantities.length !== 1 || quantities[0][1] !== '1' || ![...document.querySelectorAll('span')].some(e => e.childElementCount === 0 && normalize(e.innerText || '') === normalize(title))) return 'mismatch';
    const totals = [...text.matchAll(/총\s*결제\s*금액\s*([\d,]+)\s*원/g)].map(m=>m[1].replaceAll(',',''));
    if (!totals.length || totals.some(t=>t!==totals[0])) return '';
    if (stage === 'quote') return totals[0];
    const request = {token, title, amount:totals[0], status:'cancelled'};
    window.dispatchEvent(new CustomEvent('kimchi-order-review',{detail:request}));
    return request.status;
  }
  if (u.hostname !== 'www.coupang.com' || !u.pathname.startsWith('/vp/products/') ||
      u.searchParams.get('itemId') !== item || u.searchParams.get('vendorItemId') !== vendor) return '';
  const button = document.querySelector('button.prod-buy-btn');
  if (!button || button.disabled || !button.getClientRects().length || !/^바로\s*구매$/.test(button.innerText.trim())) return '';
  const qty = document.querySelector('input.prod-quantity__input, input[name=quantity]');
  if (qty && Number(qty.value) !== 1) return '';
  button.setAttribute('data-kimchi-ready','1');
  if (stage === 'openOrder') { button.click(); return 'opening'; }
  return 'ready';
})
