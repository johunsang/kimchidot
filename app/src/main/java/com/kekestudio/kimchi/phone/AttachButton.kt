package com.kekestudio.kimchi.phone

import android.view.Gravity
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text

/** 입력칸 옆 📎 버튼: 누르면 사진·영상 고르기(권한 없음), 첨부가 있으면 개수 표시, 길게 누르면 📱 폰 시트 */
object AttachButton {
    fun make(a: AppCompatActivity, onLong: () -> Unit): View = a.text("", 14f, 0xFFFFFFFF.toInt(), true).apply {
        gravity = Gravity.CENTER
        fun paint() {
            val n = Attachments.list(a).size
            text = if (n == 0) "" else "📎$n"   // 숫자만 있으면 무엇인지 모른다 → 클립 그림과 함께
            textSize = 13f
            // 첨부 없음: ＋ 아이콘만 / 있음: 빨강 동그라미 속 개수
            setCompoundDrawablesWithIntrinsicBounds(if (n == 0) R.drawable.ic5_plus_bold else 0, 0, 0, 0)
            compoundDrawableTintList = android.content.res.ColorStateList.valueOf(a.c(R.color.iconInk))
            setPadding(if (n == 0) a.dp(10) else 0, 0, 0, 0)
            background = if (n == 0) null else round(a.c(R.color.me), a.dp(22).toFloat())
            contentDescription = if (n == 0) a.tr(R.string.p_attach_cd) else a.tr(R.string.p_attach_n_cd, n)
        }
        paint()
        Attachments.onChange = { paint() }
        setOnClickListener {
            if (Attachments.list(a).isNotEmpty()) { onLong(); return@setOnClickListener }
            Thread {
                val got = PhoneActions.pickMedia(a, "all", 10, byUser = true)
                // 왜 안 붙었는지 알려 준다(취소·화면 없음·읽기 실패)
                if (got.isEmpty()) PhoneActions.pickNote(a)?.let { m -> a.runOnUiThread { android.widget.Toast.makeText(a, m, android.widget.Toast.LENGTH_LONG).show() } }
            }.start()
        }
        setOnLongClickListener { onLong(); true }
    }
}
