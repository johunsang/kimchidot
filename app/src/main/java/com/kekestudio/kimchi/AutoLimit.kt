package com.kekestudio.kimchi

import android.content.Context

/**
 * 사람이 누르지 않고 자동으로 나가는 답(예약 모드 자동 답장, 친구 김치의 대신 답하기)의 횟수 한도(2026-11-27 보안 점검 C1·C3).
 * 한도가 없으면 자동응답끼리 끝없이 주고받거나, 누군가 문자를 쏟아부어 문자 요금·AI 요금을 쓰게 만들 수 있다.
 * 기록은 보낸 시각만 남긴다(내용 없음).
 */
object AutoLimit {
    /** 예약 모드 자동 답장: 한 번호에 한 시간 8통·하루 20통, 전체 하루 200통 */
    const val SHOP_HOUR = 8; const val SHOP_DAY = 20; const val SHOP_ALL_DAY = 200
    /** 친구 김치가 대신 답하기: 친구 한 명에 한 시간 10번·하루 30번, 전체 하루 100번 */
    const val FRIEND_HOUR = 10; const val FRIEND_DAY = 30; const val FRIEND_ALL_DAY = 100
    private const val HOUR = 3_600_000L; private const val DAY = 86_400_000L

    /** 지난 기록(보낸 시각들)으로 볼 때 지금 한 번 더 보내도 되는가 */
    internal fun allow(times: List<Long>, now: Long, perHour: Int, perDay: Int): Boolean =
        times.count { now - it < HOUR } < perHour && times.count { now - it < DAY } < perDay

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private fun load(ctx: Context, key: String, now: Long) = sp(ctx).getString(key, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < DAY }
    private fun save(ctx: Context, key: String, l: List<Long>) = sp(ctx).edit().putString(key, l.takeLast(400).joinToString(",")).apply()

    /** 한도 안이면 이번 한 번을 적고 true. who 는 번호 끝 8자리나 친구 아이디 */
    @Synchronized fun take(ctx: Context, kind: String, who: String, perHour: Int, perDay: Int, allDay: Int, now: Long = System.currentTimeMillis()): Boolean {
        val one = "al_${kind}_" + who.filter { it.isLetterOrDigit() }.takeLast(24); val all = "al_${kind}_all"
        val a = load(ctx, one, now); val b = load(ctx, all, now)
        if (!allow(a, now, perHour, perDay) || b.size >= allDay) return false
        save(ctx, one, a + now); save(ctx, all, b + now); return true
    }
}
