(function(title, date) {
  if (location.hostname !== 'mc.coupang.com' || location.pathname !== '/ssr/mobile/order/list') return '';
  const dates = [...document.querySelectorAll('.order-box-date')];
  if (!dates.length) return document.body.innerText.includes('주문 내역이 없습니다') ? '0' : '';
  const normalize = text => text.replace(/[\s,]/g,'').toLowerCase();
  const rows = dates.filter(e => e.innerText.match(/\d+/g)?.map(Number).join('-') === date);
  let found = 0;
  for (const e of rows) {
    const row = e.parentElement?.parentElement;
    const text = row?.innerText || '';
    if (normalize(text).includes(normalize(title)) && /결제완료|상품\s*준비|배송\s*(예정|시작|중|완료)|도착\s*(예정|완료)|주문\s*접수/.test(text) && !/취소\s*(완료|접수)|결제\s*실패/.test(text)) found++;
  }
  return String(found);
})
