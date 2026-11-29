package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.movie.MovieParse
import com.kekestudio.kimchi.tools.movie.RecoAsk
import com.kekestudio.kimchi.tools.movie.Title
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** 영화 정보·OTT·추천 정리 로직 */
class MovieInfoTest {
    private val search = """{"results":[
        {"media_type":"person","id":1,"name":"봉준호"},
        {"media_type":"tv","id":93405,"name":"오징어 게임","original_name":"오징어 게임","first_air_date":"2021-09-17","poster_path":"/sq.jpg","vote_average":7.9,"vote_count":15000,"genre_ids":[10759,9648,18],"popularity":300},
        {"media_type":"movie","id":496243,"title":"기생충","original_title":"기생충","release_date":"2019-05-30","poster_path":"/p.jpg","vote_average":8.5,"vote_count":19000,"genre_ids":[35,53,18],"popularity":80,"overview":"전원 백수로 살 길 막막하지만"},
        {"media_type":"movie","id":999,"title":"기생충: 흑백판","original_title":"Parasite B&W","release_date":"2020-01-01","poster_path":"/b.jpg","vote_average":8.0,"vote_count":50,"genre_ids":[18],"popularity":5}]}"""

    @Test fun searchAndBest() {
        val l = MovieParse.results(search)
        assertEquals(3, l.size)   // 사람은 뺀다
        val t = MovieParse.best(l, "기생충")!!
        assertEquals(496243, t.id); assertEquals("movie", t.kind); assertEquals("2019", t.year)
        assertEquals(MovieParse.IMG + "/p.jpg", t.poster)
        assertEquals(93405, MovieParse.best(l, "오징어게임")!!.id)   // 띄어쓰기 무시
        assertEquals("tv", MovieParse.best(l, "오징어 게임", kind = "tv")!!.kind)
        assertNull(MovieParse.best(emptyList(), "x"))
    }

    private val detail = """{"id":496243,"title":"기생충","original_title":"기생충","release_date":"2019-05-30","runtime":132,"poster_path":"/p.jpg",
        "vote_average":8.5,"vote_count":19000,"genres":[{"id":35,"name":"코미디"},{"id":53,"name":"스릴러"}],"overview":"전원 백수",
        "credits":{"cast":[{"name":"송강호"},{"name":"이선균"},{"name":"조여정"},{"name":"최우식"},{"name":"박소담"}],"crew":[{"job":"Director","name":"봉준호"},{"job":"Writer","name":"한진원"}]},
        "videos":{"results":[{"site":"YouTube","type":"Teaser","key":"tz","iso_639_1":"en"},{"site":"YouTube","type":"Trailer","key":"en1","iso_639_1":"en"},{"site":"YouTube","type":"Trailer","key":"ko1","iso_639_1":"ko"}]},
        "watch/providers":{"results":{"KR":{"link":"x","flatrate":[{"provider_name":"Netflix"},{"provider_name":"Netflix basic with Ads"},{"provider_name":"wavve"},{"provider_name":"Unknown TV"}],
            "rent":[{"provider_name":"Google Play Movies"},{"provider_name":"wavve"}],"buy":[{"provider_name":"Apple TV"}]},"US":{"flatrate":[{"provider_name":"Hulu"}]}}},
        "release_dates":{"results":[{"iso_3166_1":"US","release_dates":[{"certification":"R"}]},{"iso_3166_1":"KR","release_dates":[{"certification":"15"}]}]}}"""

    @Test fun detailCard() {
        val c = MovieParse.detail(detail, "movie")!!
        assertEquals("기생충", c.getString("title"))
        assertEquals("", c.getString("original"))   // 같은 제목이면 비운다
        assertEquals("2019 · 코미디·스릴러 · 2시간 12분 · 15세", c.getString("meta"))
        assertEquals("감독 봉준호 · 출연 송강호, 이선균, 조여정, 최우식", c.getString("people"))
        assertEquals("8.5", c.getString("rating"))
        assertEquals("https://www.youtube.com/watch?v=ko1", c.getString("trailer"))   // 한국어 예고편 먼저
        val pv = c.getJSONArray("providers")
        val names = List(pv.length()) { pv.getJSONObject(it).getString("name") + "/" + pv.getJSONObject(it).getString("kind") }
        assertEquals(listOf("넷플릭스/구독", "웨이브/구독", "구글 플레이/대여", "애플TV/구매"), names)   // 같은 곳 한 번, 모르는 곳 빼기, 미국 무시
        assertNull(MovieParse.detail("{}", "movie"))
    }

    @Test fun serviceNames() {
        assertEquals("쿠팡플레이", MovieParse.service("Coupang Play"))
        assertEquals("티빙", MovieParse.service("TVING"))
        assertEquals("디즈니+", MovieParse.service("Disney Plus"))
        assertEquals("왓챠", MovieParse.service("Watcha"))
        assertEquals("넷플릭스", MovieParse.serviceWord("넷플에 오징어게임 있어?"))
        assertNull(MovieParse.serviceWord("영화 추천"))
        assertEquals("2시간", MovieParse.runtimeText(120)); assertEquals("45분", MovieParse.runtimeText(45)); assertEquals("", MovieParse.runtimeText(0))
    }

    @Test fun theaters() {
        val today = LocalDate.of(2026, 11, 13)
        val t = Title(1, "movie", "주토피아 2", date = "2026-11-26")
        assertTrue(MovieParse.inTheaters(t, listOf("주토피아 2"), today))   // 박스오피스에 있으면
        assertFalse(MovieParse.inTheaters(t, emptyList(), today))          // 개봉 전
        assertTrue(MovieParse.inTheaters(t.copy(date = "2026-10-20"), emptyList(), today))
        assertFalse(MovieParse.inTheaters(t.copy(date = "2026-01-01"), emptyList(), today))
        assertFalse(MovieParse.inTheaters(t.copy(kind = "tv", date = "2026-11-01"), emptyList(), today))
    }

    @Test fun boxoffice() {
        val kobis = """{"boxOfficeResult":{"dailyBoxOfficeList":[{"rank":"1","movieNm":"하얼빈","openDt":"2024-12-24","audiAcc":"4123456"},{"rank":"2","movieNm":"소방관","openDt":"2024-12-04","audiAcc":"3000000"}]}}"""
        val l = MovieParse.boxoffice(kobis)
        assertEquals(2, l.size); assertEquals("하얼빈", l[0].title); assertEquals(4123456L, l[0].audiAcc)
        val server = """{"items":[{"rank":1,"title":"하얼빈","openDt":"2024-12-24","audiAcc":5}]}"""
        assertEquals("하얼빈", MovieParse.boxoffice(server).single().title)
        assertTrue(MovieParse.boxoffice("oops").isEmpty())
    }

    private val saSearch = """[
        {"itemType":"show","showType":"movie","id":"273","imdbId":"tt6751668","tmdbId":"movie/496243","title":"Parasite","overview":"Meet the Park Family","releaseYear":2019,"originalTitle":"기생충",
         "genres":[{"id":"drama","name":"Drama"},{"id":"thriller","name":"Thriller"}],"directors":["Bong Joon Ho"],"cast":["Song Kang-ho","Lee Sun-kyun","Cho Yeo-jeong","Choi Woo-shik","Park So-dam"],
         "rating":85,"runtime":131,"imageSet":{"verticalPoster":{"w240":"https://cdn.movieofthenight.com/p240.jpg","w360":"https://cdn.movieofthenight.com/p360.jpg"}},
         "streamingOptions":{"kr":[{"service":{"id":"apple"},"type":"rent","link":"https://tv.apple.com/kr/movie/parasite/x"},{"service":{"id":"apple"},"type":"buy","link":"https://tv.apple.com/kr/movie/parasite/x"},
           {"service":{"id":"netflix"},"type":"subscription","link":"https://www.netflix.com/title/81221938"},{"service":{"id":"zee5"},"type":"subscription","link":"https://zee5"}]}},
        {"itemType":"show","showType":"movie","imdbId":"tt0084472","tmdbId":"movie/48311","title":"Parasite","originalTitle":"Parasite","releaseYear":1982,"rating":42,"streamingOptions":{}},
        {"itemType":"show","showType":"series","imdbId":"tt10919420","tmdbId":"tv/93405","title":"Squid Game","originalTitle":"오징어 게임","firstAirYear":2021,"seasonCount":3,"creators":["Hwang Dong-hyuk"],"rating":80,"streamingOptions":{"kr":[]}}]"""

    @Test fun streamingAvailability() {
        val l = MovieParse.saList(saSearch)
        assertEquals(3, l.size)
        val best = MovieParse.saBest(l, "Parasite")!!
        assertEquals("tt6751668", best.getString("imdbId"))                     // 같은 제목 중 한국에서 볼 곳 있는 것
        assertEquals("tt0084472", MovieParse.saBest(l, "x", "tt0084472")!!.getString("imdbId"))   // IMDb ID 먼저
        val t = MovieParse.saTitle(best)
        assertEquals("기생충", t.title); assertEquals("Parasite", t.original); assertEquals(496243, t.id); assertEquals(8.5, t.rating, 0.01)
        val c = MovieParse.saCard(best)
        assertEquals("2019 · 드라마·스릴러 · 2시간 11분", c.getString("meta"))
        assertEquals("감독 Bong Joon Ho · 출연 Song Kang-ho, Lee Sun-kyun, Cho Yeo-jeong, Choi Woo-shik", c.getString("people"))
        val pv = c.getJSONArray("providers")
        assertEquals(listOf("넷플릭스/구독", "애플TV/대여"), List(pv.length()) { pv.getJSONObject(it).let { p -> p.getString("name") + "/" + p.getString("kind") } })   // 구독 먼저, 모르는 곳 빼기
        assertEquals("https://www.netflix.com/title/81221938", c.getJSONObject("links").getString("넷플릭스"))
        assertEquals("https://cdn.movieofthenight.com/p360.jpg", c.getString("image"))
        assertEquals("tt6751668", c.getString("imdb"))
        assertEquals("평점 8.5", MovieParse.scoreLine(c))   // SA 점수를 TMDB 로 부르지 않는다
        val tv = MovieParse.saCard(l[2])
        assertEquals("오징어 게임", tv.getString("title")); assertEquals("tv", tv.getString("kind")); assertTrue(tv.getString("meta").contains("시즌 3"))
        assertEquals("연출 Hwang Dong-hyuk", tv.getString("people")); assertEquals(0, tv.getJSONArray("providers").length())
        assertTrue(MovieParse.saList("oops").isEmpty())
    }

    @Test fun saNewAndNetflix() {
        val j = """{"changes":[{"changeType":"new","showId":"86","timestamp":1794528000},{"changeType":"new","showId":"86","timestamp":1794528000},{"changeType":"removed","showId":"9","timestamp":1794528000},{"changeType":"new","showId":"404","timestamp":1}],
            "shows":{"86":{"showType":"movie","title":"Interstellar","originalTitle":"Interstellar","releaseYear":2014},"9":{"title":"x"}},"hasMore":true}"""
        val l = MovieParse.saNew(j)
        assertEquals(1, l.size)   // 같은 작품 한 번, 빠진 것·모르는 작품 빼기
        assertEquals("Interstellar", l[0].second.getString("title")); assertEquals("2026-11-13", l[0].first)
        assertEquals("81221938", MovieParse.netflixId("https://www.netflix.com/title/81221938"))
        assertEquals("81221938", MovieParse.netflixId("https://www.netflix.com/kr/title/81221938?x=1"))
        assertEquals("", MovieParse.netflixId("https://tv.apple.com/kr/movie/x"))
        assertEquals("넷플릭스 오리지널 · 등급 15+", MovieParse.netflixNote("""[{"titleId":"1","details":{"isOriginal":true,"maturity":{"rating":{"value":"15+"}}}}]"""))
        assertEquals("등급 R", MovieParse.netflixNote("""[{"titleId":"1","details":{"isOriginal":false,"maturity":{"rating":{"value":"R"}}}}]"""))
        assertEquals("", MovieParse.netflixNote("[]"))
        assertEquals("netflix", com.kekestudio.kimchi.tools.movie.MovieApi.saCatalog("넷플릭스")); assertNull(com.kekestudio.kimchi.tools.movie.MovieApi.saCatalog("티빙"))
    }

    @Test fun askParse() {
        val w = RecoAsk.parse("오늘 저녁 둘이 볼 가벼운 코미디")
        assertTrue(35 in w.genres); assertTrue(27 in w.without); assertEquals(120, w.maxRuntime); assertEquals("movie", w.kind)
        assertTrue(16 in w.without && 10751 in w.without)   // 둘이 → 애니·가족 빼기
        assertTrue(16 in RecoAsk.parse("둘이 볼 애니").genres)
        val d = RecoAsk.parse("넷플릭스 정주행할 한국 드라마 추천")
        assertEquals("tv", d.kind); assertEquals("넷플릭스", d.service); assertTrue(d.korean); assertFalse(18 in d.genres)
        // "한국 OTT"의 한국은 작품 국적이 아니다
        listOf("한국ott추천해줘", "한국 OTT에서 볼 만한 거 추천해줘", "국내 OTT에서 볼 영화", "한국에서 볼 수 있는 작품", "OTT 추천").forEach { assertFalse(it, RecoAsk.parse(it).korean) }
        listOf("한국 영화 추천", "국내 드라마 뭐 볼까", "K-드라마 추천", "Korean drama on Netflix", "韩剧推荐").forEach { assertTrue(it, RecoAsk.parse(it).korean) }
        val k = RecoAsk.parse("아이랑 볼 애니 1시간 반 말고 90분 이내")
        assertTrue(16 in k.genres); assertTrue(27 in k.without); assertEquals(90, k.maxRuntime)
    }

    @Test fun tasteAndRank() {
        val mem = listOf("집은 강남", RecoAsk.memo("liked", "기생충"), RecoAsk.memo("seen", "극한직업"), RecoAsk.memo("disliked", "곤지암"))
        val t = RecoAsk.taste(mem)
        assertEquals(listOf("기생충"), t.liked); assertEquals(setOf("기생충", "극한직업", "곤지암"), t.seen.toSet()); assertEquals(listOf("곤지암"), t.disliked)
        assertEquals("🎬 좋아함: 기생충", RecoAsk.memo("liked", " 기생충 "))

        fun m(id: Int, name: String, g: List<Int>, r: Double = 7.0, votes: Int = 1000) = Title(id, "movie", name, poster = "/x.jpg", rating = r, votes = votes, genres = g)
        val want = RecoAsk.parse("가벼운 코미디")
        val seeds = listOf(listOf(m(1, "살인의 추억", listOf(80, 18)), m(2, "써니", listOf(35, 18))), listOf(m(2, "써니", listOf(35, 18))))
        val disc = listOf(m(3, "극한직업", listOf(35, 28)), m(4, "공포 영화", listOf(27, 35)), m(5, "엑시트", listOf(35, 28), 7.2), m(6, "평가 적음", listOf(35), votes = 3), m(2, "써니", listOf(35, 18)))
        val r = RecoAsk.rank(seeds, disc, want, t.seen)
        assertEquals("써니", r.first().title)                // 두 작품 추천에 다 나옴 + 코미디
        assertFalse(r.any { it.title == "극한직업" })          // 본 것 빼기
        assertFalse(r.any { it.id == 4 })                      // 가벼운 → 공포 빼기
        assertFalse(r.any { it.id == 6 })                      // 평가 적은 것 빼기
        assertTrue(r.indexOfFirst { it.id == 5 } < r.indexOfFirst { it.id == 1 })   // 코미디가 범죄보다 앞
    }

    @Test fun cardJsonShape() {
        val c = MovieParse.card(Title(7, "tv", "더 글로리", "The Glory", "2022", genres = listOf(18, 80), votes = 900, rating = 8.2), seasons = 2, rank = 3)
        assertEquals("2022 · 드라마·범죄 · 시즌 2", c.getString("meta"))
        assertEquals(3, c.getInt("rank")); assertEquals("https://www.themoviedb.org/tv/7", c.getString("url"))
        assertEquals(0, JSONObject(c.toString()).getJSONArray("providers").length())
    }

    @Test fun omdbScores() {
        val j = """{"Title":"Parasite","imdbRating":"8.5","Metascore":"96","Ratings":[{"Source":"Internet Movie Database","Value":"8.5/10"},{"Source":"Rotten Tomatoes","Value":"99%"},{"Source":"Metacritic","Value":"96/100"}],"Response":"True"}"""
        val s = MovieParse.omdb(j)!!
        assertEquals(MovieParse.Scores("8.5", "99%", "96"), s)
        assertNull(MovieParse.omdb("""{"Response":"False","Error":"Invalid API key!"}"""))
        val na = MovieParse.omdb("""{"imdbRating":"N/A","Metascore":"N/A","Ratings":[],"Response":"True"}""")!!
        assertEquals(MovieParse.Scores("", "", ""), na)
        val c = MovieParse.withScores(MovieParse.detail(detail, "movie")!!, s)
        assertEquals("IMDb ⭐ 8.5 · 🍅 99% · Ⓜ 96 · TMDB 8.5", MovieParse.scoreLine(c))
        assertEquals("TMDB 8.5", MovieParse.scoreLine(MovieParse.withScores(MovieParse.detail(detail, "movie")!!, null)))
    }

    @Test fun imdbIdFromDetail() {
        assertEquals("tt6751668", MovieParse.detail(detail.replaceFirst("{", "{\"imdb_id\":\"tt6751668\","), "movie")!!.getString("imdb"))
        val tv = """{"id":5,"name":"오징어 게임","first_air_date":"2021-09-17","external_ids":{"imdb_id":"tt10919420"}}"""
        assertEquals("tt10919420", MovieParse.detail(tv, "tv")!!.getString("imdb"))
        assertEquals("", MovieParse.detail("""{"id":5,"name":"x"}""", "tv")!!.getString("imdb"))
    }

    private val kmdb = """{"Query":"기생충","TotalCount":3,"Data":[{"CollName":"kmdb_new2","TotalCount":3,"Count":3,"Result":[
        {"DOCID":"K11111","title":" !HS 기생충 !HE ","titleEng":"Parasite","prodYear":"1982","repRlsDate":"","posters":"","genre":"공포","runtime":"85","rating":"18세관람가"},
        {"DOCID":"K17829","title":" !HS 기생충 !HE ","titleEng":"Parasite","titleOrg":"","prodYear":"2019","repRlsDate":"20190530","nation":"대한민국",
         "directors":{"director":[{"directorNm":"봉준호","directorEnNm":"BONG Joon-ho"}]},
         "actors":{"actor":[{"actorNm":"송강호"},{"actorNm":"이선균"},{"actorNm":"조여정"},{"actorNm":"최우식"},{"actorNm":"박소담"}]},
         "plots":{"plot":[{"plotLang":"영어","plotText":"All unemployed"},{"plotLang":"한국어","plotText":"전원백수로 살 길 막막하지만 사이는 좋은 기택 가족."}]},
         "runtime":"131","rating":"15세관람가","genre":"드라마,코미디,스릴러","kmdbUrl":"https://www.kmdb.or.kr/db/kor/detail/movie/K/17829",
         "posters":"http://file.koreafilm.or.kr/thm/02/99/16/90/tn_DPK017829.jpg|http://file.koreafilm.or.kr/thm/02/x.jpg",
         "vods":{"vod":[{"vodClass":"메인 예고편","vodUrl":"http://www.kmdb.or.kr/trailer/play/MK1234"}]}},
        {"DOCID":"K22222","title":"기생충 : 흑백판","titleEng":"Parasite B&W","prodYear":"2020","repRlsDate":"20200226","posters":"http://file.koreafilm.or.kr/b.jpg"}]}]}"""

    @Test fun kmdbParse() {
        val l = MovieParse.kmdbList(kmdb)
        assertEquals(3, l.size)
        assertEquals("기생충", MovieParse.kmdbClean(" !HS 기생충 !HE "))
        val b = MovieParse.kmdbBest(l, "기생충")!!
        assertEquals("K17829", b.getString("DOCID"))                 // 같은 제목 중 포스터 있고 최근 개봉
        assertEquals("K11111", MovieParse.kmdbBest(l, "기생충", "1982")!!.getString("DOCID"))
        val c = MovieParse.kmdbCard(b)
        assertEquals("기생충", c.getString("title")); assertEquals("Parasite", c.getString("original"))
        assertEquals("2019 · 드라마·코미디 · 2시간 11분 · 15세", c.getString("meta"))
        assertEquals("감독 봉준호 · 출연 송강호, 이선균, 조여정, 최우식", c.getString("people"))
        assertEquals("https://file.koreafilm.or.kr/thm/02/99/16/90/tn_DPK017829.jpg", c.getString("image"))   // http → https
        assertEquals("https://www.kmdb.or.kr/trailer/play/MK1234", c.getString("trailer"))
        assertTrue(c.getString("overview").startsWith("전원백수"))   // 한국어 줄거리 먼저
        assertEquals("2019-05-30", c.getString("date")); assertEquals("https://www.kmdb.or.kr/db/kor/detail/movie/K/17829", c.getString("url"))
        assertEquals("청불", MovieParse.kmdbCard(l[0]).getString("meta").substringAfterLast(" · "))
        assertTrue(MovieParse.kmdbList("""{ "Error" : 인증키가 필요합니다. }""").isEmpty())
    }

    @Test fun saGenres() {
        assertEquals("comedy", MovieParse.saGenre(35)); assertNull(MovieParse.saGenre(10759))
        assertEquals(listOf(35, 27), MovieParse.saGenreIds(JSONObject("""{"genres":[{"id":"comedy"},{"id":"horror"},{"id":"zzz"}]}""")))
    }
}
