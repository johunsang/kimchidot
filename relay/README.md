# kimchi-relay (relay.gimchi.app)

김치 앱끼리 친구 연결·우편함·영상전화 신호만 중계하는 Cloudflare Worker.
- 내용은 폰끼리 ECDH(P-256)+AES-GCM 으로 암호화해 보낸다. Worker 는 암호문만 잠깐 보관하고 읽지 못한다.
- 요청은 폰의 서명 키(ECDSA P-256)로 서명. 친구가 아닌 사람에게는 보낼 수 없다.
- 우편함은 받은 쪽이 가져가면(ack) 지운다. 7일 지난 것도 지운다.
- 영상전화: WebSocket 으로 SDP·ICE 신호만 전달, 영상은 폰끼리(WebRTC). TURN 은 Cloudflare Realtime TURN 키가 있으면 짧은 자격 증명을 발급.

배포: `npx wrangler deploy` (gimchi.app). 비밀: `TURN_KEY_ID`, `TURN_KEY_TOKEN`(선택).
