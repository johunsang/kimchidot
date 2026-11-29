package com.kekestudio.kimchi.tools.content

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/** 도구 `attach_photos`: 글쓰기 화면의 사진 버튼을 눌러 첨부 사진(📎)을 올리게 한다 */
class AttachPhotosTool : AgentTool {
    override val name = "attach_photos"
    override fun schema(): JSONObject = fn(name,
        "사용자가 📎 로 첨부한 사진을 지금 글쓰기 화면(블로그·카페 에디터, 인스타 새 게시물)에 넣기: 사진 버튼(또는 파일 칸)을 눌러 파일 고르기 창을 띄우면 첨부 사진이 들어간다. 첨부가 없으면 안내만 돌려준다",
        JSONObject().put("button", s("누를 버튼 글자(기본: 사진·이미지·photo·컴퓨터에서 선택)")), emptyList())
    override fun label(a: JSONObject) = "🖼️ ${ToolText.t(R.string.t_lb_059)}"
    override fun run(env: ToolEnv, a: JSONObject): String {
        val n = Attachments.count()
        if (n == null || n == 0) return Attachments.status()
        val want = a.optString("button").ifBlank { "사진|이미지|photo|image|컴퓨터에서 선택|select from|갤러리" }
        val r = Browser.evalJs("""(function(){
            var re=new RegExp(${ContentJs.q(want)},'i');
            var b=[].find.call(document.querySelectorAll('button,[role=button],a,label,.se-toolbar-item'),function(x){var t=(x.innerText||'')+' '+(x.getAttribute('aria-label')||'')+' '+(x.title||'')+' '+(x.className||'');return re.test(t)&&x.getBoundingClientRect().width>4});
            if(b){ b.scrollIntoView({block:'center'}); b.click(); return 'button:'+((b.innerText||b.getAttribute('aria-label')||'').trim().slice(0,20)); }
            var f=document.querySelector('input[type=file]'); if(f){ f.click(); return 'file'; }
            return 'none'; })()""")
        if (r == "none") return "사진 버튼을 못 찾음. browser_read 로 사진 넣기 버튼 번호를 찾아 browser_click 할 것(${Attachments.status()})"
        Thread.sleep(2500)
        return "사진 넣기를 눌렀음($r) · ${Attachments.status()}. 몇 초 뒤 browser_read 로 사진이 들어갔는지 확인하고, 파일 고르기 창이 남아 있으면 사용자에게 사진을 골라 달라고 할 것"
    }
}
