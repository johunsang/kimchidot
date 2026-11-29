package com.kekestudio.kimchi.phone

import android.content.Context
import android.net.Uri

/**
 * 스토어(Google Play) 빌드용 빈 껍데기: 남의 유튜브 영상 받기는 YouTube 정책·GPL 때문에 스토어판에 넣지 않는다.
 * 진짜 구현은 src/full(디버그·직접 설치 release). NewPipeExtractor 도 스토어 AAB 에는 들어가지 않는다.
 */
object YtDownload {
    data class Result(val uri: Uri?, val message: String, val title: String = "", val channel: String = "")
    @Volatile internal var override: Boolean? = null
    val enabled: Boolean get() = false
    @Volatile var running = false
    fun download(ctx: Context, url: String, quality: String = "720", progress: (String) -> Unit = {}): Result = Result(null, YtLink.OFF_MESSAGE)
    fun firstNotice(ctx: Context): String? = null
}
