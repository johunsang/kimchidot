package com.kekestudio.kimchi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 영수증 가계부: 사진에서 읽은 영수증을 카드로 확인받고 폰 안에만 남긴다(최근 500개) */
object Receipts {
    private const val KEY = "ledger_receipts"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun all(ctx: Context): List<JSONObject> {
        val a = runCatching { JSONArray(sp(ctx).getString(KEY, "[]")) }.getOrDefault(JSONArray())
        return List(a.length()) { a.getJSONObject(it) }
    }

    fun add(ctx: Context, store: String, date: String, total: Int, items: String): String {
        if (total <= 0) return "금액이 없어 기록하지 않았어요"
        val l = all(ctx).toMutableList()
        if (l.any { it.optString("store") == store && it.optString("date") == date && it.optInt("total") == total }) return "이미 기록한 영수증이에요"
        l.add(JSONObject().put("store", store).put("date", date).put("total", total).put("items", items).put("at", System.currentTimeMillis()))
        sp(ctx).edit().putString(KEY, JSONArray(l.takeLast(500)).toString()).apply()
        val month = date.take(7)
        return "가계부에 적었어요 · ${store.ifEmpty { "가게" }} %,d원 (${month.ifEmpty { "이번 달" }} 영수증 합계 %,d원)".format(total, monthTotal(l, month))
    }

    fun monthTotal(l: List<JSONObject>, month: String) = l.filter { month.isEmpty() || it.optString("date").startsWith(month) }.sumOf { it.optInt("total") }

    fun listText(ctx: Context, month: String): String {
        val l = all(ctx).filter { month.isEmpty() || it.optString("date").startsWith(month) }
        if (l.isEmpty()) return "(영수증 기록 없음)"
        return l.joinToString("\n") { "${it.optString("date")} ${it.optString("store")} %,d원".format(it.optInt("total")) } +
            "\n합계 %,d원 (${l.size}건)".format(l.sumOf { it.optInt("total") })
    }
}
