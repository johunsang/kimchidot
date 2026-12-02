package com.kekestudio.kimchi

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 폰을 가로로 돌려도 대화 화면이 새로 만들어지지 않는다(새로 만들어지면 하던 일이 끊긴다) */
@RunWith(AndroidJUnit4::class)
class RotationKeepsWorkTest {
    @Test fun mainScreenSurvivesRotation() {
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            var first: MainActivity? = null
            sc.onActivity { first = it; it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            var land = false
            val end = SystemClock.elapsedRealtime() + 8000
            while (!land && SystemClock.elapsedRealtime() < end) { SystemClock.sleep(200); sc.onActivity { land = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE } }
            assertTrue("가로로 바뀌지 않음", land)
            SystemClock.sleep(1000)
            sc.onActivity { assertSame("화면이 새로 만들어짐", first, it); assertFalse(it.isDestroyed); it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            SystemClock.sleep(1500)
            sc.onActivity { assertSame(first, it); assertFalse(it.isDestroyed); it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            assertFalse(first!!.isDestroyed)
        }
    }
}
