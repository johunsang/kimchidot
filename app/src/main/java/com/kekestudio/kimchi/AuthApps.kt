package com.kekestudio.kimchi

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 간편인증 앱(카카오톡·네이버·PASS·토스 등) 호출 링크만 바깥 앱으로 넘긴다.
 * 인증 결과는 서버로 가고 로그인 화면은 김치 안에 남으므로(사용자가 돌아와 '인증 완료'를 누름) 앱 밖으로 새지 않는다.
 * 그 밖의 intent:/앱 링크는 지금처럼 막는다(Browser.appLink).
 */
object AuthApps {
    /** 인증 앱 패키지 */
    val PACKAGES = setOf(
        "com.kakao.talk",                       // 카카오톡 인증
        "com.nhn.android.search",               // 네이버 인증서
        "com.sktelecom.tauth", "com.kt.ktauth", "com.lguplus.smartotp",   // PASS (SKT·KT·LG U+)
        "viva.republica.toss",                  // 토스 인증서
        "com.nhnent.payapp",                    // 페이코
        "com.samsung.android.samsungpass",      // 삼성패스
        "com.kbstar.kbbank", "com.shinhan.sbanking", "com.kebhana.hanapush", "nh.smart.banking", "com.wooribank.smart.npib",  // 은행 인증서
        "com.kakaobank.channel", "com.rainist.banksalad2",
        "kr.go.nts.android",                    // 손택스 앱
    )
    /** 인증 앱 직접 주소(scheme://) */
    val SCHEMES = setOf("kakaotalk", "naversearchapp", "naversearchthirdlogin", "supertoss", "tauthlink", "ktauthexternalcall", "upluscorporation", "payco", "samsungpass")

    /** 인증 앱 링크인지(패키지 또는 scheme 으로) */
    fun isAuthLink(url: String): Boolean {
        val scheme = url.substringBefore(':').lowercase()
        if (scheme in SCHEMES) return true
        if (scheme != "intent") return false
        val pkg = Regex("[;#]package=([A-Za-z0-9._]+)").find(url)?.groupValues?.get(1)
        val inner = Regex("[;#]scheme=([A-Za-z0-9.+-]+)").find(url)?.groupValues?.get(1)?.lowercase()
        return pkg in PACKAGES || inner in SCHEMES
    }

    /** 인증 앱이면 열고 true. 앱이 없으면 플레이 스토어로 */
    fun open(ctx: Context?, url: String): Boolean {
        if (ctx == null || !isAuthLink(url)) return false
        val scheme = url.substringBefore(':').lowercase()
        val i = runCatching {
            if (scheme == "intent") Intent.parseUri(url, Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, Uri.parse(url))
        }.getOrNull() ?: return false
        // 웹에서 온 intent 는 안전하게: 지정 컴포넌트·selector 를 지우고 브라우저 호출로만
        i.component = null; i.selector = null
        i.addCategory(Intent.CATEGORY_BROWSABLE)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ok = runCatching { ctx.startActivity(i); true }.getOrDefault(false)
        if (!ok) {
            val pkg = i.`package` ?: return true
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        return true
    }
}
