package com.kekestudio.kimchi

import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 한 번에 로그인: 로그인 화면이 차례로 뜨고 건너뛰기로 다음 곳으로 넘어간다(아이디·비밀번호는 넣지 않는다) */
@RunWith(AndroidJUnit4::class)
class LoginQueueTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun find(text: String, wait: Long = 20000): AccessibilityNodeInfo? {
        val end = SystemClock.elapsedRealtime() + wait
        while (SystemClock.elapsedRealtime() < end) {
            inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)?.firstOrNull()?.let { return it }
            SystemClock.sleep(150)
        }
        return null
    }

    @Test fun opensLoginsInTurnAndSkips() {
        val i = Intent(inst.targetContext, MainActivity::class.java).putExtra("connect_all", true)
        ActivityScenario.launch<MainActivity>(i).use {
            // 어느 곳이 먼저 뜨는지는 폰마다 다르다(이미 로그인된 곳은 빠진다)
            val first = requireNotNull(find("건너뛰기 · ")) { "첫 로그인 화면이 안 뜸" }
            val name = first.text.toString(); assertTrue(name, name.contains(" 1/"))
            SystemClock.sleep(4000)
            assertTrue(first.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            val next = find(" 2/")
            if (!name.endsWith(" 1/1")) { assertNotNull("건너뛰어도 다음 곳으로 안 넘어감", next); assertNotEquals(name, next!!.text.toString()) }
            SystemClock.sleep(5000)
            inst.uiAutomation.takeScreenshot()?.let { b -> java.io.File(inst.targetContext.getExternalFilesDir(null), "login-queue-2.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        }
    }
}
