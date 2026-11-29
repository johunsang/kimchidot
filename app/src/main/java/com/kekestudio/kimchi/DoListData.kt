package com.kekestudio.kimchi

/**
 * 해줘 리스트 항목(피클 스킬 전부 + 김치 도구). 한 줄에 하나:
 *   # 한국어 분야 | English section
 *   이모지 | 한 줄 약속 | 설명 | 부탁 문장 | EN 약속 | EN 설명 | EN 부탁
 * 결제·발송·예약 확정·본인인증·비밀번호는 언제나 사용자가 한다(설명에 적는다). 가짜 사용 숫자는 넣지 않는다.
 */
object DoListData {
    data class Item(val emoji: String, val ko: String, val koSub: String, val koAsk: String, val en: String, val enSub: String, val enAsk: String, val key: String = "")
    data class Section(val ko: String, val en: String, val items: List<Item>)

    val SECTIONS: List<Section> by lazy { parse(RAW) }

    /** 앱 언어에 맞춘 목록. 중국어면 en 자리에 중국어(assets/dolist/zh-CN.txt·zh-TW.txt, 순서대로 같은 항목)를 넣는다.
     *  화면은 한국어가 아니면 en 자리를 쓰므로 중국어가 그대로 나온다 */
    fun localized(ctx: android.content.Context): List<Section> {
        val code = Lang.code(ctx)
        if (code == "ko") return SECTIONS
        // 한국에 사는 외국인(특히 중국인, 2026-11-15 사용자: "한국에서 사는 중국인들을 위한 서비스")용 묶음을 맨 앞에
        val life = foreign(ctx, code)
        if (!code.startsWith("zh")) return listOfNotNull(life) + SECTIONS
        val lines = runCatching { ctx.assets.open("dolist/$code.txt").bufferedReader().readLines() }.getOrNull() ?: return SECTIONS
        val heads = lines.filter { it.startsWith("#") }.map { it.drop(1).trim() }
        val rows = lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split("|") }.filter { it.size >= 4 }
        var n = 0
        return listOfNotNull(life) + SECTIONS.mapIndexed { si, sec ->
            Section(sec.ko, heads.getOrElse(si) { sec.en }, sec.items.map { it2 ->
                val r = rows.getOrNull(n++)
                if (r == null) it2 else it2.copy(en = r[1].trim(), enSub = r[2].trim(), enAsk = r[3].trim())
            })
        }
    }

    fun parse(raw: String): List<Section> {
        val out = mutableListOf<Section>(); var cur: Pair<String, String>? = null; val items = mutableListOf<Item>()
        fun flush() { cur?.let { out.add(Section(it.first, it.second, items.toList())) }; items.clear() }
        raw.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { l ->
            if (l.startsWith("#")) { flush(); val p = l.drop(1).split("|").map { it.trim() }; cur = p[0] to p.getOrElse(1) { p[0] } }
            else { val p = l.split("|").map { it.trim() }; if (p.size == 7) items.add(Item(p[0], p[1], p[2], p[3], p[4], p[5], p[6])) }
        }
        flush(); return out
    }

    /** assets/dolist/foreign.txt: 이모지|영어 3칸|간체 3칸|번체 3칸 */
    internal fun foreign(ctx: android.content.Context, code: String): Section? = runCatching {
        val lines = ctx.assets.open("dolist/foreign.txt").bufferedReader().readLines().filter { it.isNotBlank() }
        val h = lines.first().drop(1).split("|").map { it.trim() }
        val off = when (code) { "zh-CN" -> 4; "zh-TW" -> 7; else -> 1 }
        val items = lines.drop(1).map { it.split("|") }.filter { it.size >= 10 }.map { f ->
            Item(f[0], f[4], f[5], f[6], f[off], f[off + 1], f[off + 2], "life:" + f[3])
        }
        Section("한국 생활", h.getOrElse(if (code == "zh-CN") 1 else if (code == "zh-TW") 2 else 0) { h[0] }, items)
    }.getOrNull()

    private const val RAW = """
# 전화·문자 | Calls & texts
📞 | 가게·병원에 대신 전화해서 물어볼게요. | 영업시간, 예약 가능 여부, 재고처럼 전화로만 알 수 있는 걸 AI가 대신 묻고 통화 요약을 드려요. | 가게에 대신 전화해서 물어봐 줘 | I'll call a shop or clinic for you. | Hours, availability, stock: the AI asks by phone and sends a summary. | Call a place and ask for me
☎️ | 고객센터에 대신 전화해 드릴게요. | 요금제 변경, 해지, 문의처럼 고객센터에 할 말을 정리해 대신 통화하고 결과를 알려 드려요. | 고객센터에 대신 전화해 줘 | I'll call customer service for you. | Plan changes, cancellations, questions: I call and report back. | Call customer service for me
⏰ | 아침에 전화로 깨워 드릴게요. | 일어날 시간만 알려 주세요. 못 받으시면 조금 뒤 다시 걸어요. | 아침에 전화로 깨워 줘 | I'll wake you up with a call. | Tell me the time; I call again if you miss it. | Wake me up with a call
🙋 | 제 전화를 먼저 한번 받아 보세요. | 김치가 다른 사람에게 걸 때 어떻게 들리는지 지금 바로 들어 볼 수 있어요. | 나한테 시험 전화 걸어 줘 | Try a call from Kimchi. | Hear how Kimchi sounds when it calls someone. | Give me a test call
📨 | 걸려 온 전화를 대신 받아 메모해 드릴게요. | 바쁠 때 김치가 대신 받아 용건을 듣고 정리해 알려 드려요. | 바쁠 때 전화 대신 받아 줘 | I'll answer calls and take notes. | When you're busy, I pick up and summarize. | Answer my calls when I'm busy
✉️ | 여러 사람에게 문자를 한 번에 보내 드릴게요. | 보낼 사람과 내용을 알려 주시면 한 명씩 이름을 넣어 보내요. 보내기 전에 확인받아요. | 여러 사람에게 단체 문자 보내 줘 | I'll text a group at once. | Each message gets the person's name; you approve first. | Send a group text
🕗 | 정한 시간에 문자를 대신 보내 드릴게요. | 생일 축하, 약속 확인처럼 나중에 보낼 문자를 예약해 둬요. | 나중에 보낼 문자 예약해 줘 | I'll send a text later. | Birthday wishes and reminders, scheduled. | Schedule a text
🏥 | 병원에 문자로 물어볼게요. | 병원과 용건을 고르면 정중한 문자 초안을 만들어요. 보내기는 직접 눌러요. | 병원에 문자로 물어봐 줘 | I'll text a clinic for you. | Pick the clinic and what to ask; you tap send. | Text a clinic for me
🏪 | 가게에 문자로 물어볼게요. | 가게와 물어볼 것을 고르면 문자 초안을 만들어요. 보내기는 직접 눌러요. | 가게에 문자로 물어봐 줘 | I'll text a shop for you. | Pick the shop and the question; you tap send. | Text a shop for me
💬 | 문자 답장을 제 말투로 대신 해 드릴게요. | 정해 둔 사람과의 문자에 평소 말투로 답하고, 중요한 건 먼저 물어봐요. | 이 사람 문자 내 말투로 답해 줘 | I'll reply to texts in your style. | Important ones are checked with you first. | Reply to texts for me
🛡️ | 모르는 번호가 스팸인지 확인해 드릴게요. | 번호를 알려 주시면 스팸·사기 신고 내역을 찾아요. | 이 번호 스팸인지 확인해 줘 | I'll check if a number is spam. | Spam and scam reports looked up. | Is this number spam?
📇 | 연락처에서 사람을 찾아 드릴게요. | 이름 일부나 회사만 알아도 찾아서 바로 전화·문자할 수 있게 해요. | 연락처에서 사람 찾아 줘 | I'll find someone in your contacts. | Partial name or company is enough. | Find someone in my contacts
🗨️ | 단톡방에서 놓친 이야기를 요약해 드릴게요. | 카카오톡 알림으로 온 대화를 모아 중요한 것만 정리해요. | 단톡방 놓친 얘기 요약해 줘 | I'll summarize group chats you missed. | From KakaoTalk notifications, only what matters. | Summarize my group chats

# 한국 생활 필수 | Korea essentials
⛽ | 근처 가장 싼 주유소를 찾을게요. | 지금 있는 곳 근처 주유소를 가격순으로 보여 주고 길안내까지 열어요. | 근처 최저가 주유소 찾아 줘 | I'll find the cheapest gas nearby. | Lists nearby stations by price and opens directions. | Find the cheapest gas station nearby
🔌 | 근처 전기차 충전소 빈자리를 볼게요. | 가까운 충전소의 급속·완속과 지금 쓸 수 있는 자리를 보고 길안내를 열어요. | 근처 전기차 충전소 빈자리 찾아 줘 | I'll check EV chargers near you. | Shows fast and slow chargers that are free now and opens directions. | Find a free EV charger nearby
🚑 | 지금 받아 주는 응급실을 찾을게요. | 가까운 응급실의 남은 병상을 보고 전화와 길안내를 바로 열어요. 위급하면 119가 먼저예요. | 지금 갈 수 있는 응급실 찾아 줘 | I'll find an ER that can take you now. | Checks nearby emergency rooms and beds, then opens call and directions. Call 119 first if it is urgent. | Find an emergency room I can go to now
🛣️ | 고속도로 막히는 구간을 알려 줄게요. | 가는 길의 정체 구간과 걸리는 시간을 보고 덜 막히는 출발 시각을 알려요. | 고속도로 지금 막히는지 알려 줘 | I'll check highway traffic for your trip. | Shows jams and travel time on your route and suggests a better time to leave. | Check highway traffic on my route
🚄 | 명절 기차표 예매일을 챙길게요. | 설·추석 승차권 예매가 열리는 날과 시각을 찾아 전날과 10분 전에 알려요. | 명절 기차표 예매 열리는 날 챙겨 줘 | I'll catch holiday train ticket sales. | Finds when Lunar New Year or Chuseok tickets open and reminds you the day before and 10 minutes before. | Remind me when holiday train tickets open
💌 | 경조사비와 봉투 문구를 챙길게요. | 사이와 상황에 맞는 금액대와 봉투에 쓸 말을 알려 주고 낸 돈을 기록해요. | 축의금 얼마 내야 할지 알려 줘 | I'll help with gift money etiquette. | Suggests a fitting amount and what to write on the envelope for weddings and funerals, then logs it. | How much gift money should I give
🧾 | 연말정산에서 놓친 공제를 챙길게요. | 간소화 자료가 열리는 날을 알리고 월세·기부금·의료비처럼 따로 챙길 서류를 정리해요. | 연말정산 미리 챙겨 줘 | I'll prep your year-end tax settlement. | Reminds you when the simplified data opens and lists papers you must add yourself, like rent or donations. | Help me prepare year-end tax settlement
💰 | 잠자는 내 돈을 찾을게요. | 휴면예금·보험금·통신비·건강보험 환급금 조회 화면을 차례로 열어요. 본인인증은 직접 해요. | 숨은 내 돈 찾아 줘 | I'll look for money you forgot. | Opens the official pages for dormant accounts, unclaimed insurance, telecom and health-insurance refunds. You verify your identity. | Find my forgotten money
🚓 | 밀린 과태료·범칙금이 있는지 볼게요. | 교통 과태료·범칙금과 하이패스 미납 조회 화면을 열고 납부 기한을 알려요. 본인인증과 납부는 직접 해요. | 내 과태료 범칙금 확인해 줘 | I'll check unpaid traffic fines. | Opens the official pages for traffic fines and unpaid tolls and tracks the due date. You verify and pay. | Check my unpaid traffic fines
🚗 | 자동차 검사와 보험 만기를 챙길게요. | 검사 기한과 보험 만기일을 기억했다가 한 달 전에 알리고 예약·비교 화면을 열어요. | 자동차 검사랑 보험 만기 챙겨 줘 | I'll track car inspection and insurance. | Remembers both dates, reminds you a month ahead and opens booking and price comparison. | Track my car inspection and insurance dates
🪪 | 운전면허 갱신·여권 만료를 챙길게요. | 만료일을 기억했다가 미리 알리고 온라인 신청 화면을 열어요. | 운전면허 갱신이랑 여권 만료 챙겨 줘 | I'll track licence and passport expiry. | Remembers the dates, reminds you early and opens the online application pages. | Track my driver's licence and passport expiry
📄 | 등본·초본 같은 서류 발급을 도울게요. | 정부24에서 필요한 서류 신청 화면까지 열어요. 본인인증과 발급은 직접 해요. | 주민등록등본 발급 도와줘 | I'll help you get official papers. | Opens the right application page on the government portal. You verify your identity and issue it. | Help me get an official certificate
🏠 | 이사할 때 전입신고·확정일자를 챙길게요. | 이사 날짜에 맞춰 전입신고·확정일자·주소 한꺼번에 바꾸기·공과금 정산을 할 일로 만들고 화면을 열어요. | 이사 전입신고 확정일자 챙겨 줘 | I'll handle your move-in paperwork. | Builds a dated checklist for address registration, lease date stamp, address changes and utility settlement, and opens each page. | Help with move-in registration paperwork
✍️ | 맞춤법과 띄어쓰기를 고칠게요. | 글을 붙여 주면 틀린 곳과 고친 문장을 같이 보여 줘요. | 맞춤법 검사해 줘 | I'll fix Korean spelling and spacing. | Paste your text and I'll show what was wrong next to the corrected version. | Check my Korean spelling
💊 | 이 약 같이 먹어도 되는지 볼게요. | 약 이름이나 약 봉투 사진으로 성분·주의사항·같이 먹으면 안 되는 약을 찾아요. 진단은 하지 않아요. | 이 약 같이 먹어도 되는지 봐 줘 | I'll check if medicines mix safely. | Looks up ingredients, cautions and interactions from the name or a photo of the packet. No diagnosis. | Check if these medicines are safe together
📱 | 통신비 줄일 방법을 찾을게요. | 쓰는 요금제를 보고 선택약정 할인과 알뜰폰 요금제를 비교해 한 달 절약액을 알려요. | 통신비 줄일 방법 찾아 줘 | I'll cut your phone bill. | Compares your plan with contract discounts and budget carriers and shows the monthly saving. | Find ways to cut my phone bill
🚌 | 교통비 환급 카드를 골라 줄게요. | 한 달 대중교통 이용으로 K-패스와 기후동행카드 중 뭐가 이득인지 계산해요. | K패스랑 기후동행카드 뭐가 이득인지 계산해 줘 | I'll pick the best transit pass. | Calculates whether K-Pass or the Seoul Climate Card saves you more for your monthly rides. | Which transit pass saves me more
🏥 | 실손보험 청구를 도울게요. | 영수증·진료비 세부내역 사진을 정리하고 보험사 청구 화면을 열어요. 제출은 직접 해요. | 실손보험 청구 도와줘 | I'll help file a medical insurance claim. | Sorts your receipt photos, lists missing papers and opens the insurer's claim page. You submit. | Help me file a medical insurance claim
💉 | 아이 예방접종 날짜를 챙길게요. | 아이 생일로 다음 접종을 계산해 캘린더에 넣고 가까운 지정 병원을 찾아요. | 우리 아이 예방접종 챙겨 줘 | I'll track your child's vaccinations. | Works out the next shots from the birth date, adds them to your calendar and finds a nearby clinic. | Track my child's vaccinations
🪖 | 예비군·민방위 훈련 일정을 챙길게요. | 훈련 일정 조회 화면을 열고 날짜를 캘린더에 넣어 전날 알려요. | 예비군 민방위 훈련 일정 챙겨 줘 | I'll track reserve and civil-defence training. | Opens the official schedule page, adds your date to the calendar and reminds you the day before. | Track my reserve forces training
🧧 | 명절 준비를 챙길게요. | 선물·용돈·차례상 장보기 목록을 만들고 귀성길 출발 시각까지 정해요. | 설 추석 명절 준비 챙겨 줘 | I'll organize holiday preparations. | Builds lists for gifts, cash envelopes and holiday food shopping, and plans when to leave for the trip home. | Organize my Lunar New Year or Chuseok prep
⚖️ | 떼인 돈 받는 절차를 도울게요. | 내용증명부터 지급명령까지 순서를 정리하고 신청 화면을 열어요. 제출은 직접 해요. | 떼인 돈 받는 방법 도와줘 | I'll help recover money owed to you. | Lays out the steps from a formal notice to a court payment order and opens the filing page. You submit. | Help me recover money someone owes me
🏢 | 거래 전에 이 사업자가 믿을 만한지 볼게요. | 사업자번호로 휴업·폐업 여부와 체납·제재 이력을 확인해요. | 이 사업자 믿을 만한지 확인해 줘 | I'll vet a business before you deal. | Checks by business number whether it is active and has tax arrears or sanctions. | Check if this business is trustworthy
🅿️ | 근처 주차장을 찾을게요. | 가까운 공영·민영 주차장의 요금과 운영 시간을 보고 길안내를 열어요. | 근처 주차장 찾아 줘 | I'll find parking nearby. | Shows nearby public and private lots with fees and hours and opens directions. | Find parking nearby
# 메일·계정 | Mail & accounts
🧹 | 광고 메일을 한 번에 정리해 드릴게요. | 메일에 로그인해 두시면 광고·뉴스레터를 골라 지우고, 영수증과 금융 메일은 남겨요. | 광고 메일 정리해 줘 | I'll clean out promo mail. | Log in once; receipts and bank mail stay. | Clean up my promo emails
📥 | 중요한 메일만 골라 알려 드릴게요. | 답해야 할 메일, 마감이 있는 메일만 모아 요약해요. | 중요한 메일만 알려 줘 | I'll flag the emails that matter. | Ones that need a reply or have a deadline. | Show me important emails
✍️ | 메일 답장 초안을 써 드릴게요. | 받은 메일에 맞는 답장을 써 두고, 보내기는 직접 누르세요. | 이 메일 답장 써 줘 | I'll draft email replies. | You press send. | Draft a reply to this email
🧳 | 메일과 일정 속 예약 오류를 찾아 드릴게요. | 숙소·항공 날짜가 일정과 안 맞는 곳이 있는지 확인해요. | 내 예약 날짜 맞는지 확인해 줘 | I'll catch booking mistakes. | Hotel and flight dates checked against your calendar. | Check my bookings
🚪 | 안 쓰는 사이트 탈퇴를 도와 드릴게요. | 개인정보 포털에서 가입한 곳을 찾고, 오래 안 쓴 곳의 탈퇴 화면까지 열어요. 본인인증은 직접 해요. | 안 쓰는 사이트 탈퇴 도와줘 | I'll help you leave unused sites. | Find sign-ups and open the delete page; you verify. | Help me delete old accounts
💸 | 잊고 있던 구독을 찾아 해지·환불을 도와 드릴게요. | 결제 문자·메일에서 매달 나가는 구독을 찾고 해지 화면까지 열어요. | 잊고 있던 구독 찾아서 해지 도와줘 | I'll find forgotten subscriptions. | Then open the cancel or refund page. | Find and cancel my subscriptions
🔁 | 다른 AI가 알던 내 정보를 옮겨 드릴게요. | 다른 AI에 붙여 넣을 질문을 드리고, 나온 답을 주시면 기억할 것만 골라 저장해요. | 다른 AI에 있는 내 정보 옮겨 줘 | I'll import what another AI knew about you. | Paste its answer; I keep what's useful. | Import my info from another AI
🧠 | 저에 대해 기억해 둘 걸 저장해 드릴게요. | 취향, 신발 사이즈, 알레르기처럼 자주 쓰는 정보를 기억해 다음부터 알아서 써요. | 내 사이즈 기억해 줘 | I'll remember things about you. | Sizes, allergies, preferences, used automatically. | Remember my sizes

# 일정·알림 | Schedule & reminders
☀️ | 매일 아침 오늘 챙길 것을 알려 드릴게요. | 날씨·미세먼지·일정·할 일·공휴일을 아침마다 한 번에 정리해요. | 매일 아침 브리핑 해 줘 | I'll brief you every morning. | Weather, air, schedule, to-dos. | Brief me every morning
📰 | 관심 분야 뉴스만 골라 요약해 드릴게요. | 경제·IT·응원 팀처럼 분야를 알려 주시면 중요한 기사만 세 줄로 정리해요. | 매일 아침 관심 뉴스 요약해 줘 | I'll summarize news you care about. | Three lines per story, with links. | Summarize my news daily
📅 | 문자·캡처 속 일정을 캘린더에 넣어 드릴게요. | 예약 문자, 항공권 캡처, 청첩장 사진에서 날짜와 시간을 찾아 일정으로 넣어요. | 이 캡처 일정 캘린더에 넣어 줘 | I'll add dates from texts and screenshots. | Bookings, tickets and invitations become events. | Add this to my calendar
🗓️ | 오늘·이번 주 일정을 정리해 드릴게요. | 캘린더를 읽어 겹치는 일정과 빈 시간을 알려요. | 이번 주 일정 정리해 줘 | I'll sum up your week. | Overlaps and free time included. | What's on this week?
🔔 | 잊지 않게 정한 때에 알려 드릴게요. | 시간이나 장소를 정해 알림을 걸어 둬요. | 정한 시간에 할 일 알려 줘 | I'll remind you at the right time. | By time or place. | Remind me at a set time
✅ | 할 일을 모아 두고 챙겨 드릴게요. | 말하면 할 일에 넣고, 기한이 가까우면 먼저 알려요. | 할 일 추가해 줘 | I'll keep your to-do list. | Due-soon items come to you first. | Add a to-do
🌱 | 만들고 싶은 습관을 매일 챙겨 드릴게요. | 물 마시기, 운동, 독서처럼 목표를 정하면 정한 시간에 확인해요. | 매일 운동 습관 챙겨 줘 | I'll help you keep a habit. | Daily check-ins at your time. | Help me build a habit
🎯 | 목표를 세우고 진행을 기록해 드릴게요. | 다이어트, 시험 준비처럼 목표를 쪼개 매일 할 일로 만들어요. | 목표 세워 줘 | I'll plan and track a goal. | Broken into daily steps. | Set a goal
🔂 | 자주 하는 일을 루틴으로 묶어 드릴게요. | 출근 준비처럼 매번 하는 일을 버튼 하나로 돌려요. | 출근 루틴 만들어 줘 | I'll turn repeat tasks into a routine. | One tap runs them all. | Make a morning routine
🎂 | 가족·지인 기념일을 챙겨 드릴게요. | 생일·기념일을 기억해 며칠 전에 선물과 식당까지 미리 제안해요. | 가족 생일 챙겨 줘 | I'll keep track of birthdays. | With gift and restaurant ideas ahead. | Remind me of family birthdays
☂️ | 비 오기 전에 우산을 챙기라고 알려 드릴게요. | 출근 전 비·눈·미세먼지가 있으면 먼저 알려요. | 비 오면 아침에 알려 줘 | I'll tell you to take an umbrella. | Rain, snow or bad air before you leave. | Warn me if it rains

# 쇼핑 | Shopping
🏷️ | 사고 싶은 물건을 최저가로 찾아 드릴게요. | 쿠팡·네이버·다나와 등을 비교해 가장 싼 곳을 보여 드리고, 고르시면 주문 화면까지 열어요. 결제는 직접 해요. | 이 물건 최저가 찾아 줘 | I'll find the lowest price. | Coupang, Naver, Danawa compared; you pay. | Find the lowest price
🛒 | 쿠팡에서 물건을 찾아 장바구니에 담아 드릴게요. | 로그인해 두시면 찾고 담는 것까지 하고, 결제는 직접 눌러요. | 쿠팡에서 물건 찾아서 담아 줘 | I'll add items to your Coupang cart. | You check out. | Add something to my Coupang cart
🔄 | 지난번 산 걸 다시 주문해 드릴게요. | 주문 내역에서 찾아 같은 상품을 담아 둬요. | 지난번 산 물건 다시 주문해 줘 | I'll reorder what you bought before. | Found from your order history. | Reorder something I bought
📉 | 원하는 가격으로 떨어지면 알려 드릴게요. | 물건과 목표 가격을 알려 주시면 매일 가격을 보고 내려가면 바로 알려요. | 이 물건 가격 내려가면 알려 줘 | I'll watch a price for you. | Alert when it drops. | Tell me when the price drops
🥕 | 당근에서 좋은 매물을 찾아 드릴게요. | 찾는 물건과 가격을 알려 주시면 내 동네 매물을 모아 비교해요. | 당근에서 매물 찾아 줘 | I'll find good listings on Daangn. | Nearby listings, compared. | Search Daangn for me
👗 | 사진과 비슷한 옷을 찾아 드릴게요. | 마음에 드는 옷 사진을 올리시면 지그재그·에이블리 등에서 비슷한 옷을 모아요. | 이 사진이랑 비슷한 옷 찾아 줘 | I'll find clothes like your photo. | Zigzag, Ably and more. | Find clothes like this
👟 | 내 사이즈로 신발·옷을 찾아 드릴게요. | 기억해 둔 사이즈와 취향으로 맞는 것만 골라요. | 내 사이즈로 운동화 찾아 줘 | I'll shop in your size. | Using sizes I remember. | Find sneakers in my size
🧺 | 다이소몰에서 생활용품을 찾아 드릴게요. | 필요한 물건을 말하면 다이소몰에서 찾아 담아 둬요. | 다이소에서 물건 찾아 줘 | I'll find household items at Daiso. | Search and add to cart. | Find something at Daiso
🚚 | 택배가 어디쯤 왔는지 지켜봐 드릴게요. | 송장 번호나 주문 내역으로 출발·도착을 먼저 알려요. | 내 택배 어디쯤 왔는지 알려 줘 | I'll track your parcels. | Departure and arrival alerts. | Track my parcel
🍗 | 배달 메뉴와 가격을 비교해 드릴게요. | 먹고 싶은 걸 말하면 가게·배달비를 비교하고 주문 화면을 열어요. 결제는 직접 해요. | 배달 음식 비교해 줘 | I'll compare delivery options. | Shops and fees; you order. | Compare food delivery
🎁 | 남은 기프티콘을 정리하고 기한 전에 알려 드릴게요. | 기프티콘 사진을 모아 기한 순으로 정리해요. | 내 기프티콘 정리해 줘 | I'll organize your gift coupons. | Sorted by expiry, with reminders. | Organize my gift coupons
⭐ | 구매 후기 초안을 써 드릴게요. | 산 물건과 사진으로 후기 글을 써 두고, 등록은 확인 후 직접 해요. | 이 물건 후기 써 줘 | I'll draft a product review. | You post it. | Write a review draft
🎟️ | 출석 체크·이벤트 응모를 챙겨 드릴게요. | 매일 하는 적립 이벤트를 알려 드리고 응모 화면을 열어 둬요. | 오늘 출석 이벤트 챙겨 줘 | I'll keep up with daily check-in rewards. | Reminders and the entry page. | Daily check-in rewards

# 혜택·돈 | Benefits & money
🏛️ | 내가 받을 수 있는 정부 혜택을 찾아 드릴게요. | 정부24·보조금24에서 내 조건에 맞는 지원금·바우처·감면을 마감 순으로 정리해요. | 내가 받을 수 있는 정부 혜택 찾아 줘 | I'll find government benefits for you. | Grants and vouchers, by deadline. | Find benefits I can get
🧾 | 세금 신고 기한과 방법을 챙겨 드릴게요. | 홈택스 기한을 미리 알려 드리고 신고 순서를 안내해요. 전자서명은 직접 해요. | 이번 달 세금 신고 기한 알려 줘 | I'll keep track of tax deadlines. | Hometax steps; you sign. | Tax deadlines this month
💰 | 근로장려금·환급금을 확인해 드릴게요. | 받을 수 있는 장려금과 찾아가지 않은 환급금이 있는지 알아봐요. | 근로장려금 받을 수 있는지 확인해 줘 | I'll check refunds and tax credits. | Including unclaimed money. | Check my tax refund
💳 | 새는 구독과 고정 지출을 찾아 드릴게요. | 결제 문자와 고지서에서 매달 나가는 돈을 모아 보여 드려요. | 매달 나가는 돈 정리해 줘 | I'll find subscriptions and fixed costs. | From payment texts and bills. | List my monthly costs
📊 | 이번 달 어디에 얼마 썼는지 정리해 드릴게요. | 결제 문자로 분야별 지출을 모아 지난달과 비교해요. | 이번 달 지출 정리해 줘 | I'll sum up your spending. | By category, vs last month. | How much did I spend?
📸 | 영수증 사진으로 가계부를 써 드릴게요. | 사진을 올리면 날짜·금액·가게를 읽어 넣어요. | 이 영수증 정리해 줘 | I'll log receipts from photos. | Date, amount and store read for you. | Log this receipt
💐 | 경조사비를 기록해 드릴게요. | 누구에게 얼마 받고 냈는지 기억해 다음에 참고하게 해요. | 경조사비 기록해 줘 | I'll keep a gift-money ledger. | Who gave and got how much. | Record wedding gift money
📈 | 관심 종목과 코인 시세를 알려 드릴게요. | 종목을 정해 두면 크게 움직일 때 알려요. 투자 판단은 직접 해요. | 관심 종목 시세 알려 줘 | I'll watch stocks and coins. | Alerts on big moves. | Show my stocks
💱 | 환율을 알려 드리고 계산해 드릴게요. | 여행·해외 결제 전에 환율과 원화 금액을 바로 알려요. | 환율 알려 줘 | I'll check exchange rates. | And convert amounts. | Show exchange rates

📉 | 관심 종목이 크게 움직이면 알려 드릴게요. | 종목을 저장해 두면 하루 3% 넘게 오르내릴 때 바로 알리고 아침 브리핑에도 넣어요. | 관심 종목 크게 움직이면 알려 줘 | I'll alert you on big stock moves. | Over 3% in a day, plus the morning brief. | Alert me on big moves
🥇 | 금값·유가·코스피를 알려 드릴게요. | 금·유가·코스피·나스닥 같은 지수를 한 번에 보여 줘요. | 오늘 금값이랑 코스피 알려 줘 | I'll show gold, oil and indexes. | KOSPI, Nasdaq and more. | Gold price and KOSPI today
🪙 | 코인 시세와 코인 뉴스를 알려 드릴게요. | 비트코인 등 시세와 해외 코인 매체 소식을 모아요. | 비트코인 시세랑 뉴스 알려 줘 | I'll track crypto prices and news. | From exchanges and crypto media. | Bitcoin price and news
🛍️ | 인기 상품 가격 흐름을 알려 드릴게요. | 많이 찾는 상품의 최저가 기록을 보고 지금 사도 되는지 알려요. | 물건 가격 흐름 알려 줘 | I'll show price history for popular items. | Is now a good time to buy? | Show a price history
# 여행 | Travel
✈️ | 항공권 최저가를 찾아 드릴게요. | 가는 곳과 날짜를 알려 주시면 항공사와 예매 사이트를 비교해요. 예매는 직접 해요. | 항공권 최저가 찾아 줘 | I'll find the cheapest flights. | Airlines and booking sites compared. | Find cheapest flights
🛫 | 비행기 편이 제시간에 뜨는지 지켜봐 드릴게요. | 편명을 알려 주시면 지연·게이트를 확인하고 출발 당일 먼저 알려요. | 내 비행기 지연되는지 봐 줘 | I'll watch your flight. | Delays and gates on the day. | Watch my flight
🌍 | 지금 하늘의 비행기를 지도로 보여 드릴게요. | 편명이나 지역으로 비행기 위치를 세계 지도에 보여 줘요. | 지금 내 위를 나는 비행기 보여 줘 | I'll show planes on a live map. | By flight or area. | Show planes overhead
🏨 | 숙소를 찾아 비교해 드릴게요. | 지역·날짜·예산으로 숙소를 모아 비교하고 예약 화면을 열어요. | 숙소 찾아 줘 | I'll find and compare stays. | You book. | Find a place to stay
⚠️ | 가려는 나라의 여행 경보를 알려 드릴게요. | 외교부 여행 경보와 주의 사항을 정리해요. | 여행 갈 나라 경보 알려 줘 | I'll check travel warnings. | Official advisories. | Travel warnings for my trip
🛄 | 공항 가는 길과 붐비는 시간을 알려 드릴게요. | 공항버스·주차·출국장 혼잡을 확인해요. | 공항 출국장 혼잡 알려 줘 | I'll help with airport trips. | Buses, parking, crowds. | Is the airport busy?
🗺️ | 여행 일정을 짜 드릴게요. | 날짜·인원·취향을 알려 주시면 동선에 맞춰 하루씩 짜요. | 여행 일정 짜 줘 | I'll plan your trip. | Day by day, by route. | Plan a trip
🎪 | 이번 주말 갈 만한 곳을 찾아 드릴게요. | 가까운 축제·전시·팝업을 날짜순으로 골라요. | 이번 주말 갈 만한 곳 찾아 줘 | I'll find places to go this weekend. | Festivals, shows and pop-ups. | What to do this weekend
🏯 | 예약이 빨리 차는 곳의 오픈 날을 알려 드릴게요. | 궁 야간 개장, 휴양림처럼 예약이 열리는 날에 맞춰 먼저 알려요. | 예약 열리는 날 알려 줘 | I'll tell you when hard bookings open. | Palace night tours, forest cabins. | Alert me when bookings open

🅿️ | 인천공항 주차 남은 자리를 알려 드릴게요. | 터미널별 주차장 빈자리와 출국장 대기 시간을 지금 기준으로 보여 줘요. | 공항 주차 자리 남았는지 봐 줘 | I'll check Incheon Airport parking. | Free spaces and departure wait times. | Is there airport parking?
🚐 | 공항 리무진·공항버스를 찾아 드릴게요. | 사는 곳에서 인천공항 가는 리무진 노선과 시간표를 찾아요. | 공항버스 시간표 알려 줘 | I'll find airport limousine buses. | Routes and times to Incheon. | Airport bus times
💴 | 공항 환전소와 환율을 알려 드릴게요. | 인천공항 터미널별 환전소 위치와 운영 시간을 찾아요. | 공항 환전소 찾아 줘 | I'll find airport money exchange. | Locations and hours by terminal. | Find a money exchange at the airport
🏞️ | 가 볼 만한 관광지·맛집·쇼핑을 찾아 드릴게요. | 한국관광공사 정보로 지역별 관광지·음식점·쇼핑·숙박을 거리순으로 모아요. | 가 볼 만한 곳 찾아 줘 | I'll find sights, food and shopping. | Official tourism data, nearest first. | Find places to visit
💹 | 인천발 항공권 가격 흐름을 알려 드릴게요. | 자주 가는 노선의 최저가 기록을 보고 언제 사면 좋을지 알려요. | 항공권 가격 흐름 알려 줘 | I'll show flight price trends. | For routes from Incheon. | Flight price trend
# 예약·이동 | Booking & getting around
🍽️ | 식당을 찾아서 예약까지 도와 드릴게요. | 지역·인원·시간을 알려 주시면 갈 만한 곳을 고르고 예약 화면을 열어요. 확정은 직접 해요. | 식당 예약해 줘 | I'll find a restaurant and help you book. | You confirm. | Book a table
💈 | 미용실·네일 예약을 도와 드릴게요. | 원하는 날과 시간을 알려 주시면 빈 시간을 찾아 예약 화면을 열어요. | 미용실 예약해 줘 | I'll book a salon. | Free slots found for you. | Book a haircut
🚄 | 기차 시간표를 찾아 예매 화면까지 열어 드릴게요. | 출발·도착·날짜만 알려 주세요. 매진이면 취소표를 지켜봐요. | 기차표 찾아 줘 | I'll find trains. | Sold out? I watch for cancellations. | Find a train
🚌 | 고속·시외버스를 찾아 예매를 도와 드릴게요. | 티머니·코버스 시간표와 남은 좌석을 찾아요. | 고속버스 시간표 찾아 줘 | I'll find intercity buses. | T-money and Kobus. | Find an intercity bus
🧭 | 가장 빠른 길을 찾아 드릴게요. | 환승·출구까지 알려 드리고, 집·회사를 저장해 두면 바로 찾아요. | 회사까지 가장 빠른 길 알려 줘 | I'll find the fastest route. | Transfers and exits included. | Fastest way to work
🚏 | 버스가 언제 오는지 알려 드릴게요. | 정류장 이름이나 버스 번호로 도착 시간을 찾아요. | 우리 집 앞 버스 언제 와 | I'll tell you when the bus comes. | By stop or bus number. | When is my bus coming?
🎬 | 영화 시간표를 찾아 예매를 도와 드릴게요. | 보고 싶은 영화와 극장을 알려 주시면 시간표를 찾고 예매 화면을 열어요. | 영화 시간표 찾아 줘 | I'll find movie times. | Then open the booking page. | Movie times
📍 | 근처 가 볼 만한 곳을 찾아 지도에 보여 드릴게요. | 카페·맛집·주차장처럼 찾는 곳을 지도로 모아 보여 줘요. | 근처 조용한 카페 찾아 줘 | I'll find places nearby on a map. | Cafes, food, parking. | Find a quiet cafe nearby

# 집·생활 | Home & life
🏠 | 원하는 조건의 집과 실거래가를 찾아 드릴게요. | 지역·예산을 알려 주시면 실거래가와 매물을 정리하고 전세 위험도 함께 봐요. | 아파트 실거래가 알려 줘 | I'll find homes and real prices. | With lease-risk checks. | Home prices
♻️ | 분리수거 날을 알려 드릴게요. | 사는 곳을 알려 주시면 버리는 날에 맞춰 알려요. | 분리수거 날 알려 줘 | I'll remind you of recycling days. | For your area. | Remind me of recycling day
📣 | 우리 동네 소식을 알려 드릴게요. | 새로 생긴 가게, 무료 행사, 공사·통제처럼 내 생활에 닿는 소식만 골라요. | 우리 동네 소식 알려 줘 | I'll share local news. | New shops, free events, road work. | What's new in my area?
🌤️ | 날씨와 미세먼지를 알려 드릴게요. | 지금 있는 곳 기준으로 오늘·내일 날씨와 공기를 알려요. | 오늘 날씨 어때 | I'll check weather and air. | For where you are. | How's the weather today?
📆 | 공휴일과 연휴를 미리 알려 드릴게요. | 다음 연휴가 언제인지, 휴가를 붙이면 며칠 쉬는지 계산해요. | 다음 연휴 언제야 | I'll tell you about holidays. | And how to make long weekends. | When is the next holiday?
🍱 | 오늘 뭐 먹을지 골라 드릴게요. | 취향과 날씨를 보고 메뉴와 가까운 가게를 추천해요. | 오늘 점심 뭐 먹지 | I'll pick what to eat. | By taste and weather. | What should I eat for lunch?
🏫 | 아이 학교 급식과 학사 일정을 알려 드릴게요. | 학교 이름을 알려 주시면 급식·방학·시험 일정을 정리해요. | 우리 아이 학교 급식 알려 줘 | I'll check school meals and calendar. | Lunch menus and holidays. | What's for school lunch?

🏢 | LH 분양·임대 공고를 골라 알려 드릴게요. | 사는 지역을 알려 주시면 지금 접수 중인 LH 공고만 마감일과 함께 정리해요. | LH 임대 공고 알려 줘 | I'll find LH housing notices. | Open ones only, with deadlines. | LH rental notices
🗞️ | 지금 주요 뉴스를 알려 드릴게요. | 주요·경제·사회·연예·스포츠 헤드라인을 바로 정리해요. | 지금 주요 뉴스 알려 줘 | I'll give you the top headlines. | Across topics, right now. | Top news now
# 건강 | Health
🏥 | 지금 갈 수 있는 병원을 찾아 드릴게요. | 증상과 위치로 지금 문 연 병원과 응급실을 찾아요. | 지금 문 연 병원 찾아 줘 | I'll find clinics open now. | And ERs nearby. | Find a clinic open now
💊 | 문 연 약국과 약 정보를 알려 드릴게요. | 가까운 약국과 먹는 약의 효능·주의 사항을 찾아요. | 지금 문 연 약국 찾아 줘 | I'll find pharmacies and drug info. | Open now, plus side effects. | Find a pharmacy open now
🦷 | 올해 안 받으면 사라지는 검진을 챙겨 드릴게요. | 건강검진·스케일링처럼 해마다 받는 것을 기한 전에 알려 예약을 도와요. | 올해 건강검진 챙겨 줘 | I'll remind you of yearly checkups. | Before they expire. | Remind me of my checkup
😷 | 공기 나쁜 날 미리 알려 드릴게요. | 미세먼지·황사가 심한 날 아침에 먼저 알려요. | 미세먼지 나쁘면 알려 줘 | I'll warn you about bad air. | In the morning. | Warn me about fine dust

# 일·공부 | Work & study
📝 | 보고서·기획서를 써 드릴게요. | 주제와 자료를 주시면 목차부터 초안까지 써서 저장해 둬요. | 이 주제로 보고서 써 줘 | I'll write reports and plans. | Outline to draft. | Write a report
🎙️ | 회의를 녹음해 회의록을 만들어 드릴게요. | 말한 사람별로 받아쓰고 요약·결정·할 일을 정리해 보관함과 노션에 넣어요. | 회의 녹음 시작해 줘 | I'll record meetings and write notes. | By speaker, to Notion. | Record a meeting
🗒️ | 노션에 정리해 드릴게요. | 회의 메모·할 일을 노션 페이지에 정리해 넣어요. | 오늘 회의 내용 노션에 정리해 줘 | I'll organize notes in Notion. | Meetings and to-dos. | Put this in Notion
🖊️ | 블로그 글을 써 드릴게요. | 사진과 주제로 내 말투에 맞춘 글을 써서 편집기에 넣고, 발행은 직접 해요. | 이 사진으로 블로그 글 써 줘 | I'll write a blog post. | In your voice; you publish. | Write a blog post
▶️ | 유튜브 영상을 요약해 드릴게요. | 영상 주소를 주시면 자막을 읽어 핵심만 정리해요. | 이 유튜브 영상 요약해 줘 | I'll summarize YouTube videos. | From captions. | Summarize this video
🌐 | 웹 페이지를 읽고 요약해 드릴게요. | 긴 기사나 문서를 핵심만 정리하고 궁금한 걸 답해요. | 이 기사 요약해 줘 | I'll summarize web pages. | And answer questions. | Summarize this article
🔎 | 궁금한 걸 찾아 정리해 드릴게요. | 여러 곳을 찾아보고 출처와 함께 정리해요. | 이거 조사해서 정리해 줘 | I'll research for you. | With sources. | Research this for me
🗣️ | 외국어 회화 연습을 같이 해 드릴게요. | 면접·여행·회의처럼 상황을 정하면 대화로 연습하고 고칠 표현을 정리해요. | 면접 연습 같이 해 줘 | I'll practice a language with you. | Role-play and corrections. | Practice an interview
🌏 | 번역해서 대신 써 드릴게요. | 외국어 메일·문자를 번역하고 답장도 그 언어로 써요. | 이 문자 번역해 줘 | I'll translate and write for you. | Replies in that language too. | Translate this message

# 즐길 거리 | Fun
📱 | 유튜브 쇼츠를 계속 틀어 드릴게요. | 쇼츠를 열고 한 편이 끝나면 다음 편으로 알아서 넘겨요. | 유튜브 쇼츠 계속 틀어 줘 | I'll keep YouTube Shorts playing. | Auto-advances to the next one. | Keep Shorts playing
🍿 | 볼 만한 영화·드라마와 볼 수 있는 OTT를 찾아 드릴게요. | 취향에 맞춰 추천하고 넷플릭스·티빙·쿠팡플레이 등 어디서 볼 수 있는지 알려요. | 주말에 볼 영화 추천해 줘 | I'll recommend shows and where to watch. | Across Korean OTT services. | What should I watch?
🆕 | 보는 작품의 새 시즌을 알려 드릴게요. | 즐겨 보는 드라마의 새 시즌·신작이 나오면 먼저 알려요. | 새 시즌 나오면 알려 줘 | I'll tell you about new seasons. | For shows you follow. | Tell me about new seasons
🎤 | 좋아하는 가수 일정과 티켓 오픈을 알려 드릴게요. | 공연·방송·티켓 오픈 전에 먼저 알려요. 예매는 직접 해요. | 좋아하는 가수 일정 알려 줘 | I'll track your favorite artist. | Shows and ticket openings. | Track my favorite artist
⚽ | 응원하는 팀 경기와 결과를 알려 드릴게요. | 경기 일정과 점수를 챙겨요. | 응원하는 팀 경기 알려 줘 | I'll follow your team. | Fixtures and scores. | Follow my team
🔮 | 오늘의 심리테스트·타로·운세를 봐 드릴게요. | 심리테스트는 매일 새로, 타로는 질문에 맞춰, 운세는 생년월일로 봐요. | 오늘 운세 봐 줘 | I'll do a quiz, tarot or fortune. | Just for fun. | Read my fortune today
📷 | 인스타 팔로워를 정리해 드릴게요. | 인스타그램 공식 내보내기 파일을 주시면 맞팔 안 하는 계정과 변화를 정리해요. | 인스타 맞팔 정리해 줘 | I'll sort your Instagram followers. | From the official export file. | Check my Instagram followers
⬇️ | 영상을 저장해 드릴게요. | 영상 주소를 주시면 폰에 저장해요. 권리가 있는 영상만 받으세요. | 이 영상 저장해 줘 | I'll save a video to your phone. | Only videos you have rights to. | Save this video
🏆 | 실시간 경기 점수와 리그 순위를 보여 드릴게요. | EPL·챔스·K리그·KBO·MLB·NBA 점수와 순위표를 바로 봐요. | 리그 순위 보여 줘 | I'll show live scores and standings. | EPL, K League, KBO, MLB, NBA and more. | League standings
🎞️ | 요즘 극장 흥행작과 평점을 알려 드릴게요. | 박스오피스 순위와 IMDb·로튼토마토 점수를 함께 보여 줘요. | 요즘 박스오피스 알려 줘 | I'll show the box office and ratings. | IMDb and Rotten Tomatoes too. | What's top at the box office?
📺 | OTT별 인기 순위를 알려 드릴게요. | 넷플릭스·티빙 등 지금 많이 보는 작품과 새로 나온 작품을 정리해요. | OTT 인기 순위 알려 줘 | I'll show what's trending on OTT. | Top 10 and new arrivals. | Streaming top 10
💿 | 가수 새 앨범과 음악방송 출연을 알려 드릴게요. | 좋아하는 가수의 새 앨범·공연·음방 라인업 기사를 모아요. | 이번 주 음악방송 라인업 알려 줘 | I'll track new albums and music shows. | Albums, concerts and lineups. | Music show lineup this week
# 혜택·포인트 | Perks & points
🎁 | 조건 맞는 무료 체험단만 골라 신청할게요. | 쇼핑몰·선물하기 체험단 모집을 모아 내 조건에 맞는 것만 신청하고, 뽑히면 후기 마감을 챙겨요. | 나한테 맞는 체험단 찾아서 신청해 줘 | I'll apply to free product trials that fit you. | Collects open trials, applies to matching ones and tracks review deadlines. | Find and apply to product trials for me
💳 | 사라질 포인트·마일리지를 먼저 챙길게요. | 흩어진 포인트를 찾아 소멸 전에 쓰거나 모으는 방법을 정리하고, 기한 전에 알려요. | 사라질 포인트랑 마일리지 챙겨 줘 | I'll save points and miles before they expire. | Finds scattered points and reminds you before they vanish. | Save my expiring points and miles
✈️ | 빠진 비행 마일리지를 채울게요. | 지난 탑승 기록에서 적립 안 된 비행을 찾아 사후적립 신청 화면까지 준비해요. | 안 쌓인 비행 마일리지 사후적립해 줘 | I'll claim missing flight miles. | Finds unrecorded flights and prepares the retro-claim form. | Claim my missing flight miles
🎭 | 받을 수 있는 문화·에너지 지원을 찾을게요. | 나이·소득·지역 조건으로 문화누리카드·에너지바우처처럼 해당하는 걸 찾아 신청 화면을 열어요. | 내가 받을 문화 에너지 지원 찾아 줘 | I'll find culture and energy vouchers you qualify for. | Checks your conditions and opens the application page. | Find culture and energy support for me
⭐ | 놓친 한달사용 후기를 찾아 포인트를 챙길게요. | 한달사용 후기 기간이 남은 주문을 찾아 초안을 쓰고, 확인받고 올려요. | 놓친 한달사용 후기 찾아서 써 줘 | I'll write the one-month reviews you missed. | Finds eligible orders, drafts reviews and posts after you approve. | Write my missed one-month reviews
# 여행 준비 | Trip prep
📍 | 저장해 둔 가 볼 곳을 지도로 정리할게요. | 인스타 저장·캡처·링크 속 가게를 찾아 지역별 목록으로 만들고 지도 링크로 묶어요. | 저장해 둔 가 볼 곳 지도로 정리해 줘 | I'll turn saved spots into a map list. | Finds places from saves, screenshots or links and groups them by area. | Put my saved places on a map
💺 | 체크인 열리면 좋은 자리를 먼저 챙길게요. | 항공편을 지켜보다 온라인 체크인이 열리면 알리고 좌석 화면을 열어요. 지연·결항도 지켜봐요. | 내 비행기 체크인 열리면 좋은 자리 챙겨 줘 | I'll grab a good seat when check-in opens. | Watches your flight, alerts at check-in and tracks delays. | Get me a good seat at check-in
🎫 | 마일리지로 탈 수 있는 날짜를 찾을게요. | 원하는 노선의 마일리지 좌석이 남은 날을 찾아 표로 정리해요. | 마일리지 보너스 좌석 남은 날 찾아 줘 | I'll find dates with award seats. | Lists days with mileage seats on your route. | Find award seats for me
🧳 | 여행 계획부터 준비물까지 챙길게요. | 일정·숙소·이동·준비물 목록을 만들고, 이미 정한 건 빼고 나머지만 채워요. | 여행 계획 짜고 준비 도와줘 | I'll plan your trip and prep list. | Builds the itinerary and fills only what's missing. | Plan my trip
🚗 | 렌터카를 원하는 시간에 찾을게요. | 날짜·장소로 가격을 비교하고 예약 화면까지 열어요. 결제는 직접 해요. | 렌터카 원하는 시간에 예약 도와줘 | I'll find a rental car for your time. | Compares prices and opens the booking page. | Help me book a rental car
⏰ | 늦지 않게 출발 시각을 계산할게요. | 도착할 시각과 장소로 교통을 보고 출발 시각을 정해 알림을 걸어요. | 늦지 않게 언제 출발해야 하는지 알려 줘 | I'll tell you when to leave. | Checks transit and sets a leave-now alarm. | When should I leave
💸 | 지연·결항 보상 청구를 도울게요. | 항공편 기록으로 받을 수 있는 보상을 계산하고 항공사 청구 양식을 채워 둬요. | 비행기 지연 보상 청구 도와줘 | I'll help claim delay compensation. | Calculates what you're owed and fills the claim form. | Help claim flight delay compensation
🇺🇸 | 미국 ESTA를 공식 사이트로 신청할게요. | 대행 수수료 없이 공식 사이트를 열고 필요한 정보를 미리 정리해요. | 미국 ESTA 공식 사이트로 신청 도와줘 | I'll help with ESTA on the official site. | No agency fee: opens the official site and prepares answers. | Help me apply for ESTA
🐾 | 반려동물 해외 동반 준비를 챙길게요. | 나라별 검역 서류와 항공사 동반 규정을 정리해 일정에 넣어요. | 반려동물이랑 해외 가는 준비 챙겨 줘 | I'll prep your pet's trip abroad. | Lists quarantine papers and airline rules on a timeline. | Prep my pet's trip abroad
🏨 | 예약한 숙소에 요청 사항을 전할게요. | 체크인 시간·추가 요청을 정리해 문자나 메일 초안을 만들어요. | 예약한 숙소에 요청 사항 전해 줘 | I'll send requests to your hotel. | Drafts the message about check-in or extras. | Send requests to my hotel
💐 | 경조사 가는 길과 화환을 챙길게요. | 장소까지 가는 길·숙소·화환 주문 화면을 한 번에 준비해요. | 결혼식 장례식 가는 길이랑 화환 챙겨 줘 | I'll handle route and flowers for an event. | Prepares directions, stay and flower order. | Handle the route and flowers for an event
# 즐길 거리 | Fun
🔮 | 오늘의 운세·타로·심리테스트를 봐 줄게요. | 고르면 바로 풀어 줘요. 운세는 생년월일로 봐요. | 오늘의 운세 타로 심리테스트 봐 줘 | I'll read today's fortune, tarot or a quiz. | Pick one and get it right away. | Read my fortune or tarot
🐕 | 갈 곳의 자리·주차·반려견 동반을 확인할게요. | 가게 정보로 확인하고, 모르면 전화로 물어볼 준비를 해요. | 가려는 곳 주차랑 반려견 되는지 확인해 줘 | I'll check parking and pets at a place. | Checks listing info or prepares a call. | Check parking and pets for a place
🎪 | 팝업스토어 예약 열리는 시각을 챙길게요. | 예약 오픈 시각을 찾아 알림을 걸고 현장 대기 상황도 확인해요. | 팝업스토어 예약 열리면 챙겨 줘 | I'll catch a pop-up's booking time. | Finds the open time and checks the queue. | Catch the pop-up booking for me
⛺ | 국립공원 야영장 빈자리를 지켜볼게요. | 원하는 날 빈자리를 지켜보다 나오면 바로 알리고 예약 화면을 열어요. | 국립공원 야영장 빈자리 나오면 알려 줘 | I'll watch for campsite openings. | Alerts you when a canceled spot opens. | Watch for campsite openings
🎟️ | 산 복권 당첨을 확인할게요. | 추첨이 끝나면 번호를 맞춰 보고 결과를 알려요. | 내 복권 당첨됐는지 확인해 줘 | I'll check your lottery ticket. | Matches numbers after the draw. | Check my lottery ticket
🖊️ | 팬사인회 응모 마감과 발표를 챙길게요. | 판매처별 마감·발표일을 모아 캘린더에 넣고 하루 전에 알려요. | 팬사인회 응모 마감 챙겨 줘 | I'll track fan-sign entry deadlines. | Collects deadlines and results dates into your calendar. | Track fan-sign deadlines
🎨 | 말로 설명하면 그림을 만들게요. | 원하는 그림을 만들거나 사진을 고쳐요. GPT·제미나이 중 연결된 걸로 그려요. | 그림 만들어 줘 | I'll make an image from your words. | Creates or edits images with GPT or Gemini. | Make an image
💇 | 꽉 찬 식당·미용실 빈자리를 지켜볼게요. | 원하는 시간대 빈자리를 지켜보다 나오면 바로 알려요. | 꽉 찬 식당 빈자리 나오면 알려 줘 | I'll watch for same-day openings. | Alerts you when a full place frees up. | Watch for a free table
⛳ | 골프 티타임을 찾을게요. | 원하는 날·지역의 티타임과 가격을 비교해 예약 화면을 열어요. | 골프 티타임 찾아 줘 | I'll find golf tee times. | Compares times and prices, then opens booking. | Find golf tee times
⛷️ | 스키장·숙소·렌탈·강습을 한 번에 챙길게요. | 가까운 스키장과 숙소·렌탈·강습 가격을 비교해 일정으로 묶어요. | 스키장 여행 챙겨 줘 | I'll plan a ski trip. | Compares resorts, stays, rentals and lessons. | Plan my ski trip
🍿 | 취향에 맞는 작품과 볼 곳을 찾을게요. | 넷플릭스·티빙 등 어디서 볼 수 있는지와 대여 가격까지 찾아요. | 내 취향 영화 드라마 추천하고 어디서 보는지 알려 줘 | I'll recommend shows and where to watch. | Finds where it streams and rental prices. | Recommend shows and where to watch
🎬 | 좋은 자리로 영화 예매를 도울게요. | 시간표와 남은 좌석을 보고 가운데 자리를 골라 예매 화면을 열어요. | 영화 좋은 자리로 예매해 줘 | I'll get good movie seats. | Picks central seats and opens booking. | Book good movie seats
# 가족·지인 | Family & friends
☎️ | 부모님께 안부 전화를 드릴게요. | 대신 걸어 안부를 묻고 내용을 정리해 드려요. | 부모님께 안부 전화 걸어 줘 | I'll call your parents to check in. | Calls, asks how they are and sums it up. | Call my parents to check in
💌 | 고맙다·사랑한다는 말을 대신 전할게요. | 하고 싶은 말을 다듬어 문자나 전화로 전해요. | 고맙다는 말 대신 전해 줘 | I'll pass on a heartfelt message. | Polishes your words and sends by text or call. | Pass on a thank-you
📆 | 만나고 싶은 사람과 약속을 잡을게요. | 내 일정의 빈 시간을 골라 상대에게 물어볼 문자를 준비해요. | 친구랑 약속 잡아 줘 | I'll set up a meetup. | Picks free slots and drafts the ask. | Set up a meetup
📵 | 놓친 전화에 다시 걸어 용건을 물어볼게요. | 회의 중 놓친 번호에 대신 걸어 용건을 받아 정리해요. | 놓친 전화 다시 걸어서 용건 물어봐 줘 | I'll call back missed calls for you. | Asks what it was about and sums it up. | Call back my missed call
🧒 | 아이와 갈 체험을 찾아 예약을 도울게요. | 나이·지역에 맞는 체험·키즈 프로그램을 찾아 예약 화면을 열어요. | 아이랑 갈 체험 찾아 줘 | I'll find kids' activities. | Finds age-fit programs and opens booking. | Find activities for my kid
💍 | 예식장부터 신혼여행까지 챙길게요. | 할 일을 날짜순으로 만들고 견적 비교·예약 일정을 챙겨요. | 결혼 준비 챙겨 줘 | I'll organize wedding prep. | Builds a dated checklist and tracks quotes. | Organize my wedding prep
🌙 | 음력 생일을 해마다 양력으로 넣을게요. | 음력 날짜를 해마다 양력으로 바꿔 캘린더에 넣어요. | 부모님 음력 생신 캘린더에 넣어 줘 | I'll add lunar birthdays to your calendar. | Converts each year's date and adds them. | Add lunar birthdays
# 집·생활 더 | More home & life
🚙 | 내 차 리콜·무상수리를 확인할게요. | 차종이나 차량 번호로 리콜 대상인지 보고 서비스센터 예약 화면을 열어요. | 내 차 리콜 대상인지 확인해 줘 | I'll check recalls for your car. | Checks recall status and opens service booking. | Check my car for recalls
🏠 | 내 조건에 맞는 청약만 골라 알려 줄게요. | 지역·자격 조건으로 공고를 걸러 마감 전에 알려요. | 나한테 맞는 청약 공고 알려 줘 | I'll filter housing lotteries for you. | Matches notices to your conditions before deadlines. | Find housing lotteries for me
🔎 | 조건 맞는 집과 전세사기 위험을 볼게요. | 새 매물을 지켜보고 시세·등기로 위험 신호를 확인해요. | 조건 맞는 집 찾고 전세사기 위험 봐 줘 | I'll find homes and check lease-fraud risk. | Watches listings and checks price and registry signs. | Find a home and check fraud risk
🛞 | 윈터타이어 교체·보관 가격을 비교할게요. | 근처 매장 가격을 비교해 예약 화면을 열어요. | 타이어 교체 가격 비교해 줘 | I'll compare winter tire prices. | Compares nearby shops and opens booking. | Compare tire prices
🛋️ | 가구·가전 버리기를 신청할게요. | 구청 대형폐기물 신청과 큰 가전 무료 수거를 준비해요. | 대형폐기물 신청해 줘 | I'll arrange bulky waste pickup. | Prepares district pickup or free appliance collection. | Arrange bulky waste pickup
🧰 | 이사·청소·수리 견적을 모아 비교할게요. | 여러 업체 견적을 정리해 비교표로 보여 드려요. | 이사 견적 여러 곳 비교해 줘 | I'll compare moving and repair quotes. | Gathers quotes into a comparison table. | Compare moving quotes
🔍 | 잃어버린 물건 찾기를 도울게요. | 경찰청 유실물·지하철 분실물 센터를 찾아보고 문의할 곳을 정리해요. | 잃어버린 물건 찾아 줘 | I'll help find lost items. | Checks lost-and-found and lists who to contact. | Help find my lost item
# 건강·행정·공부 | Health, admin & study
🏊 | 체육센터 강습 등록일을 챙길게요. | 근처 센터의 강습과 접수일을 찾아 그날 알리고 신청 화면을 열어요. | 근처 체육센터 강습 신청 챙겨 줘 | I'll catch sports center sign-ups. | Finds classes and opens sign-up on the day. | Get me into a sports class
🥗 | 음식 사진으로 칼로리를 기록할게요. | 사진을 보고 칼로리를 추정해 하루 기록으로 모아요. | 이 음식 칼로리 기록해 줘 | I'll log calories from food photos. | Estimates calories and keeps a daily log. | Log this meal's calories
📱 | 내 명의로 개통된 휴대폰을 확인할게요. | 명의도용 방지 서비스로 개통 내역을 보고 가입 제한 신청 화면을 열어요. | 내 명의로 개통된 휴대폰 확인해 줘 | I'll check phone lines opened in your name. | Opens the identity-protection service; you verify. | Check phones opened in my name
🗣️ | 외국어 말하기 연습을 할게요. | 상황을 정해 음성 대화로 연습하고 고칠 점을 알려요. | 외국어 말하기 연습 해 줘 | I'll practice speaking with you. | Role-plays a scene by voice and gives feedback. | Practice speaking with me
🎞️ | 쇼츠를 만들어 올릴 준비를 할게요. | 사진·영상으로 짧은 영상을 만들고 업로드 화면까지 준비해요. | 쇼츠 만들어 줘 | I'll make a short video. | Edits clips into a short and opens upload. | Make a short
"""
}
