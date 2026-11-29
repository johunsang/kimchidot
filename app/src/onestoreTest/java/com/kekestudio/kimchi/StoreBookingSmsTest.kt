package com.kekestudio.kimchi

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 예약 모드 문자 예약 실기 시험(스토어 빌드): 손님 문자 한 통 → 일꾼(ShopWorker) → 장부 기록 + 답장.
 *  AI 없는 폰(noAi)과 AI 연결된 폰 둘 다 본다. 실제 문자는 보내지 않고(TestFlags.dry), 가게 정보·장부·대화는 끝나면 원래대로 돌린다. */
@RunWith(AndroidJUnit4::class)
class StoreBookingSmsTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun round(number: String, noAi: Boolean) {
        val before = Shop.profile(ctx).toString()
        TestFlags.dry = true; TestFlags.noAi = noAi
        try {
            Shop.saveProfile(ctx, JSONObject(before).put("on", true).put("sms", true).put("auto", true).apply {
                if (optString("name").isBlank()) put("name", "시험 미용실").put("kind", "미용실").put("open", "10:00").put("close", "20:00").put("slot", 30).put("cap", 1).put("menu", "커트 30분 20000원") })
            Shop.forget(ctx, number)
            JSONArray().also { k -> Shop.list(Shop.bookings(ctx)).filter { Shop.tail(it.optString("number")) != Shop.tail(number) }.forEach { k.put(it) }; Shop.saveBookings(ctx, k) }
            val day = Shop.dayPlus(3)   // 사흘 뒤(쉬는 날이면 대안 답장이 나온다)
            val md = day.substring(5, 7).toInt().toString() + "월 " + day.substring(8, 10).toInt() + "일"
            // 이 폰 장부에서 그날 비어 있는 시각을 골라 묻는다
            val slot = Shop.free(Shop.profile(ctx), Shop.list(Shop.bookings(ctx)).filter { Shop.tail(it.optString("number")) != Shop.tail(number) }, day, "", 1, Shop.today(), Shop.nowMin(), "15:00", 1).firstOrNull() ?: "15:00"
            val item = Shop.menu(Shop.profile(ctx).optString("menu")).firstOrNull()?.name.orEmpty()
            val text = "$md $slot $item 예약 되나요?"
            assertTrue("예약 문자로 보지 않음", Shop.wants(text, number, false))
            val t0 = System.currentTimeMillis()
            Shop.onIncoming(ctx, number, text)
            val end = System.currentTimeMillis() + 90_000; var reply = ""
            while (System.currentTimeMillis() < end && reply.isEmpty()) {
                Thread.sleep(1500)
                val t = Shop.talkOf(ctx, number); if (t.length() > 0) t.getJSONObject(t.length() - 1).takeIf { it.optString("who") == "me" }?.let { reply = it.optString("text") }
            }
            val mine = Shop.list(Shop.bookings(ctx)).filter { Shop.tail(it.optString("number")) == Shop.tail(number) }
            Log.i("BookSms", "noAi=$noAi ${(System.currentTimeMillis() - t0) / 1000}s slot=$slot reply=[${reply.replace("\n", " / ")}] booked=${mine.map { it.optString("date") + " " + it.optString("time") + " " + it.optString("status") }}")
            assertTrue("답장이 만들어지지 않음", reply.isNotBlank())
            val closedDay = reply.contains("쉬는 날") || reply.contains("찼습니다") || reply.contains("영업시간")
            if (!closedDay) { assertEquals("장부에 적히지 않음", 1, mine.size); assertEquals(day, mine[0].optString("date")); assertEquals(slot, mine[0].optString("time")); assertEquals("ok", mine[0].optString("status")) }
        } finally {
            TestFlags.dry = false; TestFlags.noAi = false
            val keep = JSONArray(); Shop.list(Shop.bookings(ctx)).filter { Shop.tail(it.optString("number")) != Shop.tail(number) }.forEach { keep.put(it) }
            Shop.saveBookings(ctx, keep); Shop.forget(ctx, number)
            ctx.getSharedPreferences("kimchi_prefs", android.content.Context.MODE_PRIVATE).edit().putString("shop_profile", before).apply()
            Thread.sleep(1500); Store(ctx).let { s -> val m = s.messages(); val k = m.filterNot { it.text.startsWith("🏪 손님 " + number.takeLast(4)) }; if (k.size != m.size) s.saveMessages(k) }
        }
    }

    @Test fun a_withoutAi() = round("01077770001", true)
    @Test fun b_withAi() = round("01077770002", false)
}
