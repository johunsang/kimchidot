package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.phone.PhoneFiles
import com.kekestudio.kimchi.phone.PhoneHub
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `files_list`: 폰의 사진·영상·음악·다운로드·문서 목록·검색·최근 파일 → 파일 카드 */
class FilesListTool : AgentTool {
    override val name = "files_list"
    override fun schema(): JSONObject = fn(name,
        "폰 파일(드라이브) 목록·검색: 사진·영상·음악·다운로드·문서·최근 파일. 결과는 파일 카드(열기·공유·첨부 버튼)로 보여 준다. 다른 앱이 만든 문서가 안 보이면 file_pick 으로 사용자가 고르게 한다",
        JSONObject().put("kind", PhoneToolKit.e("종류", "images", "videos", "audio", "downloads", "documents", "recent"))
            .put("query", s("파일 이름에 들어간 글자(없으면 전체)"))
            .put("days", PhoneToolKit.n("최근 며칠 안의 것만(0=전체)"))
            .put("limit", PhoneToolKit.n("개수(기본 12, 최대 40)")),
        listOf("kind"))
    override fun label(a: JSONObject) = "📁 ${ToolText.t(R.string.t_lb_109)} · ${a.optString("kind")} ${a.optString("query")}".trim()
    override fun run(env: ToolEnv, a: JSONObject): String {
        val kind = a.optString("kind", "recent")
        // 스토어·홈페이지 판은 갤러리 전체를 읽지 않는다(사진 선택창만). 권한을 켜라고 안내하면 사용자가 켤 수 없는 것을 찾게 된다
        if (kind in setOf("images", "videos", "recent") && !com.kekestudio.kimchi.Perms.galleryReadable(env.ctx))
            return "이 앱은 갤러리 전체 목록을 읽지 않음(사진 선택창으로 사용자가 고른 것만 읽음). 권한을 허용하라고 안내하지 말 것. 바로 file_pick(kind=${if (kind == "videos") "videos" else "images"}) 을 불러 사용자가 고르게 할 것"
        if (!PhoneHub.ensure(env.ctx, PhoneFiles.permsFor(kind))) return "사진·파일 읽기 권한이 없어 목록을 못 봄. 사용자에게 권한을 허락하거나 file_pick 으로 직접 고르라고 안내"
        val list = PhoneFiles.list(env.ctx, kind, a.optString("query"), a.optInt("days"), a.optInt("limit", 12).coerceIn(1, 40))
        if (list.isEmpty()) return "찾은 파일 없음(kind=$kind). 안드로이드 11+ 는 다른 앱이 만든 문서가 목록에 안 보일 수 있으니 file_pick 을 권함"
        val title = mapOf("images" to "🖼 " + ToolText.t(R.string.t_pc_f_images), "videos" to "🎬 " + ToolText.t(R.string.t_pc_f_videos), "audio" to "🎵 " + ToolText.t(R.string.t_pc_f_audio),
            "downloads" to "⬇️ " + ToolText.t(R.string.t_pc_f_downloads), "documents" to "📄 " + ToolText.t(R.string.t_pc_f_documents), "recent" to "🕘 " + ToolText.t(R.string.t_pc_f_recent))[kind] ?: ("📁 " + ToolText.t(R.string.t_lb_109))
        PhoneToolKit.files(env, title + (a.optString("query").takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), list)
        return "파일 카드를 보여 줬음(${list.size}개):\n" + PhoneToolKit.describe(list)
    }
}
