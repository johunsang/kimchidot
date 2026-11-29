package com.kekestudio.kimchi.phone

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.kekestudio.kimchi.BuildConfig
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

/**
 * ⬇ 유튜브 영상 받기(남의 영상 포함). 폰 안에서만: NewPipeExtractor(GPLv3)로 영상·소리 주소를 풀고,
 * googlevideo 에서 바로 받아 MediaMuxer 로 합친 뒤 갤러리 Movies/Kimchi(소리만은 Music/Kimchi) + 📎 첨부.
 * 우리 서버는 거치지 않는다. 받은 파일은 [OthersMedia] 에 "남의 영상"으로 표시해 올리기·공유를 막는다.
 * 스위치: BuildConfig.YT_DOWNLOAD(스토어 빌드는 끔). 자세한 건 docs/youtube-download.md
 */
object YtDownload {
    data class Result(val uri: Uri?, val message: String, val title: String = "", val channel: String = "")

    /** 시험용으로만 바꾼다(null 이면 빌드 스위치) */
    @Volatile internal var override: Boolean? = null
    val enabled: Boolean get() = override ?: BuildConfig.YT_DOWNLOAD

    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    private const val MAX_BYTES = 2L * 1024 * 1024 * 1024
    private const val CHUNK = 8L * 1024 * 1024
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    @Volatile private var inited = false
    @Volatile var running = false

    private fun init() {
        if (inited) return
        synchronized(this) {
            if (inited) return
            NewPipe.init(object : Downloader() {
                override fun execute(r: Request): Response {
                    val b = okhttp3.Request.Builder().url(r.url()).method(r.httpMethod(), r.dataToSend()?.toRequestBody())
                    r.headers().forEach { (k, v) -> v.forEach { b.addHeader(k, it) } }
                    b.header("User-Agent", UA)
                    http.newCall(b.build()).execute().use { res ->
                        return Response(res.code, res.message, res.headers.toMultimap(), res.body?.string(), res.request.url.toString())
                    }
                }
            })
            inited = true
        }
    }

    /** 받기(백그라운드 스레드에서). quality = best·1080·720·480·360·audio */
    fun download(ctx: Context, url: String, quality: String = "720", progress: (String) -> Unit = {}): Result {
        if (!enabled) return Result(null, YtLink.OFF_MESSAGE)
        val id = YtLink.idOf(url) ?: return Result(null, "유튜브 영상 주소가 아님: $url")
        if (running) return Result(null, "다른 영상을 받는 중이에요. 끝나면 다시 해 주세요")
        running = true
        val app = ctx.applicationContext
        val tmp = File(app.cacheDir, "yt").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        try {
            init()
            val info = runCatching { StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$id") }
                .getOrElse { return Result(null, "영상 정보를 못 읽음(비공개·연령 제한·지역 제한일 수 있음): ${it.message?.take(80)}") }
            val title = info.name.orEmpty(); val channel = info.uploaderName.orEmpty()
            val base = title.replace(Regex("[^\\w가-힣 .-]"), "_").trim().take(60).ifBlank { id }
            val label = "유튜브 · ${channel.ifBlank { "남의 영상" }}"
            val audios = info.audioStreams.filter { it.isUrl && it.format == MediaFormat.M4A }
            val audio = audios.maxByOrNull { it.averageBitrate }
            val audioOnly = quality == "audio"
            if (audioOnly) {
                audio ?: return Result(null, "받을 수 있는 소리(m4a)가 없음", title, channel)
                progress(app.tr(R.string.p_yt_audio, title))
                val a = File(tmp, "a.m4a"); fetch(audio.content, a) { progress("🎵 $it") }
                val out = File(tmp, "out.m4a"); mux(null, a, out)
                val u = saveAudio(app, out, "$base.m4a") ?: return Result(null, "소리를 저장하지 못했음", title, channel)
                OthersMedia.mark(app, u.toString(), label)
                Attachments.add(app, listOf(Att(u.toString(), "audio/mp4", "$base.m4a")))
                return Result(u, "✅ 소리만 받았어요 · ${mb(u, app)} · 음악 Kimchi 폴더 · 📎 첨부됨", title, channel)
            }
            val opts = info.videoOnlyStreams.withIndex().filter { it.value.isUrl && it.value.format == MediaFormat.MPEG_4 }
                .map { YtLink.Opt(YtLink.heightOf(it.value.resolution), YtLink.fpsOf(it.value.resolution), it.value.codec.orEmpty(), it.index) }
            val pick = YtLink.pick(opts, quality)
            val video = pick?.let { info.videoOnlyStreams[it.idx] }
            val f: File
            var res = ""
            if (video != null && audio != null) {
                res = "${pick.height}p"
                progress(app.tr(R.string.p_yt_video, res, title))
                val v = File(tmp, "v.mp4"); fetch(video.content, v) { progress(app.tr(R.string.p_yt_v, it)) }
                val a = File(tmp, "a.m4a"); fetch(audio.content, a) { progress(app.tr(R.string.p_yt_a, it)) }
                f = File(tmp, "out.mp4"); mux(v, a, f); v.delete(); a.delete()
            } else {
                // 영상·소리가 합쳐진 옛 형식(보통 360p)
                val muxed = info.videoStreams.filter { it.isUrl && it.format == MediaFormat.MPEG_4 }.maxByOrNull { YtLink.heightOf(it.resolution) }
                    ?: return Result(null, "받을 수 있는 mp4 영상이 없음", title, channel)
                res = muxed.resolution
                f = File(tmp, "out.mp4"); fetch(muxed.content, f) { progress("⬇️ $it") }
            }
            val size = f.length()
            val u = MediaIo.saveVideo(app, f, "$base.mp4") ?: return Result(null, "갤러리에 저장하지 못했음", title, channel)
            OthersMedia.mark(app, u.toString(), label)
            Attachments.add(app, listOf(Att(u.toString(), "video/mp4", "$base.mp4")))
            return Result(u, "✅ 받았어요 · $res · ${"%.1f".format(size / 1048576.0)}MB · 갤러리 Kimchi 폴더 · 📎 첨부됨", title, channel)
        } catch (t: Throwable) {
            return Result(null, "받기 실패: ${t.message?.take(100)}")
        } finally {
            running = false
            tmp.listFiles()?.forEach { it.delete() }
        }
    }

    private fun mb(u: Uri, ctx: Context): String = runCatching {
        ctx.contentResolver.openFileDescriptor(u, "r")?.use { "%.1fMB".format(it.statSize / 1048576.0) }
    }.getOrNull() ?: ""

    /** googlevideo 는 한 번에 다 받으면 느려지니 8MB 씩 나눠 받는다 */
    private fun fetch(url: String, out: File, progress: (String) -> Unit) {
        var pos = 0L; var total = -1L; var lastTick = 0L
        out.outputStream().use { o ->
            while (total < 0 || pos < total) {
                val end = pos + CHUNK - 1
                val req = okhttp3.Request.Builder().url(url).header("User-Agent", UA).header("Range", "bytes=$pos-$end").build()
                http.newCall(req).execute().use { r ->
                    if (r.code != 206 && r.code != 200) throw IllegalStateException("서버 응답 ${r.code}")
                    if (total < 0) total = YtLink.totalOf(r.header("Content-Range")) ?: r.body?.contentLength() ?: 0L
                    if (total > MAX_BYTES) throw IllegalStateException("파일이 너무 커요(2GB 넘음)")
                    val n = r.body!!.byteStream().use { it.copyTo(o, 64 * 1024) }
                    if (n == 0L) throw IllegalStateException("빈 응답")
                    pos += n
                    if (r.code == 200) total = pos
                }
                if (System.currentTimeMillis() - lastTick > 5000 && total > 0) { lastTick = System.currentTimeMillis(); progress("${pos * 100 / total}%") }
            }
        }
    }

    /** 영상(소리 없음)·소리를 한 mp4 로 합친다. video 가 null 이면 소리만 */
    private fun mux(video: File?, audio: File?, out: File) {
        val mx = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val srcs = listOfNotNull(video, audio).map { f ->
            val ex = MediaExtractor(); ex.setDataSource(f.path)
            ex.selectTrack(0)
            ex to mx.addTrack(ex.getTrackFormat(0))
        }
        mx.start()
        val buf = ByteBuffer.allocate(4 * 1024 * 1024); val info = MediaCodec.BufferInfo()
        try {
            for ((ex, track) in srcs) {
                while (true) {
                    val n = ex.readSampleData(buf, 0); if (n < 0) break
                    info.set(0, n, ex.sampleTime, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    mx.writeSampleData(track, buf, info); ex.advance()
                }
            }
        } finally {
            srcs.forEach { it.first.release() }
            runCatching { mx.stop() }; mx.release()
        }
    }

    private fun saveAudio(ctx: Context, src: File, name: String): Uri? = runCatching {
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name); put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Kimchi"); put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val u = ctx.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v)!!
            ctx.contentResolver.openOutputStream(u)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
            ctx.contentResolver.update(u, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            src.delete(); u
        } else {
            val f = File(ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Kimchi/$name").apply { parentFile?.mkdirs() }
            src.copyTo(f, true); src.delete(); MediaIo.fileUri(ctx, f)
        }
    }.getOrNull()

    /** 처음 한 번만 보여 줄 한 줄 안내(보여 줬으면 기록) */
    fun firstNotice(ctx: Context): String? {
        val sp = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
        if (sp.getBoolean("yt_dl_notice", false)) return null
        sp.edit().putBoolean("yt_dl_notice", true).apply()
        return YtLink.NOTICE
    }
}

