package com.kekestudio.kimchi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

/** 원스토어판(스토어 빌드)에서 해줘 항목 하나를 실제 길(해줘 화면이 메인에 넘기는 인텐트)로 돌리고 답을 돌려준다.
 *  am instrument -r -e q64 <부탁 base64> -e key <스킬 키> -e title <제목>. 결과는 INSTRUMENTATION_STATUS: result64.
 *  전화·문자 예약·알람은 TestFlags.dry 로 실제로 하지 않는다. 대화는 backup → 항목들 → restore 로 원래대로 돌려놓는다. */
@RunWith(AndroidJUnit4::class)
class OnestoreDoListTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val sp get() = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private fun arg(k: String) = InstrumentationRegistry.getArguments().getString(k).orEmpty()
    private fun chat() = runCatching { JSONArray(sp.getString("chat", "[]")) }.getOrElse { JSONArray() }
    private fun out(o: JSONObject) = inst.sendStatus(0, Bundle().apply { putString("result64", Base64.encodeToString(o.toString().toByteArray(), Base64.NO_WRAP)) })

    @Test fun backup() { if (!sp.contains("chat_backup_test")) sp.edit().putString("chat_backup_test", sp.getString("chat", "[]")).commit(); out(JSONObject().put("ok", true).put("ai", AiProviders.label(ctx))) }
    @Test fun restore() { sp.getString("chat_backup_test", null)?.let { sp.edit().putString("chat", it).remove("chat_backup_test").commit() }; out(JSONObject().put("ok", true)) }

    @Test fun one() {
        val q = String(Base64.decode(arg("q64"), Base64.DEFAULT))
        val tools = java.util.Collections.synchronizedList(ArrayList<String>())
        TestFlags.dry = true; TestFlags.onTool = { tools.add(it) }
        val main = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        inst.startActivitySync(Intent(main).putExtra("clear_chat", true)); Thread.sleep(2500)
        val t0 = System.currentTimeMillis()
        ctx.startActivity(Intent(main).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(DoListActivity.EXTRA_ASK, q).putExtra(DoListActivity.EXTRA_SKILL, arg("key")).putExtra(DoListActivity.EXTRA_TITLE, arg("title")).putExtra(DoListActivity.EXTRA_FORM, true))
        var ans: JSONObject? = null; var hand: String? = null
        while (System.currentTimeMillis() - t0 < 240_000) {
            Thread.sleep(3000)
            val c = chat(); val n = c.length()
            if (n >= 2 && c.getJSONObject(n - 1).optString("role") != "user") { ans = c.getJSONObject(n - 1); break }
            // 로그인·본인인증에서 사용자에게 넘기고 기다리는 중('이어서 해' 막대)이면 넘김으로 본다
            if (System.currentTimeMillis() - t0 > 30_000) runCatching {
                val root = inst.uiAutomation.rootInActiveWindow
                if (root?.findAccessibilityNodeInfosByText("이어서 해")?.any { it.isVisibleToUser && it.text?.toString() == "이어서 해" } == true) hand = "사용자 차례"
            }
            if (hand != null) break
        }
        val sec = (System.currentTimeMillis() - t0) / 1000
        val focus = runCatching { inst.uiAutomation.rootInActiveWindow?.packageName?.toString() }.getOrNull()
        out(JSONObject().put("sec", sec).put("answered", ans != null).put("text", ans?.optString("text").orEmpty())
            .put("actions", ans?.optJSONArray("actions") ?: JSONArray()).put("tools", JSONArray(tools.toList())).put("hand", hand ?: "").put("focus", focus ?: "").put("turns", chat().length()))
        Thread.sleep(1500)   // 화면 캡처 여유
    }
}
