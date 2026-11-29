package com.kekestudio.kimchi.phone

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import org.json.JSONArray
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 영상 편집(폰 안에서만, androidx.media3 transformer):
 * 앞뒤 자르기·소리 끄기·해상도 줄이기·속도·자막 → Movies/Kimchi
 */
object VideoEdit {
    data class Result(val uri: Uri?, val message: String)

    /** 자막 한 줄: 자른 뒤 영상 기준 시작·끝(초) */
    data class Sub(val start: Double, val end: Double, val text: String)

    data class Opts(
        val startMs: Long = 0, val endMs: Long = 0, val mute: Boolean = false, val height: Int = 0,
        val speed: Float = 1f, val subs: List<Sub> = emptyList(), val subPos: String = "bottom",
    )

    fun subsFrom(a: JSONArray?): List<Sub> {
        a ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val t = o.optString("text").trim()
            if (t.isEmpty()) null else Sub(o.optDouble("start", 0.0), o.optDouble("end", o.optDouble("start", 0.0) + 3), t)
        }
    }

    /** 예전 부르는 곳용 */
    fun run(ctx: Context, src: Uri, startMs: Long, endMs: Long, mute: Boolean, height: Int, timeoutSec: Long = 600): Result =
        run(ctx, src, Opts(startMs, endMs, mute, height), timeoutSec)

    /** 백그라운드 스레드에서 부른다 */
    @OptIn(UnstableApi::class)
    fun run(ctx: Context, src: Uri, o: Opts, timeoutSec: Long = 900): Result {
        val out = File(ctx.cacheDir, "video/kimchi_${System.currentTimeMillis()}.mp4").apply { parentFile?.mkdirs() }
        val latch = CountDownLatch(1)
        var err: String? = null
        val done = mutableListOf<String>()
        val sourceMs = if (o.endMs > 0) durationMs(ctx, src) else 0L
        val frameH = videoHeight(ctx, src).takeIf { it > 0 } ?: 1080
        Handler(Looper.getMainLooper()).post {
            try {
                val mi = MediaItem.Builder().setUri(src)
                if (o.startMs > 0 || o.endMs > 0) {
                    val c = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(maxOf(0, o.startMs))
                    if (o.endMs > 0) c.setEndPositionMs(o.endMs)
                    mi.setClippingConfiguration(c.build())
                    done.add("자르기 ${o.startMs / 1000.0}초~${if (o.endMs > 0) "${o.endMs / 1000.0}초" else "끝"}")
                }
                val e = EditedMediaItem.Builder(mi.build()).setRemoveAudio(o.mute)
                if (o.mute) done.add("소리 끄기")
                val video = mutableListOf<Effect>(); val audio = mutableListOf<AudioProcessor>()
                // 자막은 속도 바꾸기 전 시간(자른 영상 기준)에 맞춰 넣는다
                if (o.subs.isNotEmpty()) {
                    val outH = if (o.height > 0) o.height else frameH
                    video.add(OverlayEffect(ImmutableList.of<TextureOverlay>(SubOverlay(o.subs, (outH * 0.05f).toInt().coerceAtLeast(18), o.subPos))))
                    done.add("자막 ${o.subs.size}줄")
                }
                if (o.height > 0) { video.add(Presentation.createForHeight(o.height)); done.add("${o.height}p 로 줄이기") }
                if (o.speed > 0f && o.speed != 1f) {
                    video.add(SpeedChangeEffect(o.speed))
                    if (!o.mute) audio.add(SonicAudioProcessor().apply { setSpeed(o.speed); setPitch(1f) })
                    done.add("속도 ${o.speed}배")
                }
                if (video.isNotEmpty() || audio.isNotEmpty()) e.setEffects(Effects(audio, video))
                val transformer = Transformer.Builder(ctx)
                if (o.endMs > 0 && sourceMs > 0) {
                    val clippedMs = minOf(sourceMs, o.endMs) - maxOf(0L, o.startMs)
                    require(clippedMs > 0) { "자를 구간이 영상 범위 밖이에요." }
                    val duration = (clippedMs / (o.speed.takeIf { it > 0f } ?: 1f).toDouble()).toLong().coerceAtLeast(1L)
                    transformer.setMuxerFactory(androidx.media3.transformer.DefaultMuxer.Factory(duration))
                }
                transformer.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { latch.countDown() }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        err = exportException.message ?: "변환 실패"; latch.countDown()
                    }
                }).build().start(e.build(), out.absolutePath)
            } catch (t: Throwable) { err = t.message ?: "변환 실패"; latch.countDown() }
        }
        if (!latch.await(timeoutSec, TimeUnit.SECONDS)) return Result(null, "영상 변환이 너무 오래 걸려 멈췄음")
        err?.let { out.delete(); return Result(null, "영상 편집 실패: $it") }
        val uri = MediaIo.saveVideo(ctx, out) ?: return Result(null, "영상을 갤러리에 저장하지 못했음")
        OthersMedia.carry(ctx, src, uri)
        return Result(uri, "영상 편집 완료(${done.joinToString(", ").ifEmpty { "그대로 다시 저장" }}) → 갤러리 Movies/Kimchi")
    }

    /** 소리만 뽑기(자동 자막용, m4a). 백그라운드 스레드에서 */
    @OptIn(UnstableApi::class)
    fun extractAudio(ctx: Context, src: Uri, startMs: Long = 0, endMs: Long = 0): File? {
        val out = File(ctx.cacheDir, "video/audio_${System.currentTimeMillis()}.m4a").apply { parentFile?.mkdirs() }
        val latch = CountDownLatch(1); var ok = false
        Handler(Looper.getMainLooper()).post {
            try {
                val mi = MediaItem.Builder().setUri(src)
                if (startMs > 0 || endMs > 0) {
                    val c = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(maxOf(0, startMs))
                    if (endMs > 0) c.setEndPositionMs(endMs)
                    mi.setClippingConfiguration(c.build())
                }
                Transformer.Builder(ctx).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { ok = true; latch.countDown() }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { latch.countDown() }
                }).build().start(EditedMediaItem.Builder(mi.build()).setRemoveVideo(true).build(), out.absolutePath)
            } catch (t: Throwable) { latch.countDown() }
        }
        latch.await(300, TimeUnit.SECONDS)
        return if (ok && out.length() > 0) out else { out.delete(); null }
    }

    fun durationMs(ctx: Context, uri: Uri): Long = runCatching {
        android.media.MediaMetadataRetriever().run {
            setDataSource(ctx, uri); val d = extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L; release(); d
        }
    }.getOrDefault(0L)

    /** 화면에 보이는 세로 크기(돌림 반영) */
    fun videoHeight(ctx: Context, uri: Uri): Int = runCatching {
        android.media.MediaMetadataRetriever().run {
            setDataSource(ctx, uri)
            val w = extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val r = extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            release(); if (r == 90 || r == 270) w else h
        }
    }.getOrDefault(0)

    /** 시간에 맞춰 바뀌는 자막(흰 글자 + 반투명 검은 띠) */
    @UnstableApi
    private class SubOverlay(private val subs: List<Sub>, private val px: Int, pos: String) : TextOverlay() {
        private val settings: OverlaySettings = OverlaySettings.Builder()
            .setOverlayFrameAnchor(0f, if (pos == "top") 1f else -1f)
            .setBackgroundFrameAnchor(0f, when (pos) { "top" -> 0.85f; "center" -> 0f; else -> -0.85f })
            .build()
        override fun getText(presentationTimeUs: Long): SpannableString {
            val t = presentationTimeUs / 1_000_000.0
            val s = subs.firstOrNull { t >= it.start && t < it.end }?.text ?: " "
            val txt = if (s.isBlank()) " " else " $s "
            return SpannableString(txt).apply {
                setSpan(AbsoluteSizeSpan(px), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(Color.WHITE), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (s.isNotBlank()) setSpan(BackgroundColorSpan(0x99000000.toInt()), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = settings
    }
}
