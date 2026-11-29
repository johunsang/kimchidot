package com.kekestudio.kimchi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 권한은 처음에 한꺼번에 묻지 않고, 그 기능을 처음 쓸 때 이유와 함께 묻는다.
 * 도구가 돌기 전에 ToolRegistry 가 부르고, 화면(MainActivity)이 떠 있으면 확인 창을 띄워 기다린다.
 */
object Perms {
    private val SMS = arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
    private val CONTACTS = arrayOf(Manifest.permission.READ_CONTACTS)
    private val CAL = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    private val LOC = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
    private val MEDIA get() = if (Build.VERSION.SDK_INT >= 33)
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private val declaredCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    /** 이 판(빌드)이 그 권한을 갖고 있는가. 스토어·홈페이지 판은 갤러리 전체 읽기(READ_MEDIA_*)가 아예 없고 사진 선택창만 쓴다 */
    fun declared(ctx: Context, perm: String): Boolean = declaredCache.getOrPut(perm) {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.contains(perm) == true }.getOrDefault(false)
    }
    /** 갤러리 전체를 읽을 수 있는 판인가(아니면 사진 선택창으로 사용자가 고른 것만 읽는다) */
    fun galleryReadable(ctx: Context) = MEDIA.all { declared(ctx, it) }

    /**
     * 도구 이름 → (필요한 권한, 이유). 이 판에 없는 권한은 요구하지 않는다:
     * 없는 권한을 물으면 시스템이 창도 없이 거절해 "허용했는데도 꺼짐"이 됐다(2026-11-30 사용자 의견, 홈페이지판에서 사진 기능이 전부 막힘).
     */
    fun forTool(ctx: Context, name: String): Pair<Array<String>, String>? =
        forTool(name)?.takeUnless { (p, _) -> p.any { !declared(ctx, it) } && p.all { it in MEDIA } }

    /** 도구 이름 → (필요한 권한, 이유) */
    fun forTool(name: String): Pair<Array<String>, String>? = when (name) {
        "sms_read", "sms_later", "spending", "bills_subs", "event_ledger" -> SMS to "💬 문자 읽기·보내기"
        "sms_bulk" -> (SMS + CONTACTS) to "💬 문자 보내기·📒 연락처"
        "contacts_list", "contacts_search" -> CONTACTS to "📒 연락처 찾기"
        "calendar_list" -> arrayOf(Manifest.permission.READ_CALENDAR) to "📅 일정 보기"
        "meet", "daily_brief" -> CAL to "📅 일정 보기·넣기"
        "where_am_i" -> LOC to "📍 지금 위치"
        "photo_look", "photo_record", "attach_photos", "photo_edit", "video_edit", "video_highlight", "files_list", "gifticon", "similar_clothes" -> MEDIA to "🖼 사진·영상"
        else -> null
    }

    /** 이유 글(forTool 이 주는 한국어 값)을 앱 언어로 보여 줄 이름으로 */
    fun label(ctx: Context, why: String): String = when (why) {
        "💬 문자 읽기·보내기" -> ctx.tr(R.string.m_perm_sms)
        "💬 문자 보내기·📒 연락처" -> ctx.tr(R.string.m_perm_sms_contacts)
        "📒 연락처 찾기" -> ctx.tr(R.string.m_perm_contacts)
        "📅 일정 보기" -> ctx.tr(R.string.workspace_read_events)
        "📅 일정 보기·넣기" -> ctx.tr(R.string.m_perm_cal)
        "📍 지금 위치" -> ctx.tr(R.string.m_perm_loc)
        "🖼 사진·영상" -> ctx.tr(R.string.m_perm_media)
        else -> why
    }

    fun has(ctx: Context, p: Array<String>) = p.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** 화면이 붙여 주는 묻기 창: (권한, 이유, 결과 콜백) */
    @Volatile var asker: ((Array<String>, String, (Boolean) -> Unit) -> Unit)? = null

    /** 스토어판: 문자 기능을 쓰려면 기본 어시스턴트로 지정해 달라는 안내 창(화면이 붙여 준다) */
    @Volatile var assistAsker: (() -> Unit)? = null

    /** 없으면 물어보고 답을 기다린다(작업 스레드에서만 부른다) */
    fun ensure(ctx: Context, p: Array<String>, why: String): Boolean {
        if (p.contains(Manifest.permission.READ_SMS) && !Sms.allowed(ctx)) { assistAsker?.invoke(); return false }
        if (has(ctx, p)) return true
        val ask = asker ?: return false
        val done = CountDownLatch(1); var ok = false
        ask(p, why) { r -> ok = r; done.countDown() }
        done.await(90, TimeUnit.SECONDS)
        return ok || has(ctx, p)
    }
}
