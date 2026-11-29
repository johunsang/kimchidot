package com.kekestudio.kimchi

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

/** 화면을 눈으로 확인하거나 실제 문자로 시험하기 전에 시험폰에 보기 좋은 가게 정보와 예약을 넣는다(시험이 아니라 준비용, 일부러 되돌리지 않는다). 자동 응대는 끈다 */
@RunWith(AndroidJUnit4::class)
class SeedShop {
    @Test fun seed() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val ps = Shop.PRESETS.first { it.kind == "미용실" }
        Shop.saveProfile(ctx, JSONObject().put("on", true).put("sms", true).put("auto", false).put("name", "봄미용실").put("kind", ps.kind).put("slot", ps.slot).put("cap", ps.cap).put("menu", ps.menu)
            .put("open", "10:00").put("close", "20:00").put("closed", "월").put("addr", "서울 마포구 양화로 100, 2층").put("way", "2호선 홍대입구역 9번 출구에서 걸어서 3분"))
        Shop.saveBookings(ctx, JSONArray())
        val d0 = Shop.today(); val d1 = Shop.dayPlus(1)
        Shop.add(ctx, "01055557777", "박지수", d0, "15:00", 1, "커트", "전화", "ok")
        Shop.add(ctx, "01033334444", "이하나", d0, "16:00", 1, "펌", "", "req")
        Shop.add(ctx, "01022221111", "김민지", d0, "18:30", 1, "염색", "직접", "ok")
        Shop.add(ctx, "01077778888", "최서연", d1, "11:00", 1, "커트", "", "ok")
        Shop.add(ctx, "01099990000", "정우성", d1, "14:00", 1, "펌", "전화", "req")
        android.os.SystemClock.sleep(2000)   // 저장이 디스크에 내려가기 전에 시험 프로세스가 끝나지 않게
    }
}
