// 김치닷 PC 화면: 이 브라우저를 폰 김치닷의 "내 PC"로 짝지어, 부탁을 보내고 답·카드·진행을 받는다.
// 통로는 친구 중계(relay.gimchi.app) 그대로: 열쇠는 이 브라우저 안에서 만들고(꺼낼 수 없게 보관), 내용은 폰과 이 브라우저만 푼다.
(() => {
'use strict';
const RELAY = 'https://relay.gimchi.app';
const enc = new TextEncoder(), dec = new TextDecoder();
const $ = (id) => document.getElementById(id);

// ---------- 글(5개 언어) ----------
const T = {
  ko: { title: '김치닷 PC', brand: '김치닷', safety: '확인 숫자', sideHint: '일은 폰의 김치닷이 해요. 문자·전화·결제는 폰에서 확인한 뒤에만 보내요.', clear: '대화 지우기', unlink: '연결 끊기',
    pairTitle: '폰의 김치닷과 연결', step1: '폰에서 김치닷을 열어요.', step2: '설정 → PC에서 쓰기 → QR 찍기를 눌러요.', step3: '이 화면의 QR을 찍고 연결을 눌러요.',
    pairFine: '대화 내용은 이 PC와 폰에서만 풀려요. 서버는 암호화된 내용을 전해 주기만 하고 읽을 수 없어요.', newqr: 'QR 새로 만들기', emptyTitle: '무엇을 해 드릴까요?', placeholder: '폰의 김치닷에게 부탁하기', send: '보내기',
    mobTitle: '김치닷 앱에서 열어 주세요', mobText: '안전을 위해 이 주소로는 연결되지 않아요. 김치닷 앱에서 설정 → PC에서 쓰기 → QR 찍기를 눌러 PC 화면의 QR을 찍어 주세요.', mobOpen: '김치닷에서 열기', mobGet: '앱이 없으면 받기',
    stPair: '연결 전', stPairSub: 'QR을 폰으로 찍어 주세요', stOn: '폰과 연결됨', stWait: '폰을 기다리는 중', stWaitSub: '폰에서 김치닷을 열어 주세요', stOff: '서버와 끊김', stOffSub: '다시 연결하는 중…',
    making: 'QR 만드는 중…', qrFail: 'QR을 만들지 못했어요. 잠시 뒤 새로 만들기를 눌러 주세요.', sending: '폰으로 보내는 중', waitPhone: '폰에서 김치닷을 열면 시작해요', got: '폰이 받았어요', thinking: '생각하는 중',
    stop: '그만', stopped: '그만했어요.', onPhone: '폰에서 확인', lost: '폰에서 연결을 끊었어요. 다시 QR로 연결해 주세요.', sendFail: '보내지 못했어요. 연결을 확인해 주세요.', timeout: '폰에서 답이 없어요. 폰의 김치닷이 열려 있는지 봐 주세요.',
    unlinkAsk: '이 PC와 폰의 연결을 끊을까요? 이 PC에 남은 대화도 지워요.', clearAsk: '이 PC에 남은 대화를 지울까요? (폰의 대화는 그대로예요)', won: '원', chips: ['오늘 서울 날씨 알려줘', '근처 약국 찾아줘', '오늘 일정 알려줘', '무선 이어폰 최저가 찾아줘'] },
  en: { title: 'Kimchi Dot PC', brand: 'Kimchi Dot', safety: 'Check code', sideHint: 'Your phone does the work. Texts, calls and payments go out only after you confirm on the phone.', clear: 'Clear chat', unlink: 'Disconnect',
    pairTitle: 'Connect to Kimchi Dot on your phone', step1: 'Open Kimchi Dot on your phone.', step2: 'Go to Settings → Use on PC → Scan QR.', step3: 'Scan this QR and tap Connect.',
    pairFine: 'Messages are readable only on this PC and your phone. The server only passes them along encrypted and cannot read them.', newqr: 'New QR', emptyTitle: 'What can I do for you?', placeholder: 'Ask Kimchi Dot on your phone', send: 'Send',
    mobTitle: 'Open this in the Kimchi Dot app', mobText: 'For safety this link cannot connect. In the Kimchi Dot app go to Settings → Use on PC → Scan QR and scan the QR on your PC screen.', mobOpen: 'Open in Kimchi Dot', mobGet: 'Get the app',
    stPair: 'Not connected', stPairSub: 'Scan the QR with your phone', stOn: 'Connected to phone', stWait: 'Waiting for phone', stWaitSub: 'Open Kimchi Dot on your phone', stOff: 'Server disconnected', stOffSub: 'Reconnecting…',
    making: 'Making QR…', qrFail: 'Could not make a QR. Tap New QR in a moment.', sending: 'Sending to phone', waitPhone: 'Starts when you open Kimchi Dot on your phone', got: 'Phone received it', thinking: 'Thinking',
    stop: 'Stop', stopped: 'Stopped.', onPhone: 'Confirm on phone', lost: 'The phone disconnected this PC. Please connect again with a QR.', sendFail: 'Could not send. Check the connection.', timeout: 'No answer from the phone. Check that Kimchi Dot is open.',
    unlinkAsk: 'Disconnect this PC from your phone? The chat kept on this PC is erased too.', clearAsk: 'Erase the chat kept on this PC? (The chat on your phone stays.)', won: ' KRW', chips: ["What's the weather in Seoul today?", 'Find a pharmacy nearby', "What's on my schedule today?", 'Find the lowest price for wireless earbuds'] },
  ja: { title: 'Kimchi Dot PC', brand: 'Kimchi Dot', safety: '確認番号', sideHint: '作業はスマホの Kimchi Dot が行います。SMS・電話・決済はスマホで確認してから送ります。', clear: '会話を消す', unlink: '接続を切る',
    pairTitle: 'スマホの Kimchi Dot と接続', step1: 'スマホで Kimchi Dot を開きます。', step2: '設定 → PCで使う → QRを読み取る を押します。', step3: 'この画面のQRを読み取り、接続を押します。',
    pairFine: '会話の内容はこのPCとスマホだけで読めます。サーバーは暗号化された内容を届けるだけで、読むことはできません。', newqr: 'QRを作り直す', emptyTitle: '何をしましょうか？', placeholder: 'スマホの Kimchi Dot に頼む', send: '送信',
    mobTitle: 'Kimchi Dot アプリで開いてください', mobText: '安全のため、このリンクでは接続できません。Kimchi Dot アプリの 設定 → PCで使う → QRを読み取る で PC 画面の QR を読み取ってください。', mobOpen: 'Kimchi Dot で開く', mobGet: 'アプリを入手',
    stPair: '未接続', stPairSub: 'スマホでQRを読み取ってください', stOn: 'スマホと接続中', stWait: 'スマホを待っています', stWaitSub: 'スマホで Kimchi Dot を開いてください', stOff: 'サーバーと切断', stOffSub: '再接続しています…',
    making: 'QRを作成中…', qrFail: 'QRを作れませんでした。少ししてから作り直してください。', sending: 'スマホに送信中', waitPhone: 'スマホで Kimchi Dot を開くと始まります', got: 'スマホが受け取りました', thinking: '考え中',
    stop: '止める', stopped: '止めました。', onPhone: 'スマホで確認', lost: 'スマホ側で接続が切られました。もう一度QRで接続してください。', sendFail: '送信できませんでした。接続を確認してください。', timeout: 'スマホから返事がありません。Kimchi Dot が開いているか確認してください。',
    unlinkAsk: 'このPCとスマホの接続を切りますか？このPCに残った会話も消します。', clearAsk: 'このPCに残った会話を消しますか？（スマホの会話はそのままです）', won: 'ウォン', chips: ['今日のソウルの天気を教えて', '近くの薬局を探して', '今日の予定を教えて', 'ワイヤレスイヤホンの最安値を探して'] },
  'zh-CN': { title: 'Kimchi Dot PC', brand: 'Kimchi Dot', safety: '确认数字', sideHint: '事情由手机上的 Kimchi Dot 来做。短信、电话、付款只有在手机上确认后才会发出。', clear: '清除对话', unlink: '断开连接',
    pairTitle: '连接手机上的 Kimchi Dot', step1: '在手机上打开 Kimchi Dot。', step2: '点 设置 → 在电脑上使用 → 扫描二维码。', step3: '扫描本页的二维码，然后点连接。',
    pairFine: '对话内容只能在这台电脑和手机上解开。服务器只负责传递加密后的内容，无法读取。', newqr: '重新生成二维码', emptyTitle: '需要我做什么？', placeholder: '向手机上的 Kimchi Dot 提出请求', send: '发送',
    mobTitle: '请在 Kimchi Dot 应用中打开', mobText: '为了安全，这个链接不能连接。请在 Kimchi Dot 应用中点 设置 → 在电脑上使用 → 扫描二维码，扫描电脑屏幕上的二维码。', mobOpen: '在 Kimchi Dot 中打开', mobGet: '获取应用',
    stPair: '未连接', stPairSub: '请用手机扫描二维码', stOn: '已连接手机', stWait: '正在等待手机', stWaitSub: '请在手机上打开 Kimchi Dot', stOff: '与服务器断开', stOffSub: '正在重新连接…',
    making: '正在生成二维码…', qrFail: '无法生成二维码。请稍后点重新生成。', sending: '正在发送到手机', waitPhone: '在手机上打开 Kimchi Dot 后开始', got: '手机已收到', thinking: '思考中',
    stop: '停止', stopped: '已停止。', onPhone: '在手机上确认', lost: '手机已断开这台电脑。请重新用二维码连接。', sendFail: '发送失败。请检查连接。', timeout: '手机没有回应。请确认 Kimchi Dot 已打开。',
    unlinkAsk: '要断开这台电脑与手机的连接吗？这台电脑上保留的对话也会删除。', clearAsk: '要删除这台电脑上保留的对话吗？（手机上的对话不变）', won: '韩元', chips: ['今天首尔天气怎么样', '找附近的药店', '告诉我今天的日程', '找无线耳机的最低价'] },
  'zh-TW': { title: 'Kimchi Dot PC', brand: 'Kimchi Dot', safety: '確認數字', sideHint: '事情由手機上的 Kimchi Dot 來做。簡訊、電話、付款只有在手機上確認後才會送出。', clear: '清除對話', unlink: '中斷連線',
    pairTitle: '連接手機上的 Kimchi Dot', step1: '在手機上開啟 Kimchi Dot。', step2: '點 設定 → 在電腦上使用 → 掃描 QR。', step3: '掃描本頁的 QR，然後點連線。',
    pairFine: '對話內容只能在這台電腦和手機上解開。伺服器只負責傳遞加密後的內容，無法讀取。', newqr: '重新產生 QR', emptyTitle: '需要我做什麼？', placeholder: '向手機上的 Kimchi Dot 提出請求', send: '傳送',
    mobTitle: '請在 Kimchi Dot 應用程式中開啟', mobText: '為了安全，這個連結無法連線。請在 Kimchi Dot 應用程式中點 設定 → 在電腦上使用 → 掃描 QR，掃描電腦螢幕上的 QR。', mobOpen: '在 Kimchi Dot 中開啟', mobGet: '取得應用程式',
    stPair: '未連線', stPairSub: '請用手機掃描 QR', stOn: '已連接手機', stWait: '正在等待手機', stWaitSub: '請在手機上開啟 Kimchi Dot', stOff: '與伺服器中斷', stOffSub: '正在重新連線…',
    making: '正在產生 QR…', qrFail: '無法產生 QR。請稍後點重新產生。', sending: '正在傳送到手機', waitPhone: '在手機上開啟 Kimchi Dot 後開始', got: '手機已收到', thinking: '思考中',
    stop: '停止', stopped: '已停止。', onPhone: '在手機上確認', lost: '手機已中斷這台電腦。請重新用 QR 連線。', sendFail: '傳送失敗。請檢查連線。', timeout: '手機沒有回應。請確認 Kimchi Dot 已開啟。',
    unlinkAsk: '要中斷這台電腦與手機的連線嗎？這台電腦上保留的對話也會刪除。', clearAsk: '要刪除這台電腦上保留的對話嗎？（手機上的對話不變）', won: '韓元', chips: ['今天首爾天氣如何', '找附近的藥局', '告訴我今天的行程', '找無線耳機的最低價'] },
};
Object.entries({
  ko: { noData: '폰에서 답이 없어요. 폰의 김치닷을 열고, 최신 버전으로 업데이트해 주세요.', tabChat: '대화', tabDo: '해줘', tabPlans: '예약', doTitle: '해줘', doSearch: '부탁 찾기', plansTitle: '예약', reload: '새로 고침', schTitle: '예약 작업', ledTitle: '예약 모드 장부',
    loading: '폰에서 불러오는 중…', needPhone: '폰의 김치닷이 열려 있어야 불러올 수 있어요.', noSch: '예약 작업이 없어요. 대화에서 "매일 아침 7시에 날씨 알려줘"처럼 부탁해 보세요.', noLed: '받은 예약이 없어요.', ledOff: '예약 모드가 꺼져 있어요. 폰의 예약 모드에서 켤 수 있어요.',
    runNow: '지금 실행', once: '한 번', hourly: '매시간', daily: '매일', weekly: '매주', people: '명', noDo: '찾는 부탁이 없어요.', attach: '사진·파일 붙이기', mic: '말로 하기', tooBig: '파일이 너무 커요(한 개 600KB까지). 사진은 자동으로 줄여서 보내요.', badType: '사진, PDF, 글 파일만 붙일 수 있어요.', maxFiles: '한 번에 3개까지 붙일 수 있어요.', fileFail: '파일을 폰에 보내지 못했어요', withFiles: '붙인 파일을 보고 알려줘', stConfirmed: '확정', stPending: '대기', stCancelled: '취소', listening: '듣는 중…' },
  en: { noData: 'No answer from your phone. Open Kimchi Dot on the phone and update it to the latest version.', tabChat: 'Chat', tabDo: 'Do it', tabPlans: 'Bookings', doTitle: 'Do it', doSearch: 'Find a request', plansTitle: 'Bookings', reload: 'Refresh', schTitle: 'Scheduled tasks', ledTitle: 'Booking ledger',
    loading: 'Loading from your phone…', needPhone: 'Kimchi Dot must be open on your phone to load this.', noSch: 'No scheduled tasks. Try asking "Tell me the weather every morning at 7".', noLed: 'No bookings yet.', ledOff: 'Booking mode is off. Turn it on in Booking mode on your phone.',
    runNow: 'Run now', once: 'Once', hourly: 'Hourly', daily: 'Daily', weekly: 'Weekly', people: ' guest(s)', noDo: 'No matching request.', attach: 'Attach photo or file', mic: 'Speak', tooBig: 'File is too large (600KB each). Photos are shrunk automatically.', badType: 'Only photos, PDF and text files can be attached.', maxFiles: 'Up to 3 files at a time.', fileFail: 'Could not send the file to your phone', withFiles: 'Look at the attached files and tell me', stConfirmed: 'Confirmed', stPending: 'Pending', stCancelled: 'Cancelled', listening: 'Listening…' },
  ja: { noData: 'スマホから返事がありません。スマホで Kimchi Dot を開き、最新バージョンに更新してください。', tabChat: '会話', tabDo: 'やって', tabPlans: '予約', doTitle: 'やって', doSearch: '頼みごとを探す', plansTitle: '予約', reload: '更新', schTitle: '予約タスク', ledTitle: '予約モードの台帳',
    loading: 'スマホから読み込み中…', needPhone: 'スマホで Kimchi Dot を開いていると読み込めます。', noSch: '予約タスクはありません。「毎朝7時に天気を教えて」のように頼んでみてください。', noLed: '受けた予約はありません。', ledOff: '予約モードはオフです。スマホの予約モードでオンにできます。',
    runNow: '今すぐ実行', once: '1回', hourly: '毎時', daily: '毎日', weekly: '毎週', people: '名', noDo: '該当する頼みごとがありません。', attach: '写真・ファイルを添付', mic: '話して入力', tooBig: 'ファイルが大きすぎます（1つ600KBまで）。写真は自動で縮小して送ります。', badType: '写真、PDF、テキストファイルのみ添付できます。', maxFiles: '一度に3つまで添付できます。', fileFail: 'ファイルをスマホに送れませんでした', withFiles: '添付したファイルを見て教えて', stConfirmed: '確定', stPending: '保留', stCancelled: 'キャンセル', listening: '聞いています…' },
  'zh-CN': { noData: '手机没有回应。请在手机上打开 Kimchi Dot 并更新到最新版本。', tabChat: '对话', tabDo: '帮我做', tabPlans: '预约', doTitle: '帮我做', doSearch: '查找请求', plansTitle: '预约', reload: '刷新', schTitle: '定时任务', ledTitle: '预约模式账本',
    loading: '正在从手机读取…', needPhone: '需要在手机上打开 Kimchi Dot 才能读取。', noSch: '没有定时任务。试试说“每天早上7点告诉我天气”。', noLed: '还没有收到预约。', ledOff: '预约模式已关闭。可以在手机的预约模式中打开。',
    runNow: '立即执行', once: '一次', hourly: '每小时', daily: '每天', weekly: '每周', people: '人', noDo: '没有匹配的请求。', attach: '添加照片或文件', mic: '语音输入', tooBig: '文件太大（每个最多 600KB）。照片会自动缩小后发送。', badType: '只能添加照片、PDF 和文本文件。', maxFiles: '一次最多添加 3 个。', fileFail: '无法把文件发送到手机', withFiles: '看看附上的文件并告诉我', stConfirmed: '已确认', stPending: '待定', stCancelled: '已取消', listening: '正在听…' },
  'zh-TW': { noData: '手機沒有回應。請在手機上開啟 Kimchi Dot 並更新到最新版本。', tabChat: '對話', tabDo: '幫我做', tabPlans: '預約', doTitle: '幫我做', doSearch: '尋找請求', plansTitle: '預約', reload: '重新整理', schTitle: '排程工作', ledTitle: '預約模式帳本',
    loading: '正在從手機讀取…', needPhone: '需要在手機上開啟 Kimchi Dot 才能讀取。', noSch: '沒有排程工作。試試說「每天早上7點告訴我天氣」。', noLed: '還沒有收到預約。', ledOff: '預約模式已關閉。可以在手機的預約模式中開啟。',
    runNow: '立即執行', once: '一次', hourly: '每小時', daily: '每天', weekly: '每週', people: '人', noDo: '沒有符合的請求。', attach: '加入照片或檔案', mic: '語音輸入', tooBig: '檔案太大（每個最多 600KB）。照片會自動縮小後傳送。', badType: '只能加入照片、PDF 和文字檔。', maxFiles: '一次最多加入 3 個。', fileFail: '無法把檔案傳到手機', withFiles: '看看附上的檔案並告訴我', stConfirmed: '已確認', stPending: '待定', stCancelled: '已取消', listening: '正在聽…' },
}).forEach(([k, v]) => Object.assign(T[k], v));
let lang = 'ko';
const t = (k) => (T[lang] && T[lang][k]) || T.ko[k] || k;
function pickLang() {
  let saved = null; try { saved = localStorage.getItem('lang'); } catch {}
  const l = new URLSearchParams(location.search).get('lang') || saved || navigator.language || 'ko';
  return /^zh/i.test(l) ? (/TW|HK|Hant/i.test(l) ? 'zh-TW' : 'zh-CN') : /^ko/i.test(l) ? 'ko' : /^ja/i.test(l) ? 'ja' : 'en';
}
function applyLang() {
  document.documentElement.lang = lang; document.title = t('title'); $('lang').value = lang;
  document.querySelectorAll('[data-t]').forEach((n) => { n.textContent = t(n.dataset.t); });
  document.querySelectorAll('[data-ph]').forEach((n) => { n.placeholder = t(n.dataset.ph); });
  document.querySelectorAll('[data-title]').forEach((n) => { n.title = t(n.dataset.title); n.setAttribute('aria-label', t(n.dataset.title)); });
  const chips = $('chips'); chips.textContent = '';
  t('chips').forEach((c) => { const b = document.createElement('button'); b.type = 'button'; b.className = 'chip'; b.textContent = c; b.onclick = () => ask(c); chips.appendChild(b); });
  paintState(); render(); renderDo(); renderPlans();
  if (doLang && doLang !== lang) { doData = null; if (tab === 'dolist') loadDo(); }
}

// ---------- 작은 도구 ----------
const b64 = (u8) => { let s = ''; const a = new Uint8Array(u8); for (let i = 0; i < a.length; i += 0x8000) s += String.fromCharCode.apply(null, a.subarray(i, i + 0x8000)); return btoa(s); };
const unb64 = (s) => Uint8Array.from(atob(String(s).replace(/-/g, '+').replace(/_/g, '/').replace(/\s/g, '')), (c) => c.charCodeAt(0));
const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
const sha256 = (d) => crypto.subtle.digest('SHA-256', typeof d === 'string' ? enc.encode(d) : d);
/** 안드로이드는 서명을 DER 로, 브라우저는 r|s 64바이트로 쓴다 → 서로 바꿔 준다 */
function derToRaw(der) {
  let i = 2; if (der[1] & 0x80) i += der[1] & 0x7f;
  const rl = der[i + 1]; const r = der.slice(i + 2, i + 2 + rl); i = i + 2 + rl;
  const sl = der[i + 1]; const s = der.slice(i + 2, i + 2 + sl);
  const fix = (x) => { while (x.length > 32 && x[0] === 0) x = x.slice(1); const o = new Uint8Array(32); o.set(x, 32 - x.length); return o; };
  const out = new Uint8Array(64); out.set(fix(r), 0); out.set(fix(s), 32); return out;
}
function rawToDer(raw) {
  const part = (x) => { let i = 0; while (i < x.length - 1 && x[i] === 0) i++; x = x.slice(i); if (x[0] & 0x80) { const y = new Uint8Array(x.length + 1); y.set(x, 1); x = y; } return x; };
  const r = part(raw.slice(0, 32)), s = part(raw.slice(32));
  const out = new Uint8Array(6 + r.length + s.length);
  out[0] = 0x30; out[1] = 4 + r.length + s.length; out[2] = 2; out[3] = r.length; out.set(r, 4); out[4 + r.length] = 2; out[5 + r.length] = s.length; out.set(s, 6 + r.length);
  return out;
}
async function idOf(signPubB64) {
  const h = new Uint8Array(await sha256(unb64(signPubB64))).slice(0, 10);
  const A = 'abcdefghijklmnopqrstuvwxyz234567'; let bits = 0, val = 0, out = '';
  for (const b of h) { val = ((val << 8) | b) & 0xffff; bits += 8; while (bits >= 5) { out += A[(val >>> (bits - 5)) & 31]; bits -= 5; } }
  return out;
}

// ---------- 이 브라우저 보관함(IndexedDB): 열쇠는 꺼낼 수 없는 형태로 ----------
const db = new Promise((res, rej) => { const r = indexedDB.open('kimchidot-pc', 1); r.onupgradeneeded = () => r.result.createObjectStore('kv'); r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); });
const idb = async (mode, fn) => { const d = await db; return new Promise((res, rej) => { const tx = d.transaction('kv', mode); const q = fn(tx.objectStore('kv')); tx.oncomplete = () => res(q && q.result); tx.onerror = () => rej(tx.error); }); };
const kvGet = (k) => idb('readonly', (s) => s.get(k));
const kvSet = (k, v) => idb('readwrite', (s) => s.put(v, k));
const kvClear = () => idb('readwrite', (s) => s.clear());

// ---------- 상태 ----------
let me = null;        // { id, sign, dh, signPub, dhPub }
let phone = null;     // { id, name, dh_pub, sign_pub, dh_sig }
let msgs = [];        // 이 PC 에 남기는 대화
let ws = null, wsUp = false, phoneLive = null, backoff = 1500, lastPong = 0;
let seen = new Set();
const pending = new Map();   // rid → 타이머

// ---------- 서명·암호 ----------
async function signRaw(text) { return new Uint8Array(await crypto.subtle.sign({ name: 'ECDSA', hash: 'SHA-256' }, me.sign.privateKey, enc.encode(text))); }
async function verifyText(signPubB64, text, sigB64) {
  try {
    const key = await crypto.subtle.importKey('spki', unb64(signPubB64), { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify']);
    let sig = unb64(sigB64); if (sig.length !== 64) sig = derToRaw(sig);
    return await crypto.subtle.verify({ name: 'ECDSA', hash: 'SHA-256' }, key, sig, enc.encode(text));
  } catch { return false; }
}
const kid = async (pubB64) => hex(await sha256(unb64(pubB64))).slice(0, 8);
async function aesKey(shared, salt, usage) {
  const ikm = await crypto.subtle.importKey('raw', shared, 'HKDF', false, ['deriveBits']);
  const okm = await crypto.subtle.deriveBits({ name: 'HKDF', hash: 'SHA-256', salt, info: enc.encode('kimchi-v2') }, ikm, 256);
  return crypto.subtle.importKey('raw', okm, 'AES-GCM', false, [usage]);
}
/** 폰 앱(Friends.seal)과 같은 v2 봉인 */
async function seal(plain) {
  const eph = await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
  const ephSpki = new Uint8Array(await crypto.subtle.exportKey('spki', eph.publicKey));
  const peer = await crypto.subtle.importKey('spki', unb64(phone.dh_pub), { name: 'ECDH', namedCurve: 'P-256' }, false, []);
  const shared = await crypto.subtle.deriveBits({ name: 'ECDH', public: peer }, eph.privateKey, 256);
  const head = `v2.${b64(ephSpki)}.${await kid(phone.dh_pub)}`;
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = await crypto.subtle.encrypt({ name: 'AES-GCM', iv, additionalData: enc.encode(head), tagLength: 128 }, await aesKey(shared, ephSpki, 'encrypt'), enc.encode(plain));
  const body = `${head}.${b64(iv)}.${b64(ct)}`;
  return `${body}.${b64(rawToDer(await signRaw(body)))}`;
}
async function open(box) {
  try {
    const p = box.split('.'); if (p.length !== 6 || p[0] !== 'v2') return null;
    const body = box.slice(0, box.lastIndexOf('.'));
    if (!(await verifyText(phone.sign_pub, body, p[5]))) return null;   // 내 폰이 서명한 게 아니면 버린다
    if (p[2] !== await kid(me.dhPub)) return null;
    const ephPub = await crypto.subtle.importKey('spki', unb64(p[1]), { name: 'ECDH', namedCurve: 'P-256' }, false, []);
    const shared = await crypto.subtle.deriveBits({ name: 'ECDH', public: ephPub }, me.dh.privateKey, 256);
    const pt = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: unb64(p[3]), additionalData: enc.encode(`v2.${p[1]}.${p[2]}`), tagLength: 128 }, await aesKey(shared, unb64(p[1]), 'decrypt'), unb64(p[4]));
    return dec.decode(pt);
  } catch { return null; }
}

// ---------- 중계 서버 ----------
async function sigFor(method, path, ts, body) { return b64(await signRaw(`${method}\n${path}\n${ts}\n${hex(await sha256(body))}`)); }
async function call(method, path, obj) {
  const body = obj ? JSON.stringify(obj) : '';
  const ts = String(Date.now());
  const h = { 'x-kimchi-ts': ts, 'x-kimchi-sig': await sigFor(method, path, ts, body) };
  if (method !== 'GET') h['content-type'] = 'application/json';
  if (me.id) h['x-kimchi-id'] = me.id;
  const r = await fetch(RELAY + path, { method, headers: h, body: method === 'GET' ? undefined : body });
  let j = {}; try { j = await r.json(); } catch {}
  if (!r.ok) { const e = new Error(j.error || String(r.status)); e.status = r.status; throw e; }
  return j;
}
function pcName() {
  const ua = navigator.userAgent;
  const os = /Windows/.test(ua) ? 'Windows' : /Mac OS X/.test(ua) ? 'Mac' : /CrOS/.test(ua) ? 'ChromeOS' : /Linux/.test(ua) ? 'Linux' : 'PC';
  const br = /Edg\//.test(ua) ? 'Edge' : /Whale/.test(ua) ? 'Whale' : /Firefox/.test(ua) ? 'Firefox' : /Chrome/.test(ua) ? 'Chrome' : /Safari/.test(ua) ? 'Safari' : 'Browser';
  return `PC · ${br} · ${os}`;
}
async function ensureMe() {
  const saved = await kvGet('me');
  if (saved && saved.id) { me = saved; return; }
  const sign = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, false, ['sign', 'verify']);
  const dh = await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, false, ['deriveBits']);
  me = { id: '', sign, dh, signPub: b64(await crypto.subtle.exportKey('spki', sign.publicKey)), dhPub: b64(await crypto.subtle.exportKey('spki', dh.publicKey)) };
  const r = await call('POST', '/v1/register', { sign_pub: me.signPub, dh_pub: me.dhPub, name: pcName() });
  // 서버가 준 아이디를 그대로 믿지 않는다: 아이디는 내 서명 열쇠에서 나온 값이어야 한다. 다르면 QR 에 남의 PC 가 들어갈 수 있다(2026-11-27 보안 점검 D1)
  if (r.id !== await idOf(me.signPub)) throw new Error('id mismatch');
  me.id = r.id;
  // 받는 열쇠에 내 서명을 붙여 둔다(폰이 열쇠가 바뀌지 않았는지 확인)
  await call('POST', '/v1/prekey', { dh_pub: me.dhPub, dh_sig: b64(rawToDer(await signRaw('kimchi-dh\n' + me.dhPub))) });
  await kvSet('me', me);
}

// ---------- 짝 맺기 ----------
async function safetyCode() { const h = new Uint8Array(await sha256(me.id + '\n' + phone.id)); return String(((h[0] << 16) | (h[1] << 8) | h[2]) % 10000).padStart(4, '0'); }
async function newInvite() {
  $('qr').textContent = ''; $('qrmsg').textContent = t('making');
  try {
    const r = await call('POST', '/v1/invite', {});
    const url = `${location.origin}/pc/?c=${r.code}&p=${me.id}`;
    const q = qrcode(0, 'M'); q.addData(url); q.make();
    $('qr').innerHTML = q.createSvgTag({ cellSize: 4, margin: 0, scalable: true });
    $('qr').dataset.url = url; $('qrmsg').textContent = '';
  } catch (e) { $('qrmsg').textContent = t('qrFail'); }
}
async function adoptPhone(fromId) {
  const fr = (await call('GET', '/v1/friends')).friends || [];
  const f = fr.find((x) => x.id === fromId) || (!fromId && fr.length === 1 ? fr[0] : null);
  if (!f) return false;
  // 중계 서버가 열쇠를 바꿔치지 못하게: 아이디가 서명 키에서 나온 것인지, 받는 열쇠에 그 서명이 붙었는지 확인
  if ((await idOf(f.sign_pub)) !== f.id) return false;
  // 받는 열쇠에는 반드시 폰의 서명이 붙어 있어야 한다(비어 있으면 서버가 열쇠를 바꿔 끼울 수 있다, D2)
  if (!f.dh_sig || !(await verifyText(f.sign_pub, 'kimchi-dh\n' + f.dh_pub, f.dh_sig))) return false;
  if (phone && phone.id !== f.id) return false;
  phone = { id: f.id, name: f.name || '', dh_pub: f.dh_pub, sign_pub: f.sign_pub, dh_sig: f.dh_sig || '' };
  await kvSet('phone', phone);
  return true;
}
async function unlink(silent) {
  if (!silent && !confirm(t('unlinkAsk'))) return;
  try { if (phone) { await sendPhone({ t: 'bye' }).catch(() => {}); await call('POST', '/v1/friend/remove', { id: phone.id }).catch(() => {}); } } catch {}
  phone = null; msgs = []; phoneLive = null; pending.forEach(clearTimeout); pending.clear();
  doData = null; sch = null; led = null; atts = []; tab = 'chat'; lastSync = 0;
  await idb('readwrite', (s) => { s.delete('phone'); s.delete('msgs'); s.delete('dolist'); });
  show(); newInvite();
}

// ---------- 폰과 주고받기 ----------
async function sendPhone(obj) {
  const r = await call('POST', '/v1/send', { to: phone.id, kind: 'pc_msg', box: await seal(JSON.stringify({ ...obj, at: Date.now() })) });
  phoneLive = !!r.live; paintState(); return r;
}
async function onRelay(m) {
  if (m.n) { if (seen.has(m.n)) return; seen.add(m.n); }
  if (m.kind === 'friend_added' && !phone) { if (await adoptPhone(m.from)) { show(); hello(); } }
  else if (m.kind === 'key' && phone && m.from === phone.id) { const keep = phone; phone = null; if (!(await adoptPhone(keep.id).catch(() => false))) phone = keep; }
  else if (m.kind === 'pc_msg' && phone && m.from === phone.id) {
    const plain = await open(m.box);
    if (plain) { phoneLive = true; try { onPhone(JSON.parse(plain)); } catch {} paintState(); }
  }
}
function find(rid) { return msgs.find((x) => x.role === 'bot' && x.rid === rid); }
function onPhone(p) {
  if (p.t === 'bye') { unlink(true).then(() => alert(t('lost'))); return; }
  if (p.t === 'state') { if (p.name && phone.name !== p.name) { phone.name = p.name; kvSet('phone', phone); } syncHistory(); return; }
  if (p.t === 'data') { onData(p); return; }
  if (p.t === 'fileerr') { const b0 = find(p.rid); if (b0 && b0.status === 'run') { b0.warn = `${t('fileFail')}: ${String(p.name || '').slice(0, 60)}`; render(); } return; }
  const b = find(p.rid); if (!b) return;
  if (b.status === 'done' || b.status === 'err') return;
  clearTimeout(pending.get(p.rid));
  if (p.t === 'ack') { b.status = 'run'; b.note = t('got'); arm(p.rid, 300000); }
  else if (p.t === 'step') { b.status = 'run'; b.note = String(p.text || '').slice(0, 200); if (b.note && b.steps[b.steps.length - 1] !== b.note) b.steps.push(b.note); if (b.steps.length > 30) b.steps.shift(); arm(p.rid, 300000); }
  else if (p.t === 'cards') { b.status = 'run'; if (Array.isArray(p.cards)) b.cards = p.cards; arm(p.rid, 300000); }
  else if (p.t === 'done') { b.status = 'done'; b.say = String(p.say || ''); if (Array.isArray(p.cards)) b.cards = p.cards; b.note = ''; pending.delete(p.rid); setTimeout(() => syncHistory(true), 2500); }
  else if (p.t === 'err') { b.status = 'err'; b.note = String(p.text || t('sendFail')); pending.delete(p.rid); }
  save(); render();
}
function arm(rid, ms) { pending.set(rid, setTimeout(() => { const b = find(rid); if (b && b.status !== 'done') { b.status = 'err'; b.note = t('timeout'); save(); render(); } }, ms)); }
function hello() { if (phone) sendPhone({ t: 'hello' }).catch(onSendError); }
function onSendError(e) { if (e && e.status === 403) unlink(true).then(() => alert(t('lost'))); }

async function ask(text) {
  text = String(text || '').trim();
  const files = atts.splice(0); paintAtts();
  if (!text && files.length) text = t('withFiles');
  if (!text || !phone) return;
  if (tab !== 'chat') setTab('chat');
  const rid = hex(crypto.getRandomValues(new Uint8Array(8)));
  msgs.push({ role: 'me', text, rid, files: files.map((f) => f.name) }, { role: 'bot', rid, say: '', cards: [], steps: [], status: 'run', note: t('sending') });
  save(); render(true);
  const b = find(rid);
  try {
    // 붙인 사진·파일은 부탁보다 먼저 보낸다(폰이 받아 두었다가 이 부탁의 첨부로 쓴다)
    for (const f of files) await sendPhone({ t: 'file', rid, name: f.name, mime: f.mime, b64: f.b64 });
    const r = await sendPhone({ t: 'ask', rid, text });
    if (b.status === 'run' && b.note === t('sending')) b.note = r.live ? t('thinking') : t('waitPhone');
    arm(rid, r.live ? 60000 : 600000);
  } catch (e) { b.status = 'err'; b.note = t('sendFail'); onSendError(e); }
  save(); render();
}
function stop(rid) { const b = find(rid); if (!b || b.status !== 'run') return; sendPhone({ t: 'stop', rid }).catch(() => {}); }

// ---------- 실시간 연결 ----------
async function connect() {
  if (ws || !me) return;
  try {
    const ts = String(Date.now());
    const u = `${RELAY.replace('https://', 'wss://')}/v1/ws?id=${me.id}&ts=${ts}&sig=${encodeURIComponent(await sigFor('GET', '/v1/ws', ts, ''))}`;
    const s = new WebSocket(u); ws = s;
    s.onopen = async () => { wsUp = true; backoff = 1500; lastPong = Date.now(); paintState(); await drain(); hello(); };
    s.onmessage = async (ev) => { let m; try { m = JSON.parse(ev.data); } catch { return; } if (m.type === 'pong') { lastPong = Date.now(); return; } if (m.type) return; await onRelay(m); if (m.n) call('POST', '/v1/ack', { upto: m.n }).catch(() => {}); };
    s.onclose = s.onerror = () => { if (ws !== s) return; ws = null; wsUp = false; paintState(); setTimeout(connect, backoff); backoff = Math.min(backoff * 2, 30000); };
  } catch { ws = null; setTimeout(connect, backoff); }
}
async function drain() {
  try {
    const a = (await call('GET', '/v1/inbox')).messages || []; let max = 0;
    for (const m of a) { max = Math.max(max, m.n || 0); await onRelay(m); }
    if (max) await call('POST', '/v1/ack', { upto: max });
  } catch {}
}
setInterval(() => {
  if (ws && ws.readyState === 1) { try { ws.send('{"type":"ping"}'); } catch {} if (Date.now() - lastPong > 70000) { try { ws.close(); } catch {} } }
}, 25000);
setInterval(() => { if (phone && wsUp && !document.hidden) hello(); }, 45000);
document.addEventListener('visibilitychange', () => { if (!document.hidden) { if (!ws) connect(); else hello(); } });

// ---------- 화면 ----------
function paintState() {
  const led = $('led'); led.className = 'led';
  let title, sub;
  if (!phone) { title = t('stPair'); sub = t('stPairSub'); }
  else if (!wsUp) { led.classList.add('off'); title = t('stOff'); sub = t('stOffSub'); }
  else if (phoneLive === false) { led.classList.add('wait'); title = t('stWait'); sub = t('stWaitSub'); }
  else { led.classList.add('on'); title = t('stOn'); sub = phone.name || ''; }
  $('stateTitle').textContent = title; $('stateSub').textContent = sub;
}
function show() {
  const mobile = /Android|iPhone|iPad/i.test(navigator.userAgent) && new URLSearchParams(location.search).get('c');
  const on = !!phone && !mobile;
  $('pair').hidden = !!phone || !!mobile; $('mobile').hidden = !mobile; $('tabs').hidden = !on;
  $('chat').hidden = !on || tab !== 'chat'; $('dolist').hidden = !on || tab !== 'dolist'; $('plans').hidden = !on || tab !== 'plans';
  $('unlink').hidden = !phone; $('clear').hidden = true;   // 대화는 폰의 기록을 그대로 보여 주므로 PC 에서만 지우는 단추는 숨긴다
  $('codeBox').hidden = !phone;
  if (phone) safetyCode().then((c) => { $('safeCode').textContent = c; });
  paintState(); render(true);
  if (phone && tab === 'chat') $('input').focus();
}
function save() { kvSet('msgs', msgs.slice(-80)).catch(() => {}); }
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
const safeUrl = (u) => (/^https?:\/\//i.test(String(u || '')) ? String(u) : '');
function rich(s) {
  return esc(s).replace(/\*\*([^*\n]+)\*\*/g, '<b>$1</b>').replace(/(https?:\/\/[^\s<]+[^\s<.,)\]])/g, (u) => `<a href="${u}" target="_blank" rel="noopener noreferrer">${u}</a>`);
}
function el(tag, cls, text) { const n = document.createElement(tag); if (cls) n.className = cls; if (text != null) n.textContent = text; return n; }
function money(n) { return Number(n).toLocaleString('ko-KR') + t('won'); }
const LIST = new Set(['products', 'places', 'links', 'mails', 'videos', 'movies', 'reviews', 'deliveries', 'files']);
function itemNode(it, type) {
  // 주소 없는 장소는 지도 검색으로 연다
  const url = safeUrl(it.url || it.link) || (type === 'places' && (it.title || it.name) ? 'https://map.naver.com/p/search/' + encodeURIComponent(((it.title || it.name) + ' ' + (it.address || '')).trim()) : '');
  const n = el(url ? 'a' : 'div', 'item'); if (url) { n.href = url; n.target = '_blank'; n.rel = 'noopener noreferrer'; }
  const img = safeUrl(it.image || it.thumbnail || it.img);
  if (img) { const i = el('img'); i.loading = 'lazy'; i.referrerPolicy = 'no-referrer'; i.alt = ''; i.src = img; i.onerror = () => i.remove(); n.appendChild(i); }
  const box = el('div'); n.appendChild(box);
  box.appendChild(el('div', 't', it.title || it.name || it.subject || it.label || ''));
  if (Number(it.price) > 0) { const p = el('div', 'p', money(it.price)); if (Number(it.original) > Number(it.price)) p.appendChild(el('s', '', money(it.original))); box.appendChild(p); }
  const lines = [];
  const meta = [it.category, it.distance, it.rating && '★ ' + it.rating + (it.reviews ? ' (' + it.reviews + ')' : ''), it.open, it.source, it.channel, it.duration, it.time, it.meta].filter(Boolean).join(' · ');
  if (meta) lines.push(meta);
  [it.address, it.hours, it.subtitle, it.note, it.summary, it.value, it.extra, it.from, it.status].forEach((v) => { if (v && typeof v === 'string') lines.push(v); });
  if (lines.length) box.appendChild(el('div', 'd', lines.join('\n').slice(0, 400)));
  return n;
}
function cardNode(c) {
  const n = el('div', 'card');
  const items = Array.isArray(c.items) ? c.items : null;
  const title = c._title || c.title || '';
  if (c.type === 'choices' && Array.isArray(c.options)) {
    if (c.question || title) n.appendChild(el('h3', '', c.question || title));
    const o = el('div', 'opts');
    c.options.forEach((op) => { const label = typeof op === 'string' ? op : (op.label || op.title || op.value || ''); if (!label) return; const b = el('button', 'chip', label); b.type = 'button'; b.onclick = () => ask(typeof op === 'string' ? op : (op.value || label)); o.appendChild(b); });
    n.appendChild(o); return n;
  }
  if (c._phone) {
    const p = el('div', 'phone'); const box = el('div'); box.appendChild(el('div', 't', title)); if (c._detail) box.appendChild(el('div', 'd', String(c._detail).slice(0, 600)));
    p.appendChild(box); const bd = el('span', 'badge', t('onPhone')); bd.style.marginLeft = 'auto'; p.appendChild(bd); n.appendChild(p); return n;
  }
  if (items && items.length && (LIST.has(c.type) || typeof items[0] === 'object')) {
    if (title) n.appendChild(el('h3', '', title));
    const g = el('div', 'items'); items.slice(0, 24).forEach((it) => { if (it && typeof it === 'object') g.appendChild(itemNode(it, c.type)); }); n.appendChild(g); return n;
  }
  if (Array.isArray(c.rows) && c.rows.length) {
    if (title) n.appendChild(el('h3', '', title));
    const dl = el('dl', 'kv'); c.rows.slice(0, 40).forEach((r) => { const k = Array.isArray(r) ? r[0] : (r.label || r.title || ''); const v = Array.isArray(r) ? r.slice(1).join(' ') : (r.value || r.text || ''); dl.appendChild(el('dt', '', k)); dl.appendChild(el('dd', '', v)); }); n.appendChild(dl); return n;
  }
  const body = c.markdown || c.text || c.body || c.summary || c._detail || '';
  const url = safeUrl(c.url);
  if (!title && !body && !url) return null;
  if (title) n.appendChild(el('h3', '', title));
  if (body) { const d = el('div', 'cardtext'); d.innerHTML = rich(String(body).slice(0, 20000)); n.appendChild(d); }
  if (url) { const d = el('div', 'cardtext'); const a = el('a', '', c.url_label || url); a.href = url; a.target = '_blank'; a.rel = 'noopener noreferrer'; a.style.color = 'var(--ember)'; d.appendChild(a); n.appendChild(d); }
  else if (!body) n.appendChild(el('div', 'cardtext', ''));
  return n;
}
function render(toEnd) {
  const log = $('log'); if (!log) return;
  const near = toEnd || log.scrollHeight - log.scrollTop - log.clientHeight < 160;
  log.textContent = '';
  for (const m of msgs) {
    if (m.role === 'me') { const r = el('div', 'row me'); const bb = el('div', 'bubble', m.text); if (m.files && m.files.length) bb.appendChild(el('div', 'files', '📎 ' + m.files.join(', '))); r.appendChild(bb); log.appendChild(r); continue; }
    const r = el('div', 'row bot'); const im = el('img'); im.src = '/img/dot.svg'; im.alt = ''; r.appendChild(im);
    const body = el('div', 'botbody');
    if (m.status === 'run' && m.steps && m.steps.length > 1) { const ul = el('ul', 'steps'); m.steps.slice(0, -1).slice(-4).forEach((s) => ul.appendChild(el('li', '', s))); body.appendChild(ul); }
    if (m.say) { const b = el('div', 'bubble'); b.innerHTML = rich(m.say); body.appendChild(b); }
    (m.cards || []).forEach((c) => { const n = c && typeof c === 'object' ? cardNode(c) : null; if (n) body.appendChild(n); });
    if (m.status === 'run') { const s = el('div', 'status'); s.appendChild(el('i', 'spin')); s.appendChild(el('span', '', m.note || t('thinking'))); const b = el('button', '', t('stop')); b.type = 'button'; b.onclick = () => stop(m.rid); s.appendChild(b); body.appendChild(s); }
    else if (m.status === 'err') body.appendChild(el('div', 'status err', m.note || t('sendFail')));
    if (m.warn) body.appendChild(el('div', 'status err', m.warn));
    r.appendChild(body); log.appendChild(r);
  }
  $('empty').hidden = msgs.length > 0;
  if (near) log.scrollTop = log.scrollHeight;
}

// ---------- 폰과 같은 메뉴: 대화 · 해줘 · 예약 ----------
let tab = 'chat';
function setTab(x) {
  tab = x;
  document.querySelectorAll('.tab').forEach((b) => b.classList.toggle('on', b.dataset.tab === x));
  show();
  if (x === 'dolist') { if (!doData) loadDo(); else renderDo(); }
  if (x === 'plans') loadPlans();
}
const late = new Set();   // 답이 오지 않은 자료
const gets = new Map();   // rid → 무엇을 달라고 했는지
function get(what) {
  if (!phone) return Promise.reject(new Error('no phone'));
  const rid = hex(crypto.getRandomValues(new Uint8Array(6)));
  gets.set(rid, what); late.delete(what);
  // 9초 안에 답이 없으면(폰이 꺼져 있거나 옛 버전) 그렇게 알려 준다
  setTimeout(() => { if (gets.delete(rid)) { late.add(what); renderDo(); renderPlans(); } }, 9000);
  return sendPhone({ t: 'get', what, rid, lang });
}
function onData(p) {
  if (gets.get(p.rid) !== p.what) return;   // 내가 달라고 한 것만 받는다
  gets.delete(p.rid); late.delete(p.what);
  if (p.what === 'history' && Array.isArray(p.items)) mergeHistory(p.items);
  else if (p.what === 'dolist' && Array.isArray(p.sections)) { doData = p.sections; doLang = lang; kvSet('dolist', { lang, sections: doData }).catch(() => {}); renderDo(); }
  else if (p.what === 'schedules' && Array.isArray(p.items)) { sch = p.items; renderPlans(); }
  else if (p.what === 'ledger' && Array.isArray(p.items)) { led = { on: !!p.on, items: p.items }; renderPlans(); }
}

// 대화 기록: 폰의 대화를 그대로 가져와 보여 준다(폰이 기준). 지금 돌고 있는 내 부탁만 뒤에 붙인다
let lastSync = 0;
function syncHistory(force) {
  if (!phone || (!force && Date.now() - lastSync < 20000)) return;
  lastSync = Date.now(); get('history').catch(() => {});
}
function mergeHistory(items) {
  const live = []; const liveText = new Set();
  for (let i = 0; i < msgs.length; i++) { const m = msgs[i]; if (m.role === 'bot' && m.status === 'run') { const q = msgs.find((x) => x.role === 'me' && x.rid === m.rid); if (q) { live.push(q); liveText.add(q.text); } live.push(m); } }
  const out = [];
  items.forEach((h, i) => {
    const text = String(h.text || '');
    if (h.role === 'me') { if (liveText.has(text) && i >= items.length - 4) return; out.push({ role: 'me', text, ts: h.ts }); }
    else if (text || (Array.isArray(h.cards) && h.cards.length)) out.push({ role: 'bot', rid: 'h' + h.ts + '_' + i, say: text, cards: Array.isArray(h.cards) ? h.cards : [], steps: [], status: 'done' });
  });
  msgs = out.concat(live); save(); render();
}

// 해줘 목록
let doData = null, doLang = '';
function loadDo() { renderDo(); get('dolist').catch(() => {}); }
function renderDo() {
  const body = $('doBody'); if (!body) return; body.textContent = '';
  if (!doData) { body.appendChild(el('div', 'none', late.has('dolist') ? t('noData') : phoneLive === false ? t('needPhone') : t('loading'))); return; }
  const q = ($('doSearch').value || '').trim().toLowerCase(); let n = 0;
  doData.forEach((s) => {
    const its = (s.items || []).filter((i) => !q || `${i.t} ${i.s} ${i.a}`.toLowerCase().includes(q));
    if (!its.length) return;
    body.appendChild(el('h2', '', s.title || ''));
    const g = el('div', 'dogrid');
    its.forEach((i) => { n++; const b = el('button', 'do'); b.type = 'button'; b.appendChild(el('span', 'e', i.e || '•')); const d = el('span'); d.appendChild(el('b', '', i.t || '')); if (i.s) d.appendChild(el('small', '', i.s)); b.appendChild(d);
      b.onclick = () => { setTab('chat'); const inp = $('input'); inp.value = i.a || i.t || ''; inp.dispatchEvent(new Event('input')); inp.focus(); }; g.appendChild(b); });
    body.appendChild(g);
  });
  if (!n) body.appendChild(el('div', 'none', t('noDo')));
}

// 예약 작업 · 예약 모드 장부(보기)
let sch = null, led = null;
function loadPlans() { renderPlans(); get('schedules').catch(() => {}); get('ledger').catch(() => {}); }
const pad = (n) => String(n).padStart(2, '0');
function renderPlans() {
  const sb = $('schBody'), lb = $('ledBody'); if (!sb || !lb) return; sb.textContent = ''; lb.textContent = '';
  const wait = (w) => el('div', 'none', late.has(w) ? t('noData') : phoneLive === false ? t('needPhone') : t('loading'));
  if (!sch) sb.appendChild(wait('schedules'));
  else if (!sch.length) sb.appendChild(el('div', 'none', t('noSch')));
  else sch.forEach((s) => {
    const li = el('div', 'li'); const d = new Date(Number(s.next) || 0);
    const w = el('div', 'when', s.next ? `${pad(d.getMonth() + 1)}.${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}` : ''); w.appendChild(el('small', '', t({ hourly: 'hourly', daily: 'daily', weekly: 'weekly' }[s.repeat] || 'once'))); li.appendChild(w);
    li.appendChild(el('div', 'what', s.prompt || ''));
    const b = el('button', 'mini', t('runNow')); b.type = 'button'; b.onclick = () => ask(s.prompt); li.appendChild(b);
    sb.appendChild(li);
  });
  if (!led) lb.appendChild(wait('ledger'));
  else {
    if (!led.on) lb.appendChild(el('div', 'none', t('ledOff')));
    if (!led.items.length) { if (led.on) lb.appendChild(el('div', 'none', t('noLed'))); }
    else led.items.forEach((o) => {
      const li = el('div', 'li' + (o.past ? ' past' : ''));
      const w = el('div', 'when', String(o.date || '').slice(5).replace('-', '.')); w.appendChild(el('small', '', o.time || '')); li.appendChild(w);
      const what = el('div', 'what', [o.name, o.menu, Number(o.people) > 0 ? o.people + t('people') : ''].filter(Boolean).join(' · '));
      const st = { ok: 'stConfirmed', confirmed: 'stConfirmed', req: 'stPending', pending: 'stPending', cancel: 'stCancelled', cancelled: 'stCancelled', canceled: 'stCancelled' }[String(o.status || '').toLowerCase()];
      what.appendChild(el('small', '', [o.number, st ? t(st) : o.status, o.note].filter(Boolean).join(' · '))); li.appendChild(what);
      lb.appendChild(li);
    });
  }
}

// 사진·파일 붙이기: 사진은 이 PC 에서 줄여서, 그 밖의 파일은 600KB 까지
let atts = [];
const bytesToB64 = (buf) => b64(new Uint8Array(buf));
async function shrink(file) {
  const bmp = await createImageBitmap(file);
  let q = 0.82, side = 1600, out = null;
  for (let i = 0; i < 4; i++) {
    const k = Math.min(1, side / Math.max(bmp.width, bmp.height));
    const c = document.createElement('canvas'); c.width = Math.max(1, Math.round(bmp.width * k)); c.height = Math.max(1, Math.round(bmp.height * k));
    const g = c.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, c.width, c.height); g.drawImage(bmp, 0, 0, c.width, c.height);
    out = await new Promise((r) => c.toBlob(r, 'image/jpeg', q));
    if (out && out.size <= 560000) break;
    side = Math.round(side * 0.75); q -= 0.08;
  }
  return out;
}
async function addFiles(list) {
  for (const f of list) {
    if (atts.length >= 3) { alert(t('maxFiles')); break; }
    try {
      if (/^image\//.test(f.type)) {
        const blob = await shrink(f); if (!blob || blob.size > 600000) { alert(t('tooBig')); continue; }
        atts.push({ name: (f.name || 'photo').replace(/\.[^.]+$/, '') + '.jpg', mime: 'image/jpeg', b64: bytesToB64(await blob.arrayBuffer()), url: URL.createObjectURL(blob) });
      } else {
        const mime = f.type === 'application/pdf' || /\.pdf$/i.test(f.name) ? 'application/pdf' : (f.type === 'text/csv' || /\.csv$/i.test(f.name)) ? 'text/csv' : (f.type === 'text/plain' || /\.txt$/i.test(f.name)) ? 'text/plain' : '';
        if (!mime) { alert(t('badType')); continue; }
        if (f.size > 600000) { alert(t('tooBig')); continue; }
        atts.push({ name: f.name || 'file', mime, b64: bytesToB64(await f.arrayBuffer()) });
      }
    } catch { alert(t('badType')); }
  }
  paintAtts();
}
function paintAtts() {
  const box = $('atts'); if (!box) return; box.textContent = ''; box.hidden = !atts.length;
  atts.forEach((a, i) => { const n = el('div', 'att'); if (a.url) { const im = el('img'); im.src = a.url; im.alt = ''; n.appendChild(im); } n.appendChild(el('span', '', a.name)); const x = el('button', '', '×'); x.type = 'button'; x.onclick = () => { atts.splice(i, 1); paintAtts(); }; n.appendChild(x); box.appendChild(n); });
}

// 말로 하기: 브라우저의 음성 받아쓰기(되는 브라우저에서만 단추가 보인다)
let rec = null;
function setupMic() {
  const SR = window.SpeechRecognition || window.webkitSpeechRecognition; const btn = $('mic'); if (!SR) return;
  btn.hidden = false;
  btn.onclick = () => {
    if (rec) { rec.stop(); return; }
    const r = new SR(); rec = r; const inp = $('input'); const base = inp.value ? inp.value.replace(/\s*$/, ' ') : '';
    r.lang = { ko: 'ko-KR', en: 'en-US', ja: 'ja-JP', 'zh-CN': 'zh-CN', 'zh-TW': 'zh-TW' }[lang] || 'ko-KR'; r.interimResults = true; r.continuous = false;
    r.onresult = (e) => { let s = ''; for (const x of e.results) s += x[0].transcript; inp.value = base + s; inp.dispatchEvent(new Event('input')); };
    r.onend = r.onerror = () => { rec = null; btn.classList.remove('rec'); inp.placeholder = t('placeholder'); inp.focus(); };
    btn.classList.add('rec'); inp.placeholder = t('listening');
    try { r.start(); } catch { rec = null; btn.classList.remove('rec'); }
  };
}

// ---------- 시작 ----------
async function boot() {
  lang = pickLang(); applyLang();
  $('lang').onchange = (e) => { lang = e.target.value; try { localStorage.setItem('lang', lang); } catch {} applyLang(); };
  const q = new URLSearchParams(location.search);
  if (/Android|iPhone|iPad/i.test(navigator.userAgent) && q.get('c')) {
    $('openApp').href = 'kimchidot://pc';   // 연결 값은 넘기지 않는다: 앱의 PC에서 쓰기 화면만 열고, 짝짓기는 그 화면의 QR 찍기로만
    show(); return;
  }
  $('unlink').onclick = () => unlink(false);
  $('clear').onclick = () => { if (confirm(t('clearAsk'))) { msgs = msgs.filter((m) => m.role === 'bot' && m.status === 'run'); msgs = []; save(); render(true); } };
  $('newqr').onclick = newInvite;
  document.querySelectorAll('.tab').forEach((b) => { b.onclick = () => setTab(b.dataset.tab); });
  $('doSearch').addEventListener('input', renderDo);
  $('plansReload').onclick = loadPlans;
  $('attach').onclick = () => $('file').click();
  $('file').onchange = (e) => { addFiles([...e.target.files]); e.target.value = ''; };
  const chat = $('chat');
  chat.addEventListener('dragover', (e) => { if (e.dataTransfer && [...e.dataTransfer.types].includes('Files')) { e.preventDefault(); chat.classList.add('drop'); } });
  chat.addEventListener('dragleave', () => chat.classList.remove('drop'));
  chat.addEventListener('drop', (e) => { chat.classList.remove('drop'); if (e.dataTransfer && e.dataTransfer.files.length) { e.preventDefault(); addFiles([...e.dataTransfer.files]); } });
  $('input').addEventListener('paste', (e) => { const fs = [...(e.clipboardData ? e.clipboardData.files : [])]; if (fs.length) { e.preventDefault(); addFiles(fs); } });
  setupMic();
  const input = $('input');
  const grow = () => { input.style.height = 'auto'; input.style.height = Math.min(input.scrollHeight, 160) + 'px'; };
  input.addEventListener('input', grow);
  input.addEventListener('keydown', (e) => { if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) { e.preventDefault(); $('form').requestSubmit(); } });
  $('form').addEventListener('submit', (e) => { e.preventDefault(); const v = input.value; input.value = ''; grow(); ask(v); });
  try {
    await ensureMe();
    phone = (await kvGet('phone')) || null;
    msgs = (await kvGet('msgs')) || [];
    const savedDo = await kvGet('dolist').catch(() => null); if (savedDo && savedDo.lang === lang && Array.isArray(savedDo.sections)) { doData = savedDo.sections; doLang = lang; }
    // 새로 고침으로 끊긴 진행 표시는 정리
    msgs.forEach((m) => { if (m.role === 'bot' && m.status === 'run') { m.status = m.say ? 'done' : 'err'; if (!m.say) m.note = t('timeout'); } });
    show();
    await connect();
    if (!phone) await newInvite();
  } catch (e) { $('qrmsg').textContent = t('qrFail'); }
}
boot();
})();
