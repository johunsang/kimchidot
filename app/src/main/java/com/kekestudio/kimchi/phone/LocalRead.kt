package com.kekestudio.kimchi.phone

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import java.util.concurrent.TimeUnit

/**
 * 폰 안에서 사진의 글자·바코드 읽기. 사진을 AI 에 보내지 않아 1초 안팎에 끝나고 비용이 없다.
 * 캡처(일정·예약·송장·영수증)와 기프티콘·티켓에 쓴다. 메인 스레드에서 부르지 말 것(기다린다).
 */
object LocalRead {
    data class Seen(val text: String, val codes: List<String>)

    fun read(ctx: Context, uri: Uri, timeoutSec: Long = 8): Seen = runCatching {
        val bmp = MediaIo.loadBitmap(ctx, uri, 1600) ?: return Seen("", emptyList())
        val img = InputImage.fromBitmap(bmp, 0)
        val text = runCatching { Tasks.await(TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()).process(img), timeoutSec, TimeUnit.SECONDS).text }.getOrDefault("")
        val codes = runCatching { Tasks.await(BarcodeScanning.getClient().process(img), timeoutSec, TimeUnit.SECONDS).mapNotNull { it.rawValue } }.getOrDefault(emptyList())
        Seen(text.trim(), codes)
    }.getOrDefault(Seen("", emptyList()))

    /** 읽은 글자에서 무엇의 캡처인지 가늠(폰 안 규칙). 순서: 송장 → 영수증 → 일정 → 그 밖 */
    enum class What { PARCEL, RECEIPT, SCHEDULE, COUPON, OTHER }
    private val DATE = Regex("(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일|\\d{4}[.\\-/]\\s?\\d{1,2}[.\\-/]\\s?\\d{1,2}|\\d{1,2}[./]\\d{1,2}\\s*\\(?[월화수목금토일]\\)?|(오전|오후)\\s*\\d{1,2}\\s*시|\\d{1,2}:\\d{2}")
    fun what(text: String, codes: List<String> = emptyList()): What = when {
        Regex("(송장|운송장)\\s*(번호)?[^0-9]{0,8}\\d{9,14}|배송\\s*(출발|중|완료)|택배").containsMatchIn(text) -> What.PARCEL
        Regex("합계|결제\\s*금액|받을\\s*금액|카드\\s*승인|부가세|영수증").containsMatchIn(text) && Regex("\\d{1,3}(,\\d{3})+").containsMatchIn(text) -> What.RECEIPT
        codes.isNotEmpty() && Regex("유효\\s*기간|교환권|기프티콘|쿠폰|사용\\s*기한").containsMatchIn(text) -> What.COUPON
        DATE.containsMatchIn(text) -> What.SCHEDULE
        else -> What.OTHER
    }
}
