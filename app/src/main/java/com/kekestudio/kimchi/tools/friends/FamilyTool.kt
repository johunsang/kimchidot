package com.kekestudio.kimchi.tools.friends

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.friends.Family
import com.kekestudio.kimchi.friends.FriendHub
import com.kekestudio.kimchi.friends.Friends
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/** 도구 `family`: 가족 김치방(장보기·할 일·일정 공유) */
class FamilyTool : AgentTool {
    override val name = "family"
    override fun schema(): JSONObject = fn(name,
        "🏠 가족 김치방(가족끼리 장보기·할 일·일정 같이 쓰기, 폰끼리 암호): create(name, who: 넣을 친구들 쉼표로), list(room: 방 목록·항목 보기), " +
            "add(room, list, text, when: 항목 넣기), done(room, text: 끝/샀음 표시), undo(room, text), remove(room, text), clear(room, list: 끝난 것 지우기). " +
            "list 는 shop(장보기)·todo(할 일)·event(일정). room 을 빼면 마지막 방",
        JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("create", "list", "add", "done", "undo", "remove", "clear"))))
            .put("room", s("가족방 이름")).put("name", s("새 방 이름")).put("who", s("넣을 친구들(쉼표)"))
            .put("list", JSONObject().put("type", "string").put("enum", JSONArray(listOf("shop", "todo", "event"))))
            .put("text", s("항목")).put("when", s("날짜·시간(일정일 때)")),
        listOf("action"))
    override fun label(a: JSONObject) = "🏠 ${ToolText.t(R.string.t_lb_138)} · " + when (a.optString("action")) {
        "add" -> "${Family.LISTS[a.optString("list")] ?: ""} ${a.optString("text")}"; "done" -> "✔ ${a.optString("text")}"; "create" -> "${ToolText.t(R.string.t_lb_139)} ${a.optString("name")}"
        else -> a.optString("action") }
    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        return runCatching {
            if (a.optString("action") == "create") {
                val who = a.optString("who").split(",", "、", " 와 ", " 과 ", "랑").map { it.trim() }.filter { it.isNotEmpty() }
                val fs = who.map { w -> Friends.find(ctx, w) ?: Friends.sync(ctx).let { Friends.find(ctx, w) } ?: return "그런 친구 없음: $w" }
                if (fs.isEmpty()) return "넣을 친구(who)가 필요함"
                val r = Family.create(ctx, a.optString("name").ifBlank { "우리집" }, fs.distinctBy { it.id })
                return "가족방 '${r.optString("name")}'을 만들었음(${fs.joinToString(", ") { it.label }} 님 폰에도 생김)"
            }
            runCatching { FriendHub.poll(ctx) }
            val rm = Family.room(ctx, a.optString("room")) ?: return "가족방이 없음. family create 로 먼저 만들 것"
            fun item(list: String = "") = Family.findItem(rm, a.optString("text"), list) ?: throw IllegalStateException("'${a.optString("text")}' 항목이 없음")
            when (a.optString("action")) {
                "list" -> Family.text(rm)
                "add" -> Family.text(Family.change(ctx, rm, JSONObject().put("op", "add").put("list", a.optString("list", "shop")).put("text", a.optString("text")).put("when", a.optString("when")))).let { "넣었음\n$it" }
                "done", "undo" -> Family.text(Family.change(ctx, rm, JSONObject().put("op", "done").put("iid", item().optString("iid")).put("done", a.optString("action") == "done"))).let { "표시했음\n$it" }
                "remove" -> Family.text(Family.change(ctx, rm, JSONObject().put("op", "del").put("iid", item().optString("iid")))).let { "지웠음\n$it" }
                "clear" -> Family.text(Family.change(ctx, rm, JSONObject().put("op", "clear").put("list", a.optString("list")))).let { "끝난 것 지웠음\n$it" }
                else -> "action 확인"
            }
        }.getOrElse { "가족방 오류: ${it.message}" }
    }
}
