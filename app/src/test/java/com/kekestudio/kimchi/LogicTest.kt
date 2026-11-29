package com.kekestudio.kimchi

import com.kekestudio.kimchi.phone.VideoEdit
import com.kekestudio.kimchi.phone.WebDownload
import com.kekestudio.kimchi.tools.youtube.MyVideoDownloadTool
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class YoutubeIdTest {
    private val t = MyVideoDownloadTool()
    @Test fun bareId() = assertEquals("Kn_U9j6ZC34", t.idOf("Kn_U9j6ZC34"))
    @Test fun watchUrl() = assertEquals("dQw4w9WgXcQ", t.idOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10s"))
    @Test fun shortUrl() = assertEquals("dQw4w9WgXcQ", t.idOf("https://youtu.be/dQw4w9WgXcQ?si=abc"))
    @Test fun shorts() = assertEquals("HSCGx_8Xv6I", t.idOf("https://youtube.com/shorts/HSCGx_8Xv6I"))
    @Test fun studio() = assertEquals("Kn_U9j6ZC34", t.idOf("https://studio.youtube.com/video/Kn_U9j6ZC34/edit"))
    @Test fun live() = assertEquals("abcdefghijk", t.idOf("https://www.youtube.com/live/abcdefghijk"))
    @Test fun spaces() = assertEquals("Kn_U9j6ZC34", t.idOf("  Kn_U9j6ZC34 "))
    @Test fun garbage() { assertNull(t.idOf("영상")); assertNull(t.idOf("https://naver.com")); assertNull(t.idOf("short")) }
}

class AnswerModeTest {
    @Test fun noAnswer() = assertEquals("**61*07052767871*11*20#", AnswerMode.onNoAnswer("070-5276-7871"))
    @Test fun noAnswerSec() = assertEquals("**61*07052767871*11*30#", AnswerMode.onNoAnswer("070 5276 7871", 30))
    @Test fun busy() = assertEquals("**67*07052767871#", AnswerMode.onBusy("+070-5276-7871".removePrefix("+")))
    @Test fun unreachable() = assertEquals("**62*07052767871#", AnswerMode.onUnreachable("(070)5276-7871"))
}

class AiProvidersTest {
    @Test fun geminiLatestPicksHighestPro() {
        val l = listOf("gemini-2.0-flash", "gemini-2.5-flash", "gemini-2.5-pro", "gemini-3-flash", "gemini-3-pro", "gemini-3-pro-image", "text-embedding-004")
        assertEquals("gemini-3-pro", AiProviders.latest("gemini", l))
    }
    @Test fun geminiLatestFlashWhenNoPro() = assertEquals("gemini-3.1-flash", AiProviders.latest("gemini", listOf("gemini-2.5-pro", "gemini-3.1-flash")))
    @Test fun claudeFirstSonnetOrOpus() = assertEquals("claude-opus-5-5", AiProviders.latest("claude", listOf("claude-haiku-5-5", "claude-opus-5-5", "claude-sonnet-5-5")))
    @Test fun deepseekChat() = assertEquals("deepseek-chat", AiProviders.latest("deepseek", listOf("deepseek-reasoner", "deepseek-chat")))
    @Test fun deepseekV4PicksFlash() = assertEquals("deepseek-flash", AiProviders.latest("deepseek", listOf("deepseek-flash", "deepseek-v4-pro")))
    /** 2026-11-13 실제 목록: 미리보기·날짜 붙은 변형 섞임 */
    private val real = listOf("gemini-2.5-computer-use-preview-10-2025", "gemini-2.5-flash", "gemini-2.5-flash-native-audio-preview-12-2025",
        "gemini-2.5-pro", "gemini-3-flash-preview", "gemini-3.1-pro-preview", "gemini-3.1-pro-preview-customtools", "gemini-3.5-flash",
        "gemini-3.5-flash-lite", "gemini-3.5-transcribe", "gemini-3.8-flash", "gemini-3.8-flash-tts", "gemini-3.8-live", "gemini-omni-1.2-flash",
        "gemini-robotics-er-2-preview", "gemini-flash-latest", "gemini-embedding-2", "gemini-nano-banana-2.1")
    @Test fun geminiLatestReal() = assertEquals("gemini-3.8-flash", AiProviders.latest("gemini", real))
    @Test fun geminiPreviewProCounts() = assertEquals("gemini-3.1-pro-preview", AiProviders.latest("gemini", listOf("gemini-2.5-pro", "gemini-3.1-pro-preview", "gemini-3-flash-preview")))
    @Test fun geminiSortedRealTopIsNewest() {
        val s = AiProviders.sortedModels("gemini", real)
        assertEquals("gemini-3.8-flash", s.first())
        listOf("live", "tts", "transcribe", "computer-use", "native-audio", "omni", "robotics", "embedding", "nano-banana", "customtools").forEach { bad -> assert(s.none { it.contains(bad) }) { bad } }
    }
    private val real4 = real + listOf("gemini-4-argon", "gemini-4-carbon", "gemini-4-hydrogen", "gemini-4-neon", "lyria-3.5", "genie-4", "antigravity-preview-latest")
    @Test fun gemini4Hydrogen() = assertEquals("gemini-4-hydrogen", AiProviders.latest("gemini", real4))
    @Test fun gemini4Sorted() {
        val s = AiProviders.sortedModels("gemini", real4)
        assertEquals("gemini-4-hydrogen", s.first())
        assertTrue(s.none { it.contains("lyria") || it.contains("genie") || it.contains("antigravity") })
    }
    @Test fun emptyNull() = assertNull(AiProviders.latest("gemini", emptyList()))
    @Test fun sortedDropsNonChat() {
        val s = AiProviders.sortedModels("gemini", listOf("gemini-2.5-flash", "imagen-4", "gemini-3-pro", "text-embedding-004", "gemini-2.5-flash-tts", "gemini-3-flash", "gemma-3"))
        assertEquals(listOf("gemini-3-pro", "gemini-3-flash", "gemini-2.5-flash"), s)
    }
    @Test fun sortedClaudeKeepsApiOrder() = assertEquals(listOf("b", "a"), AiProviders.sortedModels("claude", listOf("b", "a", "b")))
    @Test fun everyProviderHasLogoAndLabel() = AiProviders.ALL.forEach { assertTrue(it.label.isNotBlank()); assertNotEquals(0, it.logo) }
}

class BulkSmsTest {
    @Test fun nameFilled() = assertEquals("민수님 내일 10시", BulkSms.personalize("{이름}님 내일 10시", "민수"))
    @Test fun nameBlankCollapses() = assertEquals("님 내일 10시", BulkSms.personalize("{이름}님  내일   10시", ""))
    @Test fun noPlaceholder() = assertEquals("회의 10시", BulkSms.personalize("회의 10시", "민수"))
}

class SubsTest {
    @Test fun parse() {
        val a = JSONArray().put(JSONObject().put("start", 1.0).put("end", 2.5).put("text", " 안녕 "))
            .put(JSONObject().put("start", 3.0).put("text", "끝 없음")).put(JSONObject().put("start", 4).put("text", "  "))
        val s = VideoEdit.subsFrom(a)
        assertEquals(2, s.size)
        assertEquals("안녕", s[0].text); assertEquals(2.5, s[0].end, 0.0)
        assertEquals(6.0, s[1].end, 0.0)   // 끝이 없으면 시작+3초
    }
    @Test fun nullEmpty() = assertTrue(VideoEdit.subsFrom(null).isEmpty())
}

class WebDownloadTest {
    @Test fun koreanTitle() = assertEquals("내 영상 1.mp4", WebDownload.starName("attachment; filename=\"x.mp4\"; filename*=UTF-8''%EB%82%B4%20%EC%98%81%EC%83%81%201.mp4"))
    @Test fun noStar() = assertNull(WebDownload.starName("attachment; filename=\"x.mp4\""))
    @Test fun mime() {
        assertEquals("video/mp4", WebDownload.guess("a.MOV")); assertEquals("video/mp4", WebDownload.guess("a.webm"))
        assertEquals("image/jpeg", WebDownload.guess("a.jpeg")); assertEquals("image/png", WebDownload.guess("a.png"))
        assertEquals("application/octet-stream", WebDownload.guess("a.zip")); assertEquals("application/octet-stream", WebDownload.guess("noext"))
    }
}
