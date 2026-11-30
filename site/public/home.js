(() => {
  const dialog = document.getElementById('cinema');
  const video = document.getElementById('movie');
  let opener;
  let seek = 0;
  function playScene() {
    if (!dialog.open) return;
    video.currentTime = seek;
    video.play().catch(() => {});
  }
  video.addEventListener('loadedmetadata', playScene);
  document.querySelectorAll('[data-seek]').forEach(link => link.addEventListener('click', event => {
    if (typeof dialog.showModal !== 'function' || event.ctrlKey || event.metaKey || event.shiftKey) return;
    event.preventDefault();
    opener = link;
    seek = Number(link.dataset.seek);
    dialog.showModal();
    if (!video.getAttribute('src')) {
      video.preload = 'auto';
      video.src = video.dataset.src;
      video.load();
    }
    if (video.readyState >= 1) playScene();
  }));
  dialog.addEventListener('click', e => { if (e.target === dialog) { const r = dialog.getBoundingClientRect(); if(e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom) dialog.close(); } });
  dialog.addEventListener('close', () => { video.pause(); if (opener) opener.focus(); });
  // 기능별 영상: 카드를 누르면 유튜브로 나가지 않고 그 자리에서 바로 재생한다
  document.querySelectorAll('a.clip').forEach(card => card.addEventListener('click', event => {
    if (event.ctrlKey || event.metaKey || event.shiftKey) return;
    const img = card.querySelector('img'); if (!img) return;
    event.preventDefault();
    const id = card.href.split('/').pop();
    const frame = document.createElement('iframe');
    frame.src = 'https://www.youtube-nocookie.com/embed/' + id + '?autoplay=1&rel=0&playsinline=1';
    frame.title = card.querySelector('strong').textContent;
    frame.allow = 'autoplay; encrypted-media; picture-in-picture; fullscreen';
    frame.allowFullscreen = true;
    img.replaceWith(frame);
  }));
  // 다른 점 구역: 3분 영상을 그 자리에서 재생한다
  const inline = document.getElementById('whymovie');
  if (inline) inline.parentNode.querySelector('.bigplay').addEventListener('click', () => {
    if (!inline.getAttribute('src')) inline.src = inline.dataset.src;
    inline.controls = true;
    inline.parentNode.classList.add('on');
    inline.play().catch(() => {});
  });
  const select = document.getElementById('lang');
  function preference() {
    let saved;
    try { saved = localStorage.getItem('lang'); } catch {}
    const lang = new URLSearchParams(location.search).get('lang') || saved || navigator.language || 'ko';
    if (/^zh/i.test(lang)) return /TW|HK|Hant/i.test(lang) ? 'zh-TW' : 'zh-CN';
    if (/^ko/i.test(lang)) return 'ko';
    if (/^ja/i.test(lang)) return 'ja';
    return 'en';
  }
  fetch('/home-languages.json?v=1132').then(r => r.json()).then(copy => {
    function apply(lang) {
      if (!copy[lang]) lang = 'ko';
      select.value = lang;
      document.documentElement.lang = lang;
      document.querySelectorAll('[data-copy]').forEach(node => { const v = copy[lang][node.dataset.copy]; if (v != null) node.textContent = v; });   // 옛 글 묶음이 캐시에 남아 있어도 빈칸이 되지 않게
      document.title = copy[lang].platform + ' - ' + copy[lang].brand;
      const play = document.getElementById('play'); if (play) play.href = 'https://play.google.com/store/apps/details?id=com.kekestudio.kimchi&hl=' + lang;
    }
    apply(preference());
    select.addEventListener('change', () => {
      apply(select.value);
      try { localStorage.setItem('lang', select.value); } catch {}
      const url = new URL(location.href); url.searchParams.set('lang',select.value); history.replaceState(null,'',url);
    });
  }).catch(() => { select.hidden = true; });
})();
