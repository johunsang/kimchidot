package com.kekestudio.kimchi

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 영화·아이돌·택배·영상 카드의 단추를 실제로 눌러 본다.
 * 읽는 것(소식·예매·배송)은 대화에 답이 오고, 보는 것(예고편·뮤비)은 유튜브 앱이나 화면 위 재생 창으로 뜬다. 브라우저 칸은 열리지 않는다.
 */
@RunWith(AndroidJUnit4::class)
class CardButtonsMoreLiveTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val me get() = inst.targetContext.packageName
    private fun root() = inst.uiAutomation.rootInActiveWindow
    private fun all(text: String) = root()?.findAccessibilityNodeInfosByText(text).orEmpty()
    private fun exact(text: String) = all(text).filter { it.text?.toString() == text }
    private fun top(): String { var n = ""; inst.runOnMainSync { n = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()?.javaClass?.simpleName.orEmpty() }; return n }
    private fun shot(name: String) { SystemClock.sleep(800); val bmp = inst.uiAutomation.takeScreenshot() ?: return
        java.io.File(inst.targetContext.getExternalFilesDir(null), name).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    private fun idle(ms: Long) { SystemClock.sleep(2500); val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { if (all("동작 중").isEmpty()) { SystemClock.sleep(1500); if (all("동작 중").isEmpty()) return }; SystemClock.sleep(500) }
        throw AssertionError("일이 끝나지 않음") }
    private fun stayedInChat(step: String) { assertEquals("$step: 다른 화면으로 넘어감", "MainActivity", top()); assertEquals("$step: 다른 앱이 앞에 있음", me, root()?.packageName?.toString())
        assertTrue("$step: 브라우저 창이 열려 있음", all("미리보기").none { it.isVisibleToUser })
        val tool = root()?.let { texts(it) }.orEmpty().firstOrNull { TOOL.containsMatchIn(it) }
        assertNull("$step: 대화에 내부 도구 이름이 보임: $tool", tool) }
    /** 화면에 보이면 안 되는 내부 도구 이름(영문_영문) */
    private val TOOL = Regex("\\b(?:show_[a-z]+|youtube_[a-z]+|video_download|web_search|idol_info|movie_[a-z]+|ott_where|map_places|where_am_i)\\b")
    /** 닫기 단추가 화면에 보이고 다른 앱 창(유튜브 작은 재생 창 등)에 가리지 않는다 */
    private fun closeVisible(close: AccessibilityNodeInfo, step: String) {
        assertTrue("$step: 닫기 단추가 화면에 안 보임", close.isVisibleToUser)
        val b = android.graphics.Rect().also { close.getBoundsInScreen(it) }
        val cover = inst.uiAutomation.windows.filter { w -> w.root?.packageName?.toString().let { it != null && it != me && it != "com.android.systemui" } }
            .firstOrNull { w -> android.graphics.Rect().also { w.getBoundsInScreen(it) }.let { android.graphics.Rect.intersects(it, b) } }
        assertNull("$step: 닫기 단추가 다른 앱 창에 가림(${cover?.root?.packageName})", cover)
    }
    private fun click(n: AccessibilityNodeInfo) { var b: AccessibilityNodeInfo? = n; while (b != null && !b.isClickable) b = b.parent; assertTrue(requireNotNull(b).performAction(AccessibilityNodeInfo.ACTION_CLICK)) }
    private fun launch(i: Intent.() -> Unit): ActivityScenario<MainActivity> =
        ActivityScenario.launch(Intent(inst.targetContext, MainActivity::class.java).putExtra("clear_chat", true).apply(i))
    private fun ask(text: String) = launch { putExtra("ask", text).putExtra("solo", true) }
    private fun card(vararg c: JSONObject) = launch { putExtra("test_card", JSONArray(c.toList()).toString()) }
    private fun waitExact(text: String, ms: Long): AccessibilityNodeInfo? { val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { exact(text).firstOrNull()?.let { return it }; SystemClock.sleep(400) }; return null }
    private fun waitPkg(pkg: String, ms: Long): Boolean { val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) { if (root()?.packageName?.toString() == pkg) return true; SystemClock.sleep(300) }; return false }
    private fun backToChat() { repeat(6) { if (root()?.packageName?.toString() == me) return; inst.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); SystemClock.sleep(1200) }
        assertEquals("뒤로 눌러도 대화로 돌아오지 않음", me, root()?.packageName?.toString()) }
    private fun noWrongLine() = assertTrue("답 위에 '실행 결과를 확인하지 못했어요'가 붙음", all("실행 결과를 아직 확인하지 못했어요").isEmpty())
    private fun texts(n: AccessibilityNodeInfo, out: MutableList<String> = mutableListOf()): List<String> { n.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        for (i in 0 until n.childCount) n.getChild(i)?.let { texts(it, out) }; return out }
    private val YT = "com.google.android.youtube"
    private fun log(s: String) = android.util.Log.i("KimchiTest", s)

    /** 영화: 예고편(주소가 없으면 예고편을 찾아 영상 카드로 답 → 유튜브 앱), OTT 딱지, 👍 → 대화에 답 */
    @Test fun movieButtons() {
        val sc = ask("영화 듄 파트2 정보 알려줘")
        val trailer = waitExact("예고편", 150_000); idle(120_000); stayedInChat("영화 찾기"); shot("m-1-movies.png")
        assertNotNull("영화 카드의 예고편 단추가 없음", trailer)
        click(exact("예고편").first()); SystemClock.sleep(2500)
        if (root()?.packageName?.toString() == YT) { shot("m-2-trailer.png"); backToChat(); stayedInChat("예고편 닫기") }
        else { idle(180_000); stayedInChat("예고편 찾기"); shot("m-2-trailer.png")
            assertTrue("예고편 부탁이 대화에 없음", all("예고편 영상 보여줘").isNotEmpty()); noWrongLine()
            val yt = exact("▶ 유튜브 앱").firstOrNull(); assertNotNull("예고편 답에 영상 카드가 없음", yt)
            assertTrue("영상 카드에 예고편 영상이 없음", (all("예고") + all("Trailer") + all("trailer")).any { it.text?.toString().let { t -> t != null && t != "예고편" && !t.contains("보여줘") } })
            click(yt!!); assertTrue("예고편이 유튜브 앱으로 열리지 않음", waitPkg(YT, 15_000)); shot("m-2b-yt.png"); backToChat(); stayedInChat("유튜브 앱") }
        click(exact("👍").first()); idle(150_000); stayedInChat("영화 👍"); shot("m-3-liked.png")
        assertTrue("👍 부탁이 대화에 없음", all("재밌게 봤어").isNotEmpty()); noWrongLine()
        assertTrue("👍 답에 추천 영화 카드가 없음", exact("예고편").size >= 2)
        // OTT 딱지: 그 앱이 있으면 앱으로, 없으면 화면 위 창으로. 어느 쪽이든 브라우저 칸은 열리지 않고 돌아올 수 있어야 한다
        val ott = all("▶ ").firstOrNull { it.text?.toString()?.startsWith("▶ ") == true && it.text?.toString() != "▶ 유튜브 앱" }
        if (ott == null) log("movie: OTT 딱지가 없는 답") else { val name = ott.text.toString(); click(ott); SystemClock.sleep(4000); shot("m-4-ott.png")
            val pkg = root()?.packageName?.toString(); log("movie: $name → $pkg, 닫기 ${exact("✕  닫기").size}")
            if (pkg == me) { val close = exact("✕  닫기").firstOrNull(); assertNotNull("$name: 앱도 창도 뜨지 않음", close); closeVisible(close!!, "$name 창"); click(close); SystemClock.sleep(1000) } else backToChat()
            stayedInChat("OTT 닫기") }
        runCatching { sc.close() }
    }

    /** 아이돌: 일정·소식 줄, 뮤비·예매 단추 */
    @Test fun idolButtons() {
        val mv = inst.targetContext.getString(R.string.t_ic_mv)
        val sc = ask("아이유 요즘 뭐 해?")
        val btn = waitExact(mv, 150_000); idle(120_000); stayedInChat("아이돌 찾기"); shot("i-1-idol.png")
        assertNotNull("아이돌 카드의 뮤비 단추가 없음", btn)
        // 카드 상자 = 단추 → 줄 → 가로 스크롤 → 상자. 그 안의 누를 수 있는 줄이 일정·소식
        val box = requireNotNull(exact(mv).first().parent?.parent?.parent)
        val rows = (0 until box.childCount).mapNotNull { box.getChild(it) }.filter { it.isClickable }
        log("idol: 누를 수 있는 줄 ${rows.size}개")
        assertTrue("아이돌 카드에 일정·소식 줄이 없음", rows.isNotEmpty())
        rows.forEach { r -> val t = texts(r).joinToString(" "); log("idol row: $t")
            assertTrue("다른 가수 기사가 섞임: $t", t.contains("아이유") || t.contains("IU", ignoreCase = false))
            assertFalse("곁들이 언급 기사가 섞임: $t", Regex("아이유(?:도|처럼)").containsMatchIn(t)) }
        run {
            val title = texts(rows.first()).maxByOrNull { it.length }.orEmpty()
            assertTrue(rows.first().performAction(AccessibilityNodeInfo.ACTION_CLICK)); SystemClock.sleep(2500)
            if (root()?.packageName?.toString() == YT) { shot("i-2-row-video.png"); backToChat() }
            else { idle(180_000); stayedInChat("아이돌 줄"); shot("i-2-row.png")
                assertTrue("줄 부탁이 대화에 없음: $title", all("핵심만 알려줘").isNotEmpty() || all("예매 일정과 방법").isNotEmpty()); noWrongLine() }
        }
        click(exact(mv).first()); idle(180_000); stayedInChat("뮤비"); shot("i-3-mv.png"); noWrongLine()
        // 뮤비 답이 영상 카드면 유튜브 앱 단추도 눌러 본다
        val ytBtn = exact("▶ 유튜브 앱").firstOrNull(); assertNotNull("뮤비 답에 영상 카드가 없음", ytBtn)
        click(ytBtn!!); assertTrue("영상이 유튜브 앱으로 열리지 않음", waitPkg(YT, 15_000)); shot("i-4-yt.png"); backToChat(); stayedInChat("유튜브 앱")
        val ticket = inst.targetContext.getString(R.string.t_ic_ticket)
        exact(ticket).firstOrNull()?.let { click(it); idle(180_000); stayedInChat("예매"); shot("i-5-ticket.png"); assertTrue("예매 부탁이 대화에 없음", all("더 자세히 알려줘").isNotEmpty()); noWrongLine() } ?: log("idol: 예매 단추가 없는 답")
        runCatching { sc.close() }
    }

    /** 택배: 배송 조회 단추와 카드 몸통 → 대화에 답(판매처를 부르지 않게 카드만 그려서 누른다) */
    @Test fun deliveryButtons() {
        val items = JSONArray()
            .put(JSONObject().put("title", "무선 이어폰").put("source", "CJ대한통운").put("status", "배송중").put("date", "11/21").put("track", "https://trace.cjlogistics.com/next/tracking.html?wblNo=123456789012"))
            .put(JSONObject().put("title", "보조배터리").put("source", "한진택배").put("status", "배송완료").put("url", "https://www.hanjin.com/kor/CMS/DeliveryMgr/WaybillResult.do?wblnum=123456789012"))
        val sc = card(JSONObject().put("type", "deliveries").put("title", "오는 중인 택배").put("items", items))
        assertNotNull("배송 조회 단추가 없음", waitExact("배송 조회", 20_000)); shot("d-1-deliveries.png")
        click(exact("배송 조회").first()); idle(180_000); stayedInChat("배송 조회"); shot("d-2-track.png")
        assertTrue("배송 부탁이 대화에 없음", all("어디까지 왔는지 알려줘").isNotEmpty()); assertTrue("상품 이름이 부탁에 없음", all("‘무선 이어폰’").isNotEmpty()); noWrongLine()
        // 조회 단추가 없는 줄은 카드 몸통을 누른다
        val body = all("보조배터리").firstOrNull { it.text?.toString()?.startsWith("[한진택배]") == true }
        assertNotNull("둘째 택배 줄이 없음", body); click(body!!); idle(180_000); stayedInChat("택배 줄"); shot("d-3-row.png")
        assertTrue("둘째 줄 부탁이 대화에 없음", all("‘보조배터리’").isNotEmpty()); noWrongLine()
        runCatching { sc.close() }
    }

    /** 영상: 유튜브가 아닌 영상은 화면 위 재생 창, 닫으면 대화로. 유튜브는 앱으로. 내용 요약은 대화에 답 */
    @Test fun videoButtons() {
        val movie = JSONObject().put("type", "movies").put("title", "시험 영화").put("items", JSONArray().put(JSONObject().put("title", "재생 창 시험").put("meta", "2026").put("trailer", "https://vimeo.com/76979871")))
        val videos = JSONObject().put("type", "videos").put("title", "시험 영상").put("items", JSONArray()
            .put(JSONObject().put("title", "김치닷 예약 모드").put("url", "https://youtu.be/5AW6vQXgv3o").put("channel", "김치닷"))
            .put(JSONObject().put("title", "김치닷 회의록").put("url", "https://youtu.be/cGlO0DsnIbg").put("channel", "김치닷")))
        val sc = card(movie, videos)
        assertNotNull(waitExact("예고편", 20_000)); shot("v-1-cards.png")
        click(exact("예고편").first())
        val close = waitExact("✕  닫기", 15_000); SystemClock.sleep(5000); shot("v-2-viewer.png")
        assertNotNull("재생 창이 뜨지 않음", close); assertEquals("재생 창이 다른 앱으로 넘어감", me, root()?.packageName?.toString()); closeVisible(close!!, "재생 창")
        click(close!!); SystemClock.sleep(1000); assertTrue("재생 창이 닫히지 않음", exact("✕  닫기").isEmpty()); stayedInChat("재생 창 닫기")
        // 뒤로 단추로도 닫힌다
        click(exact("예고편").first()); assertNotNull(waitExact("✕  닫기", 15_000)); inst.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); SystemClock.sleep(1200)
        assertTrue("뒤로 눌러도 재생 창이 남음", exact("✕  닫기").isEmpty()); stayedInChat("재생 창 뒤로")
        click(exact("▶ 유튜브 앱").first()); assertTrue("영상이 유튜브 앱으로 열리지 않음", waitPkg(YT, 15_000)); shot("v-3-yt.png"); backToChat(); stayedInChat("유튜브 앱")
        click(exact("내용 요약").first()); idle(240_000); stayedInChat("내용 요약"); shot("v-4-sum.png")
        assertTrue("요약 부탁이 대화에 없음", all("김치닷 예약 모드").size >= 2); noWrongLine()
        click(exact("모두 요약").first()); idle(300_000); stayedInChat("모두 요약"); shot("v-5-sum-all.png"); noWrongLine()
        assertTrue("모두 요약 부탁이 대화에 없음", all("하나씩 내용 요약해 줘").isNotEmpty())
        assertTrue("모두 요약 답에 영상 제목별 요약이 없음", all("김치닷 회의록").size >= 3)
        runCatching { sc.close() }
    }

    /** 다른 가수: 이름만 말해도 가수 카드, 소식 줄은 그 가수 이야기만, 뮤비 → 영상 카드 */
    @Test fun idolOthers() {
        val mv = inst.targetContext.getString(R.string.t_ic_mv)
        for ((q, names) in listOf("에스파 요즘 뭐 해?" to listOf("에스파", "aespa", "카리나", "지젤", "윈터", "닝닝"),
                                  "임영웅 근황 알려줘" to listOf("임영웅", "영웅"),
                                  "데이식스 요즘 어때?" to listOf("데이식스", "DAY6", "성진", "영케이", "원필", "도운"))) {
            val tag = names.first()
            val sc = ask(q)
            val btn = waitExact(mv, 150_000); idle(120_000); stayedInChat("$tag 찾기"); shot("io-$tag-1.png")
            assertNotNull("$tag: 가수 카드(뮤비 단추)가 없음", btn)
            val box = requireNotNull(exact(mv).first().parent?.parent?.parent)
            val rows = (0 until box.childCount).mapNotNull { box.getChild(it) }.filter { it.isClickable }
            rows.forEach { r -> val t = texts(r).joinToString(" "); log("idol $tag row: $t")
                assertTrue("$tag: 다른 가수 기사가 섞임: $t", names.any { t.contains(it, ignoreCase = true) }) }
            click(exact(mv).first()); idle(180_000); stayedInChat("$tag 뮤비"); shot("io-$tag-2.png"); noWrongLine()
            assertNotNull("$tag: 뮤비 답에 영상 카드가 없음", exact("▶ 유튜브 앱").firstOrNull())
            runCatching { sc.close() }
        }
    }

    /** 다른 영화: 카드에 예고편 단추가 늘 있고, 누르면 유튜브 앱 또는 예고편 영상 카드 */
    @Test fun movieOthers() {
        for ((q, tag) in listOf("영화 기생충 정보 알려줘" to "parasite", "인터스텔라 영화 정보" to "interstellar", "영화 범죄도시4 알려줘" to "roundup4")) {
            val sc = ask(q)
            val trailer = waitExact("예고편", 150_000); idle(120_000); stayedInChat("$tag 찾기"); shot("mo-$tag-1.png")
            assertNotNull("$tag: 영화 카드의 예고편 단추가 없음", trailer)
            click(exact("예고편").first()); SystemClock.sleep(2500)
            if (root()?.packageName?.toString() == YT) { shot("mo-$tag-2.png"); backToChat(); stayedInChat("$tag 예고편 닫기") }
            else { idle(180_000); stayedInChat("$tag 예고편 찾기"); shot("mo-$tag-2.png"); noWrongLine()
                assertTrue("$tag: 예고편 부탁이 대화에 없음", all("예고편 영상 보여줘").isNotEmpty())
                assertNotNull("$tag: 예고편 답에 영상 카드가 없음", exact("▶ 유튜브 앱").firstOrNull()) }
            inst.uiAutomation.executeShellCommand("am force-stop $YT").close()
            runCatching { sc.close() }
        }
    }
}
