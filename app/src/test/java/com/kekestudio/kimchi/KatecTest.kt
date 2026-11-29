package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.kskill.Katec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 기준값은 PROJ(tmerc bessel +towgs84)로 계산 */
class KatecTest {
    private fun check(lat: Double, lon: Double, x: Double, y: Double) {
        val (gx, gy) = Katec.fromWgs84(lat, lon)
        assertEquals(x, gx, 2.0); assertEquals(y, gy, 2.0)
    }
    @Test fun points() {
        check(37.5665, 126.9780, 309910.14, 552073.35)
        check(37.26126126126126, 127.02758657506843, 313941.91, 518151.72)
        check(35.1796, 129.0756, 498164.72, 287275.01)
        check(33.4996, 126.5312, 263722.20, 101365.13)
    }
    @Test fun roundTrip() {
        for ((lat, lon) in listOf(37.5665 to 126.9780, 37.2612 to 127.0275, 35.1796 to 129.0756, 33.4996 to 126.5312)) {
            val (x, y) = Katec.fromWgs84(lat, lon); val (la, lo) = Katec.toWgs84(x, y)
            assertEquals(lat, la, 2e-5); assertEquals(lon, lo, 2e-5)
        }
        val (la, lo) = Katec.toWgs84(309910.14, 552073.35)
        assertEquals(37.5665, la, 3e-5); assertEquals(126.9780, lo, 3e-5)
    }
    @Test fun url() {
        val u = Katec.fixOpinetUrl("https://kskill.gimchi.app/v1/opinet/around?lat=37.5665&lng=126.9780&radius=3000&prodcd=B027")
        assertTrue(u, u.startsWith("https://kskill.gimchi.app/v1/opinet/around?radius=3000&prodcd=B027&x=3099") && u.contains("&y=5520"))
        assertEquals("https://kskill.gimchi.app/v1/opinet/around?x=309910&y=552073", Katec.fixOpinetUrl("https://kskill.gimchi.app/v1/opinet/around?x=309910&y=552073"))
    }
}

class GasNearbyTest {
    @Test fun wants() {
        assertTrue(GasNearby.wants("근처 최저가 주유소 찾아줘"))
        assertTrue(GasNearby.wants("가까운 주유소 싼 데 어디야"))
        assertTrue(!GasNearby.wants("수원역 근처 주유소 찾아줘"))
        assertTrue(!GasNearby.wants("주유소 창업 비용 알려줘"))
    }
}
