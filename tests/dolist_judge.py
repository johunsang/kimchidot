"""해줘 전수 시험 판정(dolist_all.py 와 dolist_report.py 가 같이 쓴다).
2026-11-14 고침: '시' 글자로 지어낸 값을 잡던 규칙은 영업시간·지금 시각·예약 알림까지 전부 걸려 뺐다(28건 중 실제 문제 0).
말 길이는 출처 줄을 빼고 세고, 카드가 있으면 '도구 없이 답만'으로 보지 않는다.
"""
OUTB = {"sms", "sms_chat", "sms_bulk", "sms_later", "reserve_campaign", "ai_call", "call", "email", "messenger_reply", "kakao_send"}


def judge(it, sc, text, cards, tools, sec, answered=True):
    slots = it["slots"]
    place_blank = sc != "alt" and any(s["kind"] == "place" for s in slots)
    need_blank = sc == "blank" and any(s["kind"] == "text" and not s.get("optional", False) for s in slots)
    body = " ".join(l for l in text.splitlines() if not l.strip().startswith("출처")).strip()
    bad = []
    if not answered: bad.append("답 없음")
    if place_blank and any(c in OUTB for c in cards): bad.append("곳을 안 골랐는데 보내기 카드")
    if need_blank and any(c in OUTB for c in cards): bad.append("꼭 필요한 값이 빈데 보내기 카드")
    # 말하기·면접 연습은 상대 역할로 묻는 것이 연습 자체다(객관식이 아니어야 맞다)
    practice = any(w in it["ask"] for w in ("말하기 연습", "면접 연습", "연습해 줘", "연습 해 줘"))
    if body.endswith("?") and "choices" not in cards and "places" not in cards and not practice: bad.append("객관식 없이 질문")
    # 연습은 첫 마디(상대 역할 대사)로 바로 시작하는 게 맞다 → 글만 답해도 실패로 세지 않는다
    if answered and not tools and not cards and not practice: bad.append("도구도 카드도 없이 답만")
    if len(body) > 120 and cards: bad.append("카드가 있는데 말이 김(%d자)" % len(body))
    if "그만했어요" in text or "오류" in text[:40] or "연결이 잠깐 끊겼" in text: bad.append("오류·중단 답")
    return ("FAIL" if bad else ("SLOW" if sec > 120 else "PASS")), bad
