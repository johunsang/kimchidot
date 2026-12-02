package com.kekestudio.kimchi.friends

import android.content.Context
import com.kekestudio.kimchi.PriceWatch
import org.json.JSONObject

/**
 * 시험 통로(개발용 빌드 + test_hook 켠 폰만, MainActivity 가 부른다): 두 폰 e2e 가 같은 순서로 시작하게.
 *   adb shell am start -n com.kekestudio.kimchi/.MainActivity --es ftest '{"do":"meet","who":"hub",...}'
 * 결과는 kimchi_prefs 의 ftest_out 에 {"id":…, "out":…} 로 남는다.
 */
object TestHook {
    fun run(ctx: Context, raw: String) {
        val j = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val out = runCatching { exec(ctx, j) }.getOrElse { "오류: ${it.message}" }
        ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit()
            .putString("ftest_out", JSONObject().put("id", j.optString("id")).put("out", out).toString()).apply()
    }

    private fun friend(ctx: Context, j: JSONObject) = Friends.find(ctx, j.optString("who")) ?: error("친구 없음 ${j.optString("who")}")

    private fun exec(ctx: Context, j: JSONObject): String = when (j.optString("do")) {
        "poll" -> FriendHub.poll(ctx).toString()
        "perm" -> { val f = friend(ctx, j); if (j.optBoolean("reset")) Perm.reset(ctx, f.id) else Perm.set(ctx, f.id, j.optString("cal").ifBlank { null },
            if (j.has("mem")) j.optBoolean("mem") else null, if (j.has("fam")) j.optBoolean("fam") else null); Perm.text(Perm.get(ctx, f.id)) }
        "meet" -> { val f = friend(ctx, j); val now = System.currentTimeMillis()
            Meet.start(ctx, f, j.optString("title"), j.optInt("minutes", 60), now + j.optLong("from_h", 24) * 3_600_000L,
                now + j.optLong("to_h", 24 * 7) * 3_600_000L, j.optInt("ds", 10), j.optInt("de", 21), j.optString("place")) }
        "meet_state" -> Meet.all(ctx).toString()
        "meet_cleanup" -> Meet.cleanupForTest(ctx, j.optString("stamp")).toString()
        "skill_save" -> { Skills.add(ctx, j.optString("name"), j.optString("desc"), j.optString("steps"))
            repeat(j.optInt("good")) { Skills.rate(ctx, j.optString("name"), true) }; Skills.listText(ctx) }
        "skill_share_top" -> Skills.shareTop(ctx, friend(ctx, j), j.optInt("n", 1), j.optInt("min", 60))
        "skill_list" -> Skills.listText(ctx) + "\n---\n" + Skills.offersText(ctx)
        "skill_delete" -> Skills.delete(ctx, j.optString("name"))
        "fam_create" -> Family.create(ctx, j.optString("name"), listOf(friend(ctx, j))).optString("rid")
        "fam_add" -> Family.text(Family.change(ctx, Family.room(ctx, j.optString("room")) ?: error("방 없음"),
            JSONObject().put("op", "add").put("list", j.optString("list", "shop")).put("text", j.optString("text"))))
        "fam_done" -> { val r = Family.room(ctx, j.optString("room")) ?: error("방 없음")
            Family.text(Family.change(ctx, r, JSONObject().put("op", "done").put("iid", Family.findItem(r, j.optString("text"))?.optString("iid") ?: error("항목 없음")).put("done", true))) }
        "fam_list" -> Family.rooms(ctx).joinToString("\n\n") { Family.text(it) }
        "fam_leave" -> { val p = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
            val keep = org.json.JSONArray(Family.rooms(ctx).filter { !it.optString("name").contains(j.optString("name")) })
            p.edit().putString("family_rooms", keep.toString()).apply(); keep.length().toString() }
        "watch" -> { val r = PriceWatch.add(ctx, j.optString("title"), j.optString("url"), 0, 0, 24, j.optString("kind", "text"), j.optString("keyword"), j.optString("gone"))
            val id = PriceWatch.all(ctx).last().optString("id")
            // 화면에 보이게: 앱 안 브라우저를 띄운 채 확인
            runCatching { com.kekestudio.kimchi.Schedules.ensureBrowser(ctx); com.kekestudio.kimchi.Browser.showNow() }
            PriceWatch.checkNow(ctx, id); "$r|$id" }
        "watch_remove" -> { PriceWatch.all(ctx).filter { it.optString("title").contains(j.optString("title")) }.forEach { PriceWatch.remove(ctx, it.optString("id")) }; "ok" }
        "friend_invite" -> Friends.invite(ctx).first
        "friend_accept" -> Friends.accept(ctx, j.optString("code")).let { FriendHub.schedule(ctx); it.id }
        "friend_ids" -> Friends.sync(ctx).joinToString(",") { it.id } + "|" + Friends.myId(ctx)
        "miniapp_make" -> MiniApps.make(ctx, j.optString("name"), j.optString("emoji"), j.optString("desc"), j.optString("html")).second
        "miniapp_share" -> MiniApps.share(ctx, friend(ctx, j), MiniApps.byName(ctx, j.optString("name"))?.optString("id") ?: error("미니앱 없음")).second
        "miniapp_accept" -> { val f = friend(ctx, j); FriendHub.action(ctx, f, "miniapp:" + j.optString("pid")) }
        "miniapp_set_shared" -> MiniApps.saveShared(ctx, MiniApps.byName(ctx, j.optString("name"))?.optString("id") ?: error("미니앱 없음"), j.optString("data")).toString()
        "miniapp_delete" -> MiniApps.all(ctx).filter { it.optString("name").contains(j.optString("name")) }.onEach { MiniApps.delete(ctx, it.optString("id")) }.size.toString()
        else -> "모르는 do"
    }
}
