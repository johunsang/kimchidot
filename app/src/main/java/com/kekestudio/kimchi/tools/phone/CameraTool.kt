package com.kekestudio.kimchi.tools.phone

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.net.Uri
import com.kekestudio.kimchi.phone.MediaIo
import com.kekestudio.kimchi.phone.PhoneActions
import com.kekestudio.kimchi.phone.Vision
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import org.json.JSONObject

/** 도구 `camera_take`: 시스템 카메라로 사진·영상 찍기 → 갤러리 저장·첨부, 사진은 AI 가 바로 본다 */
class CameraTool : AgentTool {
    override val name = "camera_take"
    override fun schema(): JSONObject = fn(name,
        "📷 카메라로 사진(photo) 또는 영상(video) 찍기. 찍은 건 갤러리(Pictures/Kimchi, Movies/Kimchi)에 저장되고 📎 첨부가 된다. 사진은 바로 다음에 AI 에게 보이니 " +
            "무엇인지·글자 읽기·번역·상품 검색어(쿠팡·네이버)·영수증·명함 정리를 이어서 한다",
        JSONObject().put("mode", PhoneToolKit.e("찍을 것", "photo", "video")), listOf("mode"))
    override fun label(a: JSONObject) = if (a.optString("mode") == "video") "🎥 ${ToolText.t(R.string.t_lb_115)}" else "📷 ${ToolText.t(R.string.t_lb_116)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val video = a.optString("mode") == "video"
        val att = (if (video) PhoneActions.takeVideo(env.ctx) else PhoneActions.takePhoto(env.ctx)) ?: return "찍지 않았음(사용자가 취소했거나 카메라 앱이 없음)"
        com.kekestudio.kimchi.phone.Attachments.freshForAi = false
        val u = Uri.parse(att.uri)
        if (video) MediaIo.videoFrame(env.ctx, u)?.let { Vision.add("찍은 영상 첫 화면", MediaIo.bitmapDataUrl(it)) }
        else MediaIo.dataUrl(env.ctx, u)?.let { Vision.add("방금 찍은 사진", it) }
        PhoneToolKit.attsCard(env, if (video) "🎥 " + ToolText.t(R.string.t_pc_rec_video) else "📷 " + ToolText.t(R.string.t_pc_photo), listOf(att))
        return "${if (video) "영상" else "사진"}을 찍어 저장·첨부함: ${att.uri}. 바로 다음 메시지에 그 사진이 보인다"
    }
}
