package com.kekestudio.kimchi.tools.phone

import android.content.Intent
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.meeting.MeetingActivity
import com.kekestudio.kimchi.meeting.MeetingNotes
import com.kekestudio.kimchi.meeting.MeetingNotion
import com.kekestudio.kimchi.meeting.MeetingRecService
import com.kekestudio.kimchi.meeting.MeetingWork
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolText
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 회의 녹음·회의록(phone_more what=meeting 으로 부른다). action=open|record|list|get */
class MeetingTool : AgentTool {
    override val name = "meeting_note"
    override fun schema(): JSONObject = fn(name, "회의 녹음·회의록",
        JSONObject().put("action", s("open|record|list|get")).put("id", s("회의 id")).put("save_notion", JSONObject().put("type", "boolean")), listOf("action"))
    override fun label(a: JSONObject) = "🎙 ${ToolText.t(R.string.mt_title)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        return when (a.optString("action")) {
            "open", "record" -> {
                val rec = a.optString("action") == "record"
                ctx.startActivity(Intent(ctx, MeetingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("start", rec))
                when {
                    MeetingRecService.running -> "이미 녹음 중(${MeetingNotes.clock(MeetingRecService.elapsed() / 1000.0)}). 회의록 화면을 열었음. 멈춤을 누르면 화자별 받아쓰기와 회의록이 자동으로 만들어짐"
                    rec -> "회의록 화면을 열고 녹음을 시작함(마이크 허락 창이 뜰 수 있음). 끝나면 [멈춤] → 화자별 받아쓰기 → 회의록 자동 정리 → 보관함 저장. 짧게 알릴 것"
                    else -> "회의록 화면을 열었음(녹음 시작·파일 불러오기·지난 회의록)"
                } + if (!MeetingNotes.canTranscribe(ctx)) ". ⚠ 받아쓰기에 OpenAI API 키나 제미나이 키가 필요함(설정 > AI 키). ChatGPT 로그인만으로는 OpenAI 가 음성을 막음" else ""
            }
            "list" -> MeetingNotes.list(ctx).take(15).joinToString("\n") { m ->
                "id=${m.id} · ${MeetingNotes.titleOf(m.minutes, m.title)} · ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(m.at))} · ${MeetingNotes.clock(m.dur.toDouble())} · 화자 ${MeetingNotes.speakers(m).size}명" +
                    (if (MeetingWork.busy == m.id) " · 정리 중" else if (m.minutes.isBlank()) " · 회의록 없음" else "")
            }.ifBlank { "저장된 회의록 없음. action=record 로 녹음 시작 가능" }
            "get" -> {
                val m = a.optString("id").takeIf { it.isNotBlank() }?.let { MeetingNotes.get(ctx, it) } ?: MeetingNotes.list(ctx).firstOrNull() ?: return "회의록 없음"
                if (m.lines.isEmpty()) return if (MeetingWork.busy == m.id) "아직 받아쓰는 중. 잠시 뒤 다시" else "받아쓰기 없음(실패). 회의록 화면에서 [다시 받아쓰기]"
                val cfg = MeetingNotes.notionCfg(ctx)
                val md = MeetingNotes.markdown(ctx, m, cfg.transcript).take(30000)
                if (a.optBoolean("save_notion")) {
                    // 사용자가 노션 저장을 직접 부탁함(회의록 화면 [노션에 저장]·자동 저장·대화) → 앱이 노션 설정대로 직접 저장(MeetingNotion)
                    if (m.minutes.isBlank()) return "아직 회의록이 없음(정리 중이거나 실패). 회의록 화면에서 [다시 정리] 뒤 다시"
                    val url = runCatching { MeetingNotion.save(ctx, m) }.getOrElse { return "노션 저장 실패: ${it.message}. 이 이유를 그대로 짧게 알리고 끝낼 것(다른 방법으로 다시 저장하지 말 것)" }
                    "노션 저장 끝: $url (설정: ${cfg.mode}${if (cfg.mode != "new") " " + cfg.url else ""}). show_links 로 이 주소 하나만 보여 주고 한 줄로 알린다. 할 일·일정·메모는 추가하지 않는다"
                } else "id=${m.id}\n아래 마크다운을 그대로 쓰면 됨(노션에 넣으려면 save_notion=true 로 다시 get):\n\n$md"
            }
            else -> "action 은 open|record|list|get"
        }
    }
}
