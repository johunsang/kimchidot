package com.kekestudio.kimchi.tools.realestate

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Schedules
import com.kekestudio.kimchi.SecureBox
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.life.LifeHttp
import com.kekestudio.kimchi.tools.life.LifeStore
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate

/** 도구 `real_estate`: 청약 공고(청약홈)·아파트 실거래가(국토부 공개 자료)와 알림 */
class RealEstateTool : AgentTool {
    override val name = "real_estate"
    override fun schema(): JSONObject = fn(name,
        "부동산 공공 자료. action: subscriptions(청약홈 APT 분양 공고: region 시도·query 단지 이름으로 거름, only_new=지난번에 못 본 것만) | rents(국토부 아파트 전월세 실거래: lawd_cd=시군구 코드 5자리, apt 단지 이름, months 최근 몇 달 — 키 없어도 김치 서버로 됨). 매매 실거래가는 여기서 하지 않는다(매매 시세는 browser_open https://m.land.naver.com 에서 단지를 찾아 볼 것) | set_key(key: 공공데이터포털 인증키를 폰 금고에) | watch(kind=subscriptions|rents, 매주 월 9시 새 공고·전월세 거래 알림) | unwatch. 시군구 코드를 모르면 web_search '○○구 법정동코드'",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("subscriptions", "rents", "set_key", "watch", "unwatch"))))
            .put("region", s("시도(서울|경기|인천|부산 등)")).put("query", s("단지·지역 이름 일부")).put("only_new", JSONObject().put("type", "boolean"))
            .put("lawd_cd", s("시군구 코드 5자리(예: 강남구 11680)")).put("apt", s("아파트 단지 이름 일부")).put("months", JSONObject().put("type", "integer"))
            .put("key", s("공공데이터포털 인증키")).put("kind", JSONObject().put("type", "string").put("enum", JSONArray(listOf("subscriptions", "rents")))),
        listOf("action"))
    override fun label(a: JSONObject) = "🏠 ${ToolText.t(R.string.t_lb_020)} · ${a.optString("action")} ${a.optString("region")}${a.optString("apt")}".trim()

    private val LIST = "https://www.applyhome.co.kr/ai/aia/selectAPTLttotPblancListView.do"

    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        val action = a.optString("action")
        return when (action) {
            "subscriptions" -> {
                val all = RealEstateParse.notices(LifeHttp.get(LIST))
                if (all.isEmpty()) return "청약홈 목록을 못 읽었어요. 직접 보기: $LIST"
                val region = a.optString("region").trim(); val q = a.optString("query").trim()
                var hit = all.filter { (region.isEmpty() || it.region.contains(region)) && (q.isEmpty() || it.name.contains(q) || it.region.contains(q)) }
                val seen = LifeStore.obj(ctx, "re_seen")
                if (a.optBoolean("only_new")) hit = hit.filterNot { seen.has(it.id) }
                all.forEach { seen.put(it.id, 1) }; LifeStore.putObj(ctx, "re_seen", seen)
                if (hit.isEmpty()) "청약홈 최근 공고 ${all.size}건 중 조건에 맞는 ${if (a.optBoolean("only_new")) "새 " else ""}공고 없음"
                else "청약홈 APT 분양 공고(${hit.size}건, 출처 $LIST):\n" + hit.take(12).joinToString("\n") {
                    "${it.name} · ${it.region} ${it.supply} ${it.type} · 공고 ${it.noticeDate} · 접수 ${it.receipt} · 발표 ${it.announce} · ☎ ${it.phone}"
                }
            }
            // 매매 실거래가는 뺐다(2026-11-14 사용자 지시 "아파트 매매 실거래가도": 국토부 자료 신청이 없어 응답 없음)
            "trades" -> "아파트 매매 실거래가는 지원하지 않음. 매매 시세는 browser_open https://m.land.naver.com 에서 단지를 찾아 보고, 전월세는 action=rents 로"
            "rents" -> {
                // 사용자 키가 있으면 그걸로, 없으면 김치 데이터 서버(국토부 공개 자료 중계, 시군구 코드·연월만 보냄)
                val key = SecureBox.get(ctx, "datagokr_key")
                val cd = a.optString("lawd_cd").filter { it.isDigit() }.take(5)
                if (cd.length != 5) return "lawd_cd(시군구 코드 5자리)가 필요해요. web_search 로 '○○구 법정동코드' 찾기"
                val rent = action == "rents"
                fun xmlOf(ym: String): String =
                    if (key.isBlank()) runCatching { com.kekestudio.kimchi.tools.data.KimchiData.bind(ctx)
                        com.kekestudio.kimchi.tools.data.KimchiData.get("rtms", mapOf("kind" to if (rent) "rent" else "trade", "lawd" to cd, "ym" to ym)).optString("xml") }.getOrDefault("")
                    else runCatching { LifeHttp.get("https://apis.data.go.kr/1613000/RTMSDataSvcApt${if (rent) "Rent" else "Trade"}/getRTMSDataSvcApt${if (rent) "Rent" else "Trade"}?serviceKey=" +
                        URLEncoder.encode(key, "UTF-8") + "&LAWD_CD=$cd&DEAL_YMD=$ym&pageNo=1&numOfRows=1000") }.getOrDefault("")
                if (rent) {
                    val apt = a.optString("apt").trim(); val now = LocalDate.now()
                    val rows = (0 until a.optInt("months", 2).coerceIn(1, 6)).flatMap { i -> val m = now.minusMonths(i.toLong())
                        RealEstateParse.rents(xmlOf("%d%02d".format(m.year, m.monthValue))) }.filter { apt.isEmpty() || it.apt.contains(apt) }.sortedByDescending { it.date }
                    return if (rows.isEmpty()) "최근 전월세 거래 없음(코드 $cd $apt)"
                    else "국토부 전월세 실거래(만원, 최근 ${rows.size}건, 출처 국토교통부):\n" + rows.take(20).joinToString("\n") {
                        "${it.date} ${it.apt} ${it.area}㎡(${RealEstateParse.pyeong(it.area)}평) ${it.floor}층 " + if (it.monthly > 0) "보증금 ${RealEstateParse.won(it.deposit)} / 월 ${it.monthly}만" else "전세 ${RealEstateParse.won(it.deposit)}" }
                }
                val apt = a.optString("apt").trim()
                val now = LocalDate.now()
                val rows = (0 until a.optInt("months", 3).coerceIn(1, 6)).flatMap { i ->
                    val m = now.minusMonths(i.toLong()); val ym = "%d%02d".format(m.year, m.monthValue)
                    val xml = xmlOf(ym)
                    if (xml.contains("SERVICE_KEY_IS_NOT_REGISTERED") || xml.contains("Unauthorized")) return "인증키가 아직 승인 전이거나 틀렸어요(data.go.kr 마이페이지 확인)"
                    RealEstateParse.trades(xml)
                }.filter { apt.isEmpty() || it.apt.contains(apt) }.sortedByDescending { it.date }
                if (rows.isEmpty()) "최근 거래 없음(코드 $cd ${apt})"
                else "국토부 실거래가(만원, 최근 ${rows.size}건):\n" + rows.take(20).joinToString("\n") {
                    "${it.date} ${it.apt}(${it.dong}) ${it.area}㎡(${RealEstateParse.pyeong(it.area)}평) ${it.floor}층 ${RealEstateParse.won(it.price)}"
                }
            }
            "set_key" -> { val k = a.optString("key").trim(); if (k.length < 20) "키가 너무 짧아요" else { SecureBox.put(ctx, "datagokr_key", k); "폰 금고에 저장했어요" } }
            "watch" -> {
                val kind = a.optString("kind", "subscriptions")
                val p = if (kind == "trades" || kind == "rents") "real_estate(action=rents, lawd_cd=${a.optString("lawd_cd")}, apt=${a.optString("apt")}, months=1) 로 지난주 새 전월세 거래를 보고"
                        else "real_estate(action=subscriptions, region=${a.optString("region")}, query=${a.optString("query")}, only_new=true) 로 새 청약 공고를 보고"
                if (kind == "subscriptions") RealEstateParse.notices(LifeHttp.get(LIST)).let { l -> val seen = LifeStore.obj(ctx, "re_seen"); l.forEach { seen.put(it.id, 1) }; LifeStore.putObj(ctx, "re_seen", seen) }
                val d = LocalDate.now().with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.MONDAY))
                Schedules.add(ctx, "[부동산 알림] $p 있으면 show_info 로 알려 줘(없으면 '새 소식 없음' 한 줄)", "$d 09:00", "weekly")
            }
            "unwatch" -> {
                val l = Schedules.all(ctx).filter { it.optString("prompt").startsWith("[부동산 알림]") }; l.forEach { Schedules.cancel(ctx, it.optString("id")) }
                "부동산 알림 ${l.size}개를 껐어요"
            }
            else -> "action 은 subscriptions|trades|set_key|watch|unwatch"
        }
    }
}
