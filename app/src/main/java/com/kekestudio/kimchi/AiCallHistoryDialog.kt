package com.kekestudio.kimchi

import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal class AiCallHistoryDialog(
    private val activity: AppCompatActivity,
    private val loadCalls: () -> JSONArray,
    private val loadDetail: (String) -> String,
) {
    private fun panel() = Ui.vbox(activity).apply {
        val pad = activity.dp(20)
        setPadding(pad, pad / 2, pad, pad / 2)
    }

    private fun LinearLayout.message(value: String) {
        addView(activity.text(value, 15f, activity.c(R.color.ink)).apply { setTextIsSelectable(true) })
    }

    fun show(): AlertDialog = dialog("최근 AI 통화") { content ->
        val calls = withContext(Dispatchers.IO) { loadCalls() }
        if (calls.length() == 0) content.message("이 계정에 아직 통화 기록이 없어요.")
        for (i in 0 until calls.length()) {
            val call = calls.optJSONObject(i) ?: continue
            val id = call.optString("callId").takeUnless { call.isNull("callId") || it.isBlank() }
            content.addView(activity.text(AiCallRecord.label(call), 16f, activity.c(R.color.ink)).apply {
                val pad = activity.dp(12)
                setPadding(0, pad, 0, pad)
                if (id != null) {
                    isFocusable = true
                    setOnClickListener {
                        dialog("통화 상세") { detail ->
                            detail.message(withContext(Dispatchers.IO) { loadDetail(id) })
                        }
                    }
                }
            })
        }
    }

    private fun dialog(title: String, load: suspend (LinearLayout) -> Unit): AlertDialog {
        val content = panel()
        val scroll = ScrollView(activity).apply { addView(content) }
        val dialog = AlertDialog.Builder(activity).setTitle(title).setView(scroll)
            .setPositiveButton("닫기", null).setNeutralButton("새로고침", null).create()
        var job: Job? = null
        dialog.setOnDismissListener { job?.cancel() }
        dialog.show()
        val refresh = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
        fun reload() {
            refresh.isEnabled = false
            content.removeAllViews()
            val loading = activity.text("불러오는 중…", 15f, activity.c(R.color.sub))
            content.addView(loading)
            job = activity.lifecycleScope.launch {
                try {
                    load(content)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    content.message("불러오지 못했어요. 연결을 확인한 뒤 새로고침해 주세요.")
                } finally {
                    content.removeView(loading)
                    refresh.isEnabled = true
                }
            }
        }
        refresh.setOnClickListener { reload() }
        reload()
        return dialog
    }
}
