package com.kekestudio.kimchi.phone

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * 주요 장면 영상(하이라이트): 긴 영상에서 장면이 크게 바뀌거나 움직임이 많은 곳을 골라 짧게 이어 붙인다.
 * 전부 폰 안에서(프레임 비교 + media3). 구간을 직접 주면 그 구간들을 이어 붙인다.
 */
object Highlight {
    data class Seg(val startMs: Long, val endMs: Long) {
        val lenMs get() = endMs - startMs
        override fun toString() = "%.1f~%.1f초".format(startMs / 1000.0, endMs / 1000.0)
    }

    /** 장면 고르기. 백그라운드 스레드에서 */
    fun pick(ctx: Context, uri: Uri, targetSec: Int = 30, clipSec: Double = 3.0): List<Seg> {
        val dur = VideoEdit.durationMs(ctx, uri)
        if (dur <= 0) return emptyList()
        val target = (targetSec * 1000L).coerceAtLeast(3000)
        if (dur <= target) return listOf(Seg(0, dur))
        val clip = (clipSec * 1000).toLong().coerceIn(1500, 8000)
        val n = (target / clip).toInt().coerceIn(1, 40)
        // 0.5초~(길이/240) 간격으로 작은 흑백 그림을 뽑아 이웃끼리 비교
        val step = maxOf(500L, dur / 240)
        val times = ArrayList<Long>(); val score = ArrayList<Double>()
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            var prev: IntArray? = null
            var t = 0L
            while (t < dur) {
                val f = frame(r, t)
                if (f != null) {
                    val g = gray(f); f.recycle()
                    val p = prev
                    // 화면 변화량 + 밝기·대비(검은 화면 빼기)
                    val diff = if (p == null) 0.0 else g.indices.sumOf { abs(g[it] - p[it]).toDouble() } / g.size
                    val mean = g.average(); val spread = g.sumOf { abs(it - mean) } / g.size
                    val s = diff + (if (spread < 6 || mean < 12) -50.0 else spread * 0.15)
                    times.add(t); score.add(s); prev = g
                }
                t += step
            }
        } catch (_: Throwable) {
        } finally { runCatching { r.release() } }
        if (times.isEmpty()) return evenly(dur, n, clip)
        // 점수 높은 순서로, 이미 고른 곳과 겹치지 않게
        val order = times.indices.sortedByDescending { score[it] }
        val chosen = ArrayList<Long>()
        for (i in order) {
            if (chosen.size >= n) break
            val c = times[i]
            if (chosen.any { abs(it - c) < clip * 1.5 }) continue
            chosen.add(c)
        }
        // 첫 장면(도입)은 꼭 넣는다
        if (chosen.none { it < clip * 2 } && chosen.size >= n) chosen.removeAt(chosen.size - 1)
        if (chosen.none { it < clip * 2 }) chosen.add(0L)
        return chosen.sorted().map { c ->
            val s = (c - clip / 4).coerceAtLeast(0); Seg(s, (s + clip).coerceAtMost(dur))
        }.filter { it.lenMs >= 800 }
    }

    private fun evenly(dur: Long, n: Int, clip: Long): List<Seg> =
        (0 until n).map { i -> val s = (dur - clip) * i / maxOf(1, n - 1); Seg(s, (s + clip).coerceAtMost(dur)) }

    private fun frame(r: MediaMetadataRetriever, t: Long): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 32, 18)
        else r.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { Bitmap.createScaledBitmap(it, 32, 18, true) }
    }.getOrNull()

    private fun gray(b: Bitmap): IntArray {
        val s = if (b.width == 16 && b.height == 9) b else Bitmap.createScaledBitmap(b, 16, 9, true)
        val px = IntArray(16 * 9); s.getPixels(px, 0, 16, 0, 0, 16, 9)
        if (s !== b) s.recycle()
        return IntArray(px.size) { val c = px[it]; (((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 6 + (c and 255)) / 10 }
    }

    /** 구간들을 순서대로 이어 붙여 새 영상으로. 백그라운드 스레드에서 */
    @OptIn(UnstableApi::class)
    fun build(ctx: Context, uri: Uri, segs: List<Seg>, mute: Boolean = false, height: Int = 0, timeoutSec: Long = 900): VideoEdit.Result {
        if (segs.isEmpty()) return VideoEdit.Result(null, "고를 장면이 없음")
        val out = File(ctx.cacheDir, "video/highlight_${System.currentTimeMillis()}.mp4").apply { parentFile?.mkdirs() }
        val latch = CountDownLatch(1); var err: String? = null
        Handler(Looper.getMainLooper()).post {
            try {
                val items = segs.map { s ->
                    val mi = MediaItem.Builder().setUri(uri).setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder().setStartPositionMs(s.startMs).setEndPositionMs(s.endMs).build()).build()
                    val e = EditedMediaItem.Builder(mi).setRemoveAudio(mute)
                    if (height > 0) e.setEffects(Effects(emptyList(), listOf(Presentation.createForHeight(height))))
                    e.build()
                }
                val comp = Composition.Builder(EditedMediaItemSequence(items)).build()
                Transformer.Builder(ctx).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { latch.countDown() }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        err = exportException.message ?: "변환 실패"; latch.countDown()
                    }
                }).build().start(comp, out.absolutePath)
            } catch (t: Throwable) { err = t.message ?: "변환 실패"; latch.countDown() }
        }
        if (!latch.await(timeoutSec, TimeUnit.SECONDS)) return VideoEdit.Result(null, "영상 변환이 너무 오래 걸려 멈췄음")
        err?.let { out.delete(); return VideoEdit.Result(null, "주요 장면 영상 실패: $it") }
        val u = MediaIo.saveVideo(ctx, out, "kimchi_highlight_${System.currentTimeMillis()}.mp4") ?: return VideoEdit.Result(null, "갤러리에 저장하지 못했음")
        OthersMedia.carry(ctx, uri, u)
        val total = segs.sumOf { it.lenMs } / 1000.0
        return VideoEdit.Result(u, "주요 장면 ${segs.size}개 · %.0f초 영상 완성 → 갤러리 Movies/Kimchi".format(total))
    }
}
