package com.kekestudio.kimchi

import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * ChatGPT 로그인 중 브라우저가 앞에 있는 동안에도 앱이 로그인 결과(127.0.0.1 콜백)를 받는가.
 * 2026-11-26 테스터 "승인은 하는데 연결이 안 되네요". 콜백은 맥에서 adb forward 로 넣는다(?error=test → "거부됨: test").
 */
@RunWith(AndroidJUnit4::class)
class OAuthBackgroundTest {
    @Test fun callbackArrivesWhileBrowserIsInFront() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val act = inst.startActivitySync(Intent(inst.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(2000)
        var msg: String? = null
        OAuthManager.login(act) { _, m -> msg = m }
        val wait = (InstrumentationRegistry.getArguments().getString("wait") ?: "150").toLong()
        val end = System.currentTimeMillis() + wait * 1000
        while (msg == null && System.currentTimeMillis() < end) Thread.sleep(500)
        Log.i("OAuthBg", "result=$msg")
        assertEquals("거부됨: test", msg)
    }
}
