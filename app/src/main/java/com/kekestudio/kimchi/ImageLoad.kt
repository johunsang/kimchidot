package com.kekestudio.kimchi

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** 상품 사진 불러오기: 같은 주소는 한 번만 받고, 새로 요청한 사진부터, 실패하면 한 번 더, 디스크 캐시 */
object ImageLoad {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    /** 나중에 요청한 것(지금 화면에 보이는 새 카드)부터 받는다 */
    private val queue = object : LinkedBlockingDeque<Runnable>() {
        override fun offer(e: Runnable) = offerFirst(e)
    }
    private val pool = ThreadPoolExecutor(6, 6, 30, TimeUnit.SECONDS, queue)
    private val main = Handler(Looper.getMainLooper())
    private val waiting = HashMap<String, MutableList<ImageView>>()
    @Volatile private var http: OkHttpClient = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()

    /** 앱 시작 때 디스크 캐시(50MB) 연결 */
    @Synchronized fun init(dir: File) {
        if (http.cache != null) return
        http = http.newBuilder().cache(Cache(File(dir, "img"), 50L * 1024 * 1024)).build()
    }

    private fun referer(url: String) = when {
        "coupang" in url -> "https://www.coupang.com/"
        "pstatic" in url || "naver" in url -> "https://search.shopping.naver.com/"
        "danawa" in url || "danuri" in url -> "https://www.danawa.com/"
        "enuri" in url -> "https://www.enuri.com/"
        "11st" in url -> "https://www.11st.co.kr/"
        "gmarket" in url || "gstatic" in url -> "https://www.gmarket.co.kr/"
        else -> Regex("^(https?://[^/]+)/").find(url)?.groupValues?.get(1)?.plus("/") ?: ""
    }

    private fun load(url: String, px: Int): Bitmap? {
        val req = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36")
            .header("Accept", "image/webp,image/jpeg,image/png,image/*;q=0.8")
            .apply { referer(url).takeIf { it.isNotEmpty() }?.let { header("Referer", it) } }.build()
        val bytes = http.newCall(req).execute().use { r -> if (!r.isSuccessful) null else r.body?.bytes() } ?: return null
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, b)
        var s = 1; while (b.outWidth / (s * 2) >= px && b.outHeight / (s * 2) >= px) s *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
    }

    fun into(v: ImageView, raw: String) {
        val url = raw.trim().let { if (it.startsWith("//")) "https:$it" else it }
        v.tag = url
        v.scaleType = ImageView.ScaleType.CENTER
        v.setImageResource(R.drawable.ic5_image)
        if (!url.startsWith("http")) return
        cache.get(url)?.let { v.scaleType = ImageView.ScaleType.CENTER_CROP; v.setImageBitmap(it); return }
        synchronized(waiting) {
            val list = waiting[url]
            if (list != null) { list.add(v); return }
            waiting[url] = mutableListOf(v)
        }
        val px = (92 * v.resources.displayMetrics.density).toInt()
        pool.execute {
            val bmp = runCatching { load(url, px) }.getOrNull()
                ?: runCatching { Thread.sleep(600); load(url, px) }.getOrNull()
            bmp?.let { cache.put(url, it) }
            val views = synchronized(waiting) { waiting.remove(url) } ?: return@execute
            if (bmp != null) main.post { views.forEach { if (it.tag == url) { it.scaleType = ImageView.ScaleType.CENTER_CROP; it.setImageBitmap(bmp) } } }
        }
    }
}
