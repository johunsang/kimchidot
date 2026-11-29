package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.ToolRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** 모든 도구 스키마: AI 회사들이 받아 주는 모양인지 */
class ToolSchemaTest {
    private val tools = ToolRegistry.all

    @Test fun namesUniqueAndValid() {
        val names = tools.map { it.name }
        assertEquals("도구 이름 겹침: ${names.groupBy { it }.filter { it.value.size > 1 }.keys}", names.size, names.toSet().size)
        names.forEach { assertTrue("이름 형식: $it", Regex("^[a-zA-Z0-9_-]{1,64}$").matches(it)) }
        assertTrue("도구가 너무 많음(${names.size}): 언어별로 하나씩 빼고 보내도 128개를 넘음", names.count { it != ToolRegistry.LANG_OFF_KO } <= 128 && names.count { it != ToolRegistry.LANG_OFF_FOREIGN } <= 128)
    }

    @Test fun schemasWellFormed() {
        val bad = mutableListOf<String>()
        tools.forEach { t ->
            val s = runCatching { t.schema() }.getOrElse { bad.add("${t.name}: schema() 오류 ${it.message}"); return@forEach }
            if (s.optString("name") != t.name) bad.add("${t.name}: schema 이름이 다름(${s.optString("name")})")
            if (s.optString("description").isBlank()) bad.add("${t.name}: 설명 없음")
            if (s.optString("description").length > 1024) bad.add("${t.name}: 설명 1024자 넘음(${s.optString("description").length})")
            val p = s.optJSONObject("parameters") ?: run { bad.add("${t.name}: parameters 없음"); return@forEach }
            if (p.optString("type") != "object") bad.add("${t.name}: parameters.type != object")
            val props = p.optJSONObject("properties") ?: JSONObject()
            val req = p.optJSONArray("required")
            if (req != null) for (i in 0 until req.length()) if (!props.has(req.getString(i))) bad.add("${t.name}: required '${req.getString(i)}' 가 properties 에 없음")
            props.keys().forEach { k -> checkProp("${t.name}.$k", props.getJSONObject(k), bad) }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    private fun checkProp(path: String, o: JSONObject, bad: MutableList<String>) {
        val type = o.opt("type")
        if (type == null && !o.has("enum") && !o.has("anyOf")) { bad.add("$path: type 없음"); return }
        if (type == "array") {
            val it = o.optJSONObject("items") ?: run { bad.add("$path: array 인데 items 없음"); return }
            checkProp("$path[]", it, bad)
        }
        if (type == "object") o.optJSONObject("properties")?.let { ps -> ps.keys().forEach { k -> checkProp("$path.$k", ps.getJSONObject(k), bad) } }
        if (o.has("enum") && (o.optJSONArray("enum")?.length() ?: 0) == 0) bad.add("$path: 빈 enum")
    }

    @Test fun labelsDontCrash() {
        tools.forEach { t -> runCatching { t.label(JSONObject()) }.onFailure { fail("${t.name}.label({}) 오류: ${it.message}") } }
    }
}
