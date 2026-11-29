package com.kekestudio.kimchi.services

/** 서비스 안내 하나: 택배 조회 — 운송장·주문내역에서 모아보기 */
object ParcelService : ServiceGuide {
    override val title = "택배"
    override val guide = """
[택배 조회 — 운송장·주문내역에서 모아보기]
- 운송장 번호가 있으면 parcel_track(carrier, number) → show_deliveries(status=지금 상태, arrive=마지막 단계 시각·위치, track=조회 주소)
- 택배사 공식 조회(비로그인): CJ대한통운 https://trace.cjlogistics.com/next/tracking.html?wblNo=N · 우체국 https://service.epost.go.kr/trace.RetrieveDomRigiTraceList.comm?sid1=N&displayHeader=N · 롯데 https://www.lotteglogis.com/mobile/reservation/tracking/linkView?InvNo=N · 로젠 https://www.ilogen.com/m/personal/trace/N
- 한진·경동·대신 등은 주소로 바로 조회가 안 된다 → parcel_track 이 네이버 검색 "택배사 운송장 번호"로 열고 화면 글자를 돌려준다(한진 공식 https://www.hanjin.com/kor/CMS/DeliveryMgr/WaybillSch.do?mCode=MN038 에 browser_type 으로 넣어도 됨)
- 번호가 없으면: 문자(sms_read)에서 "운송장"·"송장" 찾기 → 쿠팡·네이버페이 주문목록(delivery_orders)
- "조회된 정보가 없음/발송 준비중"이면 그대로 알려 준다(아직 집하 전일 수 있음). 받는 분 이름·주소·전화는 카드에 쓰지 않는다
- 반품·교환 접수는 사용자가 시킨 것만, 마지막 버튼 전에 확인(반품 신청 버튼은 막혀 있음)
    """.trimIndent()
}
