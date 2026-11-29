package com.kekestudio.kimchi

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

/**
 * AI 키 쉽게 연결(2026-11-30 사용자 "더 쉽게 해줘"): 설정에서 '키 받아서 바로 연결'을 누르면 앱 안 브라우저로 그 회사 키 화면을 열고,
 * 사용자가 거기서 키를 '복사'하는 순간 알아채 "이 키로 연결할까요?"만 묻는다 → 확인 → 저장 → 그 AI 로 전환 → 클립보드에서 키 지움.
 * 설정 화면으로 돌아와 길게 눌러 붙여 넣고 저장할 필요가 없다. 로그인·키 만들기는 사용자가 직접 한다.
 * 클립보드는 사용자가 이 버튼을 누른 뒤 20분 동안, 앱이 앞에 있을 때만 본다. 키 모양이 아니면 읽은 글을 쓰지 않는다.
 */
object AiKeyAssist {
    private const val WINDOW_MS = 20 * 60_000L
    @Volatile private var pending: String? = null
    @Volatile private var since = 0L
    @Volatile private var asking = false
    @Volatile private var connecting = false
    private var listener: ClipboardManager.OnPrimaryClipChangedListener? = null

    /** 회사별 키 모양. 딥시크의 sk- 는 클로드(sk-ant-)와 겹치지 않게 본다 */
    private val SHAPES = mapOf(
        "gemini" to Regex("^AIza[0-9A-Za-z_-]{30,}$"),
        "claude" to Regex("^sk-ant-[0-9A-Za-z_-]{20,}$"),
        "deepseek" to Regex("^sk-(?!ant-)[0-9A-Za-z]{20,}$"),
    )
    fun supports(id: String) = id in SHAPES

    /** 복사한 글에서 기다리는 회사의 키를 찾는다(앞뒤 공백·따옴표는 뗀다). 아니면 null */
    fun detect(waiting: String?, text: String?): String? {
        val shape = SHAPES[waiting ?: return null] ?: return null
        val t = text?.trim()?.trim('"', '\'', '`')?.trim() ?: return null
        if (t.length > 300 || t.any { it.isWhitespace() }) return null
        return t.takeIf { shape.matches(it) }
    }

    fun waiting(): String? = pending?.takeIf { System.currentTimeMillis() - since < WINDOW_MS }

    /** 설정에서 누름: 기다리기 시작하고 키 화면을 앱 안 브라우저로 연다 */
    fun begin(act: Activity, id: String) {
        val p = AiProviders.ALL.firstOrNull { it.id == id && supports(id) } ?: return
        pending = id; since = System.currentTimeMillis()
        Toast.makeText(act, act.tr(R.string.ak_hint, p.label), Toast.LENGTH_LONG).show()
        Browser.openInternal(act, p.keyUrl)
    }

    /** 메인 화면이 앞에 올 때: 복사를 지켜본다. 이미 복사해 둔 키가 있으면 바로 묻는다 */
    fun attach(act: Activity) {
        if (waiting() == null) { pending = null; return }
        val cm = act.getSystemService(ClipboardManager::class.java) ?: return
        detach(act)
        listener = ClipboardManager.OnPrimaryClipChangedListener { check(act, cm) }.also { cm.addPrimaryClipChangedListener(it) }
        Browser.onStatus?.invoke(act.tr(R.string.ak_bar))
        act.window.decorView.post { check(act, cm) }
    }

    fun detach(ctx: Context) {
        val l = listener ?: return
        listener = null
        runCatching { ctx.getSystemService(ClipboardManager::class.java)?.removePrimaryClipChangedListener(l) }
    }

    private fun check(act: Activity, cm: ClipboardManager) {
        val id = waiting() ?: return
        if (asking || act.isFinishing || act.isDestroyed) return
        // 키 모양일 때만 쓴다. 다른 글은 변수에도 남기지 않는다
        val key = detect(id, runCatching { cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(act)?.toString() }.getOrNull()) ?: return
        val p = AiProviders.ALL.first { it.id == id }
        asking = true
        AlertDialog.Builder(act)
            .setTitle(act.tr(R.string.ak_ask_title, p.label))
            .setMessage(act.tr(R.string.ak_ask_text, key.takeLast(4)))
            .setNegativeButton(act.tr(R.string.ak_no), null)
            // 아니요·뒤로 가기·화면이 닫힘: 다시 물을 수 있게 푼다(연결을 누른 경우는 확인이 끝날 때 푼다)
            .setOnDismissListener { if (!connecting) asking = false }
            .setPositiveButton(act.tr(R.string.ak_yes)) { _, _ -> connecting = true; connect(act, id, key) { ok, model ->
                connecting = false
                asking = false
                if (ok) { pending = null; detach(act); clearClip(cm); Browser.onStatus?.invoke(act.tr(R.string.ak_done, p.label, model)) }
                Toast.makeText(act, if (ok) act.tr(R.string.ak_done, p.label, model) else act.tr(R.string.ak_fail, p.label), Toast.LENGTH_LONG).show()
            } }
            .show()
    }

    /**
     * 키를 확인하고 맞으면 저장·전환한다. 틀리면 예전 키로 되돌린다. [done] 은 화면 스레드에서 (성공, 고른 모델).
     * 설정 화면의 '붙여 넣어 연결'도 이 길을 쓴다.
     */
    fun connect(act: Activity, id: String, key: String, done: (Boolean, String) -> Unit) {
        val ctx = act.applicationContext
        Thread {
            val before = AiProviders.key(ctx, id)
            AiProviders.setKey(ctx, id, key)
            val list = runCatching { AiProviders.models(ctx, id) }.getOrDefault(emptyList())
            if (list.isEmpty()) AiProviders.setKey(ctx, id, before)
            else {
                if (!AiProviders.isManual(ctx, id)) AiProviders.latest(id, list)?.let { AiProviders.setModel(ctx, id, it) }
                AiProviders.setCurrent(ctx, id)
            }
            val model = AiProviders.model(ctx, id)
            act.runOnUiThread { if (!act.isDestroyed) done(list.isNotEmpty(), model) else { connecting = false; asking = false } }
        }.start()
    }

    /** 클립보드에 있는 글이 그 회사 키 모양이면 돌려준다(설정 화면의 '붙여 넣어 연결') */
    fun fromClipboard(ctx: Context, id: String): String? =
        detect(id, runCatching { ctx.getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull())

    fun clearClip(cm: ClipboardManager) {
        runCatching { if (android.os.Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", "")) }
    }
}
