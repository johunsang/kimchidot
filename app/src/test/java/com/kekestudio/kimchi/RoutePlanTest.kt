package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.transit.MyPlaces
import com.kekestudio.kimchi.tools.transit.RoutePlan
import org.junit.Assert.*
import org.junit.Test

/** 대중교통 경로 단계 정리: 네이버 지도 '상세보기' 화면 글자(강남역→서울역, tests 자료) */
class RoutePlanTest {
    private fun fx(n: String) = javaClass.classLoader!!.getResource("route/naver_gangnam_seoul_$n.txt")!!.readText()

    @Test fun subwayTransfer() {
        val r = RoutePlan.parseDetail(fx("d0"))
        assertEquals(36, r.min); assertEquals("09:43", r.arrive); assertEquals("1,650원", r.fare)
        assertEquals(1, r.transfers); assertEquals(8, r.walk)
        assertEquals("강남역", r.start); assertEquals("서울역", r.end); assertEquals("09:07", r.startTime)
        val rides = r.steps.filter { it.kind != "walk" }
        assertEquals(listOf("2호선", "4호선"), rides.map { it.line })
        val a = rides[0]
        assertEquals("강남역", a.from); assertEquals("사당역", a.to); assertEquals(4, a.stops)
        assertEquals("교대역 방면", a.dir); assertEquals("빠른환승: 6-1", a.fast); assertEquals("09:07", a.next); assertEquals("내선순환행", a.head)
        assertEquals("오른쪽", a.door)
        assertTrue(a.via.contains("교대역"))
        val b = rides[1]
        assertEquals("사당역", b.from); assertEquals("서울역", b.to); assertEquals(7, b.stops); assertEquals("빠른하차: 9-3", b.fast)
        // 순서: 2호선 → 걷기(사당 환승) → 4호선 → 걷기(출구에서 도착지)
        assertEquals(listOf("subway", "walk", "subway", "walk"), r.steps.map { it.kind })
        assertEquals(2, r.steps[1].min); assertEquals("155m", r.steps[1].dist); assertEquals("사당역", r.steps[1].to)
        assertEquals("서울역14번출구", r.steps[3].from); assertEquals("서울역", r.steps[3].to); assertEquals(6, r.steps[3].min)
        assertEquals("2호선 → 4호선", r.summary())
    }

    @Test fun walkFirstAndThreeLines() {
        val r = RoutePlan.parseDetail(fx("d2"))
        assertEquals(listOf("walk", "subway", "walk", "subway", "walk", "subway", "walk"), r.steps.map { it.kind })
        assertEquals("강남역7번출구", r.steps[0].to); assertEquals(2, r.steps[0].min); assertEquals("186m", r.steps[0].dist)
        assertEquals("신분당", r.steps[1].line); assertEquals("강남역", r.steps[1].from); assertEquals("신사역", r.steps[1].to)
        assertEquals(2, r.transfers); assertEquals("2,350원", r.fare)
    }

    @Test fun busArrivals() {
        val r = RoutePlan.parseDetail(fx("d3"))
        val bus = r.steps.filter { it.kind == "bus" }
        assertEquals(2, bus.size)
        assertEquals("강남역9번출구", bus[0].from); assertEquals("녹사평역", bus[0].to); assertEquals(11, bus[0].stops)
        assertTrue(bus[0].line, bus[0].line.contains("740"))
        assertTrue(bus[0].buses.first(), bus[0].buses.first().startsWith("740 13분"))
        assertEquals("동자동", bus[1].to)
        RoutePlan.fillTimes(r, 9 * 60 + 4)
        assertTrue(bus[0].eta, bus[0].eta.startsWith("13분 뒤 도착"))
        assertEquals("1,500원", r.fare)
    }

    @Test fun expressLine() {
        val r = RoutePlan.parseDetail(fx("d9"))
        val nine = r.steps.first { it.line == "9호선" }
        assertTrue(nine.express); assertEquals("신논현역", nine.from)
    }

    @Test fun timesFilled() {
        val r = RoutePlan.parseDetail(fx("d0"))
        RoutePlan.fillTimes(r, 9 * 60 + 4)
        assertEquals("09:07", r.steps[0].depart); assertEquals("09:16", r.steps[0].arrive)
        assertEquals("3분 뒤 출발", r.steps[0].eta)
        // 4호선은 09:21 열차(사당 도착 09:18 → 걷기 2분 → 09:21 탑승)
        assertEquals("09:21", r.steps[2].depart)
        assertTrue(RoutePlan.brief(r).contains("빠른환승"))
    }

    @Test fun fastestFirst() {
        assertEquals(listOf(1, 3, 0), RoutePlan.pickFastest(listOf(36, 35, 47, 36), listOf(1, 2, 1, 0)))
    }

    @Test fun urlsAndNames() {
        val a = RoutePlan.Place("강남역", 37.497942, 127.027621); val b = RoutePlan.Place("서울역", 37.554648, 126.970702)
        val u = RoutePlan.naverUrl(a, b)
        assertTrue(u, u.startsWith("https://map.naver.com/p/directions/14140650.08,4508742.63,")); assertTrue(u.endsWith("/-/transit"))
        assertTrue(RoutePlan.kakaoUrl(a, b).startsWith("https://map.kakao.com/link/from/"))
        assertEquals("강남역", RoutePlan.geoQuery("강남역9번출구")); assertEquals("강남역", RoutePlan.geoQuery("지하철2호선강남역(중)"))
        assertEquals("09:43", RoutePlan.clock("오전 9:43 도착")); assertEquals("13:05", RoutePlan.clock("오후 1:05"))
        assertEquals(65, RoutePlan.minutes("1시간 5분"))
    }

    @Test fun myPlaceWords() {
        assertEquals("home", MyPlaces.keyOf("집에 가는 길")); assertEquals("home", MyPlaces.keyOf("우리집"))
        assertEquals("work", MyPlaces.keyOf("회사까지 얼마나 걸려")); assertEquals("work", MyPlaces.keyOf("직장"))
        assertNull(MyPlaces.keyOf("강남역")); assertNull(MyPlaces.keyOf("집합건물"))
        assertTrue(MyPlaces.isHere("")); assertTrue(MyPlaces.isHere("내 위치")); assertTrue(MyPlaces.isHere("여기")); assertFalse(MyPlaces.isHere("서울역"))
    }
}
