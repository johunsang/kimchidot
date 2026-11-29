package com.kekestudio.kimchi

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * targetSdk 36(Play 요구)에서 안드로이드 15+ 폰은 화면이 상태 막대·내비 막대 밑까지 그려진다(edge-to-edge 강제).
 * 직접 여백을 챙기지 않는 화면(fitsSystemWindows 가 없는 화면)은 여기서 막대·키보드만큼 여백을 준다.
 * 안드로이드 14 이하 폰에서는 아무것도 하지 않는다.
 */
object EdgeInsets {
    @Volatile private var installed = false

    fun install(app: Application) {
        if (installed || Build.VERSION.SDK_INT < 35) return
        installed = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPostCreated(a: Activity, b: Bundle?) = fix(a)
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    private fun fix(a: Activity) {
        val content = a.findViewById<ViewGroup>(android.R.id.content) ?: return
        if (content.getChildAt(0)?.fitsSystemWindows == true) return
        ViewCompat.setOnApplyWindowInsetsListener(content) { v, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(i.left, i.top, i.right, i.bottom); insets
        }
        ViewCompat.requestApplyInsets(content)
    }
}
