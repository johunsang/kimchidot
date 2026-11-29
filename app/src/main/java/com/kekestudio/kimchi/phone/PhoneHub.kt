package com.kekestudio.kimchi.phone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * 도구(백그라운드 스레드)가 화면 쪽 일을 부탁하는 통로.
 * 카메라·사진 고르기·권한 묻기처럼 결과를 기다려야 하는 일은 activityResultRegistry 로 그때그때 등록해 기다린다.
 */
object PhoneHub {
    private var ref: WeakReference<AppCompatActivity>? = null
    private val main = Handler(Looper.getMainLooper())
    private val seq = AtomicInteger()

    fun bind(a: AppCompatActivity) { ref = WeakReference(a) }
    val activity: AppCompatActivity? get() = ref?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    /** 메인 스레드에서 실행하고 결과를 기다린다 */
    fun <T> onUi(timeoutSec: Long = 10, block: () -> T): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        var out: T? = null; val l = CountDownLatch(1)
        main.post { try { out = block() } catch (_: Throwable) {} finally { l.countDown() } }
        l.await(timeoutSec, TimeUnit.SECONDS)
        return out
    }

    /** 다른 화면(카메라·사진 고르기 등)을 띄우고 결과를 기다린다(백그라운드 스레드 전용) */
    fun <I, O> await(contract: ActivityResultContract<I, O>, input: I, timeoutSec: Long = 300): O? {
        val a = activity ?: return null
        // 시험 중(개발 빌드의 test_dry)에는 고르는 화면을 띄우지 않는다: 누를 사람이 없어 5분을 그냥 기다렸다
        if (com.kekestudio.kimchi.TestFlags.dry) return null
        if (com.kekestudio.kimchi.BuildConfig.DEBUG && a.getSharedPreferences("kimchi_prefs", android.content.Context.MODE_PRIVATE).getBoolean("test_dry", false)) return null
        var out: O? = null; val l = CountDownLatch(1)
        main.post {
            try {
                val key = "kimchi_phone_${seq.incrementAndGet()}"
                lateinit var launcher: androidx.activity.result.ActivityResultLauncher<I>
                launcher = a.activityResultRegistry.register(key, contract) { r -> out = r; launcher.unregister(); l.countDown() }
                launcher.launch(input)
            } catch (_: Throwable) { l.countDown() }
        }
        l.await(timeoutSec, TimeUnit.SECONDS)
        return out
    }

    /** 화면에서 바로 띄우기(결과를 콜백으로) */
    fun <I, O> launch(contract: ActivityResultContract<I, O>, input: I, cb: (O) -> Unit) {
        val a = activity ?: return
        main.post {
            val key = "kimchi_phone_${seq.incrementAndGet()}"
            lateinit var launcher: androidx.activity.result.ActivityResultLauncher<I>
            launcher = a.activityResultRegistry.register(key, contract) { r -> launcher.unregister(); cb(r) }
            runCatching { launcher.launch(input) }.onFailure { launcher.unregister() }
        }
    }

    /** 권한이 없으면 물어보고 결과를 기다린다. 다 있으면 true */
    fun ensure(ctx: Context, perms: List<String>): Boolean {
        val need = perms.filter { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) return true
        // 이 판에 없는 권한은 물어도 창 없이 거절된다 → 묻지 않고 바로 "없음"
        if (need.any { !com.kekestudio.kimchi.Perms.declared(ctx, it) }) return false
        val r = await(ActivityResultContracts.RequestMultiplePermissions(), need.toTypedArray(), 120) ?: return false
        return need.all { r[it] == true || ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }

    /** 다른 앱·설정 화면 열기 */
    fun start(ctx: Context, i: Intent): Boolean {
        val a = activity
        return runCatching {
            if (a != null) onUi { a.startActivity(i) } ?: error("x")
            else ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrElse { false }
    }

    fun toast(msg: String) { main.post { activity?.let { android.widget.Toast.makeText(it, msg, android.widget.Toast.LENGTH_SHORT).show() } } }
}
