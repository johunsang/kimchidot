package com.kekestudio.kimchi

import android.content.Intent
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 키보드를 띄웠을 때 대화 입력칸이 키보드 위에 보이는가(2026-11-26 테스터 "질문할 때 써지는 화면이 검정으로 보여요": 입력칸이 키보드에 가림) */
@RunWith(AndroidJUnit4::class)
class KeyboardInputVisibleTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun edit(): AccessibilityNodeInfo? {
        val q = ArrayDeque(listOfNotNull(inst.uiAutomation.rootInActiveWindow))
        while (q.isNotEmpty()) { val x = q.removeFirst(); if (x.className == "android.widget.EditText") return x; for (i in 0 until x.childCount) x.getChild(i)?.let { q.add(it) } }
        return null
    }
    private fun imeTop(): Int? = inst.uiAutomation.windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.let { Rect().also { r -> it.getBoundsInScreen(r) }.top }

    @Test fun inputStaysAboveKeyboard() {
        inst.uiAutomation.serviceInfo = inst.uiAutomation.serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        val act = inst.startActivitySync(Intent(inst.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            Thread.sleep(2500)
            val e = edit(); assertTrue("입력칸이 없음", e != null)
            val before = Rect().also { e!!.getBoundsInScreen(it) }
            e!!.performAction(AccessibilityNodeInfo.ACTION_FOCUS); e.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            var top: Int? = null; val end = System.currentTimeMillis() + 8000
            while (System.currentTimeMillis() < end && top == null) { Thread.sleep(500); top = imeTop() }
            // 글자를 넣어 본다(보내지 않음): 화면 캡처로 글자가 보이는지 확인하고 끝나면 지운다
            edit()?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "내일 서울 날씨 알려줘") })
            Thread.sleep(4500); top = imeTop()
            edit()?.let { n -> val b = Rect().also { n.getBoundsInScreen(it) }; val shot = inst.uiAutomation.takeScreenshot()
                if (shot != null) { var bright = 0; val y = b.centerY(); for (x in b.left until b.right step 2) { val p = shot.getPixel(x, y); if (android.graphics.Color.red(p) > 200 && android.graphics.Color.green(p) > 200 && android.graphics.Color.blue(p) > 200) bright++ }
                    Log.i("KbInput", "bright pixels on text line=$bright"); assertTrue("입력한 글자가 밝게 보이지 않음", bright > 20) } }
            val after = Rect().also { edit()?.getBoundsInScreen(it) }
            Log.i("KbInput", "sdk=${android.os.Build.VERSION.SDK_INT} before=$before after=$after imeTop=$top")
            assertTrue("키보드가 뜨지 않음", top != null)
            assertTrue("입력칸이 키보드에 가림(입력칸 아래 ${after.bottom} > 키보드 위 $top)", after.bottom <= top!! + 4 && after.height() > 20)
        } finally { runCatching { edit()?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "") }) }; act.finish() }
    }
}
