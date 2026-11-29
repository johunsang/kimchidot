package com.kekestudio.kimchi

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import java.io.File

/** 실기 시험용: 해줘 항목과 질문 칸을 build/doforms.json 으로 내보냄 */
class DoFormsExport {
    @Test fun export() {
        val out = JSONArray()
        DoListData.SECTIONS.forEach { sec -> sec.items.forEach { it ->
            out.put(JSONObject().put("section", sec.ko).put("ask", it.koAsk).put("title", it.ko)
                .put("slots", JSONArray(DoForms.slots(it.koAsk).map { s -> JSONObject().put("key", s.key).put("kind", s.kind).put("opts", JSONArray(s.opts)).put("optional", s.optional) })))
        } }
        File("build/doforms.json").writeText(out.toString(1))
    }
}
