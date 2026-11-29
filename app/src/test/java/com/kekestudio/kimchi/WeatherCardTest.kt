package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.place.WeatherCard
import org.junit.Assert.*
import org.junit.Test

class WeatherCardTest {
    @Test fun kma() {
        val c = WeatherCard.from("현재 위치 지금 12.3°C, 흐림, 습도 70%, 바람 2.1m/s (기상청 동네예보, 대구)\n2026-11-14: 8~14°C, 비, 비 확률 60%\n2026-11-15: 5~12°C, 맑음, 비 확률 0%\n(출처: 기상청)")!!
        assertEquals("현재 위치 날씨", c.getString("title"))
        val r = c.getJSONArray("rows")
        assertEquals(3, r.length())
        assertEquals("12° 흐림", r.getJSONObject(0).getString("value"))
        assertEquals("오늘", r.getJSONObject(1).getString("label"))
        assertEquals("8~14° · 비 60%", r.getJSONObject(1).getString("value"))
        assertEquals("기상청 동네예보", c.getString("subtitle"))
    }
    @Test fun openMeteo() {
        val c = WeatherCard.from("부산 지금 15.2°C(체감 13.9°C), 구름 조금, 바람 8.0km/h\n2026-11-14: 9.1~16.4°C, 맑음, 비 확률 5%")!!
        assertEquals("15° 구름 조금 (체감 14°)", c.getJSONArray("rows").getJSONObject(0).getString("value"))
        assertEquals("9~16° · 비 5%", c.getJSONArray("rows").getJSONObject(1).getString("value"))
    }
    @Test fun notWeather() { assertNull(WeatherCard.from("‘어디’ 위치를 못 찾음")) }
}
