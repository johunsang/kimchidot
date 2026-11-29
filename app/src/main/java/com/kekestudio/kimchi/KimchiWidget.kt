package com.kekestudio.kimchi

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/** 홈 화면 위젯: 오늘 할 일(위 4개)·🎤 바로 말하기·루틴 버튼(3개) */
class KimchiWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) { ids.forEach { m.updateAppWidget(it, views(ctx)) } }

    companion object {
        private val ROUTINE_BTNS = intArrayOf(R.id.w_r1, R.id.w_r2, R.id.w_r3)

        fun refresh(ctx: Context) = runCatching {
            val m = AppWidgetManager.getInstance(ctx)
            val ids = m.getAppWidgetIds(ComponentName(ctx, KimchiWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { m.updateAppWidget(it, views(ctx)) }
        }

        /** 오늘(또는 날짜 없는·지난) 못 한 일 먼저 */
        fun todayTasks(tasks: List<Task>, today: String): List<Task> =
            tasks.filter { !it.done && (it.due.isEmpty() || it.due <= today) }.sortedWith(compareBy({ it.due.isEmpty() }, { it.due }))

        private fun open(ctx: Context, code: Int, fill: Intent.() -> Unit) = PendingIntent.getActivity(ctx, code,
            Trusted.main(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).apply(fill),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun views(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_kimchi)
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.KOREA).format(java.util.Date())
            val t = todayTasks(Store(ctx).tasks(), today)
            v.setTextViewText(R.id.w_tasks, if (t.isEmpty()) ctx.tr(R.string.s_w_empty) else t.take(4).joinToString("\n") { "• " + it.text.take(24) })
            v.setTextViewText(R.id.w_head, if (t.isEmpty()) ctx.tr(R.string.s_w_head) else ctx.tr(R.string.s_w_head_n, t.size))
            v.setTextViewText(R.id.w_mic, ctx.tr(R.string.s_w_mic)); v.setContentDescription(R.id.w_mic, ctx.tr(R.string.s_w_mic_cd))
            v.setOnClickPendingIntent(R.id.w_mic, open(ctx, 900) { putExtra("w_voice", true) })
            v.setOnClickPendingIntent(R.id.w_tasks_box, open(ctx, 901) { putExtra("w_tasks", true) })
            val rs = Routines.all(ctx)
            ROUTINE_BTNS.forEachIndexed { i, id ->
                val r = rs.getOrNull(i)
                if (r == null) v.setViewVisibility(id, View.GONE) else {
                    v.setViewVisibility(id, View.VISIBLE)
                    v.setTextViewText(id, "🔁 " + r.optString("name").take(6))
                    v.setOnClickPendingIntent(id, open(ctx, 910 + i) { putExtra("w_routine", r.optString("id")) })
                }
            }
            v.setViewVisibility(R.id.w_routines, if (rs.isEmpty()) View.GONE else View.VISIBLE)
            return v
        }
    }
}
