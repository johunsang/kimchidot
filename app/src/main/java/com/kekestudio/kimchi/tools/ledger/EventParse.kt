package com.kekestudio.kimchi.tools.ledger

import java.time.LocalDate

/** 청첩장·부고·돌잔치 문자 읽기 */
object EventParse {
    data class Invite(val kind: String, val who: String, val date: String, val time: String, val place: String, val until: String, val account: String)

    private val WEDDING = Regex("청첩|결혼식|결혼합니다|웨딩|화촉|혼례|신랑|신부")
    private val FUNERAL = Regex("부고|별세|소천|영면|장례|발인|빈소|부친상|모친상|빙부상|빙모상|조부상|조모상|시부상|시모상|운명")
    private val DOL = Regex("돌잔치|첫돌|돌\\s*파티")

    fun kind(body: String) = when {
        FUNERAL.containsMatchIn(body) -> "부고"
        DOL.containsMatchIn(body) -> "돌잔치"
        WEDDING.containsMatchIn(body) -> "결혼"
        else -> null
    }

    private val DATE_FULL = Regex("(20\\d{2})\\s*[년.\\-/]\\s*(\\d{1,2})\\s*[월.\\-/]\\s*(\\d{1,2})")
    private val DATE_MD = Regex("(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일|(?<![\\d.])(\\d{1,2})[./](\\d{1,2})(?![\\d.])")

    /** 글 안 첫 날짜(연도가 없으면 받은 날 기준으로 가까운 미래) */
    fun date(text: String, received: LocalDate): LocalDate? {
        DATE_FULL.find(text)?.let { m -> return runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull() }
        val m = DATE_MD.find(text) ?: return null
        val mo = (m.groups[1] ?: m.groups[3])!!.value.toInt(); val d = (m.groups[2] ?: m.groups[4])!!.value.toInt()
        val x = runCatching { LocalDate.of(received.year, mo, d) }.getOrNull() ?: return null
        return if (x.isBefore(received.minusDays(7))) x.plusYears(1) else x
    }

    /** 오전/오후 N시 M분·반, 또는 HH:mm → HH:mm */
    fun time(text: String): String {
        Regex("(오전|오후|낮|저녁|밤)?\\s*(\\d{1,2})\\s*시\\s*(?:(\\d{1,2})\\s*분|(반))?").find(text)?.let { m ->
            var h = m.groupValues[2].toInt(); val mi = if (m.groupValues[4].isNotEmpty()) 30 else m.groupValues[3].toIntOrNull() ?: 0
            if (m.groupValues[1] in listOf("오후", "저녁", "밤") && h < 12) h += 12
            if (m.groupValues[1] == "낮" && h < 6) h += 12
            if (h in 0..23) return "%02d:%02d".format(h, mi)
        }
        Regex("(?<!\\d)([01]?\\d|2[0-3]):([0-5]\\d)").find(text)?.let { return "%02d:%s".format(it.groupValues[1].toInt(), it.groupValues[2]) }
        return ""
    }

    private val PLACE_KEY = Regex("(?:장소|예식장|빈소|식장|장례식장)\\s*[:：]?\\s*([^\\n]{2,40})")
    private val PLACE_WORD = Regex("([가-힣A-Za-z0-9\\s]{0,20}(?:웨딩홀|웨딩|컨벤션|예식장|호텔|장례식장|장례문화원|병원 장례식장|성당|교회|가든)[가-힣A-Za-z0-9\\s]{0,15}(?:\\d+\\s*층|\\d+호실|홀)?)")

    fun place(text: String): String {
        PLACE_KEY.find(text)?.let { return it.groupValues[1].trim().trimEnd(',', '.', ')') }
        return PLACE_WORD.find(text)?.groupValues?.get(1)?.trim().orEmpty()
    }

    /** 이름 끝에 붙은 '님'·'씨'는 뗀다(박영수님 → 박영수) */
    fun who(text: String, kind: String): String = Regex("[가-힣]{3,5}").replace(whoRaw(text, kind)) { m ->
        val v = m.value; if (v.endsWith("님") || v.endsWith("씨")) v.dropLast(1) else v
    }

    private fun whoRaw(text: String, kind: String): String {
        val name = "[가-힣]{2,4}"
        if (kind == "부고") {
            Regex("(?:故|고\\)|\\(고\\)|고인)\\s*($name)").find(text)?.let { return "故 " + it.groupValues[1] }
            Regex("($name)\\s*(?:님의?|씨의?)?\\s*(부친|모친|빙부|빙모|조부|조모|시부|시모|장인|장모|배우자)").find(text)?.let { return it.groupValues[1] + " " + it.groupValues[2] + "상" }
        } else {
            Regex("($name)\\s*[♡♥❤&]\\s*($name)").find(text)?.let { return it.groupValues[1] + "♡" + it.groupValues[2] }
            Regex("신랑\\s*[:：]?\\s*($name)").find(text)?.let { r -> val b = Regex("신부\\s*[:：]?\\s*($name)").find(text)?.groupValues?.get(1); return r.groupValues[1] + (b?.let { "♡$it" } ?: "") }
            Regex("($name)\\s*(?:의|이)?\\s*(?:결혼|돌잔치|첫돌)").find(text)?.let { if (it.groupValues[1] !in listOf("저희", "우리", "아들", "딸")) return it.groupValues[1] }
        }
        return ""
    }

    private val BANK = "국민|KB|신한|우리|하나|농협|NH|카카오뱅크|카카오|기업|IBK|토스|새마을|우체국|SC제일|씨티|수협|부산|대구|경남|광주|전북|케이뱅크"
    fun account(text: String): String = Regex("($BANK)(?:은행)?[^\\d\\n]{0,6}(\\d[\\d-]{7,}\\d)(\\s*\\(?[가-힣]{2,4}\\)?)?").find(text)?.let {
        (it.groupValues[1] + " " + it.groupValues[2] + it.groupValues[3]).trim()
    }.orEmpty()

    fun parse(body: String, received: LocalDate): Invite? {
        val k = kind(body) ?: return null
        val d = date(body, received)
        // 부고는 발인 날을 따로
        val until = if (k == "부고") Regex("발인[^\\n]{0,30}").find(body)?.value?.let { date(it, received)?.toString() }.orEmpty() else ""
        return Invite(k, who(body, k), d?.toString().orEmpty(), time(if (k == "부고") body.substringBefore("발인") else body), place(body), until, account(body))
    }
}
