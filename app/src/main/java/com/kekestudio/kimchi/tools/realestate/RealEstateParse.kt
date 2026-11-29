package com.kekestudio.kimchi.tools.realestate

/** 청약홈 분양정보 목록·국토부 실거래가 API 응답 읽기 */
object RealEstateParse {
    data class Notice(val id: String, val region: String, val supply: String, val type: String, val name: String, val builder: String,
                      val phone: String, val noticeDate: String, val receipt: String, val announce: String)
    data class Trade(val apt: String, val dong: String, val area: Double, val floor: String, val price: Int, val date: String)

    private fun text(h: String) = h.replace(Regex("(?is)<img[^>]*>"), "").replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()

    /** 청약홈 APT 분양정보 목록(https://www.applyhome.co.kr/ai/aia/selectAPTLttotPblancListView.do) */
    fun notices(html: String): List<Notice> = Regex("(?is)<tr[^>]*data-pbno=\"(\\d+)\"[^>]*>(.*?)</tr>").findAll(html).map { m ->
        val td = Regex("(?is)<td[^>]*>(.*?)</td>").findAll(m.groupValues[2]).map { text(it.groupValues[1]) }.toList()
        fun at(i: Int) = td.getOrElse(i) { "" }
        Notice(m.groupValues[1], at(0), at(1), at(2), at(3), at(4), at(5).removePrefix("☎").trim(), at(6), at(7), at(8))
    }.toList()

    /** 국토부 아파트 매매 실거래가(apis.data.go.kr/1613000/RTMSDataSvcAptTrade) XML */
    fun trades(xml: String): List<Trade> = Regex("(?s)<item>(.*?)</item>").findAll(xml).map { m ->
        val b = m.groupValues[1]
        fun f(k: String) = Regex("<$k>\\s*(.*?)\\s*</$k>").find(b)?.groupValues?.get(1)?.trim().orEmpty()
        Trade(f("aptNm"), f("umdNm"), f("excluUseAr").toDoubleOrNull() ?: 0.0, f("floor"),
            f("dealAmount").replace(",", "").toIntOrNull() ?: 0,
            "%s-%02d-%02d".format(f("dealYear"), f("dealMonth").toIntOrNull() ?: 0, f("dealDay").toIntOrNull() ?: 0))
    }.toList()

    data class Rent(val apt: String, val area: Double, val floor: String, val deposit: Int, val monthly: Int, val date: String)
    /** 국토부 아파트 전월세 실거래(RTMSDataSvcAptRent) XML */
    fun rents(xml: String): List<Rent> = Regex("(?s)<item>(.*?)</item>").findAll(xml).map { m ->
        val b = m.groupValues[1]
        fun f(k: String) = Regex("<$k>\\s*(.*?)\\s*</$k>").find(b)?.groupValues?.get(1)?.trim().orEmpty()
        Rent(f("aptNm"), f("excluUseAr").toDoubleOrNull() ?: 0.0, f("floor"), f("deposit").replace(",", "").toIntOrNull() ?: 0,
            f("monthlyRent").replace(",", "").toIntOrNull() ?: 0, "%s-%02d-%02d".format(f("dealYear"), f("dealMonth").toIntOrNull() ?: 0, f("dealDay").toIntOrNull() ?: 0))
    }.toList()

    /** 만원 → "12억 5,000만" */
    fun won(man: Int): String = if (man >= 10000) "${man / 10000}억" + (if (man % 10000 > 0) " ${"%,d".format(man % 10000)}만" else "") else "${"%,d".format(man)}만"

    /** 전용면적 m² → 평(소수 한 자리) */
    fun pyeong(m2: Double) = Math.round(m2 / 3.3058 * 10) / 10.0
}
