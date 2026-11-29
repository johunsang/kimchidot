package com.kekestudio.kimchi.phone

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.kekestudio.kimchi.OAuthManager
import com.kekestudio.kimchi.Prefs.gptKey
import com.kekestudio.kimchi.Prefs.gptModel
import com.kekestudio.kimchi.Prefs.oauthLoggedIn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * GPT 이미지 만들기·고치기, 영상 소리로 자막 뽑기.
 * 김치와 같은 ChatGPT 로그인(또는 사용자가 넣은 API 키)으로 OpenAI 를 직접 부른다(우리 서버 없음).
 */
object AiMedia {
    private val http = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(300, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()
    private const val IMAGE_MODEL = "gpt-image-1"

    // 그림·음성은 ChatGPT 로그인으로 막혀 있어 API 키가 있으면 키를 먼저 쓴다
    private fun bearer(ctx: Context): String = when {
        ctx.gptKey.isNotEmpty() -> ctx.gptKey
        ctx.oauthLoggedIn -> OAuthManager.validAccessToken(ctx) ?: error("로그인이 만료됐어요. 설정에서 다시 로그인")
        else -> error("설정에서 ChatGPT 로그인을 해 주세요")
    }

    data class Img(val uri: Uri?, val message: String)

    private fun sizeOf(s: String) = when (s) { "portrait", "세로", "9:16", "4:5" -> "1024x1536"; "landscape", "가로", "16:9" -> "1536x1024"; else -> "1024x1024" }

    /** 제미나이 키가 있는지(그림 엔진 둘째) */
    private fun geminiKey(ctx: Context) = com.kekestudio.kimchi.AiProviders.key(ctx, "gemini")
    private fun hasGpt(ctx: Context) = ctx.gptKey.isNotEmpty() || ctx.oauthLoggedIn

    /** 제미나이 그림 모델: 목록에서 gemini-…-image 중 버전이 가장 높은 것, 못 받으면 gemini-2.5-flash-image */
    private fun geminiImageModel(key: String): String = runCatching {
        val r = http.newCall(Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200&key=$key").build()).execute().use { it.body?.string().orEmpty() }
        val a = JSONObject(r).optJSONArray("models") ?: JSONArray()
        (0 until a.length()).map { a.getJSONObject(it).optString("name").removePrefix("models/") }
            .filter { it.startsWith("gemini-") && it.contains("image") && !it.contains("tts") }
            .maxByOrNull { Regex("gemini-(\\d+(?:\\.\\d+)?)").find(it)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0 }
    }.getOrNull() ?: "gemini-2.5-flash-image"

    /** 제미나이로 그림 만들기·고치기(src 가 있으면 그 사진을 고침) */
    private fun viaGemini(ctx: Context, prompt: String, src: ByteArray?): ByteArray {
        val key = geminiKey(ctx).ifEmpty { error("제미나이 키가 없어요") }
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        if (src != null) parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/png").put("data", Base64.encodeToString(src, Base64.NO_WRAP))))
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")))
        val req = Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models/${geminiImageModel(key)}:generateContent?key=$key")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        val txt = http.newCall(req).execute().use { r -> val t = r.body?.string().orEmpty(); if (!r.isSuccessful) error("제미나이 ${r.code} ${t.take(160)}"); t }
        val cands = JSONObject(txt).optJSONArray("candidates") ?: error("제미나이가 그림을 돌려주지 않았어요")
        for (i in 0 until cands.length()) {
            val ps = cands.getJSONObject(i).optJSONObject("content")?.optJSONArray("parts") ?: continue
            for (j in 0 until ps.length()) {
                val d = ps.getJSONObject(j).let { it.optJSONObject("inlineData") ?: it.optJSONObject("inline_data") } ?: continue
                return Base64.decode(d.optString("data"), Base64.DEFAULT)
            }
        }
        error("제미나이가 그림을 돌려주지 않았어요")
    }

    /** engine: auto(GPT 먼저, 없거나 실패하면 제미나이) | gpt | gemini */
    fun generate(ctx: Context, prompt: String, size: String = "square", quality: String = "medium", engine: String = "auto"): Img {
        if (engine == "gemini" || (engine == "auto" && !hasGpt(ctx) && geminiKey(ctx).isNotEmpty()))
            return runCatching { save(ctx, viaGemini(ctx, prompt, null), "그림 만들기(제미나이)") }.getOrElse { Img(null, "그림 만들기 실패: ${it.message}") }
        val r = generateGpt(ctx, prompt, size, quality)
        if (r.uri == null && engine == "auto" && geminiKey(ctx).isNotEmpty())
            return runCatching { save(ctx, viaGemini(ctx, prompt, null), "그림 만들기(제미나이)") }.getOrElse { r }
        return r
    }

    /** 제미나이로 사진 고치기 */
    fun editGemini(ctx: Context, src: Bitmap, prompt: String): Img = runCatching {
        val bo = ByteArrayOutputStream(); src.compress(Bitmap.CompressFormat.PNG, 100, bo)
        save(ctx, viaGemini(ctx, prompt, bo.toByteArray()), "그림 고치기(제미나이)")
    }.getOrElse { Img(null, "그림 고치기 실패: ${it.message}") }
    fun canGemini(ctx: Context) = geminiKey(ctx).isNotEmpty()
    fun canGpt(ctx: Context) = hasGpt(ctx)

    /** 글로 새 그림 만들기(GPT) → 갤러리 Pictures/Kimchi */
    private fun generateGpt(ctx: Context, prompt: String, size: String = "square", quality: String = "medium"): Img = runCatching {
        val body = JSONObject().put("model", IMAGE_MODEL).put("prompt", prompt).put("size", sizeOf(size)).put("quality", quality).put("n", 1)
        val req = Request.Builder().url("https://api.openai.com/v1/images/generations").addHeader("Authorization", "Bearer ${bearer(ctx)}")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        val bytes = runCatching { call(req) }.getOrElse { e ->
            android.util.Log.w("KimchiImg", "images api: ${e.message}")
            viaResponses(ctx, prompt, null, size) ?: throw e
        }
        save(ctx, bytes, "그림 만들기")
    }.getOrElse { Img(null, "그림 만들기 실패: ${friendly(ctx, it)}") }

    /**
     * 이미지 전용 주소가 막혀 있으면(로그인 권한) 대화 주소(responses)의 image_generation 도구로 만든다.
     * src 가 있으면 그 사진을 함께 보내 고치게 한다
     */
    private fun viaResponses(ctx: Context, prompt: String, src: ByteArray?, size: String): ByteArray? {
        val content = JSONArray().put(JSONObject().put("type", "input_text").put("text", prompt))
        if (src != null) content.put(JSONObject().put("type", "input_image").put("image_url", "data:image/png;base64," + Base64.encodeToString(src, Base64.NO_WRAP)))
        val tool = JSONObject().put("type", "image_generation").put("size", if (size == "auto") "auto" else sizeOf(size))
        val body = JSONObject().put("model", ctx.gptModel).put("store", false).put("stream", true)
            .put("input", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
            .put("tools", JSONArray().put(tool)).put("tool_choice", JSONObject().put("type", "image_generation"))
        val req = Request.Builder().url("https://api.openai.com/v1/responses").addHeader("Authorization", "Bearer ${bearer(ctx)}")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) { val s = r.body?.string().orEmpty(); android.util.Log.w("KimchiImg", "responses ${r.code}: ${s.take(300)}"); error("${r.code} ${runCatching { JSONObject(s).optJSONObject("error")?.optString("message") }.getOrNull() ?: s.take(160)}") }
            val src2 = r.body?.source() ?: return null
            while (!src2.exhausted()) {
                val line = src2.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val ev = runCatching { JSONObject(line.removePrefix("data:").trim()) }.getOrNull() ?: continue
                when (ev.optString("type")) {
                    "response.output_item.done" -> ev.optJSONObject("item")?.let { o ->
                        if (o.optString("type") == "image_generation_call" && o.optString("result").isNotEmpty()) return Base64.decode(o.optString("result"), Base64.DEFAULT)
                    }
                    "response.failed", "error" -> error(ev.optJSONObject("response")?.optJSONObject("error")?.optString("message") ?: ev.optString("message", "이미지 오류"))
                    "response.completed" -> return null
                }
            }
            return null
        }
    }

    /** 사진을 글대로 고치기(배경 바꾸기·스타일·물건 지우기 등) */
    fun edit(ctx: Context, src: Bitmap, prompt: String, size: String = "auto"): Img = runCatching {
        val png = ByteArrayOutputStream().also { scaleDown(src, 1536).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", IMAGE_MODEL).addFormDataPart("prompt", prompt)
            .addFormDataPart("image[]", "image.png", png.toRequestBody("image/png".toMediaType()))
        if (size != "auto") mb.addFormDataPart("size", sizeOf(size))
        val req = Request.Builder().url("https://api.openai.com/v1/images/edits").addHeader("Authorization", "Bearer ${bearer(ctx)}")
            .post(mb.build()).build()
        val bytes = runCatching { call(req) }.getOrElse { e ->
            android.util.Log.w("KimchiImg", "edits api: ${e.message}")
            viaResponses(ctx, prompt, png, size) ?: throw e
        }
        save(ctx, bytes, "AI로 고치기")
    }.getOrElse { Img(null, "AI로 고치기 실패: ${friendly(ctx, it)}") }

    /** ChatGPT 로그인만으로는 이미지·음성 API 를 못 쓴다(OpenAI 정책). API 키가 있어야 함 */
    private fun friendly(ctx: Context, e: Throwable): String {
        val m = e.message.orEmpty()
        return if (ctx.gptKey.isEmpty() && (m.contains("not authorized") || m.contains("not supported") || m.contains("401")))
            "ChatGPT 로그인으로는 OpenAI 가 그림·음성 기능을 막아 둬서, 설정에 OpenAI API 키를 넣어야 쓸 수 있어요" else m
    }

    private fun call(req: Request): ByteArray = http.newCall(req).execute().use { r ->
        val s = r.body?.string().orEmpty()
        if (!r.isSuccessful) error("${r.code} ${runCatching { JSONObject(s).optJSONObject("error")?.optString("message") }.getOrNull() ?: s.take(160)}")
        val b64 = JSONObject(s).optJSONArray("data")?.optJSONObject(0)?.optString("b64_json").orEmpty()
        if (b64.isEmpty()) error("그림을 받지 못했어요")
        Base64.decode(b64, Base64.DEFAULT)
    }

    private fun save(ctx: Context, bytes: ByteArray, what: String): Img {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return Img(null, "$what: 그림을 읽지 못했어요")
        val uri = MediaIo.saveImage(ctx, bmp, "kimchi_ai_${System.currentTimeMillis()}.jpg") ?: return Img(null, "$what: 갤러리에 저장하지 못했어요")
        return Img(uri, "$what 완료 → 갤러리 Pictures/Kimchi")
    }

    private fun scaleDown(b: Bitmap, max: Int): Bitmap {
        val m = maxOf(b.width, b.height); if (m <= max) return b
        val k = max.toFloat() / m; return Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)
    }

    /** 영상 소리 → 자막 줄들(시작·끝 초). 자른 구간이 있으면 그 구간 기준 시간 */
    fun transcribe(ctx: Context, video: Uri, startMs: Long = 0, endMs: Long = 0, lang: String = "ko"): Pair<List<VideoEdit.Sub>, String> {
        val audio = VideoEdit.extractAudio(ctx, video, startMs, endMs) ?: return emptyList<VideoEdit.Sub>() to "영상에서 소리를 뽑지 못했어요(소리 없는 영상?)"
        return try {
            if (audio.length() > 24L * 1024 * 1024) return emptyList<VideoEdit.Sub>() to "영상이 너무 길어요(소리 24MB 넘음). 잘라서 다시"
            val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("model", "whisper-1").addFormDataPart("language", lang)
                .addFormDataPart("response_format", "verbose_json").addFormDataPart("timestamp_granularities[]", "segment")
                .addFormDataPart("file", "audio.m4a", audio.asRequestBody("audio/mp4".toMediaType())).build()
            val req = Request.Builder().url("https://api.openai.com/v1/audio/transcriptions").addHeader("Authorization", "Bearer ${bearer(ctx)}").post(mb).build()
            http.newCall(req).execute().use { r ->
                val s = r.body?.string().orEmpty()
                if (!r.isSuccessful) return emptyList<VideoEdit.Sub>() to "자막 뽑기 실패: ${if (ctx.gptKey.isEmpty() && r.code == 401) "ChatGPT 로그인으로는 OpenAI 가 음성 받아쓰기를 막아 둬서 설정에 OpenAI API 키가 필요해요. 자막 글을 직접 주면 그대로 넣을 수 있어요" else "${r.code} ${s.take(160)}"}"
                val seg = JSONObject(s).optJSONArray("segments") ?: JSONArray()
                val subs = (0 until seg.length()).mapNotNull { i ->
                    val o = seg.getJSONObject(i); val t = o.optString("text").trim()
                    if (t.isEmpty()) null else VideoEdit.Sub(o.optDouble("start"), o.optDouble("end"), t)
                }
                subs to "자막 ${subs.size}줄 뽑음"
            }
        } catch (t: Throwable) { emptyList<VideoEdit.Sub>() to "자막 뽑기 실패: ${t.message}" } finally { audio.delete() }
    }

    fun subsJson(subs: List<VideoEdit.Sub>): JSONArray = JSONArray().apply {
        subs.forEach { put(JSONObject().put("start", it.start).put("end", it.end).put("text", it.text)) }
    }
}
