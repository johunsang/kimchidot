package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 시험용(DEBUG 빌드만): 유심 없는 시험폰에서 "문자가 왔다"를 흉내 내 답장 글을 로그(KB: smstest)로 본다. 실제로 보내지 않는다.
 *   adb shell am start -n com.kekestudio.kimchi/.MainActivity --es sms_test 'quick|01055550101|오늘 몇 시에 봐?'
 * kind: chatlog=긴 문자 대화(주고받은 것 전체) · cal=내 일정 · quick=답장 제안 · chat=문자 대화 이어 쓰기(body 앞에 "목표>>" 를 붙일 수 있다) · shop=가게 예약 응대(장부·문자는 건드리지 않음) · tone=말투 근거 글
 */
object SmsTestHook {
    fun run(ctx: Context, spec: String) {
        if (!BuildConfig.DEBUG) return
        val p = spec.split("|", limit = 3); if (p.size < 3) return
        val (kind, number, body) = Triple(p[0], p[1], p[2])
        val out = runCatching {
            when (kind) {
                "quick" -> QuickReply.suggest(ctx, number, body)
                "chat" -> {
                    val goal = body.substringBefore(">>", "약속 잡기"); val them = body.substringAfter(">>")
                    val c = JSONObject().put("number", number).put("to", "").put("goal", goal)
                        .put("log", JSONArray().put(JSONObject().put("them", them)))
                    Agent(ctx, Store(ctx)).text(SmsChat.prompt(ctx, c), SmsChat.history(c))
                }
                // 긴 대화 시험: body 는 base64(JSON {"goal":…,"log":[{"me":…}|{"them":…}…]}) — 지금까지 주고받은 것을 통째로 넣는다
                "chatlog" -> {
                    val j = JSONObject(String(android.util.Base64.decode(body, android.util.Base64.DEFAULT)))
                    val c = JSONObject().put("number", number).put("to", j.optString("to")).put("goal", j.optString("goal")).put("log", j.getJSONArray("log"))
                    Agent(ctx, Store(ctx)).text(SmsChat.prompt(ctx, c), SmsChat.history(c))
                }
                "cal" -> Device.events(ctx, 14)
                // 가게 긴 대화: 손님 문자를 차례로 넣는다(앞 문자가 이어진다). 장부·실제 문자는 건드리지 않는다. body 가 "!clear" 면 시험 기록을 지운다
                "shopturn" -> if (body == "!clear") { Shop.forget(ctx, number); "지움" } else {
                    val d = Shop.handle(ctx, number, body, dry = true)
                    Shop.say(ctx, number, "them", body); if (d.reply.isNotBlank()) Shop.say(ctx, number, "me", d.reply)
                    "${d.act} ${d.date} ${d.time} ${d.note} | ${d.reply}"
                }
                "shopinfo" -> Shop.profile(ctx).toString().take(600)
                // 가격 알림 시험: pwlist=목록, pw=그 id 를 지금 한 번 확인(알림 문구 또는 없음 + 바뀐 상태)
                "pwlist" -> PriceWatch.listText(ctx)
                "pw" -> { val msg = PriceWatch.check(ctx, number); val o = PriceWatch.all(ctx).firstOrNull { it.optString("id") == number }
                    "알림=${msg ?: "없음"} | ${o?.let { PriceWatch.label(it) }} | ${o?.optString("url")?.take(110)}" }
                // pwclear=가격 알림 전부 지우기(시험폰 정리) · pwmall=검색 화면(body=주소)에서 상품 3개를 골라 상품 화면 값 읽기를 목록 값과 견준다
                "pwclear" -> { val l = PriceWatch.all(ctx); l.forEach { PriceWatch.remove(ctx, it.optString("id")) }; "${l.size}개 지움" }
                "pwmall" -> {
                    Schedules.ensureBrowser(ctx); Browser.openQuiet(body); Thread.sleep(2500)
                    val items = JSONObject(Browser.products()).optJSONArray("items") ?: JSONArray()
                    val picks = (0 until items.length()).map { items.getJSONObject(it) }.filter { !it.optBoolean("ad") && it.optInt("price") > 0 && it.optString("url").startsWith("http") }.take(3)
                    if (picks.isEmpty()) "목록을 못 읽음(${items.length()}개)" else picks.joinToString("\n") { it2 ->
                        Browser.openQuiet(it2.optString("url")); Thread.sleep(2500)
                        val raw = PriceWatch.readPage(0).first; val hint = PriceWatch.readPage(it2.optInt("price")).first
                        val list = it2.optInt("price")
                        fun ok(v: Int) = if (v == list) "같음" else if (list > 0 && Math.abs(v - list) <= list * 0.15) "비슷" else "다름"
                        "목록 $list | 기준 없이 $raw(${ok(raw)}) | 기준 주고 $hint(${ok(hint)}) | 목록화면=${PriceWatch.isListUrl(it2.optString("url"))} | ${it2.optString("title").take(24)} | ${Browser.currentUrl().take(70)}"
                    }
                }
                // prodimg=검색 화면(body=주소)의 상품 사진 주소가 어떻게 읽히는지(앞 4개) + 그 칸의 img 태그 원문
                "prodimg" -> {
                    Schedules.ensureBrowser(ctx); Browser.openQuiet(body); Thread.sleep(3000)
                    val items = JSONObject(Browser.products()).optJSONArray("items") ?: JSONArray()
                    (0 until minOf(4, items.length())).joinToString("\n") { i -> items.getJSONObject(i).let { "${it.optInt("price")} img=[${it.optString("image").take(130)}] ${it.optString("title").take(20)}" } } +
                        "\nIMG태그: " + Browser.evalJs("(function(){var a=[].slice.call(document.querySelectorAll('a[href*=\"/vp/products/\"] img, li img')).slice(0,4);return a.map(function(i){return i.outerHTML.slice(0,330)}).join(' ## ')})()")
                }
                // probe=주소(body)를 열어 지금 주소·글 앞부분·상품 목록 앞 5개·값 후보를 본다. body 앞에 "js:식>>" 을 붙이면 그 식의 결과도
                "probe" -> {
                    val expr = if (body.startsWith("js:")) body.substringAfter("js:").substringBefore(">>") else ""
                    val url = if (expr.isEmpty()) body else body.substringAfter(">>")
                    Schedules.ensureBrowser(ctx); Browser.openQuiet(url); Thread.sleep(if (number.length > 3) number.toLong() else 3500)
                    val items = runCatching { JSONObject(Browser.products()).optJSONArray("items") }.getOrNull() ?: JSONArray()
                    "지금 주소: ${Browser.currentUrl().take(140)}\n글: ${Browser.evalJs("(document.body.innerText||'').replace(/\\s+/g,' ').slice(0,500)")}\n상품 ${items.length()}개\n" +
                        (0 until minOf(5, items.length())).joinToString("\n") { i -> items.getJSONObject(i).let { "· ${it.optInt("price")}/${it.optInt("original")} ad=${it.optBoolean("ad")} img=${it.optString("image").startsWith("http")} [${it.optString("title").take(34)}] ${it.optString("url").take(90)}" } } +
                        "\n값 읽기(기준 없이): ${PriceWatch.readPage(0).first}" + (if (expr.isEmpty()) "" else "\njs: " + Browser.evalJs(expr).take(1500))
                }
                // tabs=탭 시험: body 를 쉼표로 나눠 차례로 한다(new|close|번호|주소). 줄마다 결과와 지금 탭 줄
                "tabs" -> { Schedules.ensureBrowser(ctx); body.split(",").joinToString("\n") { step ->
                    val r = if (step.startsWith("http")) { Browser.openQuiet(step); "열림" } else (Browser.tab(step) ?: "됨").ifEmpty { "됨" }
                    "$step → $r · ${Browser.tabsLine().trim().ifEmpty { "(탭 1개)" }}" } }
                "shop" -> Shop.handle(ctx, number, body, dry = true).toString()
                "tone" -> SmsTone.note(ctx, number) ?: "(줄 근거 없음)"
                else -> "kind?"
            }
        }.getOrElse { "오류: ${it.message}" }
        android.util.Log.i("KB", "smstest $kind $number => " + out.replace("\n", " ⏎ "))
    }
}
