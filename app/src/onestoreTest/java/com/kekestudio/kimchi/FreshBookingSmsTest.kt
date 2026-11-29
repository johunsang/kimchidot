package com.kekestudio.kimchi

import android.content.Intent
import android.provider.Telephony
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 심사자와 같은 조건의 예약 문자 시험: 갓 설치(가게 정보 없음, AI 연결 없음)에서 예약 모드·문자 예약·자동 응대만 켜고,
 *  실제 수신 방송과 같은 모양(PDU)의 문자를 수신기(SmsReceiver)에 넣는다. 실제 문자는 보내지 않는다(TestFlags.dry).
 *  2026-11-26 원스토어 재반려("내일 오후 2시 예약 되나요?"에 답장·장부 없음) 재현용. */
@RunWith(AndroidJUnit4::class)
class FreshBookingSmsTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** SMS-DELIVER PDU(3gpp, UCS2) */
    private fun pdu(from: String, body: String): ByteArray {
        val intl = from.startsWith("+"); val digits = from.filter { it.isDigit() }
        val out = java.io.ByteArrayOutputStream()
        out.write(0x00); out.write(0x04); out.write(digits.length); out.write(if (intl) 0x91 else 0x81)
        (digits + if (digits.length % 2 == 1) "F" else "").chunked(2).forEach { out.write(Integer.parseInt("" + it[1] + it[0], 16)) }
        out.write(0x00); out.write(0x08)
        val c = java.util.Calendar.getInstance()
        fun bcd(v: Int) = ((v % 10) shl 4) or (v / 10)
        listOf(c.get(java.util.Calendar.YEAR) % 100, c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE), c.get(java.util.Calendar.SECOND)).forEach { out.write(bcd(it)) }
        out.write(bcd(36))   // UTC+9
        val ud = body.toByteArray(Charsets.UTF_16BE); out.write(ud.size); out.write(ud)
        return out.toByteArray()
    }

    private fun receive(from: String, body: String) {
        val i = Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION).putExtra("pdus", arrayOf<Any>(pdu(from, body))).putExtra("format", "3gpp")
        val parsed = Telephony.Sms.Intents.getMessagesFromIntent(i)
        assertEquals("시험 PDU 가 잘못됨", body, parsed.joinToString("") { it.messageBody ?: "" })
        Log.i("FreshSms", "from=${parsed[0].originatingAddress} mobile=${Shop.isMobile(parsed[0].originatingAddress ?: "")} wants=${Shop.wants(body, parsed[0].originatingAddress ?: "", false)} allowed=${Sms.allowed(ctx)} smsOn=${Shop.smsOn(ctx)}")
        SmsReceiver().onReceive(ctx, i)
    }

    private fun round(from: String, viaNotification: Boolean = false, twice: Boolean = false) {
        val before = Shop.profile(ctx).toString(); val bookBefore = Shop.bookings(ctx).toString()
        TestFlags.dry = true
        try {
            // 심사자가 한 것: 받기 설정에서 세 개만 켬(가게 정보는 비어 있음)
            Shop.saveProfile(ctx, JSONObject().put("on", true).put("sms", true).put("auto", true))
            Shop.forget(ctx, from)
            val t0 = System.currentTimeMillis()
            val body = "내일 오후 2시 예약 되나요?"
            if (viaNotification) {
                // 저장 안 된 번호의 채팅+ 알림: 제목이 번호(하이픈 포함)
                val title = from.replace(Regex("^(010)(\\d{4})(\\d{4})$"), "$1-$2-$3")
                assertEquals(from, Messengers.senderNumber(ctx, title))
                assertTrue(Shop.wants(body, Messengers.senderNumber(ctx, title)!!, false)); Shop.onIncoming(ctx, Messengers.senderNumber(ctx, title)!!, body)
            } else receive(from, body)
            if (twice) Shop.onIncoming(ctx, from, body)   // 같은 문자가 두 길로 와도 한 번만
            var reply = ""; val end = t0 + 60_000
            while (System.currentTimeMillis() < end && reply.isEmpty()) {
                Thread.sleep(1000)
                val t = Shop.talkOf(ctx, from); if (t.length() > 0) t.getJSONObject(t.length() - 1).takeIf { it.optString("who") == "me" }?.let { reply = it.optString("text") }
            }
            val mine = Shop.list(Shop.bookings(ctx)).filter { Shop.tail(it.optString("number")) == Shop.tail(from) }
            Log.i("FreshSms", "$from ${(System.currentTimeMillis() - t0) / 1000}s talk=${Shop.talkOf(ctx, from).length()} reply=[${reply.replace("\n", " / ")}] booked=${mine.map { it.optString("date") + " " + it.optString("time") + " " + it.optString("status") }}")
            assertTrue("답장이 만들어지지 않음", reply.isNotBlank())
            assertEquals("장부에 적히지 않음", 1, mine.size); assertEquals(Shop.dayPlus(1), mine[0].optString("date")); assertEquals("14:00", mine[0].optString("time"))
        } finally {
            TestFlags.dry = false
            val sp = ctx.getSharedPreferences("kimchi_prefs", android.content.Context.MODE_PRIVATE)
            sp.edit().putString("shop_profile", before).putString("shop_bookings", bookBefore).apply(); Shop.forget(ctx, from)
            Thread.sleep(1000); Store(ctx).let { s -> val m = s.messages(); val k = m.filterNot { it.text.startsWith("🏪 손님 " + from.takeLast(4)) }; if (k.size != m.size) s.saveMessages(k) }
        }
    }

    @Test fun a_national() = round("01077770011")
    @Test fun b_international() = round("+821077770012")
    @Test fun c_rcsNotification() = round("01077770013", viaNotification = true)
    @Test fun d_bothWaysOnce() = round("01077770014", twice = true)
}
