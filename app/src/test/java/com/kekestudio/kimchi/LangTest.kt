package com.kekestudio.kimchi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** 다국어: 다섯 언어 모두 같은 키, 같은 %자리, 번역본에 한국어가 섞이지 않음 + 언어 고르기 */
class LangTest {
    private val res = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }
    private val dirs = listOf("values", "values-en", "values-zh-rCN", "values-zh-rTW", "values-ja")
    private val hangul = Regex("[가-힣]")
    private val fmt = Regex("%(\\d+\\$)?[sdf]")

    /** 폴더 안 모든 xml 의 <string>·<plurals> 이름→값 */
    private fun load(dir: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        File(res, dir).listFiles { f -> f.extension == "xml" }.orEmpty().sortedBy { it.name }.forEach { f ->
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
            for (tag in listOf("string", "plurals", "string-array")) {
                val nl = doc.getElementsByTagName(tag)
                for (i in 0 until nl.length) {
                    val e = nl.item(i) as org.w3c.dom.Element
                    if (e.getAttribute("translatable") == "false") continue
                    val k = e.getAttribute("name")
                    assertTrue("$dir/${f.name}: 키 겹침 $k", k !in out)
                    out[k] = e.textContent
                }
            }
        }
        return out
    }

    @Test fun allLanguagesHaveSameKeys() {
        val base = load("values")
        assertTrue("기본 문자열이 너무 적음", base.size > 4)
        for (d in dirs.drop(1)) {
            val m = load(d)
            val missing = base.keys - m.keys
            val extra = m.keys - base.keys
            assertTrue("$d 에 없는 키 ${missing.size}개: ${missing.take(20)}", missing.isEmpty())
            assertTrue("$d 에만 있는 키: ${extra.take(20)}", extra.isEmpty())
        }
    }

    @Test fun placeholdersMatch() {
        val base = load("values")
        for (d in dirs.drop(1)) {
            val m = load(d)
            base.forEach { (k, v) ->
                val want = fmt.findAll(v).map { it.value }.toList().sorted()
                val got = fmt.findAll(m[k] ?: return@forEach).map { it.value }.toList().sorted()
                assertEquals("$d/$k 의 %자리", want, got)
            }
        }
    }

    @Test fun translationsHaveNoHangul() {
        // 원문 고유명(예: 1345, 하이코리아)은 괄호 안 한글을 허용하지 않는다 → 번역본은 한글 0자
        // 예외: 키가 _ko 로 끝나는 것(한국어 문자 초안 예시 등)
        for (d in dirs.drop(1)) {
            val bad = load(d).filter { (k, v) -> !k.endsWith("_ko") && hangul.containsMatchIn(v) }
            assertTrue("$d 에 한국어가 남음 ${bad.size}개: ${bad.entries.take(10)}", bad.isEmpty())
        }
    }

    @Test fun normPicksSupportedLanguage() {
        assertEquals("ko", Lang.norm(Locale.KOREA))
        assertEquals("en", Lang.norm(Locale.UK))
        assertEquals("ja", Lang.norm(Locale.JAPAN))
        assertEquals("zh-CN", Lang.norm(Locale.SIMPLIFIED_CHINESE))
        assertEquals("zh-TW", Lang.norm(Locale.TRADITIONAL_CHINESE))
        assertEquals("zh-TW", Lang.norm(Locale.forLanguageTag("zh-Hant-HK")))
        assertEquals("zh-TW", Lang.norm(Locale.forLanguageTag("zh-HK")))
        assertEquals("zh-CN", Lang.norm(Locale.forLanguageTag("zh-Hans-SG")))
        assertEquals(null, Lang.norm(Locale.forLanguageTag("vi-VN")))
    }

    @Test fun tagsAndNamesCoverAll() {
        assertEquals(listOf("", "ko", "en", "zh-CN", "zh-TW", "ja"), Lang.TAGS)
        Lang.TAGS.drop(1).forEach { assertTrue(it, Lang.NAMES[it]!!.isNotBlank()) }
        // locales_config 와 같은 목록(폰 설정에서 고를 수 있는 언어)
        val cfg = File(res, "xml/locales_config.xml").readText()
        Lang.TAGS.drop(1).forEach { assertTrue("locales_config 에 $it", cfg.contains("\"$it\"")) }
        assertTrue(!Lang.ONLY_KO)
    }

    @Test fun wakeWordInOtherLanguages() {
        assertEquals("오늘 날씨", WakeWord.match("김치야 오늘 날씨"))
        assertEquals("what's the weather", WakeWord.match("Hey Kimchi, what's the weather"))
        assertEquals("天気は", WakeWord.match("キムチ 天気は"))
        assertEquals("今天天气", WakeWord.match("泡菜 今天天气"))
        assertEquals(null, WakeWord.match("I like kimchi stew"))
    }
}
