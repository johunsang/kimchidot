package com.kekestudio.kimchi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 대신 기다리기: 가격 하락(price)·재입고(restock)·예약 빈자리(slot)·티켓 오픈(ticket)·글자 나타남/사라짐(text).
 * 가격·재입고 알림: 정한 간격마다 숨은 브라우저로 상품 화면을 열어 가격·품절을 직접 읽는다(AI 호출 없음 → 비용 없음).
 * 목표가 이하로 내려가거나 품절이 풀리면 알린다.
 */
object PriceWatch {
    private const val KEY = "price_watch"
    private val fmt = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA)
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun all(ctx: Context): MutableList<JSONObject> {
        val a = JSONArray(sp(ctx).getString(KEY, "[]")); return MutableList(a.length()) { a.getJSONObject(it) }
    }
    private fun save(ctx: Context, l: List<JSONObject>) = sp(ctx).edit().putString(KEY, JSONArray(l).toString()).apply()

    val KINDS = listOf("price", "restock", "slot", "ticket", "text")
    /** 종류별 기본 '사라지면 알림' 글자(빈자리·티켓) */
    fun defaultGone(kind: String) = when (kind) {
        "slot" -> "예약 마감|예약마감|마감되었|매진|잔여 0|예약 불가|예약불가|대기 신청"
        "ticket" -> "오픈 예정|판매 예정|오픈예정|판매예정|coming soon|예매 오픈 전|티켓오픈 전"
        else -> ""
    }

    fun add(ctx: Context, title: String, url: String, target: Int, now: Int, everyHours: Int,
            kind: String = "price", keyword: String = "", gone: String = "", openAt: Long = 0): String {
        if (!url.startsWith("http")) return "주소(http…)가 필요해요"
        val k = kind.takeIf { it in KINDS } ?: "price"
        // 가격·재입고는 상품 화면만 지켜본다(2026-11-14: 싼 순 검색 화면을 지켜보다가 케이스 3,000원에 "목표가 도달"이 울렸다)
        if (k in setOf("price", "restock") && isListUrl(url))
            return "⛔ 검색 결과·목록 화면은 지켜볼 수 없음(맨 위 값이 케이스·액세서리일 수 있다). browser_products 로 뽑은 그 상품의 url(상품 화면 주소)과 now_price 를 넣어 다시 부를 것"
        if (k == "text" && keyword.isBlank() && gone.isBlank()) return "글자 지켜보기는 keyword(나타나면) 또는 gone(사라지면)이 필요해요"
        val id = System.currentTimeMillis().toString()
        val o = JSONObject().put("id", id).put("title", title.take(60)).put("url", url).put("target", target).put("kind", k)
            .put("keyword", keyword.take(80)).put("gone", gone.take(120).ifBlank { defaultGone(k) }).put("open_at", openAt)
            .put("price", now).put("soldout", false).put("every", everyHours.coerceIn(1, 48)).put("checked", "")
        save(ctx, all(ctx) + o)
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("pw-$id", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<PriceWatchWorker>(o.optInt("every").toLong(), TimeUnit.HOURS)
                .setInputData(workDataOf("id" to id)).build())
        // 티켓 오픈 시각을 알면 10분 전에 한 번 더 알린다
        val early = openAt - 10 * 60_000L - System.currentTimeMillis()
        if (openAt > 0 && early > 0) WorkManager.getInstance(ctx).enqueueUniqueWork("pwo-$id", androidx.work.ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<PriceWatchWorker>().setInitialDelay(early, TimeUnit.MILLISECONDS).setInputData(workDataOf("id" to id, "open" to true)).build())
        val what = when (k) {
            "slot" -> "예약 빈자리가 나면"; "ticket" -> "티켓이 열리면" + if (openAt > 0) "(오픈 ${fmt.format(Date(openAt))}, 10분 전에도 알림)" else ""
            "restock" -> "재입고되면"; "text" -> listOfNotNull(keyword.takeIf { it.isNotBlank() }?.let { "'$it'이(가) 나타나면" }, gone.takeIf { it.isNotBlank() }?.let { "'$it'이(가) 사라지면" }).joinToString(" 또는 ")
            else -> if (target > 0) "%,d원 이하가 되면".format(target) else "가격이 내려가면"
        }
        return "🔔 대신 기다리기 등록: ${title.take(30)} · $what · ${o.optInt("every")}시간마다 확인"
    }

    /** 한 번 확인한 결과 */
    data class Seen(val price: Int, val soldout: Boolean, val hasKeyword: Boolean, val hasGone: Boolean)

    /** 글자 목록('|'로 나눔) 중 하나라도 들어 있나 */
    fun containsAny(page: String, words: String): Boolean = words.split("|").map { it.trim() }.filter { it.isNotEmpty() }.any { page.contains(it, ignoreCase = true) }

    /**
     * 알릴지 정하기(순수 함수, 단위 시험). o 에는 지난번 상태(price·soldout·had_kw·had_gone·seen)가 들어 있다.
     * 알림 문구 또는 null.
     */
    fun decide(o: JSONObject, now: Seen, ctx: Context? = null): String? {
        // ctx 가 있으면 앱 언어로, 없으면(단위 시험) 한국어 그대로
        fun t(id: Int, ko: String, vararg a: Any): String = ctx?.tr(id, *a) ?: ko
        fun won(n: Int): String = "%,d".format(n).let { ctx?.tr(R.string.b_won, it) ?: "${it}원" }
        val title = o.optString("title"); val kind = o.optString("kind", "price")
        val before = o.optInt("price"); val wasSold = o.optBoolean("soldout"); val target = o.optInt("target")
        val first = !o.optBoolean("seen"); val hadKw = o.optBoolean("had_kw"); val hadGone = o.optBoolean("had_gone")
        val kw = o.optString("keyword"); val gone = o.optString("gone")
        when (kind) {
            "slot", "ticket", "text" -> {
                if (kw.isNotBlank() && now.hasKeyword && !hadKw) return when (kind) {
                    "slot" -> t(R.string.b_pw_slot_kw, "🔔 예약 빈자리! $title · '$kw'이(가) 보여요", title, kw); "ticket" -> t(R.string.b_pw_ticket_kw, "🎫 티켓 오픈! $title · '$kw'이(가) 보여요", title, kw)
                    else -> t(R.string.b_pw_text_kw, "🔔 $title · '$kw'이(가) 나타났어요", title, kw) }
                if (gone.isNotBlank() && hadGone && !now.hasGone && !first) return when (kind) {
                    "slot" -> t(R.string.b_pw_slot_gone, "🔔 예약 빈자리가 난 것 같아요! $title · 마감 표시가 사라졌어요", title); "ticket" -> t(R.string.b_pw_ticket_gone, "🎫 티켓이 열린 것 같아요! $title · 오픈 예정 표시가 사라졌어요", title)
                    else -> gone.split("|").first().let { g -> t(R.string.b_pw_text_gone, "🔔 $title · '$g' 표시가 사라졌어요", title, g) } }
                return null
            }
        }
        if (now.price <= 0 && !now.soldout) return null
        // 목표가·지난 값의 30% 도 안 되는 값은 같은 물건이 아니다(2026-11-14: 에어팟 목표 22만 원에 케이스 3,000원을 읽고 "목표가 도달"이 울렸다)
        if (!plausible(now.price, target, before)) return null
        return when {
            wasSold && !now.soldout -> t(R.string.b_pw_restock, "🔔 재입고! $title", title) + if (now.price > 0) won(now.price).let { p -> t(R.string.b_pw_now, " · 지금 $p", p) } else ""
            kind == "restock" -> null
            // 이미 이 값(또는 더 싼 값)으로 알렸으면 다시 울리지 않는다. 더 내려가면 다시 알린다
            !now.soldout && target > 0 && now.price in 1..target && o.optInt("told").let { it > 0 && now.price >= it } -> null
            !now.soldout && target > 0 && now.price in 1..target -> t(R.string.b_pw_target, "🔔 목표가 도달! $title · ${won(now.price)} (목표 ${won(target)})", title, won(now.price), won(target))
            !now.soldout && target == 0 && before > 0 && now.price in 1 until before -> t(R.string.b_pw_drop, "🔔 가격 하락! $title · ${won(before)} → ${won(now.price)}", title, won(before), won(now.price))
            else -> null
        }
    }

    private val PRODUCT_URL = Regex("/vp/products/|/products/\\d|/product/|/goods/|/item/|/p/\\d|product\\.html|vip\\.jsp|prdNo=|goodsNo=|itemId=|pcode=", RegexOption.IGNORE_CASE)
    private val LIST_URL = Regex("/search|dsearch|search_result|/wholesale|[?&](query|q|keyword|searchKeyword|sword|search_key|kwd|k)=", RegexOption.IGNORE_CASE)
    /** 검색 결과·목록 화면인가(상품 화면이 아님) */
    fun isListUrl(url: String): Boolean = LIST_URL.containsMatchIn(url) && !PRODUCT_URL.containsMatchIn(url)

    /** 상품 화면에서 읽은 값 후보(믿을 만한 순) 가운데 고른다: 기준의 30%~300% 안에서 기준에 가장 가까운 값, 없으면 첫 값(그러면 decide 가 걸러 낸다) */
    fun pickPrice(cands: List<Int>, ref: Int): Int {
        val c = cands.filter { it > 0 }; if (c.isEmpty()) return 0
        if (ref <= 0) return c.first()
        // 기준 근처(30%~300%) 후보 가운데 기준에 가장 가까운 값: 정가(38,000)와 할인가(26,600)가 함께 있으면 지난 값·목표가에 가까운 쪽이 지금 파는 값이다
        return c.filter { it >= ref * 0.3 && it <= ref * 3L }.minByOrNull { Math.abs(it - ref) } ?: c.first()
    }

    fun plausible(price: Int, target: Int, before: Int): Boolean {
        if (price <= 0) return true
        // 목표가가 있으면 그것이 기준(지난번에 잘못 읽은 싼 값이 기준이 되면 계속 울린다). 없을 때만 지난 값
        val ref = if (target > 0) target else before
        return ref <= 0 || price >= ref * 0.3
    }

    /** 지난번 상태를 이번 것으로 */
    fun remember(o: JSONObject, now: Seen) {
        if (now.price > 0) o.put("price", now.price)
        o.put("soldout", now.soldout).put("had_kw", now.hasKeyword).put("had_gone", now.hasGone).put("seen", true)
    }

    fun remove(ctx: Context, id: String) {
        WorkManager.getInstance(ctx).cancelUniqueWork("pw-$id"); save(ctx, all(ctx).filter { it.optString("id") != id })
    }

    fun checkNow(ctx: Context, id: String) {
        WorkManager.getInstance(ctx).enqueue(OneTimeWorkRequestBuilder<PriceWatchWorker>().setInputData(workDataOf("id" to id)).build())
    }

    fun label(o: JSONObject): String {
        val p = o.optInt("price"); val t = o.optInt("target")
        when (o.optString("kind", "price")) {
            "slot", "ticket", "text" -> return "${mapOf("slot" to "🗓 빈자리", "ticket" to "🎫 티켓", "text" to "🔎 글자")[o.optString("kind")]} ${o.optString("title").take(28)}" +
                (o.optString("keyword").takeIf { it.isNotBlank() }?.let { " · '$it' 나타나면" } ?: "") + " · ${o.optInt("every")}시간마다" +
                (if (o.optLong("open_at") > 0) " · 오픈 ${fmt.format(Date(o.optLong("open_at")))}" else "") +
                (o.optString("checked").takeIf { it.isNotEmpty() }?.let { " · 확인 $it" } ?: "")
        }
        if (o.optBoolean("needs_pick")) return "⚠ ${o.optString("title").take(28)} · 검색 화면이라 값을 믿을 수 없음 · 상품을 다시 골라 등록해 주세요"
        return "${o.optString("title").take(28)} · 지금 ${if (o.optBoolean("soldout")) "품절" else if (p > 0) "%,d원".format(p) else "?"}" +
                " · 목표 ${if (t > 0) "%,d원".format(t) else "하락"} · ${o.optInt("every")}시간마다" +
                (o.optString("checked").takeIf { it.isNotEmpty() }?.let { " · 확인 $it" } ?: "")
    }

    fun listText(ctx: Context) = all(ctx).joinToString("\n") { "[${it.optString("id")}] ${label(it)}" }.ifEmpty { "(가격 알림 없음)" }

    /** 지금 열린 상품 화면에서 가격·품절 읽기. ref(목표가, 없으면 지난 값)가 있으면 값 후보 가운데 그 근처 것을 고른다(쿠폰 2,500원·적립금 같은 숫자를 값으로 읽지 않게) */
    fun readPage(ref: Int = 0): Pair<Int, Boolean> {
        val r = Browser.evalJs("""(function(){
          var c=[], soldout=false, num=function(v){return parseInt(String(v).replace(/[^\d]/g,''))||0};
          // 1) 구조화 데이터(schema.org Product)
          document.querySelectorAll('script[type="application/ld+json"]').forEach(function(s){
            try{ var d=JSON.parse(s.textContent); (Array.isArray(d)?d:[d]).forEach(function(x){
              var o=x.offers||(x['@graph']||[]).map(function(g){return g.offers}).filter(Boolean)[0]; if(!o) return;
              if(Array.isArray(o)) o=o[0];
              if(o.price||o.lowPrice) c.push(num(o.price||o.lowPrice));
              if(o.availability && /OutOfStock|SoldOut/i.test(o.availability)) soldout=true; }); }catch(e){}
          });
          // 2) 메타 태그
          var m=document.querySelector('meta[property="product:price:amount"],meta[property="og:price:amount"],meta[itemprop="price"]');
          if(m) c.push(num(m.content));
          // 3) 화면 글자: 판매가·할인가·최종가 근처
          var t=document.body.innerText.replace(/\s+/g,' ');
          var T0=t;
          // 단위 가격('100g당 483원', '1개당 924원')은 값이 아니다. 네이버 가격비교에서 이것을 값으로 읽었다
          t=t.replace(/[0-9a-zA-Z가-힣]{0,6}당\s*[\d,]+\s*원/g,' ');
          // 정가(줄 그은 값, '원가·정가 N원')는 맨 뒤로 돌린다: 지금 파는 값이 따로 있다
          var bad={}; document.querySelectorAll('del,s,strike,[class*="price-before"]').forEach(function(n){ var v=num((n.innerText||'').slice(0,20)); if(v>=100) bad[v]=1 });
          (t.slice(0,6000).match(/(?:원가|정가|정상가|소비자가|기존가)\s*([\d,]{3,})\s*원/g)||[]).forEach(function(x){ bad[num(x)]=1 });
          // 'N원 쿠폰적용가', '27% 20,900원'(할인율 바로 뒤 값)은 지금 파는 값
          // 첫구매 혜택가는 누구나 사는 값이 아니다(컬리 '2,075 원 첫구매')
          (t.slice(0,6000).match(/([\d,]{3,})\s*원\s*첫\s*구매/g)||[]).forEach(function(x){ bad[num(x)]=1 });
          // 이 둘은 화면 위쪽에 실제로 보이는 값이라 구조화 데이터보다 먼저 믿는다(29CM 은 구조화 데이터 값이 화면 값과 달랐다)
          var top=[];
          // '22,000원 48% 11,550원' 꼴(정가 → 할인율 → 지금 값)이 화면의 첫 값 자리에 있을 때만 믿는다. 아래쪽 추천 상품의 '39% 29,160원'을 읽지 않게
          var fp=t.search(/\d{1,3}(?:,\d{3})+\s*원|₩\s*\d{1,3}(?:,\d{3})+/);
          if(fp>=0){ var pm=/(\d{1,3}(?:,\d{3})+)\s*원?[^\d가-힣A-Za-z]{0,4}\d{1,2}\s*%\s*(?:₩\s*)?(\d{1,3}(?:,\d{3})+)\s*원?(?!\s*첫\s*구매)/.exec(t.slice(fp,fp+160));
            if(pm && num(pm[2])<num(pm[1])){ top.push(num(pm[2])); bad[num(pm[1])]=1 } }
          // 가격비교 화면의 '최저11,830원'
          if(fp>=0){ var lm=/최저\s*(\d{1,3}(?:,\d{3})+)\s*원/.exec(t.slice(Math.max(0,fp-10),fp+40)); if(lm) top.push(num(lm[1])) }
          // 'N원 쿠폰가·판매가'(값이 이름표 앞)는 첫 값 자리 근처에서만. 아래 추천 상품의 '…원 판매가격 5,300원'을 앞 값의 이름표로 읽지 않게(SSG)
          (t.slice(Math.max(0,fp),Math.max(0,fp)+600).match(/([\d,]{3,})\s*원\s*(?:쿠폰\s*적용가|쿠폰가|최종\s*가|할인가|판매가)(?!격)/g)||[]).slice(0,1).forEach(function(x){ top.push(num(x)) });
          (t.match(/(?:최종\s*가|할인가|판매가|쿠폰\s*적용가|와우\s*할인가|현재가|최저가)[^0-9]{0,15}([\d,]{3,})\s*원/g)||[]).slice(0,4).forEach(function(x){ c.push(num(x.replace(/^[^0-9]*/,''))) });
          // 3-1) 해외몰(알리): '72% ₩1,794'가 지금 값, 그 밖의 ₩ 숫자는 후보
          (t.slice(0,3000).match(/(?:가격인하|할인|쿠폰)\s*₩\s*[\d,]{3,}/g)||[]).forEach(function(x){ bad[num(x)]=1 });
          (t.slice(0,3000).match(/₩\s*[\d,]{3,}\s*(?:쿠폰|적립|할인)/g)||[]).forEach(function(x){ bad[num(x)]=1 });
          (t.slice(0,3000).match(/₩\s*[\d,]{3,}/g)||[]).slice(0,6).forEach(function(x){ var n=num(x); if(n>=100) c.push(n) });
          // 4) 화면 앞쪽의 '…원' 숫자들
          (t.match(/[\d]{1,3}(?:,[\d]{3})+\s*원/g)||[]).slice(0,12).forEach(function(x){ var n=num(x); if(n>=100) c.push(n) });
          if(/일시\s*품절|품절되었|재고\s*없음|sold\s*out|현재 구매할 수 없|판매\s*중지/i.test(t)) soldout=true;
          top.forEach(function(v){ delete bad[v] });   // 지금 값으로 확인된 숫자는 정가·첫구매가와 같아도 밀어내지 않는다
          c=top.concat(c); c=c.filter(function(v){return !bad[v]}).concat(c.filter(function(v){return bad[v]}));
          return c.join(',')+'|'+soldout+'|'+T0.slice(0,30000);
        })()""")
        val parts = r.split("|", limit = 3)
        lastText = parts.getOrElse(2) { "" }
        val cands = parts.getOrNull(0).orEmpty().split(",").mapNotNull { it.toIntOrNull() }
        return pickPrice(cands, ref) to (parts.getOrNull(1) == "true")
    }
    /** 마지막으로 읽은 화면 글자(앞 3만 자) */
    @Volatile var lastText = ""

    /** 한 개 확인: 바뀐 게 있으면 알림 문구, 없으면 null */
    fun check(ctx: Context, id: String): String? {
        val l = all(ctx); val o = l.firstOrNull { it.optString("id") == id } ?: return null
        Schedules.ensureBrowser(ctx)
        val pk = o.optString("kind", "price") in setOf("price", "restock")
        val ref = if (o.optInt("target") > 0) o.optInt("target") else o.optInt("price")
        Browser.openQuiet(o.optString("url"))
        Thread.sleep(2500)   // 늦게 그려지는 화면(예약·티켓) 기다림
        // 예전에 검색 결과 화면으로 등록된 알림: 값을 믿을 수 없으니 알리지 않는다. 자동으로 상품을 골라 옮기는 것은 엉뚱한 상품을 골라서 하지 않는다
        // (2026-11-14 시험: 목표 22만 원 에어팟에 6만 9천 원짜리를 골랐다). 한 번만 "상품을 다시 골라 주세요"라고 알린다
        if (pk && isListUrl(o.optString("url"))) {
            val first = !o.optBoolean("needs_pick")
            o.put("checked", fmt.format(Date())).put("needs_pick", true); save(ctx, l)
            return if (first) ctx.tr(R.string.b_pw_needs_pick, o.optString("title")) else null
        }
        var (price, soldout) = readPage(if (pk) ref else 0)
        // 값도 품절도 못 읽었으면 화면이 덜 열린 것일 수 있다: 한 번 더 기다렸다 읽는다
        if (pk && price == 0 && !soldout) { Thread.sleep(3000); readPage(ref).let { price = it.first; soldout = it.second } }
        val page = lastText
        val seen = Seen(price, soldout, o.optString("keyword").isNotBlank() && containsAny(page, o.optString("keyword")),
            o.optString("gone").isNotBlank() && containsAny(page, o.optString("gone")))
        val msg = decide(o, seen, ctx)
        // 목표가 알림을 냈으면 그 값을 적어 두고(같은 값에 또 울리지 않게), 목표가 위로 올라가면 지운다
        val tg = o.optInt("target")
        if (tg > 0 && price in 1..tg && msg != null) o.put("told", price) else if (tg > 0 && price > tg) o.remove("told")
        o.put("checked", fmt.format(Date())); remember(o, seen)
        save(ctx, l)
        return msg
    }
}

class PriceWatchWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val id = inputData.getString("id") ?: return Result.failure()
        val msg = (if (inputData.getBoolean("open", false)) PriceWatch.all(ctx).firstOrNull { it.optString("id") == id }?.let { ctx.tr(R.string.b_pw_open_soon, it.optString("title")) }
            else runCatching { PriceWatch.check(ctx, id) }.getOrNull()) ?: return Result.success()
        val o = PriceWatch.all(ctx).firstOrNull { it.optString("id") == id }
        val store = Store(ctx); val msgs = store.messages()
        val card = JSONObject().put("type", "link").put("url", o?.optString("url") ?: "").put("title", ctx.tr(R.string.b_open_link))
        msgs.add(Msg("assistant", msg, JSONArray().put(card))); store.saveMessages(msgs)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("price", ctx.tr(R.string.b_ch_price), NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(ctx, 8, Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(id.takeLast(6).toInt() + 3, NotificationCompat.Builder(ctx, "price").setSmallIcon(android.R.drawable.stat_notify_more)
                .setContentTitle(ctx.tr(R.string.b_pw_title)).setContentText(msg).setStyle(NotificationCompat.BigTextStyle().bigText(msg))
                .setContentIntent(pi).setAutoCancel(true).build())
        }
        // 목표가에 닿았거나 재입고면 다음부터는 하락만 지켜본다
        return Result.success()
    }
}
