package com.kekestudio.kimchi.tools.style

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.Agent
import com.kekestudio.kimchi.Browser
import com.kekestudio.kimchi.WritingStyle
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONArray
import org.json.JSONObject

/**
 * 도구 `style_learn`: 내 스레드 글을 모아 문체(말투·길이·줄바꿈·이모지·해시태그·자주 쓰는 말)를 배워 폰에 보관.
 * 이후 초안은 이 문체로 쓴다. 로그인은 사용자가 직접(🔗 연결 → 스레드)
 */
class StyleLearnTool : AgentTool {
    override val name = "style_learn"
    override fun schema(): JSONObject = fn(name,
        "📝 내 문체 학습: 내 스레드 프로필의 글을 모아(최대 40개) 말투·문장 길이·줄바꿈·이모지·해시태그·자주 쓰는 표현을 배워 저장한다. " +
            "이후 스레드·인스타·블로그·댓글 초안은 이 문체로 쓴다. '내 문체 배워', '내 말투로 써줘'(아직 안 배웠으면) 때 쓴다. handle 을 모르면 비워 두면 내 프로필을 찾는다. 1분쯤 걸린다",
        JSONObject().put("platform", JSONObject().put("type", "string").put("enum", JSONArray(listOf("threads"))))
            .put("handle", s("내 스레드 아이디(@ 빼고, 모르면 비움)"))
            .put("forget", JSONObject().put("type", "boolean").put("description", "true=배운 문체 지우기")),
        emptyList())
    override fun label(a: JSONObject) = if (a.optBoolean("forget")) "📝 ${ToolText.t(R.string.t_lb_060)}" else "📝 ${ToolText.t(R.string.t_lb_061)}"

    override fun run(env: ToolEnv, a: JSONObject): String {
        if (a.optBoolean("forget")) { WritingStyle.clear(env.ctx, "threads"); return "스레드 문체를 지웠음" }
        var handle = a.optString("handle").trim().removePrefix("@")
        if (handle.isEmpty()) {
            Browser.open("https://www.threads.com/")
            Thread.sleep(1500)
            handle = Browser.evalJs(FIND_ME).trim('"', ' ')
            if (handle.isEmpty() || handle == "null") return "스레드에 로그인돼 있지 않거나 내 프로필을 못 찾았음. 사용자에게 🔗 연결 → 🧵 스레드에서 로그인하거나 아이디를 알려 달라고 할 것"
        }
        Browser.open("https://www.threads.com/@$handle")
        Thread.sleep(1500)
        val got = LinkedHashSet<String>()
        for (round in 0 until 8) {
            Browser.status("📝 " + ToolText.t(R.string.t_bs_posts, got.size))
            val arr = runCatching { JSONArray(Browser.evalJs(COLLECT.replace("__ME__", handle))) }.getOrDefault(JSONArray())
            for (i in 0 until arr.length()) arr.optString(i).trim().takeIf { it.length >= 6 }?.let { got.add(it) }
            if (got.size >= 40) break
            Browser.evalJs("(function(){window.scrollBy(0, window.innerHeight*1.8);return 'ok'})()"); Thread.sleep(1300)
        }
        if (got.size < 3) return "내 글을 ${got.size}개밖에 못 모았음(글이 적거나 화면을 못 읽음). 사용자에게 글이 더 있는지, 로그인됐는지 확인할 것"
        val posts = got.toList().take(40)
        val input = JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray().put(JSONObject().put("type", "input_text")
            .put("text", posts.mapIndexed { i, p -> "[글 ${i + 1}]\n$p" }.joinToString("\n\n").take(14000)))))
        val guide = runCatching {
            Agent(env.ctx, env.store).text("""
                아래는 한 사람이 스레드에 직접 쓴 글들이다. 이 사람이 쓴 것처럼 새 글을 쓸 수 있게 '문체 안내'를 한국어로 만든다.
                항목별로 짧게(전체 1,200자 안): 말투(반말/존댓말·어미 예: ~함, ~했음, ~요), 글 길이·문단·줄바꿈 습관, 첫 문장 여는 방식, 마무리 방식,
                이모지·기호·ㅋㅋ 사용, 해시태그·멘션 습관, 자주 쓰는 단어·표현(실제 예 5개), 주로 쓰는 주제, 피하는 것(안 쓰는 말투·표현).
                지어내지 말고 글에 실제로 있는 것만. 개인정보(전화·주소·실명)는 적지 않는다.
            """.trimIndent(), input)
        }.getOrElse { return "문체 분석 실패: ${it.message}" }
        if (guide.isBlank()) return "문체 분석 결과가 비었음"
        // 예시는 중간 길이 글 위주로
        val samples = posts.sortedBy { kotlin.math.abs(it.length - 120) }.take(4)
        WritingStyle.save(env.ctx, "threads", guide, samples, posts.size)
        return "스레드 글 ${posts.size}개로 문체를 배워 저장했음(@$handle). 아래 안내를 사용자에게 짧게 요약해 보여 줄 것(show_info 권장):\n$guide"
    }

    companion object {
        /** 내 프로필 아이디 찾기: 아래 메뉴의 '프로필' 링크 */
        private val FIND_ME = """
            (function(){
              var a=[].find.call(document.querySelectorAll('a[href^="/@"]'),function(x){
                var l=(x.getAttribute('aria-label')||'')+' '+((x.querySelector('svg')||{}).getAttribute?x.querySelector('svg').getAttribute('aria-label')||'':'');
                return /프로필|Profile/i.test(l);});
              if(!a) return '';
              return a.getAttribute('href').replace(/^\/@/,'').split(/[/?#]/)[0];
            })()
        """.trimIndent()

        /** 프로필 화면에서 내 글 본문만 뽑기(글 상자마다 가장 긴 글 덩어리, 아이디·시간·숫자 줄 빼기) */
        private val COLLECT = """
            (function(){
              var me='__ME__', out=[];
              var boxes=document.querySelectorAll('div[data-pressable-container="true"]');
              if(!boxes.length) boxes=document.querySelectorAll('article');
              [].forEach.call(boxes,function(b){
                var au=b.querySelector('a[href^="/@"]'); if(au && au.getAttribute('href').indexOf('/@'+me)!==0) return;
                var best='';
                [].forEach.call(b.querySelectorAll('[dir="auto"]'),function(e){
                  var t=(e.innerText||'').trim();
                  if(t===me||/^\d+[초분시일주]|^\d+[smhdw]$|^[\d.,천만KM]+$|^(번역하기|Translate|더 보기|More)$/i.test(t)) return;
                  if(t.length>best.length) best=t;
                });
                best=best.replace(/\s*(번역하기|번역 보기|Translate|See translation)\s*$/,'').trim();
                if(best.length>=6) out.push(best);
              });
              return JSON.stringify(out);
            })()
        """.trimIndent()
    }
}
