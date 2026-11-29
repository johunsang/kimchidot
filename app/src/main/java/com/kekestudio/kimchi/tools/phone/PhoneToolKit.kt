package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.phone.Att
import com.kekestudio.kimchi.phone.PhoneFiles
import com.kekestudio.kimchi.tools.ToolEnv
import org.json.JSONArray
import org.json.JSONObject

/** 폰 도구들이 같이 쓰는 것: 카드 붙이기, 숫자·배열 스키마 */
internal object PhoneToolKit {
    fun n(desc: String) = JSONObject().put("type", "number").put("description", desc)
    fun b(desc: String) = JSONObject().put("type", "boolean").put("description", desc)
    fun e(desc: String, vararg v: String) = JSONObject().put("type", "string").put("description", desc).put("enum", JSONArray(v.toList()))

    fun info(env: ToolEnv, icon: String, title: String, rows: JSONArray, note: String = "", subtitle: String = "") {
        env.cards.put(JSONObject().put("type", "info").put("icon", icon).put("title", title).put("rows", rows)
            .put("note", note).put("subtitle", subtitle))
    }

    fun files(env: ToolEnv, title: String, list: List<PhoneFiles.F>, note: String = "") { env.cards.put(PhoneFiles.card(title, list, note)) }

    fun attsCard(env: ToolEnv, title: String, list: List<Att>, note: String = "") {
        env.cards.put(JSONObject().put("type", "files").put("title", title).put("note", note).put("attached", true)
            .put("items", JSONArray().apply { list.forEach { put(it.toJson()) } }))
    }

    fun describe(list: List<PhoneFiles.F>): String = list.mapIndexed { i, f ->
        "${i + 1}) ${f.name} · ${f.mime} · ${PhoneFiles.sizeText(f.size)} · ${PhoneFiles.dateText(f.date)}${if (f.folder.isNotBlank()) " · ${f.folder}" else ""} · ${f.uri}"
    }.joinToString("\n")
}
