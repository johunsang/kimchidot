package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.map.PlaceResults
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PlaceResultsTest {
    private fun place(name: String, address: String = "") = JSONObject().put("name", name).put("address", address)

    @Test fun secondLookupKeepsFirstDestinationAndDoesNotAttachOrigin() {
        val results = PlaceResults()
        val gallery = place("그라운드시소 센트럴")
        val station = place("서울역")
        results.remember(JSONArray().put(gallery))
        results.remember(JSONArray().put(station))
        assertEquals(1, gallery.getInt("id"))
        assertEquals(2, station.getInt("id"))
        assertEquals(listOf(gallery), PlaceResults.destinations("서울역 근처 실내 장소로 그라운드시소 센트럴을 골랐어요.", results.all))
        assertTrue(PlaceResults.destinations("서울역 15번 출구에서 걸어서 카페일므디로 가세요.", results.all).isEmpty())
        assertTrue(PlaceResults.destinations("확인한 목적지가 없습니다.", results.all).isEmpty())
    }

    @Test fun stationInsideVenueNameIsNotASecondDestination() {
        val venue = place("롯데마트 제타플렉스 서울역점")
        val places = JSONArray().put(place("서울역")).put(venue)
        assertEquals(listOf(venue), PlaceResults.destinations("서울역에서 가까운 롯데마트 제타플렉스 서울역점을 추천해요.", places))
    }

    @Test fun duplicateNamesRequireAnAddress() {
        val places = JSONArray().put(place("중앙도서관", "강동구 고덕로 1")).put(place("중앙도서관", "수원시 지동로 2"))
        assertTrue(PlaceResults.destinations("중앙도서관", places).isEmpty())
        assertEquals("수원시 지동로 2", PlaceResults.destinations("중앙도서관 · 수원시 지동로 2", places).single().getString("address"))
    }
}
